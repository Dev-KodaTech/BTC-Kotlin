# Implementation Plan: Plataforma de Investimento em Bitcoin

**Branch**: `001-bitcoin-investment-platform` | **Date**: 2026-12-07 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/001-bitcoin-investment-platform/spec.md`

**Constitution**: este plano está conforme a **Bitcoins Constitution versão 1.0.0**.

## Summary

Plataforma multitenant em que cada cliente tem uma conta isolada com saldo em reais, compra e
vende bitcoin pela cotação real do Mercado Bitcoin e acompanha posição, extrato, volume do dia e
histórico de cotações. Não há movimentação financeira real.

Abordagem técnica: monorepo com três builds Gradle autônomos. `/backend` é uma API REST em
Kotlin + Spring Boot, organizada em Clean Architecture + Hexagonal + DDD (módulos `domain`,
`application`, `infrastructure`, `api`, `bootstrap`), com PostgreSQL, Redis e Kafka. `/frontend`
é uma aplicação Compose Multiplatform para Web (`wasmJs`) com Material 3. `/shared` é uma
biblioteca Kotlin Multiplatform com os contratos, as validações de formato, a formatação pt-BR e
as constantes usadas pelos dois lados. Erros previsíveis são valores; toda regra de negócio fica
no `domain` do backend.

## Technical Context

**Language/Version**: Kotlin 2.4.21 nos três builds; JDK 25 (LTS); Gradle 9.7.1 (Kotlin DSL)

**Primary Dependencies**:

- Backend: Spring Boot 4.2.0 (Spring MVC, Spring Security 7.2.0 com JWT HS256, Hibernate ORM
  7.4.15, Hibernate Validator 9.1.6, Flyway 12.11.0, Spring Data Redis, spring-kafka 4.2.0),
  kotlinx.serialization 1.13.0, SLF4J 2.0.20 + Logback 1.6.6
- Shared: Kotlin Multiplatform (alvos `jvm` e `wasmJs`), kotlinx.serialization 1.13.0,
  kotlinx-datetime 0.8.0
- Frontend: Compose Multiplatform 1.13.0, Material 3 1.13.0, Ktor Client 3.6.2,
  lifecycle-viewmodel-compose 2.11.0, navigation-compose 2.10.0

**Storage**: PostgreSQL 18.7 (schema único, `customer_id` em toda tabela de cliente); Redis
8.12.1 (cache da cotação, última cotação conhecida, contador de login, vaga de consulta ao vivo);
Apache Kafka 4.4.0 (somente notificações por email, com outbox no PostgreSQL)

**Testing**: JUnit 6.1.3 e kotlin-test; Testcontainers 2.0.5 (PostgreSQL, Redis, Kafka, Mailpit);
`mockwebserver3` 5.5.1 para a fonte de cotação; `commonTest` em `/shared` (JVM e Wasm em Node);
testes de ViewModel com kotlinx-coroutines-test e Turbine 1.2.1; Gatling 3.16.1 para SC-009

**Target Platform**: servidor Linux em contêineres Docker (backend sem estado atrás de NGINX
1.30.8); navegadores com WasmGC e WebGL2 (Chrome 119+, Firefox 120+, Safari 18.2+)

**Project Type**: aplicação web (API REST + frontend web + biblioteca compartilhada), monorepo
com três builds Gradle autônomos

**Performance Goals**: 1.000 clientes autenticados simultâneos; consultas de saldo, cotação,
posição e primeira página do extrato com p95 abaixo de 2 s (SC-009)

**Constraints**: valores monetários exatos (`NUMERIC`/`BigDecimal`, arredondamento para baixo);
compra e venda sempre com cotação obtida durante a operação; operações do mesmo cliente
serializadas; fonte de cotação limitada a 1 requisição por segundo; fuso America/Sao_Paulo para
calendário civil; interface e mensagens em pt-BR, API com representação neutra

**Scale/Scope**: 9 user stories, 54 requisitos funcionais, 11 endpoints REST, 9 telas, 7 tabelas,
5 contextos (identity, account, trading, quotation, notification)

Todas as versões e as decisões marcadas como PESQUISAR estão resolvidas em
[research.md](./research.md). Não há NEEDS CLARIFICATION em aberto. Itens marcados como
"A VERIFICAR" em research.md são verificações de implementação, não decisões pendentes.

## Constitution Check

*GATE: avaliado antes da Fase 0 e reavaliado após a Fase 1.*

| Princípio | Como o plano atende | Resultado |
|---|---|---|
| **I. Arquitetura em Camadas** | Módulos Gradle por camada com dependência verificada pelo build: `api` e `infrastructure` → `application` → `domain`. `domain` não depende de nada além da biblioteca padrão. `bootstrap` é o único módulo que conhece todos e faz a composição. Portas são definidas em `application`. | PASS |
| **II. Lógica de Negócio Isolada** | Conversão, arredondamento, FIFO, reinvestimento e avaliação da posição existem só em `domain`. O frontend coleta entrada, valida formato com `/shared/validation` e apresenta a resposta; não estima quantidades. `/shared` não contém regra de negócio. Adaptadores só executam. | PASS |
| **III. Erro como Valor** | Casos de uso retornam `Outcome<T, E>` com `E` selado por caso de uso. Exceções de Spring, Hibernate, HTTP, Redis, Kafka e SMTP são convertidas em `Outcome` dentro do adaptador. Um único mapeador na `api` traduz cada erro para status HTTP e código ([contracts/errors.md](./contracts/errors.md)). | PASS |
| **IV. Desenvolvimento Guiado por Testes** | Testes antes ou junto de cada comportamento: unitários puros no `domain`, portas falsas na `application`, integração com Testcontainers em `infrastructure` e `bootstrap`, HTTP isolado na `api`, `commonTest` em `/shared`, ViewModels no frontend. CI falha com teste falhando. | PASS |
| **V. Simplicidade** | Cada item além do mínimo está justificado em Complexity Tracking. Decisões de simplificação: sem lock distribuído, sem eleição de líder, sem Actuator, sem biblioteca de DI no frontend, sem biblioteca de decimais em `/shared`, sem refresh token. | PASS com justificativas |
| **VI. Agnosticismo Tecnológico** | Todas as escolhas tecnológicas estão neste plano e em research.md; a Constitution não é alterada. | PASS |
| **Engineering Standards** | Isolamento entre tenants: `customerId` do JWT como parâmetro obrigatório de todo repositório, testado por acesso cruzado (SC-004). Semântica HTTP: `GET` para leitura, `POST` para criação com 201, erros nunca com 2xx. Padronização: ktlint + detekt nos três builds, obrigatórios no CI. | PASS |

**Reavaliação pós-design (Fase 1)**: o modelo de dados, os contratos e o quickstart não
introduziram violação. O único acréscimo em relação à entrada do plano foi o quarto uso do Redis
(vaga de consulta ao vivo), registrado em Complexity Tracking. Resultado: **PASS**.

## Project Structure

### Documentation (this feature)

```text
specs/001-bitcoin-investment-platform/
├── plan.md              # Este arquivo
├── research.md          # Fase 0: decisões, versões e pesquisas
├── data-model.md        # Fase 1: domínio, esquema, Redis, evento
├── quickstart.md        # Fase 1: guia de execução e validação
├── contracts/
│   ├── openapi.yaml     # Contrato REST (OpenAPI 3.1)
│   └── errors.md        # Códigos de erro e status HTTP por operação
└── tasks.md             # Fase 2 (/speckit-tasks; não é criado por /speckit-plan)
```

### Source Code (repository root)

```text
/
├── backend/                         # build Gradle autônomo (includeBuild("../shared"))
│   ├── settings.gradle.kts
│   ├── gradle/libs.versions.toml
│   ├── gradlew
│   ├── config/detekt/detekt.yml
│   ├── Dockerfile                   # multi-stage: temurin 25 JDK → temurin 25 JRE
│   ├── domain/                      # Kotlin puro
│   │   └── src/{main,test}/kotlin/.../domain/
│   │       ├── shared/              # Outcome, Money, BitcoinAmount, BitcoinPrice
│   │       ├── identity/            # Customer, EmailAddress, PasswordHash
│   │       ├── account/             # Account, LedgerEntry, OperationAmount
│   │       ├── trading/             # Investment, InvestmentPosition, DailyVolume
│   │       ├── quotation/           # Quote, QuoteHistoryPoint, TenMinuteMark
│   │       └── notification/        # NotificationEvent, NotificationFailure
│   ├── application/                 # casos de uso e portas, sem framework
│   │   └── src/{main,test}/kotlin/.../application/
│   │       ├── shared/              # Clock, TransactionRunner
│   │       ├── identity/            # RegisterCustomer, Login; CustomerRepository, PasswordHasher,
│   │       │                        # AccessTokenIssuer, LoginAttemptTracker
│   │       ├── account/             # Deposit, GetBalance, GetStatement; AccountRepository, FinancialLedger
│   │       ├── trading/             # PurchaseBitcoin, SellBitcoin, GetPosition, GetDailyVolume;
│   │       │                        # InvestmentRepository
│   │       ├── quotation/           # GetCurrentQuote, GetQuoteHistory, CollectQuote, PurgeQuoteHistory;
│   │       │                        # QuoteProvider, QuoteCache, QuoteHistoryRepository
│   │       └── notification/        # SendNotification; EmailSender, EventPublisher,
│   │                                # NotificationFailureRepository
│   ├── infrastructure/              # adaptadores
│   │   └── src/{main,test}/
│   │       ├── kotlin/.../infrastructure/
│   │       │   ├── persistence/     # entidades JPA, mapeadores, repositórios, TransactionRunner
│   │       │   ├── quotation/       # MercadoBitcoinQuoteProvider, LiveQuoteGate, RedisQuoteCache
│   │       │   ├── identity/        # Argon2PasswordHasher, JwtAccessTokenIssuer, RedisLoginAttemptTracker
│   │       │   ├── notification/    # OutboxEventPublisher, OutboxRelay, NotificationConsumer,
│   │       │   │                    # SmtpEmailSender, modelos de email pt-BR
│   │       │   └── scheduling/      # agendadores de coleta e expurgo de cotações
│   │       └── resources/db/migration/   # Flyway V1__...sql
│   ├── api/                         # borda HTTP
│   │   └── src/{main,test}/kotlin/.../api/
│   │       ├── identity/ account/ trading/ quotation/ health/   # controllers
│   │       ├── validation/          # mapeamento programático e ConstraintValidators
│   │       ├── error/               # ErrorResponseMapper (único), handlers
│   │       └── security/            # resolução do CustomerId a partir do JWT, filtro de requestId
│   ├── bootstrap/                   # composição: @SpringBootApplication, @Configuration, application.yml
│   │   └── src/{main,test}/         # testes de contrato HTTP e de ponta a ponta (SC-002, SC-003, SC-004, FR-052)
│   └── load-tests/                  # simulações Gatling em Kotlin (SC-009)
│
├── shared/                          # build Gradle autônomo, Kotlin Multiplatform (jvm, wasmJs)
│   ├── settings.gradle.kts          # rootProject.name = "shared"
│   ├── gradle/libs.versions.toml
│   ├── gradlew
│   ├── config/detekt/detekt.yml
│   └── src/
│       ├── commonMain/kotlin/.../shared/
│       │   ├── contracts/           # DTOs @Serializable de request e response, configuração do Json
│       │   ├── validation/          # email, senha, valor decimal, teto por operação, datas, paginação
│       │   ├── formatting/          # R$, BTC com 8 casas, percentual, datas pt-BR em America/Sao_Paulo
│       │   └── constants/           # ApiRoutes, ErrorCode, FieldErrorCode
│       ├── commonTest/kotlin/
│       └── wasmJsMain/kotlin/       # inicialização do banco de fusos (@js-joda/timezone)
│
├── frontend/                        # build Gradle autônomo (includeBuild("../shared"))
│   ├── settings.gradle.kts
│   ├── gradle/libs.versions.toml
│   ├── gradlew
│   ├── config/detekt/detekt.yml
│   ├── Dockerfile                   # multi-stage: temurin 25 JDK → nginx alpine (arquivos estáticos)
│   ├── nginx.conf                   # servidor estático: application/wasm, compressão, fallback
│   ├── core/                        # tema Material 3 claro, tipografia Roboto, utilitários de UI
│   ├── data/                        # cliente Ktor, chamadas por rota, conversão de falha em resultado
│   ├── state/                       # ViewModels, sessão (token e expiração), testes de ViewModel
│   ├── ui/                          # 9 telas e componentes
│   └── app/                         # ponto de entrada wasmJsMain, navegação, composição manual
│
├── deploy/
│   ├── nginx/nginx.conf             # borda: / → frontend, /api → réplicas do backend
│   └── quote-stub/                  # resposta fixa da fonte para carga e desenvolvimento offline
├── docker-compose.yml               # NGINX, backend ×2, frontend, PostgreSQL, Redis, Kafka, Mailpit
├── .github/
│   ├── workflows/{backend,frontend,shared}.yml
│   └── scripts/check-version-alignment.sh
├── docs/adr/                        # somente ADRs
├── specs/                           # Spec Kit
└── README.md                        # execução no Linux
```

**Structure Decision**: aplicação web em monorepo com três builds Gradle autônomos na raiz
(`/backend`, `/shared`, `/frontend`), cada um com `gradlew`, `settings.gradle.kts`, catálogo de
versões e lint próprios; `/backend` e `/frontend` têm Dockerfile. Não há `settings.gradle.kts` na
raiz. `/backend` e `/frontend` consomem `/shared` por Composite Build. A pasta `/deploy` foi
acrescentada para a configuração do NGINX de borda e o simulador da fonte, que não pertencem a
nenhum dos três builds. Os alvos Android e iOS não são criados; `/shared` e os módulos `core`,
`data`, `state` e `ui` do frontend mantêm o código em `commonMain` para não impedir a adição.

## Arquitetura do backend

### Dependências entre módulos

```text
bootstrap ──▶ api ──────────────┐
    │                           ▼
    ├───────▶ infrastructure ─▶ application ─▶ domain
    │
    └─ (único que conhece todos; contém a composição e a configuração)

