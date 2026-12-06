# FIAP X - Arquitetura da plataforma de processamento de vídeos

## 1. Contexto

O projeto base (`projeto-fiapx`, em Go) é um único processo que recebe o vídeo, roda o `ffmpeg`
**dentro da requisição HTTP**, grava tudo em disco local e lista os `.zip` de todos. Problemas:

| Problema do projeto base | Consequência |
|---|---|
| Processamento síncrono na requisição | Vídeo longo = requisição presa por minutos; poucos uploads simultâneos derrubam o servidor |
| Sem fila | Em pico, requisições estouram timeout ou se perdem |
| Sem usuários | Qualquer um vê e baixa os arquivos de todos |
| Disco local | Não escala horizontalmente (outra réplica não enxerga os arquivos) |
| Sem persistência de status | Não há como saber se um vídeo falhou |
| Sem testes, CI/CD, observabilidade | Sem garantia de qualidade nem visibilidade |

A nova versão mantém a regra de negócio (extrair 1 frame por segundo com `ffmpeg` e entregar um
`.zip`) e redesenha o resto como **microsserviços orientados a eventos**.

## 2. Requisitos e como são atendidos

| Requisito (PDF) | Solução |
|---|---|
| Processar mais de um vídeo ao mesmo tempo | Upload de vários arquivos por requisição; `processor-service` com N consumidores por réplica e N réplicas (HPA/`--scale`) consumindo a mesma fila |
| Em picos, não perder requisição | Upload confirmado só depois de gravar vídeo (S3) + registro + evento no **outbox** (mesma transação); fila **durável** com mensagens persistentes, *publisher confirms*, *ack* manual após o processamento, *retry* e **DLQ** |
| Protegido por usuário e senha | `auth-service`: cadastro, senha com BCrypt, login emite **JWT**; os outros serviços validam o token; rate limit no login (Kong) |
| Listagem de status dos vídeos do usuário | `GET /api/videos` (só os do dono), com cache Redis; status `PENDING → PROCESSING → COMPLETED/FAILED` |
| Notificar o usuário em caso de erro | `notification-service` consome `video.processing.failed` e envia e-mail (também avisa o sucesso, configurável) |
| Persistir os dados | PostgreSQL (usuários, vídeos, outbox) com migrations Flyway; arquivos em object storage S3 |
| Arquitetura escalável | Serviços stateless, fila entre API e workers, storage compartilhado, HPA no Kubernetes |
| Versionado no GitHub | Monorepo `fiapx-video-platform` |
| Testes que garantam qualidade | Unitários, BDD (Cucumber), integração com Testcontainers; JaCoCo bloqueia o build abaixo de 80% |
| CI/CD | GitHub Actions: testes por serviço → imagens no GHCR → deploy no Kubernetes |

## 3. Visão de containers (C4 nível 2)

```mermaid
flowchart LR
    user([Usuário<br/>navegador / API])

    subgraph edge[Borda]
        kong[Kong API Gateway<br/>roteamento, rate limit,<br/>correlation-id, métricas]
    end

    subgraph services[Microsserviços - Java 21 / Spring Boot 4]
        auth[auth-service<br/>cadastro e login, JWT]
        video[video-service<br/>upload, status, download<br/>+ interface web]
        proc[processor-service<br/>worker ffmpeg + zip<br/>N réplicas]
        notif[notification-service<br/>e-mail]
    end

    subgraph data[Dados e mensageria]
        pgauth[(PostgreSQL<br/>auth_db)]
        pgvideo[(PostgreSQL<br/>video_db + outbox)]
        redis[(Redis<br/>cache e idempotência)]
        s3[(Object storage S3<br/>vídeos e .zip)]
        mq{{RabbitMQ<br/>fiapx.video.events}}
        smtp[SMTP<br/>Mailpit local]
    end

    user -->|HTTPS| kong
    kong -->|/api/auth| auth
    kong -->|/api/videos, /| video
    auth --> pgauth
    video --> pgvideo
    video --> redis
    video -->|grava vídeo / lê zip| s3
    video -->|video.uploaded<br/>via outbox| mq
    mq -->|processor.video-uploaded| proc
    proc -->|baixa vídeo / grava zip| s3
    proc -->|video.processing.*| mq
    mq -->|video.processing-status| video
    mq -->|notification.processing-results| notif
    notif --> redis
    notif --> smtp
```

