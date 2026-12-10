# BTC-Kotlin: plataforma de investimento em bitcoin

Plataforma multitenant em que cada cliente tem uma conta isolada com saldo em reais, compra e vende
bitcoin pela cotação real do Mercado Bitcoin e acompanha posição, extrato, volume do dia e histórico
de cotações. **Não há movimentação financeira real.**

| Pasta | O que é |
|---|---|
| `backend/` | API REST em Kotlin + Spring Boot (Clean Architecture + Hexagonal + DDD), PostgreSQL, Redis e Kafka |
| `frontend/` | Compose Multiplatform para Web (`wasmJs`), Material 3 |
| `shared/` | Kotlin Multiplatform: contratos, validação de formato, formatação pt-BR e constantes |
| `deploy/` | NGINX de borda e simulador da fonte de cotação (`quote-stub`) |
| `docs/adr/` | Registros de decisões de arquitetura |
| `specs/` | Especificação, plano, modelo de dados, contratos e tarefas |

São três builds Gradle autônomos (não há build na raiz). `backend` e `frontend` consomem `shared` por
Composite Build.

## Pré-requisitos (Linux)

| Ferramenta | Versão | Para quê |
|---|---|---|
| Docker Engine + Docker Compose v2 | recentes, com BuildKit | subir tudo; Testcontainers nos testes |
| JDK | 25 (Temurin) | rodar o Gradle fora do Docker |
| Git, curl, jq, uuidgen | — | comandos deste guia |

Gradle, Node, Yarn e Binaryen não precisam ser instalados: cada build usa o próprio `gradlew`, e o
plugin do Kotlin baixa as ferramentas de Wasm.

## Variáveis de ambiente

Copie `.env.example` para `.env` na raiz e preencha. O `.env` nunca é versionado.

```bash
cp .env.example .env
sed -i "s|^JWT_SECRET=.*|JWT_SECRET=$(openssl rand -base64 32)|" .env
sed -i "s|^POSTGRES_PASSWORD=.*|POSTGRES_PASSWORD=$(openssl rand -hex 16)|" .env
```

| Variável | Exemplo local | Observação |
|---|---|---|
| `JWT_SECRET` | 32 bytes aleatórios em Base64 (`openssl rand -base64 32`) | obrigatório, no mínimo 256 bits; o backend não sobe sem ele |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | `bitcoins`, `bitcoins`, senha local | obrigatórios |
| `QUOTE_SOURCE_BASE_URL` | `https://api.mercadobitcoin.net/api/v4` | `http://quote-stub:8080` para trabalhar sem a fonte real |
| `QUOTE_SOURCE_USER_AGENT` | identificação da aplicação | sem `User-Agent` aceito, a fonte responde 403 |
| `SMTP_HOST`, `SMTP_PORT` | `mailpit`, `1025` | em produção, os dados do provedor (Resend por SMTP) |
| `SMTP_USERNAME`, `SMTP_PASSWORD` | vazios no Mailpit | — |
| `MAIL_FROM` | `no-reply@exemplo.local` | — |

## Subir com Docker

```bash
docker compose up --build -d --wait
docker compose ps
```

Sobem `nginx`, `backend` (2 réplicas), `frontend`, `postgres`, `redis`, `kafka`, `mailpit` e
`quote-stub`, todos com healthcheck.

| Endereço | O que é |
|---|---|
| http://localhost:8080 | aplicação (telas) |
| http://localhost:8080/api/v1 | API REST, pelo NGINX |
| http://localhost:8025 | Mailpit: caixa de entrada dos emails enviados |

Para parar: `docker compose down` (acrescente `--volumes` para apagar os dados).

Se o backend não subir com `password authentication failed`, o volume `postgres-data` foi criado
com outra `POSTGRES_PASSWORD`: volte à senha anterior no `.env` ou apague os dados locais com
`docker compose down --volumes`. Para validar sem tocar nos dados existentes, use outro projeto:
`docker compose -p bitcoins-validacao up --build -d --wait`.

### Sem a fonte real de cotação

O serviço `quote-stub` responde `GET /tickers` com uma cotação fixa no formato do Mercado Bitcoin:

```bash
QUOTE_SOURCE_BASE_URL=http://quote-stub:8080 docker compose up --build -d --wait
```

## Testes e lint