api ──▶ shared (contracts, validation, constants)
infrastructure ──▶ shared (formatting, para os emails em pt-BR)
domain e application NÃO dependem de shared, Spring, JPA ou Jakarta
```

- `domain` e `application` aplicam apenas o plugin Kotlin JVM; a ausência de dependências de
  framework é garantida pelo próprio classpath do módulo.
- `api` não depende de `infrastructure`, e vice-versa.

### Erro como valor

- `Outcome<out T, out E>` (selado: `Success`, `Failure`) no `domain`. Cada caso de uso declara seu
  tipo selado de erro, por exemplo `PurchaseError = InsufficientBalance | AmountBelowMinimumFraction
  | QuoteUnavailable | OperationInProgress | ServiceUnavailable`.
- Portas retornam `Outcome`. Adaptadores capturam as exceções da tecnologia na fronteira e as
  convertem; nenhuma exceção atravessa para `application`.
- `TransactionRunner.inTransaction { ... }` confirma em `Success` e desfaz em `Failure`.
- `ErrorResponseMapper` (único, na `api`) faz a correspondência exaustiva (`when` sem `else`)
  entre erro de aplicação e `(status HTTP, ErrorCode, mensagem pt-BR)`. Erros do próprio
  framework HTTP (JSON ilegível, rota inexistente, validação Jakarta, não autenticado) passam
  pelo mesmo mapeador.

### Fluxos de escrita

**Depósito**: valida formato e `Idempotency-Key` → transação { trava `account` do cliente
(`FOR UPDATE`) → procura a chave (se existe, devolve o resultado gravado ou `IDEMPOTENCY_KEY_REUSED`)
→ credita → insere `ledger_entry` → insere `outbox_event` → insere `idempotency_key` }.

**Compra**: valida formato → obtém cotação ao vivo pelo `LiveQuoteGate` (fora da transação) →
transação { trava `account` → confere que a cotação foi recebida há no máximo 5 s (senão
`QUOTE_UNAVAILABLE`, FR-021) → `Investment.purchase` calcula a quantidade → `Account.debit` →
insere `investment`, `ledger_entry`, `outbox_event` }.

**Venda**: valida formato → obtém cotação ao vivo → transação { trava `account` → confere a idade máxima de 5 s
da cotação (FR-031) → carrega
investimentos abertos em FIFO → `InvestmentPosition.executeLiquidation` → atualiza os liquidados,
insere o reinvestimento se houver, credita a conta → insere um `ledger_entry` por resgate e um
por reinvestimento → insere `outbox_event` }.

Compra e venda seguem o mesmo padrão de idempotência: a chave é procurada logo depois de travar a
conta e gravada no fim da transação (data-model.md seção 2.9). Em compra e venda, um pedido
repetido ainda consulta a cotação, que vem antes do lock, mas a resposta é a gravada e nada muda. Se
a fonte falhar, a transação ainda trava a conta e lê a chave: um pedido já efetivado devolve o
resultado gravado, uma primeira execução ainda em andamento resulta em `OPERATION_IN_PROGRESS`, e
só uma chave livre vira `QUOTE_UNAVAILABLE`. A porta `IdempotencyStore<R>` fica em `application/shared`, com uma
implementação JPA por tipo de resultado; o resultado é gravado como JSON pela infraestrutura.
O cabeçalho `Idempotency-Key` é validado no controller, depois da validação do corpo.

A linha `account` é o ponto de serialização por cliente (FR-052). Não há lock distribuído. O
tempo máximo de espera do lock é de 5 s.

A cotação é obtida antes do lock. Se a espera pelo lock fizer a cotação passar de 5 s, a operação
é recusada com `QUOTE_UNAVAILABLE` (FR-021, FR-031); se a espera atingir 5 s, com
`OPERATION_IN_PROGRESS` (FR-052). Nos dois casos nada é alterado e a operação pode ser repetida.
A cotação não é buscada de novo com a conta travada.

### Cotação

- **Telas** (`GET /quotes/current`, posição): lê `quote:current` (TTL 30 s); se ausente, vai à
  fonte pelo portão e grava o cache; se a fonte falhar, devolve `quote:last-known` com
  `stale = true`; se não houver, `QUOTE_UNAVAILABLE`.
- **Compra e venda**: nunca leem cache. Sempre `LiveQuoteGate` (research.md, R-12).
- **Coleta de 10 minutos**: `@Scheduled(cron = "0 0/10 * * * *", zone = "America/Sao_Paulo")` em
  todas as réplicas; a marca é o instante truncado para 10 minutos; `INSERT ... ON CONFLICT DO
  NOTHING`. Falha não grava ponto.
- **Expurgo**: diário, remove pontos com mais de 90 dias.

### Notificações

Operação grava `outbox_event` na mesma transação → `OutboxRelay` (agendado a cada 1 s, lote com
`FOR UPDATE SKIP LOCKED`) publica em `notification.email.v1` e marca `published_at` após a
confirmação do Kafka → `NotificationConsumer` monta o email em pt-BR com `/shared/formatting` e
envia por SMTP; após 3 tentativas sem sucesso grava `notification_failure` com o `operationId`.
Kafka ou SMTP fora do ar nunca afetam a operação (FR-050). Uma vez por dia, o `OutboxRelay`
remove os eventos publicados há mais de 7 dias.

### Segurança e isolamento

- Rotas públicas: `POST /api/v1/customers`, `POST /api/v1/auth/login`, `GET /api/health`. Todo o
  resto exige JWT válido. Nas rotas públicas o cabeçalho `Authorization` é ignorado: um token
  vencido ou inválido não as recusa com 401. `GET /api/health` é rota operacional, sem dados de cliente e fora de
  `/api/v1`; não é funcionalidade do cliente e por isso não entra em FR-006.
- O `CustomerId` é resolvido do `sub` do JWT por um `HandlerMethodArgumentResolver` e passado aos
  casos de uso. Nenhum DTO de request e nenhuma rota contém identificador de cliente.
- Todo método de repositório de dados de cliente recebe `customerId`. A única exceção é o volume
  do dia (FR-010).
- Logs: `requestId` (cabeçalho `X-Request-Id` gerado pelo NGINX), `operationId` e `customerId` no
  MDC. Senha, token, segredo e corpo de email nunca são registrados; um teste verifica que o
  log de um login não contém a senha nem o token.
  O `operationId` existe somente em depósito, compra e venda: o controller o gera no início da
  requisição, grava no MDC e o passa ao caso de uso, que o usa no lançamento e no evento.
  Cadastro, login e consultas não têm `operationId`.

## Frontend

- **Dependências entre módulos**: `app` → `ui` → `state` → `data` → `shared`; `ui` → `core`.
- **Tema** (`core`): `lightColorScheme` com primária `#1B6B51`, primary container `#A6F2D1`
  (texto `#002117`), secondary container `#CEE9DB`, fundo `#F5FBF5`, surface container `#E9EFE9`,
  texto `#171D1A`, texto secundário `#404944`, contorno `#BFC9C2`, error container `#FFDAD6`
  (texto `#410002`). Somente tema claro. Roboto 400, 500 e 700 empacotada; numerais tabulares nos
  valores. Do design de referência ("Exemplo 2 · Material 3 claro") vêm a paleta e o estilo:
  cartão de destaque com cantos de 28, cartões de 12, botões em pílula, alvos de toque de 44 ou
  mais. O layout é próprio, feito com `Modifier`.