Cada serviço tem uma responsabilidade e escala de forma independente. Nenhum serviço lê o banco do
outro (*database per service*); a integração é só por eventos (e pelo JWT, validado localmente
com o segredo compartilhado, sem chamada síncrona ao `auth-service`).

| Serviço | Responsabilidade | Dados próprios | Escala por |
|---|---|---|---|
| auth-service | Usuários e emissão de JWT | `auth_db.users` | requisições de login |
| video-service | API de vídeos, interface web, outbox | `video_db.videos`, `video_db.outbox_messages`, cache | requisições HTTP / uploads |
| processor-service | Extração de frames e geração do `.zip` | nenhum (stateless) | **tamanho da fila** / CPU |
| notification-service | E-mails ao usuário | chaves de idempotência no Redis | volume de eventos |

## 4. Fluxo principal

```mermaid
sequenceDiagram
    autonumber
    actor U as Usuário
    participant K as Kong
    participant A as auth-service
    participant V as video-service
    participant S3 as Object storage
    participant DB as PostgreSQL (video_db)
    participant Q as RabbitMQ
    participant P as processor-service (N réplicas)
    participant N as notification-service

    U->>K: POST /api/auth/login
    K->>A: login
    A-->>U: JWT
    U->>K: POST /api/videos (vários arquivos + JWT)
    K->>V: upload
    V->>V: valida token e formatos
    V->>S3: grava cada vídeo
    V->>DB: BEGIN; INSERT videos (PENDING); INSERT outbox; COMMIT
    V-->>U: 202 Accepted (ids, status PENDING)
    loop a cada 500 ms (relay do outbox)
        V->>DB: SELECT ... FOR UPDATE SKIP LOCKED
        V->>Q: publica video.uploaded (persistente, aguarda confirm)
        V->>DB: marca publicado
    end
    Q->>P: video.uploaded (prefetch 1)
    P->>Q: video.processing.started
    P->>S3: baixa o vídeo
    P->>P: ffmpeg -vf fps=1 → frames → .zip
    P->>S3: grava frames.zip
    P->>Q: video.processing.completed (aguarda confirm)
    P-->>Q: ack da mensagem de entrada
    Q->>V: status → atualiza vídeo, invalida cache
    Q->>N: resultado → e-mail ao usuário
    U->>K: GET /api/videos (polling da interface)
    K->>V: lista (Redis → PostgreSQL)
    U->>K: GET /api/videos/{id}/download
    V->>S3: stream do .zip
    V-->>U: frames.zip
```

## 5. Garantias contra perda e duplicidade

```mermaid
flowchart TD
    up[upload aceito] --> outbox[(outbox na mesma<br/>transação do vídeo)]
    outbox -->|relay com publisher confirm| q1[[processor.video-uploaded<br/>durável]]
    q1 --> w{worker}
    w -->|sucesso| done[COMPLETED + ack]
    w -->|vídeo inválido<br/>ffmpeg falhou / sem frames / timeout| failed[FAILED + ack<br/>sem retry: não adianta]
    w -->|falha de infraestrutura<br/>storage, broker, disco| retry[retry com backoff<br/>2s, 4s, 8s]
    retry --> w
    retry -->|esgotou| dlq[[processor.video-uploaded.dlq]]
    dlq --> failed2[FAILED: "tente novamente"]
    failed --> mail[e-mail ao usuário]
    failed2 --> mail
```

- **Nada se perde no caminho API → fila.** O `202` só é devolvido depois do commit que grava o
  vídeo e o evento juntos (*transactional outbox*). Se o RabbitMQ estiver fora, o evento espera
  no banco (métrica `fiapx_outbox_pending`) e é publicado quando o broker volta.
- **Nada se perde na fila.** Filas duráveis, mensagens persistentes, *publisher confirms* no
  produtor e *ack* só depois que o resultado foi publicado. Se um worker morrer no meio, a
  mensagem volta para a fila e outro worker a processa.
- **Pico vira fila, não erro.** O upload é rápido (só grava o arquivo); o trabalho pesado fica na
  fila. Com `prefetch=1`, cada consumidor pega um vídeo por vez e o resto espera no broker,
  não na memória dos workers. Mais réplicas drenam a fila mais rápido.
- **Erros classificados.** Vídeo inválido falha na hora (o usuário é avisado sem esperar
  retries). Falha transitória é tentada de novo; se persistir, a DLQ transforma em `FAILED`. Um
  alerta do Prometheus dispara se houver mensagens em DLQ.