```bash
(cd shared   && ./gradlew check)     # ktlint, detekt, jvmTest e wasmJsNodeTest
(cd backend  && ./gradlew check)     # ktlint, detekt, unitários, integração e sistema (Testcontainers)
(cd frontend && ./gradlew check)     # ktlint, detekt e testes de ViewModel
.github/scripts/check-version-alignment.sh   # Kotlin e kotlinx.serialization iguais nos três builds
```

Os testes de integração e de sistema do backend precisam do Docker em execução. Os testes de sistema
ficam em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/system/` e cobrem a identidade de
caixa e a conservação de bitcoin (SC-002, SC-003), o isolamento entre clientes (SC-004), operações
simultâneas (FR-052) e a fonte de cotação fora do ar (SC-006).

## Aplicativo iOS (macOS)

O aplicativo iOS vive dentro do build `frontend` (módulos `ios-ui`, `ios-app` e o projeto Xcode em
`frontend/iosApp`), com Compose Multiplatform e Material 3 ([ADR 0008](docs/adr/0008-ios-dentro-do-build-frontend-com-material-3.md)).
Ele consome a mesma API da plataforma, sem mudança no contrato.

Pré-requisitos: macOS 15.6 ou superior, Xcode 26.3, um Apple ID (assinatura gratuita com
Personal Team) e JDK 21 ou superior.

> **Mac Intel × Apple Silicon**: o Compose Multiplatform não publica o alvo `iosX64`. Em Mac Intel
> (`uname -m` → `x86_64`) o aplicativo roda só no aparelho físico, e os testes no simulador rodam no
> job `ios` do CI. Em Apple Silicon (`arm64`) há simulador e aparelho.

```bash
cd frontend
./gradlew :ios-app:linkDebugFrameworkIosArm64      # framework do aparelho (qualquer Mac)
# Apple Silicon: testes no simulador
./gradlew :core:iosSimulatorArm64Test :data:iosSimulatorArm64Test :state:iosSimulatorArm64Test :ios-ui:iosSimulatorArm64Test
```

Endereço da API, assinatura, execução no aparelho e validação completa:
[specs/002-ios-app/quickstart.md](specs/002-ios-app/quickstart.md).

## Teste de carga (SC-009)

Simulação Gatling com 1.000 clientes simultâneos, sempre contra o simulador da fonte:

```bash
QUOTE_SOURCE_BASE_URL=http://quote-stub:8080 docker compose up --build -d --wait
(cd backend && ./gradlew :load-tests:gatlingRun)
```

Parâmetros opcionais: `-Dusers=1000`, `-DrampSeconds=60`, `-DdurationSeconds=180` e
`-DbaseUrl=http://localhost:8080/api/v1`. A execução falha se o p95 de alguma consulta (saldo,
cotação, posição, primeira página do extrato) passar de 2 s ou se SC-002 ou SC-003 não valer para
algum cliente usado. O relatório fica em `backend/load-tests/build/reports/gatling/`. No CI, a
simulação roda por acionamento manual do workflow `backend`.

## CI

Um workflow por pasta (`.github/workflows/`), com filtro de caminhos: alinhamento de versões, lint,
testes e build. O workflow `frontend` tem também o job `ios` (macOS, Xcode 26.3): lint, testes no
simulador de `core`, `data`, `state`, `ios-ui` e `shared`, framework do aplicativo e `xcodebuild` do
projeto sem assinatura. Na `main`, `backend` e `frontend` publicam as imagens no GitHub Container Registry
(`ghcr.io/<repositório>/backend` e `.../frontend`). Não há deploy.

## Documentação

- Guia de validação de ponta a ponta: [specs/001-bitcoin-investment-platform/quickstart.md](specs/001-bitcoin-investment-platform/quickstart.md)
- Contrato REST: [openapi.yaml](specs/001-bitcoin-investment-platform/contracts/openapi.yaml) e [errors.md](specs/001-bitcoin-investment-platform/contracts/errors.md)
- Guia do aplicativo iOS: [specs/002-ios-app/quickstart.md](specs/002-ios-app/quickstart.md)
- Decisões: [docs/adr/](docs/adr/), inclusive o [ADR 0008](docs/adr/0008-ios-dentro-do-build-frontend-com-material-3.md) (iOS dentro do build `frontend`, com Material 3)

## Termos de uso da fonte de cotação

Os termos da API do Mercado Bitcoin vedam o uso para prestação de serviços comerciais e em produto
concorrente. Este projeto é de estudo e não movimenta dinheiro real; antes de qualquer uso comercial
é necessário autorização por escrito ou outra fonte. Ver [ADR 0007](docs/adr/0007-termos-de-uso-da-fonte-de-cotacao.md).