- **Telas** (`ui`, uma por funcionalidade, FR-053): cadastro, login, início (saldo, cotação atual,
  volume do dia), depósito, compra, posição, venda, extrato (filtro de período e paginação) e
  histórico de cotações de 24 horas (gráfico de linha em `Canvas` e tabela dos pontos).
- **Sem estimativa**: as telas de compra e venda mostram a cotação atual e o saldo; quantidade,
  valor resgatado e reinvestimento só aparecem a partir da resposta da API. O bloco "Você
  recebe" do design de referência não é implementado.
- **Sem regra de negócio**: o ViewModel valida formato com `/shared/validation`, chama `data` e
  expõe estado. Variação percentual e valor bruto vêm prontos da API.
- **Estados transversais**: aviso de cotação defasada com a data e hora da cotação quando
  `stale = true`; resposta com `code = UNAUTHENTICATED` ou expiração local do token leva ao login com a
  mensagem de sessão expirada; `INVALID_CREDENTIALS`, que também é 401, é erro da tela de login; cada `ErrorCode` tem tratamento explícito.
- **Dados** (`data`): Ktor Client com URL relativa `/api/v1` (mesma origem), `Json` de
  `/shared/contracts`, cabeçalho `Authorization` a partir da sessão. Toda falha de rede ou de
  desserialização vira resultado, nunca exceção para o ViewModel.