- **Duplicatas são inofensivas (at-least-once + consumidores idempotentes).**
  - O status do vídeo só avança (`PENDING → PROCESSING → COMPLETED/FAILED`); evento repetido ou
    fora de ordem é ignorado. `@Version` (lock otimista) evita sobrescrita concorrente.
  - Os ids dos eventos do worker são determinísticos (`videoId + status`); o
    `notification-service` guarda no Redis os ids já notificados (TTL de 7 dias) e não manda o
    mesmo e-mail duas vezes.
  - O `.zip` é gravado sempre na mesma chave, então reprocessar sobrescreve em vez de duplicar.

## 6. Escalabilidade

- **Workers:** `PROCESSOR_CONCURRENCY` consumidores por réplica × número de réplicas.
  Localmente: `docker compose up -d --scale processor-service=4`. No Kubernetes: HPA por CPU
  (2 a 10 réplicas, `k8s/apps/hpa.yaml`) ou, opcionalmente, KEDA escalando pelo **tamanho da
  fila** (`k8s/optional/keda-processor.yaml`), que é a métrica mais fiel para esse tipo de carga.
- **API:** `video-service` e `auth-service` são stateless (JWT, arquivos no S3, cache no Redis):
  qualquer réplica atende qualquer requisição. O relay do outbox usa `FOR UPDATE SKIP LOCKED`, então
  várias réplicas publicam em paralelo sem duplicar.
- **Arquivos:** object storage S3 (SeaweedFS localmente; Amazon S3 em nuvem, só mudando endpoint e
  credenciais). Uploads de até 1 GB por arquivo, gravados em streaming (disco temporário, não memória).
- **Banco:** índice `(owner_id, created_at)` para a listagem; a listagem (consultada a cada 3 s pela
  interface) fica em cache no Redis por 60 s e é invalidada a cada mudança de status.

## 7. Segurança

- Senhas com BCrypt; mensagem única para "e-mail inexistente" e "senha errada".
- JWT HS256 com emissor e expiração; validado em cada serviço (`sub` = id do usuário).
- Isolamento por dono: um usuário não lista, consulta nem baixa vídeo de outro (retorna 404, sem
  revelar que o vídeo existe).
- Kong é a única porta de entrada; serviços, bancos e broker ficam na rede interna.
  Rate limiting em `/api/auth`.
- Segredos fora do código: `.env` (local), `secretGenerator` do Kustomize e GitHub Secrets (CD).
- Validação de formato (mp4, avi, mov, mkv, wmv, flv, webm), tamanho máximo e quantidade de arquivos.
- Containers rodando com usuário não-root.

## 8. Observabilidade

- **Métricas:** Micrometer/Prometheus em todos os serviços + RabbitMQ (profundidade de cada fila)
  + Kong. Métricas de negócio: `fiapx_videos_uploaded_total`, `fiapx_videos_status_changed_total`,
  `fiapx_video_processing_seconds` (histograma, por resultado), `fiapx_video_processing_active`,
  `fiapx_outbox_pending`, `fiapx_notifications_sent_total`.
- **Dashboard Grafana** provisionado automaticamente (`infra/grafana/dashboards/fiapx-overview.json`):
  vídeos enviados/concluídos/falhos, fila e DLQs, vídeos em processamento por worker, p50/p95 do
  tempo de processamento, requisições e erros HTTP, outbox, notificações, memória.
- **Alertas** (`infra/prometheus/alerts.yml`): mensagens em DLQ, fila acumulando, outbox parado,
  serviço fora do ar.
- **Health checks:** `/actuator/health/liveness` e `/readiness` usados pelas probes do Kubernetes.
  A readiness do `video-service` depende só do banco: se o broker ou o Redis caírem, o serviço
  continua aceitando uploads (outbox) e listando (direto do banco).
- **Rastreabilidade:** o Kong gera `X-Correlation-ID` em cada requisição.

## 9. Qualidade de software

- **Arquitetura hexagonal** em cada serviço: `domain` (regras, sem framework) → `application`
  (casos de uso e portas) → `infrastructure` (JPA, RabbitMQ, S3, ffmpeg, SMTP, Redis) e
  `presentation` (REST). Os casos de uso são testados com dublês em memória das portas.
