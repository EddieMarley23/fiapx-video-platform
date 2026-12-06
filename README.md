# FIAP X - Plataforma de Processamento de Vídeos

Hackathon SOAT - Fase 5. Evolução do projeto base (um único processo Go que extraía os frames de
um vídeo dentro da requisição) para uma plataforma de **microsserviços em Java 21 / Spring Boot 4**:
o usuário se cadastra, envia **vários vídeos de uma vez**, acompanha o **status** de cada um, recebe
**e-mail** se algo falhar e baixa um `.zip` com os frames.

- Arquitetura, decisões e garantias: [`docs/ARQUITETURA.md`](docs/ARQUITETURA.md)
- Roteiro do vídeo de apresentação: [`docs/ROTEIRO-VIDEO.md`](docs/ROTEIRO-VIDEO.md)

```
Usuário ──▶ Kong ──▶ auth-service ──▶ PostgreSQL (auth_db)
                └──▶ video-service ─▶ PostgreSQL (video_db + outbox), Redis, S3
                          │  ▲
                 video.uploaded │  video.processing.*
                          ▼  │
                       RabbitMQ ──▶ processor-service (N réplicas, ffmpeg) ─▶ S3
                          └──────▶ notification-service ─▶ SMTP, Redis
```

| Serviço | Porta interna | Função |
|---|---|---|
| `auth-service` | 8081 | Cadastro, login (BCrypt + JWT) |
| `video-service` | 8082 | Upload múltiplo, listagem de status, download do `.zip`, interface web, outbox |
| `processor-service` | 8083 | Worker: consome a fila, roda o `ffmpeg`, gera e grava o `.zip` |
| `notification-service` | 8084 | E-mail de falha (e de sucesso) com idempotência |

Stack: RabbitMQ, PostgreSQL + Flyway, Redis, object storage S3 (SeaweedFS), Kong, Prometheus +
Grafana, Docker Compose, Kubernetes (Kustomize + HPA), GitHub Actions.

## Como rodar

Pré-requisitos: Docker com Compose v2 e Java 21 (só para rodar os testes fora do Docker).

```bash
cp .env.example .env          # defina JWT_SECRET
docker compose up -d --build
```

| Endereço | O quê |
|---|---|
| http://localhost:9000 | Aplicação (interface web, via Kong) |
| http://localhost:9000/api/videos/swagger-ui.html | Swagger do video-service |
| http://localhost:9000/api/auth/swagger-ui.html | Swagger do auth-service |
| http://localhost:3000 | Grafana (admin / `GRAFANA_ADMIN_PASSWORD`), dashboard "FIAP X" |
| http://localhost:9090 | Prometheus (alertas em *Alerts*) |
| http://localhost:15672 | RabbitMQ (filas e DLQs) |
| http://localhost:8025 | Mailpit (e-mails enviados) |

Portas configuráveis no `.env` (`GATEWAY_PORT`, `GRAFANA_PORT`, ...).

Mais workers em paralelo: `docker compose up -d --scale processor-service=4`.

Se o build de imagens for lento ou instável na sua máquina, compile no host e rode sem build:

```bash
./mvnw -DskipTests package
docker compose -f docker-compose.yml -f docker-compose.jars.yml up -d
```

### Demonstração automatizada

```bash
python3 scripts/demo.py             # cadastro, login, 3 vídeos válidos + 1 corrompido, status, download, e-mail
python3 scripts/demo.py --peak 30   # 30 uploads simultâneos: acompanhe a fila no Grafana
```

Os vídeos de teste são gerados com o `ffmpeg` da imagem do processor e ficam em `scripts/output/`.

## API

Todas as rotas passam pelo gateway (`http://localhost:9000`). As de vídeo exigem
`Authorization: Bearer <token>`.

| Método | Rota | Descrição |
|---|---|---|
| POST | `/api/auth/register` | `{name, email, password}` → 201 |
| POST | `/api/auth/login` | `{email, password}` → `{accessToken, tokenType, expiresIn}` |
| POST | `/api/videos` | multipart, um ou mais arquivos no campo `files` → 202 com os vídeos em `PENDING` |
| GET | `/api/videos` | vídeos do usuário com status (`PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`) |
| GET | `/api/videos/{id}` | um vídeo |
| GET | `/api/videos/{id}/download` | `.zip` com os frames (409 se ainda não concluiu) |

```bash
TOKEN=$(curl -s localhost:9000/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"ana@fiapx.com","password":"senha-segura"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["accessToken"])')
curl -H "Authorization: Bearer $TOKEN" -F files=@aula1.mp4 -F files=@aula2.mp4 localhost:9000/api/videos
curl -H "Authorization: Bearer $TOKEN" localhost:9000/api/videos
```

## Testes

```bash
./mvnw verify                          # todos os serviços
./mvnw -pl video-service -am verify    # um serviço
```

- Unitários (domínio e casos de uso), web (`@WebMvcTest` com JWT), **BDD** (Cucumber, cenários em
  português em `*/src/test/resources/features`) e **integração** (`*IT`, Testcontainers com
  PostgreSQL, RabbitMQ, Redis, SeaweedFS e Mailpit reais). Os ITs precisam de Docker.
- O build falha com cobertura de linhas abaixo de 80% (JaCoCo, unitários + integração).
  Relatório: `*/target/site/jacoco-merged/index.html`; BDD: `*/target/cucumber-report.html`.

## Banco de dados e recursos

- `infra/postgres/init.sql`: cria `auth_db` e `video_db` (executado na primeira subida do Postgres).
- Tabelas: migrations Flyway em `auth-service/.../db/migration` e `video-service/.../db/migration`,
  aplicadas na inicialização. Esquema consolidado: `infra/postgres/schema.sql`.
- Filas, exchanges e DLQs: declaradas pelos serviços na inicialização (`RabbitTopology.java`).
- Bucket S3: criado pelo `video-service` na inicialização.

## Kubernetes

```bash
cp k8s/secrets.env.example k8s/secrets.env   # ajuste os segredos
kubectl apply -k k8s/
```

Sobe infraestrutura de demonstração (Postgres, Redis, RabbitMQ, SeaweedFS, Mailpit), os quatro
serviços com probes e limites, HPA (processor 2→10, video 2→6, auth 2→4) e o Kong em NodePort
`30900`. `k8s/optional/keda-processor.yaml` escala os workers pelo tamanho da fila.

## CI/CD

`.github/workflows/ci-cd.yml`:

1. **PR e push na `main`:** `verify` de cada serviço em paralelo (inclui Testcontainers e a trava
   de cobertura); relatórios como artefatos; SonarCloud se `SONAR_TOKEN` existir.
2. **Push na `main`:** imagens publicadas em `ghcr.io/<owner>/fiapx-<serviço>:<sha>`.
3. **Deploy** (com `DEPLOY_ENABLED=true` e o secret `KUBE_CONFIG`): `kubectl apply -k k8s/`
   com as imagens do commit e espera o rollout.

## Estrutura

```
auth-service/ video-service/ processor-service/ notification-service/
  src/main/java/br/com/fiapx/<serviço>/
    domain/          regras de negócio, sem framework
    application/     casos de uso, portas, contratos de eventos
    infrastructure/  JPA, RabbitMQ, S3, ffmpeg, SMTP, Redis, JWT
    presentation/    controllers REST
infra/      postgres, kong, prometheus, grafana, seaweedfs
k8s/        manifestos Kustomize
docs/       arquitetura e roteiro do vídeo
scripts/    demo.py
```