- **Idempotência** (FR-055): o ViewModel de depósito, compra ou venda gera uma `Idempotency-Key`
  (UUID) ao enviar e a mantém enquanto o pedido não tiver resposta conclusiva: falha de rede,
  resposta inesperada e `OPERATION_IN_PROGRESS` reenviam a mesma chave. A chave pendente fica no
  `sessionStorage` (`PendingRequests`), com o cliente (email do login, normalizado), o tipo e o valor
  do pedido, e não na tela: sair da tela, voltar ou recarregar a página e repetir o mesmo pedido
  reenvia a mesma chave. Outro cliente que entre na mesma aba nunca usa nem descarta essa chave, e o
  "Sair" não a apaga. Sucesso ou recusa descartam a chave; um pedido com outro valor recebe chave nova.
- **Composição**: manual no módulo `app`, sem biblioteca de injeção de dependência.

## Infraestrutura e CI/CD

- **docker-compose.yml** (raiz): `nginx` (borda, porta 8080 do host), `backend` com
  `deploy.replicas: 2`, `frontend`, `postgres`, `redis`, `kafka` (KRaft), `mailpit`. O NGINX de
  borda encaminha `/api/` para as réplicas do backend e o restante para o `frontend`, e injeta
  `X-Request-Id`.
- **Dockerfiles**: multi-stage em `/backend` e `/frontend`. O contexto de build é a própria
  pasta; `/shared` entra como contexto nomeado adicional (`additional_contexts: shared: ./shared`
  no compose, `--build-context shared=./shared` no CI), preservando a independência de cada um.