- **Pirâmide de testes** (90 testes executados no `verify`):
  - unitários de domínio e casos de uso;
  - testes web (`@WebMvcTest`) com segurança real (JWT válido, inválido, expirado);
  - **BDD** em português (Cucumber), um `.feature` por serviço descrevendo os requisitos;
  - **integração com Testcontainers**: PostgreSQL + Flyway, RabbitMQ, Redis, SeaweedFS (S3) e
    Mailpit (SMTP) reais, cobrindo upload → outbox → fila → status → cache → download, o worker
    com DLQ, e o e-mail único mesmo com reentrega.
  - O `ffmpeg` é isolado atrás da porta `FrameExtractor`; nos testes um script simula sucesso,
    vídeo corrompido, vídeo sem frames e timeout.
- **Cobertura** (JaCoCo, unitários + integração), com mínimo de 80% exigido no build:

  | Serviço | Linhas cobertas |
  |---|---|
  | auth-service | 97,6% |
  | video-service | 96,7% |
  | processor-service | 89,3% |
  | notification-service | 97,8% |

- SonarQube/SonarCloud opcional no pipeline (quality gate), habilitado por secret.

## 10. CI/CD

```mermaid
flowchart LR
    pr[Pull request / push na main] --> t1[auth-service<br/>verify]
    pr --> t2[video-service<br/>verify]
    pr --> t3[processor-service<br/>verify]
    pr --> t4[notification-service<br/>verify]
    t1 & t2 & t3 & t4 --> img[Build e push das 4 imagens<br/>ghcr.io, tag = SHA]
    img --> dep[kubectl apply -k k8s/<br/>imagens do commit<br/>rollout status]
```

`.github/workflows/ci-cd.yml`: em PR roda só os testes (matriz por serviço, com relatórios de
cobertura e BDD como artefatos). Em push na `main` também publica as imagens no GitHub Container
Registry (sem secrets extras: usa o `GITHUB_TOKEN`) e, se `DEPLOY_ENABLED=true`, faz o deploy no
cluster com as imagens daquele commit.

## 11. Decisões (ADRs resumidos)

| # | Decisão | Alternativas | Motivo |
|---|---|---|---|
| 1 | Java 21 + Spring Boot 4 | Go (base) | Stack dominada pela equipe; ecossistema maduro (AMQP, JPA, Security, Micrometer) |
| 2 | RabbitMQ | Kafka, SQS | Fila de trabalho com ack, retry e DLQ nativos; simples de operar; Kafka é melhor para streaming/replay, que não é o caso |
| 3 | Transactional outbox | Publicar direto após salvar | Evita vídeo salvo sem evento (ou evento sem vídeo) se o broker falhar |
| 4 | Object storage S3 (SeaweedFS local) | Disco local, banco | Arquivos grandes fora do banco e acessíveis a todas as réplicas; troca por Amazon S3 sem mudar código. MinIO foi descartado porque as imagens oficiais deixaram de ser distribuídas publicamente |
| 5 | Worker sem banco, status via eventos | Worker gravando no banco do video-service | Mantém *database per service*; o worker fica stateless e escala livremente |
| 6 | JWT validado localmente | Gateway chamando o auth-service a cada requisição | Sem ponto único de falha nem latência extra por requisição |
| 7 | Redis para cache e idempotência | Cache em memória | Compartilhado entre réplicas; o cache é opcional (falha de Redis não derruba a listagem) |
| 8 | Monorepo multi-módulo | Um repositório por serviço | Um único link de entrega, um `./mvnw verify`; os serviços continuam independentes (sem código compartilhado, imagens e deploys separados) |
| 9 | Contrato de eventos duplicado em cada serviço | Biblioteca compartilhada | Evita acoplamento de versão entre serviços; consumidores ignoram campos desconhecidos |

## 12. Recursos e scripts entregues

- Banco: `infra/postgres/init.sql` (cria `auth_db` e `video_db`), migrations Flyway em
  `*/src/main/resources/db/migration` e o esquema consolidado em `infra/postgres/schema.sql`.
- Mensageria: topologia declarada pelos serviços (`RabbitTopology.java`), documentada na seção 3.
- Infra local: `docker-compose.yml`; Kubernetes: `k8s/` (Kustomize, HPA, KEDA opcional).
- Gateway: `infra/kong/kong.yml`. Observabilidade: `infra/prometheus`, `infra/grafana`.

## 13. Evolução (fora do escopo atual)

- Na AWS: RDS, ElastiCache, Amazon MQ, S3 (com URLs pré-assinadas para upload/download direto,
  tirando o tráfego de arquivos da API) e SES para e-mail.
- Política de ciclo de vida no bucket (apagar vídeos de origem após o processamento).
- Notificação em tempo real (WebSocket/SSE) no lugar do polling da interface.
- Tracing distribuído (OpenTelemetry) e logs centralizados.
