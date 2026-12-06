# Roteiro do vídeo (máx. 10 minutos)

O PDF pede: documentação, arquitetura escolhida e o projeto funcionando.

Antes de gravar: `docker compose up -d --build`, rode `python3 scripts/demo.py` uma vez (gera os
vídeos de teste em `scripts/output/`) e deixe abertas as abas: aplicação (:9000), Grafana (:3000),
RabbitMQ (:15672), Mailpit (:8025) e o repositório no GitHub (README, `docs/ARQUITETURA.md`,
aba Actions).

| Tempo | Cena | O que mostrar / falar |
|---|---|---|
| 0:00 - 0:45 | Problema | Projeto base: processa o vídeo dentro da requisição, disco local, sem login, sem fila. Em pico, perde requisições e não escala |
| 0:45 - 2:30 | Arquitetura | Diagrama de containers (`docs/ARQUITETURA.md` §3): Kong, 4 microsserviços, RabbitMQ, PostgreSQL, Redis, S3. Por que fila + workers. Tabela requisito → solução (§2) |
| 2:30 - 3:30 | Garantias | Diagrama §5: outbox, fila durável, confirms, ack após processar, retry, DLQ, idempotência. "Pico vira fila, não erro" |
| 3:30 - 6:00 | Demo funcional | Na interface: criar conta, login; tentar a API sem token (401). Enviar 3 vídeos + 1 corrompido de uma vez; ver PENDING → PROCESSING → COMPLETED/FAILED; baixar e abrir um `.zip`; mostrar o e-mail de falha no Mailpit |
| 6:00 - 7:30 | Escala e pico | `docker compose up -d --scale processor-service=4`; `python3 scripts/demo.py --peak 30`; no Grafana a fila sobe e é drenada, vídeos em processamento por worker, 30/30 aceitos |
| 7:30 - 8:30 | Qualidade | Estrutura hexagonal; um `.feature` em português; ITs com Testcontainers; tabela de cobertura (§9); `./mvnw verify` |
| 8:30 - 9:30 | CI/CD e infra | Aba Actions: testes por serviço → imagens no GHCR → deploy; `k8s/` com HPA e KEDA opcional; scripts do banco (`infra/postgres`, Flyway) |
| 9:30 - 10:00 | Fechamento | Requisitos atendidos e próximos passos (§13) |