- **Backend sem estado**: nenhuma sessão em memória; JWT com segredo compartilhado; cache,
  contadores e vaga de consulta no Redis; agendadores idempotentes.
- **GitHub Actions**, um workflow por pasta com filtro de `paths`:
  - `backend.yml`: `backend/**`, `shared/**`
  - `frontend.yml`: `frontend/**`, `shared/**`
  - `shared.yml`: `shared/**`
  - Cada um roda verificação de alinhamento de versões, lint (ktlint + detekt), testes e build.
    Na `main`, `backend.yml` e `frontend.yml` constroem e publicam as imagens no GitHub Container
    Registry. Não há deploy. A simulação de carga roda por acionamento manual.
- **README.md** (raiz): pré-requisitos, variáveis de ambiente, subir com Docker e rodar testes no
  Linux. O conteúdo de referência está em [quickstart.md](./quickstart.md).
- **ADRs** em `/docs/adr`: arquitetura em camadas, monorepo com três builds, outbox + Kafka,
  portão de cotação ao vivo, alinhamento de versão do Kotlin, exceção do detekt alpha, termos de uso da fonte de cotação
  (research.md, R-13).

## Estratégia de testes (Constitution IV)

| Camada | Tipo | O que cobre |
|---|---|---|
| `domain` | unitário puro | `Money`, `BitcoinAmount`, compra, venda FIFO, reinvestimento, avaliação; todos os cenários numéricos da spec |
| `application` | unitário com portas falsas | fluxo de cada caso de uso e cada erro do contrato |
| `infrastructure` | integração (Testcontainers) | repositórios com `customerId`, lock, unicidade de marca, outbox, Redis, Kafka, SMTP (Mailpit), fonte simulada (lenta, malformada, 403, preços inválidos) |
| `api` | integração HTTP isolada | mapeador de erros do framework, validação Jakarta, resolução do `CustomerId`, consistência entre `ErrorCode` e mapeador |
| `bootstrap` | contrato HTTP e ponta a ponta | contrato de [openapi.yaml](./contracts/openapi.yaml), cada linha de [errors.md](./contracts/errors.md), autenticação e os testes obrigatórios abaixo |
| `/shared` | `commonTest` (JVM e Wasm) | validação e formatação |
| `/frontend` `state` | ViewModel | estados de tela, erros, sessão expirada, cotação defasada |

Testes obrigatórios:

- **SC-002 identidade de caixa** e **SC-003 conservação de bitcoin**: sequências geradas de
  depósitos, compras e vendas, com verificação das duas identidades ao final, inclusive com
  operações simultâneas.
- **SC-004 acesso cruzado**: dois clientes; cada consulta e operação de A nunca retorna nem altera
  dados de B.
- **FR-052 operações simultâneas**: duas compras que somadas excedem o saldo, duas vendas que
  somadas excedem a posição, depósito junto com compra; resultado igual ao sequencial.
- **SC-009 carga**: simulação Gatling com 1.000 clientes e asserção de p95 abaixo de 2 s.
- **SC-006 e SC-008**: fonte fora do ar recusa 100% das compras e vendas e mantém a cotação
  defasada nas telas; SMTP fora do ar registra a falha e não altera a operação.

## Complexity Tracking

Itens além do mínimo, com a necessidade concreta (Constitution V).

| Item | Necessidade concreta | Alternativa mais simples rejeitada porque |
|---|---|---|
| Kafka + tabela outbox | FR-050 e SC-008: falha de email nunca pode desfazer ou bloquear a operação, e toda operação deve gerar tentativa de notificação. A outbox garante que o evento existe se, e somente se, a operação foi confirmada; o Kafka desacopla o envio do tempo de resposta. | Enviar o email dentro da requisição prende a resposta ao SMTP e perde a notificação se o processo cair após o commit. Publicar no Kafka direto, sem outbox, perde ou inventa eventos quando banco e broker divergem. |
| Redis | FR-017: cache de 30 s compartilhado entre réplicas e clientes; FR-018 e FR-029: última cotação conhecida visível a todas as réplicas; FR-005: contador de tentativas que expira sozinho e vale para todas as réplicas. | Cache em memória por réplica multiplicaria as chamadas à fonte e daria respostas diferentes por réplica; contador em memória permitiria 5 tentativas por réplica; contador no PostgreSQL exigiria job de expiração. |
| Redis: vaga de consulta ao vivo (`quote:live:slot`) | A fonte limita `/tickers` a 1 requisição por segundo, e FR-021 e FR-031 exigem cotação obtida durante a operação. A vaga garante a cadência no conjunto das réplicas sem armazenar preço. | Cadência só local obriga a reconfigurar a cada mudança de escala; sem cadência, o limite é estourado já com poucos clientes (research.md, R-12). |
| NGINX com 2 réplicas do backend | SC-009 e o requisito de backend sem estado e escalável horizontalmente: rodar 2 réplicas localmente é o que comprova que não há estado em memória e exercita unicidade de marca, outbox com `SKIP LOCKED` e cadência entre réplicas. | Com 1 réplica, defeitos de concorrência entre réplicas só apareceriam em produção. |
| Monorepo com três builds Gradle autônomos | Backend e frontend têm ciclos, toolchains (JVM e Wasm/Node) e pipelines independentes; mudança em um não deve compilar nem testar o outro. `/shared` precisa ser consumido pelos dois sem publicação. | Um único build multi-projeto obrigaria todo pipeline a configurar Spring e Compose juntos e acoplaria as versões de plugins; repositórios separados exigiriam publicar `/shared` a cada mudança de contrato. |
| Entidades JPA separadas das entidades de domínio | Constitution I e II: o `domain` não pode depender de JPA. Agregados com value objects imutáveis (`Money`, `BitcoinAmount`) e invariantes no construtor não convivem com os requisitos do Hibernate (construtor sem argumentos, classes abertas, mutabilidade). | Anotar as entidades de domínio com JPA faria o domínio depender da infraestrutura e exporia estado mutável. |
| detekt em versão alpha | A entrada exige detekt; não há versão estável compatível com Kotlin 2.4 e JDK 25 (research.md, R-04). | detekt 1.23.8 não é mantido e não suporta a toolchain; remover o detekt descumpre a decisão de lint. |
| Botão "Sair" no frontend (`SessionStore.logout`), não listado em FR-053 | Segurança da conta: o cliente precisa encerrar a sessão num computador compartilhado sem esperar a expiração do token; a ação só apaga o token do `sessionStorage` e volta ao login, sem rota nova na API. | Depender só da expiração do token deixa a sessão aberta para o próximo usuário do navegador até o token vencer. |

## Fases

- **Fase 0 (concluída)**: [research.md](./research.md).
- **Fase 1 (concluída)**: [data-model.md](./data-model.md), [contracts/](./contracts/),
  [quickstart.md](./quickstart.md).
- **Fase 2**: `/speckit-tasks` gera `tasks.md` a partir destes artefatos.
