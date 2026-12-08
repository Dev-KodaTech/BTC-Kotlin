---

description: "Task list for feature 001-bitcoin-investment-platform"
---

# Tasks: Plataforma de Investimento em Bitcoin

**Input**: Design documents from `/specs/001-bitcoin-investment-platform/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/openapi.yaml, contracts/errors.md, quickstart.md

**Tests**: INCLUÍDOS. A Constitution 1.0.0 (Princípio IV) e o plano exigem TDD: em cada fase, as
tarefas de teste vêm antes da implementação e devem falhar antes de ela existir.

**Organization**: tarefas agrupadas por user story, para implementação e teste independentes.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: pode rodar em paralelo (arquivos diferentes, sem dependência de tarefa incompleta)
- **[Story]**: user story da spec (US1 a US9)
- Regras de campo citam `data-model.md` pelo nome `Entidade.campo`; a definição canônica está lá

## Path Conventions

- Três builds Gradle autônomos: `backend/`, `shared/`, `frontend/`. Não há build na raiz.
- Pacote base: `com.bitcoins`. Caminhos de código Kotlin:
  - backend: `backend/<módulo>/src/{main,test}/kotlin/com/bitcoins/<módulo>/<contexto>/`
  - shared: `shared/src/{commonMain,commonTest}/kotlin/com/bitcoins/shared/<pacote>/`
  - frontend: `frontend/<módulo>/src/{commonMain,commonTest,wasmJsMain}/kotlin/com/bitcoins/frontend/<módulo>/`
- Versões: sempre as fixadas em research.md (R-01, R-02, R-03, R-04, R-11).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: criar os três builds, o lint, o ambiente local e o CI.

- [X] T001 Criar o build `/shared` (Kotlin Multiplatform, alvos `jvm` e `wasmJs { browser(); nodejs() }`, `group`, `version`, `rootProject.name = "shared"`, `jvmToolchain(25)`, wrapper Gradle 9.7.1) em `shared/settings.gradle.kts`, `shared/build.gradle.kts`, `shared/gradle/libs.versions.toml` e `shared/gradle.properties`; confirmar que o plugin Kotlin 2.4.21 aceita Gradle 9.7.1 sem aviso e, se avisar, fixar 9.7.0 nos três builds (research.md R-01)
- [X] T002 Criar o build `/backend` com `includeBuild("../shared")` e os módulos `domain`, `application`, `infrastructure`, `api`, `bootstrap`, com as dependências entre módulos do plano (`domain` e `application` só com Kotlin JVM; BOM do Spring Boot 4.2.0 como `platform`, sem o plugin de dependency management; kotlinx.serialization 1.13.0 sobrescrevendo o BOM) em `backend/settings.gradle.kts`, `backend/build.gradle.kts`, `backend/gradle/libs.versions.toml` e `backend/<módulo>/build.gradle.kts`
- [X] T003 Criar o build `/frontend` com `includeBuild("../shared")` e os módulos `core`, `data`, `state`, `ui`, `app` (Compose Multiplatform 1.13.0, alvo `wasmJs`, código em `commonMain`, ponto de entrada em `app/src/wasmJsMain`) em `frontend/settings.gradle.kts`, `frontend/build.gradle.kts`, `frontend/gradle/libs.versions.toml` e `frontend/<módulo>/build.gradle.kts`
- [X] T004 [P] Configurar ktlint 1.8.0 (plugin 14.2.0) e detekt 2.0.0-alpha.7 com regras de nomenclatura em `shared/build.gradle.kts`, `shared/config/detekt/detekt.yml` e `shared/.editorconfig`, ligados à tarefa `check` (research.md R-04)
- [X] T005 [P] Configurar ktlint e detekt em todos os módulos do backend em `backend/build.gradle.kts`, `backend/config/detekt/detekt.yml` e `backend/.editorconfig`, ligados à tarefa `check`
- [X] T006 [P] Configurar ktlint (com `io.nlopez.compose.rules:ktlint:0.6.10`) e detekt em todos os módulos do frontend em `frontend/build.gradle.kts`, `frontend/config/detekt/detekt.yml` e `frontend/.editorconfig`, ligados à tarefa `check`
- [X] T007 [P] Criar o script que falha quando `kotlin` ou `kotlinx-serialization` diferem entre os três catálogos em `.github/scripts/check-version-alignment.sh` (research.md R-10)
- [X] T008 [P] Criar `.gitignore` e `.env.example` na raiz com as variáveis da seção 2 de quickstart.md (sem valores secretos)
- [X] T009 Criar `docker-compose.yml` na raiz com `postgres:18.7`, `redis:8.12.1`, `apache/kafka:4.4.0` (KRaft) e `axllent/mailpit:v1.34.1`, com healthchecks (research.md R-11); os serviços `nginx`, `backend` e `frontend` entram em T041 e T042
- [X] T010 [P] Criar os workflows com filtro de `paths` (alinhamento de versões, lint, testes, build) em `.github/workflows/shared.yml`, `.github/workflows/backend.yml` e `.github/workflows/frontend.yml`, conforme a seção "Infraestrutura e CI/CD" de plan.md; a publicação de imagens entra em T143

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: núcleo compartilhado, borda HTTP, segurança, persistência e casca do frontend, dos quais todas as user stories dependem.

**⚠️ CRITICAL**: nenhuma user story começa antes de esta fase terminar.

### Domínio e aplicação (núcleo)

- [X] T011 [P] Teste unitário de `Outcome` (map, flatMap, fold) em `backend/domain/src/test/kotlin/com/bitcoins/domain/shared/OutcomeTest.kt`
- [X] T012 [P] Testes unitários de `Money`, `BitcoinAmount` e `BitcoinPrice` (escala, não negatividade, arredondamento para baixo em produto e divisão; data-model.md seção 1) em `backend/domain/src/test/kotlin/com/bitcoins/domain/shared/MonetaryValuesTest.kt`
- [X] T013 Implementar `Outcome` selado em `backend/domain/src/main/kotlin/com/bitcoins/domain/shared/Outcome.kt`
- [X] T014 Implementar os value objects de data-model.md seção 1 (`Money`, `BitcoinAmount`, `BitcoinPrice`) em `backend/domain/src/main/kotlin/com/bitcoins/domain/shared/Money.kt`, `BitcoinAmount.kt` e `BitcoinPrice.kt`
- [X] T015 [P] Implementar os identificadores `CustomerId`, `InvestmentId` e `OperationId` em `backend/domain/src/main/kotlin/com/bitcoins/domain/shared/Identifiers.kt`
- [X] T016 [P] Declarar as portas `Clock` e `TransactionRunner` (confirma em `Success`, desfaz em `Failure`) em `backend/application/src/main/kotlin/com/bitcoins/application/shared/Clock.kt` e `TransactionRunner.kt`, mais as versões falsas para teste em `backend/application/src/test/kotlin/com/bitcoins/application/shared/Fakes.kt`

### /shared (contratos, validação, formatação, constantes)

- [X] T017 [P] Testes em `commonTest` da validação de valor decimal (formato, positivo, até 2 casas, teto por operação) e da ordem de precedência dos códigos (research.md R-09) em `shared/src/commonTest/kotlin/com/bitcoins/shared/validation/AmountValidationTest.kt`
- [X] T018 [P] Testes em `commonTest` da formatação pt-BR de reais, bitcoin com 8 casas, percentual e data e hora em America/Sao_Paulo em `shared/src/commonTest/kotlin/com/bitcoins/shared/formatting/FormattingTest.kt`
- [X] T019 [P] Implementar `ErrorCode`, `FieldErrorCode` (todas as linhas de contracts/errors.md) e `ApiRoutes` (rotas de contracts/openapi.yaml) em `shared/src/commonMain/kotlin/com/bitcoins/shared/constants/ErrorCode.kt`, `FieldErrorCode.kt` e `ApiRoutes.kt`
- [X] T020 [P] Implementar `ErrorResponse`, `FieldError`, `AmountRequest` e a configuração única do `Json` (`explicitNulls`, `encodeDefaults`) em `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/ErrorResponse.kt`, `AmountRequest.kt` e `ApiJson.kt` (schemas de contracts/openapi.yaml)
- [X] T021 Implementar a validação textual de valor decimal, retornando `FieldErrorCode` na ordem de precedência de research.md R-09, em `shared/src/commonMain/kotlin/com/bitcoins/shared/validation/AmountValidation.kt`
- [X] T022 Implementar a formatação pt-BR (reais, bitcoin, percentual, data e hora) com kotlinx-datetime e a inicialização do banco de fusos no Wasm em `shared/src/commonMain/kotlin/com/bitcoins/shared/formatting/BrFormat.kt` e `shared/src/wasmJsMain/kotlin/com/bitcoins/shared/formatting/TimeZoneInit.kt` (research.md R-03)

### Backend: borda, segurança, persistência

- [X] T023 Criar a aplicação Spring Boot com `application.yml` (threads virtuais, logs estruturados com `requestId`, `operationId` e `customerId`, propriedades por variável de ambiente; research.md R-16 D-13 e D-14) em `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/Application.kt` e `backend/bootstrap/src/main/resources/application.yml`
- [X] T024 Criar a base de testes de integração com Testcontainers e `@ServiceConnection` (PostgreSQL, Redis, Kafka, Mailpit) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/IntegrationTestBase.kt` e a equivalente para adaptadores em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/InfrastructureTestBase.kt` (research.md R-15)
- [X] T025 [P] Teste de integração: não há conversor Jackson no Spring MVC e um DTO `@Serializable` é serializado com o `Json` de `/shared` em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/JsonConverterTest.kt` (research.md R-07)
- [X] T026 Configurar kotlinx.serialization como único conversor JSON (bean `KotlinSerializationJsonHttpMessageConverter` com predicado `true`, exclusão do starter Jackson) em `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/JsonConfig.kt`
- [X] T027 [P] Testes do mapeador único de erros para os erros do framework (JSON ilegível, rota inexistente, verbo incorreto, tipo de conteúdo, falha inesperada), conferindo status e `code` de contracts/errors.md, em `backend/api/src/test/kotlin/com/bitcoins/api/error/FrameworkErrorMappingTest.kt`
- [X] T028 Implementar `ErrorResponseMapper` (único ponto que traduz erro em status HTTP, `ErrorCode` e mensagem pt-BR) e o `@RestControllerAdvice` que o usa em `backend/api/src/main/kotlin/com/bitcoins/api/error/ErrorResponseMapper.kt` e `GlobalExceptionHandler.kt`
- [X] T155 [P] Teste do filtro de `requestId` (usa o `X-Request-Id` recebido, gera um quando ausente, grava no MDC e devolve no cabeçalho da resposta) em `backend/api/src/test/kotlin/com/bitcoins/api/security/RequestIdFilterTest.kt`
- [X] T029 [P] Implementar o filtro de `requestId` (lê `X-Request-Id` ou gera, grava no MDC e devolve no cabeçalho) em `backend/api/src/main/kotlin/com/bitcoins/api/security/RequestIdFilter.kt`
- [X] T030 [P] Teste de integração: rota protegida sem token, com token inválido e com token expirado responde 401 `UNAUTHENTICATED` com `WWW-Authenticate: Bearer`; `GET /api/health` responde 204 sem token, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/SecurityBaselineTest.kt`
- [X] T031 Configurar o Spring Security (sem estado, CSRF desligado, rotas públicas do plano, `NimbusJwtDecoder` e `NimbusJwtEncoder` HS256 a partir de `JWT_SECRET` com falha na inicialização se ausente ou menor que 256 bits, `AuthenticationEntryPoint` usando o `ErrorResponseMapper`) em `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/SecurityConfig.kt` (research.md R-06)
- [X] T156 [P] Teste do `AuthenticatedCustomerResolver` (entrega o `CustomerId` do `sub` do JWT; nunca lê identificador de cliente de rota, query ou corpo) em `backend/api/src/test/kotlin/com/bitcoins/api/security/AuthenticatedCustomerResolverTest.kt`
- [X] T032 [P] Implementar o `HandlerMethodArgumentResolver` que entrega o `CustomerId` do `sub` do JWT aos controllers em `backend/api/src/main/kotlin/com/bitcoins/api/security/AuthenticatedCustomerResolver.kt`
- [X] T033 [P] Implementar `GET /api/health` (204) em `backend/api/src/main/kotlin/com/bitcoins/api/health/HealthController.kt`
- [X] T034 Implementar `TransactionRunner` com `TransactionTemplate` e a porta `Clock` do sistema em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/SpringTransactionRunner.kt` e `SystemClock.kt`, com teste de integração de confirmação e de desfazer em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/persistence/SpringTransactionRunnerTest.kt`
- [X] T157 [P] Teste da validação programática: `AmountRequest` inválido responde 400 `VALIDATION_FAILED` com `fields` contendo o `FieldErrorCode` de `/shared/validation`, na ordem de precedência de research.md R-09, em `backend/api/src/test/kotlin/com/bitcoins/api/validation/AmountRequestValidationTest.kt`
- [X] T035 Registrar a infraestrutura do Jakarta Validation programático: bean `ValidationConfigurationCustomizer`, a constraint `@ValidOperationAmount` com `ConstraintValidator` delegando a `/shared/validation`, o mapeamento de `AmountRequest.amount` e a conversão de `MethodArgumentNotValidException` em `VALIDATION_FAILED` com `fields`, em `backend/api/src/main/kotlin/com/bitcoins/api/validation/ConstraintMappingConfig.kt` e `ValidOperationAmount.kt` (research.md R-08)

### Frontend: casca

- [X] T036 [P] Implementar o tema Material 3 claro (paleta e formas da seção "Frontend" de plan.md), a tipografia Roboto empacotada com `preloadFont` e o estilo de numerais tabulares em `frontend/core/src/commonMain/kotlin/com/bitcoins/frontend/core/theme/Theme.kt`, `Typography.kt` e `frontend/core/src/commonMain/composeResources/font/`; verificar se `fontFeatureSettings = "tnum"` funciona no Wasm e aplicar a alternativa de research.md R-03 se não funcionar
- [X] T037 [P] Implementar os componentes de UI comuns (campo de valor em reais, botão principal, cartão, aviso de erro, aviso de cotação defasada, estado de carregamento) em `frontend/core/src/commonMain/kotlin/com/bitcoins/frontend/core/components/`
- [X] T038 [P] Teste de `ApiClient` com motor falso do Ktor: sucesso desserializa, erro HTTP vira `ApiFailure` com `ErrorResponse`, falha de rede vira resultado, `UNAUTHENTICATED` sinaliza sessão expirada e `INVALID_CREDENTIALS` não sinaliza, em `frontend/data/src/commonTest/kotlin/com/bitcoins/frontend/data/ApiClientTest.kt`
- [X] T039 Implementar `ApiClient` (Ktor com `ktor-client-js`, base relativa `/api/v1`, `Json` de `/shared`, cabeçalho `Authorization`, toda falha como resultado; sessão expirada decidida pelo `code`, nunca pelo status) e `ApiResult` em `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/ApiClient.kt` e `ApiResult.kt`
- [X] T040 Implementar `SessionStore` (token e expiração em `sessionStorage`, estado observável, expiração local) em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/session/SessionStore.kt` e `frontend/state/src/wasmJsMain/kotlin/com/bitcoins/frontend/state/session/BrowserSessionStorage.kt`, com teste em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/session/SessionStoreTest.kt` (research.md R-16 D-10)
- [X] T041 Implementar o ponto de entrada, a composição manual, a navegação com `bindToBrowserNavigation()`, a barra superior e o redirecionamento para o login quando a sessão expira em `frontend/app/src/wasmJsMain/kotlin/com/bitcoins/frontend/app/Main.kt`, `AppNavigation.kt` e `frontend/app/src/wasmJsMain/resources/index.html`; criar `frontend/Dockerfile` (multi-stage, `shared` como contexto nomeado) e `frontend/nginx.conf` (`application/wasm`, compressão, fallback para `index.html`) e adicionar o serviço `frontend` em `docker-compose.yml`
- [X] T042 Criar `backend/Dockerfile` (multi-stage, `shared` como contexto nomeado, imagens de research.md R-11) e `deploy/nginx/nginx.conf` (borda: `/api/` para as réplicas do backend, o restante para o `frontend`, injeta `X-Request-Id`), e adicionar os serviços `nginx` e `backend` com `deploy.replicas: 2` em `docker-compose.yml`

**Checkpoint**: `./gradlew check` passa nos três builds e `docker compose up --build` sobe a casca vazia com `GET /api/health` respondendo 204 pelo NGINX.

---

## Phase 3: User Story 1 - Conta e acesso (Priority: P1) 🎯 MVP

**Goal**: cadastro com email único, login com token de 2 horas, bloqueio temporário e proteção de todas as demais rotas.

**Independent Test**: cadastrar um cliente, fazer login, chamar uma rota protegida com e sem token; repetir o cadastro com o mesmo email em outra caixa; errar a senha 5 vezes e verificar o bloqueio (quickstart.md 5.1).

### Tests for User Story 1 ⚠️ escrever primeiro e ver falhar

- [X] T043 [P] [US1] Testes unitários de `EmailAddress` (normalização, formato) e `Customer` (data-model.md `Customer.name`, `Customer.email`) em `backend/domain/src/test/kotlin/com/bitcoins/domain/identity/CustomerTest.kt`
- [X] T044 [P] [US1] Testes dos casos de uso `RegisterCustomer` e `Login` com portas falsas: sucesso, `EmailAlreadyRegistered`, `InvalidCredentials` igual para senha errada e email inexistente, bloqueio após 5 falhas, contagem para email inexistente, zeragem no sucesso, e `PasswordHasher` chamado contra um hash fictício quando o email não existe (FR-005; research.md R-05; research.md R-16 D-5 e D-6) em `backend/application/src/test/kotlin/com/bitcoins/application/identity/RegisterCustomerTest.kt` e `LoginTest.kt`
- [X] T045 [P] [US1] Testes de contrato HTTP de `POST /customers` e `POST /auth/login` cobrindo cada linha dessas operações em contracts/errors.md (inclusive `Retry-After` no 429 e `fields` no 400) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/identity/IdentityApiTest.kt`
- [X] T046 [P] [US1] Testes em `commonTest` da validação de nome (não vazio, até 120), email (formato, até 254) e senha (8 a 128), com os códigos `REQUIRED`, `TOO_LONG`, `INVALID_EMAIL` e `PASSWORD_TOO_SHORT` de contracts/errors.md, em `shared/src/commonTest/kotlin/com/bitcoins/shared/validation/IdentityValidationTest.kt`
- [X] T047 [P] [US1] Testes dos ViewModels de cadastro e login (erro por campo, email em uso, credenciais inválidas, bloqueio, sucesso grava a sessão) em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/identity/RegisterViewModelTest.kt` e `LoginViewModelTest.kt`
- [X] T148 [P] [US1] Teste que captura o log de cadastro e login e verifica que senha, token e segredo não aparecem e que `requestId` aparece em todas as linhas, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/identity/LogSafetyTest.kt`

### Implementation for User Story 1

- [X] T048 [P] [US1] Implementar `EmailAddress`, `PasswordHash` e `Customer` conforme data-model.md seção 2.1 (`Customer.name`, `Customer.email`, `Customer.passwordHash`, `Customer.registeredAt`) em `backend/domain/src/main/kotlin/com/bitcoins/domain/identity/EmailAddress.kt`, `PasswordHash.kt` e `Customer.kt`
- [X] T049 [P] [US1] Implementar a validação de nome, email e senha (nome até 120, email até 254, senha de 8 a 128 caracteres; FR-003, research.md R-16 D-16) em `shared/src/commonMain/kotlin/com/bitcoins/shared/validation/IdentityValidation.kt`
- [X] T050 [P] [US1] Implementar os DTOs `RegisterCustomerRequest`, `CustomerResponse`, `LoginRequest` e `LoginResponse` (schemas de contracts/openapi.yaml) em `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/IdentityContracts.kt`
- [X] T051 [US1] Declarar as portas `CustomerRepository`, `PasswordHasher`, `AccessTokenIssuer` e `LoginAttemptTracker` e implementar os casos de uso `RegisterCustomer` (cria `Customer` e `Account` com saldo zero na mesma transação) e `Login` (quando o email não existe, verifica a senha contra um hash fictício fixo antes de devolver `InvalidCredentials`, para igualar o tempo de resposta), com seus erros selados, em `backend/application/src/main/kotlin/com/bitcoins/application/identity/`
- [X] T052 [US1] Criar a migration das tabelas `customer` e `account` conforme data-model.md seção 3 (`customer.email` único, `account.balance` com `CHECK`) em `backend/infrastructure/src/main/resources/db/migration/V1__identity_and_account.sql`
- [X] T053 [US1] Implementar a entidade JPA, o mapeador e o `JpaCustomerRepository` (violação de unicidade de `customer.email` convertida em `EmailAlreadyRegistered`) em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/identity/`, com teste de integração (inclusive dois cadastros simultâneos do mesmo email) em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/persistence/identity/JpaCustomerRepositoryTest.kt`
- [X] T054 [P] [US1] Implementar `Argon2PasswordHasher` (parâmetros e semáforo de research.md R-05) em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/identity/Argon2PasswordHasher.kt`, com teste em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/identity/Argon2PasswordHasherTest.kt`
- [X] T055 [P] [US1] Implementar `JwtAccessTokenIssuer` (claims `sub`, `iat`, `exp` de 2 horas) em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/identity/JwtAccessTokenIssuer.kt`, com teste em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/identity/JwtAccessTokenIssuerTest.kt`
- [X] T056 [P] [US1] Implementar `RedisLoginAttemptTracker` com as chaves `login:failures:*` e `login:blocked:*` de data-model.md seção 4 (falha do Redis convertida em `ServiceUnavailable`) em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/identity/RedisLoginAttemptTracker.kt`, com teste de integração em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/identity/RedisLoginAttemptTrackerTest.kt`
- [X] T057 [US1] Declarar as constraints `@NotBlankName`, `@ValidEmail` e `@ValidPassword` e o mapeamento programático de `RegisterCustomerRequest` e `LoginRequest` em `backend/api/src/main/kotlin/com/bitcoins/api/validation/IdentityConstraints.kt`
- [X] T058 [US1] Implementar `CustomerController` e `AuthController` e acrescentar os erros de identidade ao `ErrorResponseMapper` em `backend/api/src/main/kotlin/com/bitcoins/api/identity/CustomerController.kt` e `AuthController.kt`
- [X] T059 [US1] Registrar os beans de identidade na composição em `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/IdentityConfig.kt`
- [X] T060 [P] [US1] Implementar `IdentityApi` (chamadas de cadastro e login) em `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/IdentityApi.kt`
- [X] T061 [US1] Implementar `RegisterViewModel` e `LoginViewModel` em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/identity/`
- [X] T062 [US1] Implementar as telas de cadastro e login, ligá-las à navegação e exibir a mensagem de sessão expirada no login em `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/identity/RegisterScreen.kt` e `LoginScreen.kt`

**Checkpoint**: US1 funcional e testável sozinha, pela API e pelas telas.

---

## Phase 4: User Story 2 - Depósito e saldo (Priority: P1)

**Goal**: depositar um valor em reais com saldo atualizado na hora, registro no extrato, email de confirmação e consulta de saldo.

**Independent Test**: depositar valores válidos e inválidos em uma conta nova e conferir saldo, lançamento, email no Mailpit e registro de falha com o SMTP parado (quickstart.md 5.2 e 5.6).

### Tests for User Story 2 ⚠️

- [X] T063 [P] [US2] Testes unitários de `OperationAmount`, `Account` (`deposit`, `credit`, `debit` com `InsufficientBalance`) e `LedgerEntry` de depósito (data-model.md `Account.balance`, tabela da seção 2.5) em `backend/domain/src/test/kotlin/com/bitcoins/domain/account/AccountTest.kt`
- [X] T159 [P] [US2] Teste unitário de `NotificationFailure` (data-model.md `NotificationFailure.reason`: texto com mais de 500 caracteres é truncado para 500; até 500 é preservado) em `backend/domain/src/test/kotlin/com/bitcoins/domain/notification/NotificationFailureTest.kt`
- [X] T064 [P] [US2] Testes dos casos de uso `Deposit` e `GetBalance` com portas falsas (saldo, lançamento, evento de outbox na mesma transação, `OperationInProgress`) em `backend/application/src/test/kotlin/com/bitcoins/application/account/DepositTest.kt`
- [X] T065 [P] [US2] Testes de contrato HTTP de `POST /account/deposits` e `GET /account/balance` (cada código de campo de `amount` em contracts/errors.md; isolamento entre dois clientes) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/account/DepositApiTest.kt`
- [X] T066 [P] [US2] Teste de integração da notificação: depósito gera email no Mailpit; com SMTP parado o depósito continua válido e surge uma linha em `notification_failure` com o `operation_id`; com Kafka parado o depósito responde 201 e o evento é publicado depois (FR-050, SC-008) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/notification/DepositNotificationTest.kt`
- [X] T067 [P] [US2] Testes dos ViewModels de depósito e de início (saldo) em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/account/DepositViewModelTest.kt` e `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/home/HomeViewModelTest.kt`
- [X] T158 [P] [US2] Teste na `api` que verifica que o teto por operação de `/shared` é igual ao de `OperationAmount` (data-model.md seção 6) em `backend/api/src/test/kotlin/com/bitcoins/api/validation/OperationCeilingConsistencyTest.kt`
- [X] T164 [P] [US2] Testes de idempotência do caso de uso `Deposit` com portas falsas: mesma chave e mesmo valor devolvem o resultado original marcado como repetido, sem novo lançamento, evento ou crédito; mesma chave com outro valor vira `IdempotencyKeyReused` sem alterar nada; a mesma chave de outro cliente é independente; depósito recusado não grava a chave (FR-055; data-model.md seção 2.9) em `backend/application/src/test/kotlin/com/bitcoins/application/account/DepositTest.kt`
- [X] T165 [P] [US2] Testes de contrato HTTP da `Idempotency-Key` em `POST /account/deposits`: cabeçalho ausente (`REQUIRED`) e fora do formato (`INVALID_IDEMPOTENCY_KEY`) com 400; repetição devolve 201 com o mesmo corpo e `Idempotent-Replayed: true`, um único lançamento e um único evento; outra quantia com a mesma chave devolve 422 `IDEMPOTENCY_KEY_REUSED` (contracts/openapi.yaml, contracts/errors.md) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/account/DepositIdempotencyApiTest.kt`
- [X] T166 [P] [US2] Teste de integração de `JpaIdempotencyStore` (grava e lê o resultado, a chave vale por cliente, o resultado de outra operação não é decodificado) e do expurgo das chaves com mais de 24 horas em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/persistence/idempotency/JpaIdempotencyStoreTest.kt`
- [X] T167 [P] [US2] Testes da chave no `DepositViewModel`: cada novo depósito envia uma chave nova; falha de rede, resposta inesperada e `OPERATION_IN_PROGRESS` reenviam a mesma chave; sucesso, recusa e mudança do valor descartam a chave, em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/account/DepositViewModelTest.kt`
- [X] T163 [P] [US2] Teste que captura o log de um depósito e verifica que `requestId`, `operationId` e `customerId` aparecem e que o `operationId` do log é o mesmo gravado em `ledger_entry` (data-model.md `LedgerEntry.operationId`), em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/account/DepositLogTest.kt`

### Implementation for User Story 2

- [X] T068 [P] [US2] Implementar `OperationAmount` e `Account` (data-model.md seção 1: `OperationAmount`; seção 2.2: `Account.customerId`, `Account.balance`) em `backend/domain/src/main/kotlin/com/bitcoins/domain/account/OperationAmount.kt` e `Account.kt`
- [X] T069 [P] [US2] Implementar `LedgerEntry` e `LedgerEntryType` com as regras de presença por tipo de data-model.md seção 2.5 (`LedgerEntry.customerId`, `LedgerEntry.type`, `LedgerEntry.operationId`, `LedgerEntry.occurredAt`, `LedgerEntry.brlAmount`, `LedgerEntry.btcQuantity`, `LedgerEntry.price`, `LedgerEntry.investmentId`, `LedgerEntry.sourceInvestmentId`) em `backend/domain/src/main/kotlin/com/bitcoins/domain/account/LedgerEntry.kt`
- [X] T070 [P] [US2] Implementar `NotificationEvent` (data-model.md seção 5: `NotificationEvent.eventId`, `NotificationEvent.eventType`, `NotificationEvent.operationId`, `NotificationEvent.customerId`, `NotificationEvent.recipientName`, `NotificationEvent.recipientEmail`, `NotificationEvent.occurredAt`, `NotificationEvent.brlAmount`, `NotificationEvent.btcQuantity`, com as regras de presença por tipo de evento) e `NotificationFailure` (data-model.md seção 2.8: `NotificationFailure.eventId`, `NotificationFailure.operationId`, `NotificationFailure.customerId`, `NotificationFailure.eventType`, `NotificationFailure.reason`, `NotificationFailure.failedAt`) em `backend/domain/src/main/kotlin/com/bitcoins/domain/notification/NotificationEvent.kt` e `NotificationFailure.kt`
- [X] T071 [P] [US2] Implementar os DTOs `BalanceResponse` e `DepositResponse` em `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/AccountContracts.kt`
- [X] T072 [US2] Declarar as portas `AccountRepository` (com `findForUpdate(customerId)`), `FinancialLedger` (inserção), `EventPublisher`, `EmailSender` e `NotificationFailureRepository`, e implementar os casos de uso `Deposit`, `GetBalance` e `SendNotification` em `backend/application/src/main/kotlin/com/bitcoins/application/account/` e `backend/application/src/main/kotlin/com/bitcoins/application/notification/`
- [X] T073 [US2] Criar a migration das tabelas `ledger_entry`, `outbox_event` e `notification_failure` conforme data-model.md seção 3: `ledger_entry.type` (`CHECK` dos 4 tipos), `ledger_entry.brl_amount` (`CHECK >= 0`), `ledger_entry.btc_quantity`, `ledger_entry.price` e `ledger_entry.investment_id` (nulos somente em `DEPOSIT`), `ledger_entry.source_investment_id` (preenchido somente em `REINVESTMENT`), os índices de extrato e de volume do dia; `outbox_event.event_type` (`VARCHAR(24)`), `outbox_event.published_at` (nulo até a confirmação) e o índice parcial de não publicados; `notification_failure.event_id` (PK), `notification_failure.event_type` (`VARCHAR(24)`) e `notification_failure.reason` (`VARCHAR(500)`), em `backend/infrastructure/src/main/resources/db/migration/V2__ledger_outbox_notification.sql`
- [X] T074 [US2] Implementar `JpaAccountRepository` com lock pessimista e tempo máximo de espera de 5 s convertido em `OperationInProgress`, e `JpaFinancialLedger` (somente inserção), em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/account/`, com teste de integração do lock e do `customerId` obrigatório em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/persistence/account/JpaAccountRepositoryTest.kt`
- [X] T075 [US2] Implementar `OutboxEventPublisher` (grava em `outbox_event` na transação corrente) e `OutboxRelay` (lote com `FOR UPDATE SKIP LOCKED`, publica em `notification.email.v1` com chave `customerId`, marca `published_at` após a confirmação; remove as linhas publicadas há mais de 7 dias) em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/notification/OutboxEventPublisher.kt` e `OutboxRelay.kt`, com teste de integração (publicação e expurgo) em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/notification/OutboxRelayTest.kt`
- [X] T076 [US2] Implementar `NotificationConsumer` (3 tentativas com intervalo crescente, depois grava a falha com `ON CONFLICT DO NOTHING`), `JpaNotificationFailureRepository`, `SmtpEmailSender` e o modelo de email de depósito em pt-BR usando `/shared/formatting` em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/notification/NotificationConsumer.kt`, `JpaNotificationFailureRepository.kt`, `SmtpEmailSender.kt` e `EmailTemplates.kt` (research.md R-16 D-7 e D-8)
- [X] T077 [US2] Implementar `AccountController` (saldo e depósito; no depósito, gera o `OperationId`, grava no MDC e o passa ao caso de uso) e acrescentar os erros de conta ao `ErrorResponseMapper` em `backend/api/src/main/kotlin/com/bitcoins/api/account/AccountController.kt`
- [X] T078 [US2] Registrar os beans de conta e notificação, o tópico Kafka e os agendamentos do `OutboxRelay` (publicação a cada 1 s e expurgo diário) em `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/AccountConfig.kt` e `NotificationConfig.kt`
- [X] T079 [P] [US2] Implementar `AccountApi` (saldo e depósito) em `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/AccountApi.kt`
- [X] T080 [US2] Implementar `DepositViewModel` e `HomeViewModel` (saldo) em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/DepositViewModel.kt` e `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/home/HomeViewModel.kt`
- [X] T081 [US2] Implementar a tela de depósito e a tela inicial com o cartão de saldo, ligadas à navegação, em `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/account/DepositScreen.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/home/HomeScreen.kt`
- [X] T168 [P] [US2] Acrescentar `IDEMPOTENCY_KEY_REUSED` a `ErrorCode`, `INVALID_IDEMPOTENCY_KEY` a `FieldErrorCode` e o objeto `ApiHeaders` (`Idempotency-Key`, `Idempotent-Replayed`) em `shared/src/commonMain/kotlin/com/bitcoins/shared/constants/`
- [X] T169 [US2] Declarar a porta `IdempotencyStore<R>` (`IdempotencyKey`, `IdempotentOperation`, `IdempotentRequest`, `IdempotentRecord`) em `backend/application/src/main/kotlin/com/bitcoins/application/shared/Idempotency.kt` e aplicá-la ao `Deposit` (chave lida após travar a conta e gravada no fim da transação; `DepositError.IdempotencyKeyReused`; `DepositResult.replayed`) conforme data-model.md seção 2.9
- [X] T170 [US2] Criar a migration da tabela `idempotency_key` conforme data-model.md seção 3 (PK `(customer_id, idempotency_key)`, `CHECK` de `operation_type` e de `amount`, índice de `created_at`) em `backend/infrastructure/src/main/resources/db/migration/V2_1__idempotency_key.sql`, e implementar `JpaIdempotencyStore`, o codec JSON do resultado do depósito e `IdempotencyKeyPurge` (remove chaves com mais de 24 horas) em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/idempotency/`
- [X] T171 [US2] Ler e validar o cabeçalho `Idempotency-Key` no `AccountController` (depois do corpo), responder a repetição com `Idempotent-Replayed: true`, mapear `IdempotencyKeyReused` para 422 no `ErrorResponseMapper` e registrar o store do depósito e o expurgo de hora em hora em `backend/api/src/main/kotlin/com/bitcoins/api/account/AccountController.kt` e `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/AccountConfig.kt`
- [X] T172 [US2] Enviar a `Idempotency-Key` em `AccountApi.deposit` e gerir a chave no `DepositViewModel` (FR-055; plan.md, Frontend), trocando o aviso de "confira o saldo" por uma repetição segura, em `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/AccountApi.kt`, `ApiClient.kt` e `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/DepositViewModel.kt`

**Checkpoint**: US1 e US2 formam o MVP: conta, acesso, depósito, saldo e notificação.

---

## Phase 5: User Story 3 - Cotação atual (Priority: P2)

**Goal**: exibir preço de compra, preço de venda e data e hora da fonte, com cache de 30 s e fallback sinalizado como defasado.

**Independent Test**: consultar a cotação com a fonte simulada disponível, indisponível com cotação anterior e indisponível sem nenhuma cotação (quickstart.md 5.5).

### Tests for User Story 3 ⚠️

- [X] T082 [P] [US3] Testes unitários de `Quote` (invariante de data-model.md seção 1: `Quote.buyPrice`, `Quote.sellPrice`; idade máxima de 5 s para negociação: `Quote.receivedAt`) em `backend/domain/src/test/kotlin/com/bitcoins/domain/quotation/QuoteTest.kt`
- [X] T083 [P] [US3] Testes do caso de uso `GetCurrentQuote` com portas falsas (acerto de cache, ida à fonte, fallback com `stale`, `QuoteUnavailable`) em `backend/application/src/test/kotlin/com/bitcoins/application/quotation/GetCurrentQuoteTest.kt`
- [X] T084 [P] [US3] Testes de integração de `MercadoBitcoinQuoteProvider` com `mockwebserver3`: resposta válida, lenta, malformada, 403 com HTML, 429, preço zero, negativo, `buy > sell`, par diferente e `date` em segundos, mais a presença do `User-Agent` (research.md R-12) em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/quotation/MercadoBitcoinQuoteProviderTest.kt`
- [X] T085 [P] [US3] Testes de `LiveQuoteGate`: operações simultâneas compartilham uma chamada, nenhuma recebe resposta de chamada iniciada antes da sua chegada, cadência de 1 chamada por segundo entre dois portões no mesmo Redis, espera máxima vira `QuoteUnavailable`, queda do Redis cai para cadência local, suspensão após bloqueio da fonte, resposta válida atualiza a última cotação conhecida e resposta inválida não atualiza, em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/quotation/LiveQuoteGateTest.kt`
- [X] T086 [P] [US3] Teste de contrato HTTP de `GET /quotes/current` (200 fresco, 200 com `stale: true`, 503 `QUOTE_UNAVAILABLE`, 401) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/quotation/CurrentQuoteApiTest.kt`
- [X] T087 [P] [US3] Teste do `HomeViewModel` para a cotação (fresca, defasada com data e hora, indisponível) em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/home/HomeQuoteStateTest.kt`

### Implementation for User Story 3

- [X] T088 [P] [US3] Implementar `Quote` conforme data-model.md seção 1 (`Quote.buyPrice`, `Quote.sellPrice`, `Quote.quotedAt`, `Quote.receivedAt`), com `isFreshForTrading(now)`, em `backend/domain/src/main/kotlin/com/bitcoins/domain/quotation/Quote.kt`
- [X] T089 [P] [US3] Implementar o DTO `QuoteResponse` em `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/QuoteResponse.kt` (ktlint e detekt exigem o nome da única classe do arquivo; o `QuoteHistoryResponse` de T141 pode reunir os dois em `QuotationContracts.kt`)
- [X] T090 [US3] Declarar as portas `QuoteProvider` (`fetchLive`) e `QuoteCache` (corrente e última conhecida) e implementar `GetCurrentQuote` em `backend/application/src/main/kotlin/com/bitcoins/application/quotation/`
- [X] T091 [US3] Implementar `MercadoBitcoinQuoteProvider` (`RestClient` sobre o `HttpClient` do JDK, tempos e `User-Agent` configuráveis, conversão de toda falha em `QuoteUnavailable`, preço para 2 casas com arredondamento para baixo) em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/quotation/MercadoBitcoinQuoteProvider.kt`
- [X] T092 [US3] Implementar `RedisQuoteCache` com as chaves `quote:current` (TTL de 30 s) e `quote:last-known` de data-model.md seção 4 em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/quotation/RedisQuoteCache.kt`, com teste de integração em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/quotation/RedisQuoteCacheTest.kt`
- [X] T093 [US3] Implementar `LiveQuoteGate` (voo compartilhado estrito e vaga `quote:live:slot` de data-model.md seção 4) e fazer o `QuoteProvider` passar por ele; toda resposta válida obtida pelo portão grava `quote:last-known` pela porta `QuoteCache` (vale para telas, compra, venda e coleta), e falha ao gravar não invalida a cotação obtida, em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/quotation/LiveQuoteGate.kt`
- [X] T094 [US3] Implementar `QuoteController` (`GET /quotes/current`), acrescentar `QuoteUnavailable` ao `ErrorResponseMapper` e registrar os beans de cotação em `backend/api/src/main/kotlin/com/bitcoins/api/quotation/QuoteController.kt` e `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/QuotationConfig.kt`
- [X] T095 [P] [US3] Implementar `QuotationApi` (cotação atual) em `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/QuotationApi.kt`
- [X] T096 [US3] Acrescentar a cotação ao `HomeViewModel` e à tela inicial (dois preços, data e hora, aviso de defasagem, estado indisponível) em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/home/HomeViewModel.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/home/HomeScreen.kt`

**Checkpoint**: cotação atual visível na tela inicial, com e sem a fonte.

---

## Phase 6: User Story 4 - Compra de bitcoin (Priority: P2)

**Goal**: comprar bitcoin com o saldo pela cotação ao vivo, gerando investimento, lançamento e email.

**Independent Test**: com saldo conhecido e fonte simulada, comprar valores válidos e inválidos e conferir saldo, investimento, extrato e email (quickstart.md 5.3).

**Depends on**: US2 (conta, saldo, outbox) e US3 (cotação ao vivo).

### Tests for User Story 4 ⚠️

- [X] T097 [P] [US4] Testes unitários de `Investment.purchase` com os cenários 1, 2 e a compra de fração zero da spec (data-model.md seção 2.4, regra de compra; `Investment.quantity`, `Investment.investedAmount`, `Investment.purchasePrice`) em `backend/domain/src/test/kotlin/com/bitcoins/domain/trading/InvestmentPurchaseTest.kt`
- [X] T098 [P] [US4] Testes do caso de uso `PurchaseBitcoin` com portas falsas: cotação buscada antes da transação e nunca do cache, cotação recebida há mais de 5 s na efetivação vira `QuoteUnavailable` sem alterar nada (FR-021), conta liberada após espera que deixa a cotação com mais de 5 s vira `QuoteUnavailable` sem nova consulta à fonte, `InsufficientBalance`, `AmountBelowMinimumFraction`, `QuoteUnavailable` mesmo havendo última cotação conhecida, lançamento e evento gravados, em `backend/application/src/test/kotlin/com/bitcoins/application/trading/PurchaseBitcoinTest.kt`
- [X] T099 [P] [US4] Teste de contrato HTTP de `POST /investments/purchases` (cada linha da operação em contracts/errors.md, email de compra no Mailpit, com SMTP parado a compra continua válida e surge a linha em `notification_failure` (SC-008), duas compras simultâneas de todo o saldo com exatamente uma aceita) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/trading/PurchaseApiTest.kt`
- [X] T100 [P] [US4] Teste do `PurchaseViewModel` (mostra cotação e saldo, não calcula quantidade, exibe o resultado da resposta, trata cada erro) em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/trading/PurchaseViewModelTest.kt`

### Implementation for User Story 4

- [X] T101 [P] [US4] Implementar `Investment` com `purchase` e os campos de data-model.md seção 2.3 (`Investment.customerId`, `Investment.purchasedAt`, `Investment.investedAmount`, `Investment.purchasePrice`, `Investment.quantity`, `Investment.status`, `Investment.origin`, `Investment.sourceInvestmentId`, `Investment.createdAt`, `Investment.liquidatedAt`) em `backend/domain/src/main/kotlin/com/bitcoins/domain/trading/Investment.kt`
- [X] T102 [P] [US4] Implementar o DTO `PurchaseResponse` em `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/TradingContracts.kt` (implementado em `PurchaseResponse.kt`, pela mesma regra de nome de arquivo do ktlint e do detekt citada em T089; `SaleResponse` e `PositionResponse` podem reuni-lo depois em `TradingContracts.kt`)
- [X] T103 [US4] Declarar a porta `InvestmentRepository` e implementar o caso de uso `PurchaseBitcoin` (fluxo "Compra" de plan.md, incluindo a conferência da idade da cotação após travar a conta) em `backend/application/src/main/kotlin/com/bitcoins/application/trading/`
- [X] T104 [US4] Criar a migration da tabela `investment` conforme data-model.md seção 3: `investment.invested_amount` (`CHECK >= 0`), `investment.purchase_price` e `investment.quantity` (`CHECK > 0`), `investment.status` (`OPEN`, `LIQUIDATED`), `investment.origin` (`PURCHASE`, `REINVESTMENT`), `investment.source_investment_id` (presente se, e somente se, `REINVESTMENT`), `investment.liquidated_at` (presente se, e somente se, `LIQUIDATED`) e o índice parcial `(customer_id, purchased_at, sequence) WHERE status = 'OPEN'`; acrescentar as chaves estrangeiras de `ledger_entry.investment_id` e `ledger_entry.source_investment_id` para `investment` (adiadas na V2, que veio antes da tabela), em `backend/infrastructure/src/main/resources/db/migration/V3__investment.sql`
- [X] T105 [US4] Implementar a entidade JPA, o mapeador e o `JpaInvestmentRepository` (inserção e leitura por `customerId`) em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/trading/`, com teste de integração em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/persistence/trading/JpaInvestmentRepositoryTest.kt`
- [X] T106 [US4] Acrescentar o modelo de email de compra (valor investido e quantidade comprada) em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/notification/EmailTemplates.kt`
- [X] T107 [US4] Implementar `InvestmentController` com `POST /investments/purchases` (gera o `OperationId`, grava no MDC e o passa ao caso de uso), acrescentar os erros de compra ao `ErrorResponseMapper` e registrar os beans de negociação em `backend/api/src/main/kotlin/com/bitcoins/api/trading/InvestmentController.kt` e `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/TradingConfig.kt`
- [X] T108 [P] [US4] Implementar `TradingApi` (compra) em `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/TradingApi.kt`
- [X] T173 [US4] Aplicar a `Idempotency-Key` à compra (FR-055; data-model.md seção 2.9): testes do caso de uso e do contrato como em T164 e T165 em `PurchaseBitcoinTest.kt` e `PurchaseApiTest.kt`; `IdempotencyStore<PurchaseResult>` com codec JSON; cabeçalho no `InvestmentController`; chave gerida no `PurchaseViewModel` como em T172
- [X] T109 [US4] Implementar `PurchaseViewModel` e a tela de compra (cotação atual, saldo, campo de valor, resultado vindo da API, sem estimativa) em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/trading/PurchaseViewModel.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/trading/PurchaseScreen.kt`

**Checkpoint**: compra funcional de ponta a ponta.

---

## Phase 7: User Story 5 - Posição dos investimentos (Priority: P2)

**Goal**: listar os investimentos abertos em ordem FIFO com variação percentual e valor bruto atual.

**Independent Test**: criar investimentos com preços conhecidos e conferir os cálculos contra uma cotação conhecida, inclusive com a fonte fora do ar.

**Depends on**: US4 (investimentos) e US3 (cotação com fallback).

### Tests for User Story 5 ⚠️

- [X] T110 [P] [US5] Testes unitários de `InvestmentPosition.evaluate` com os cenários 1, 2 e 3a da spec e o arredondamento `FLOOR` do percentual negativo (data-model.md seção 2.4; research.md R-16 D-1) em `backend/domain/src/test/kotlin/com/bitcoins/domain/trading/InvestmentPositionEvaluationTest.kt`
- [X] T160 [P] [US5] Testes do caso de uso `GetPosition` com portas falsas (investimentos abertos lidos em FIFO com `customerId`, cotação fresca, fallback com `stale`, sem cotação devolve variação e valor bruto indisponíveis, lista vazia) em `backend/application/src/test/kotlin/com/bitcoins/application/trading/GetPositionTest.kt`
- [X] T111 [P] [US5] Teste de contrato HTTP de `GET /investments/position` (lista vazia, ordem FIFO, `stale`, `quote: null` com campos nulos, isolamento entre clientes) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/trading/PositionApiTest.kt`
- [X] T112 [P] [US5] Teste do `PositionViewModel` (lista, vazio, defasado, indisponível) em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/trading/PositionViewModelTest.kt`

### Implementation for User Story 5

- [X] T113 [US5] Implementar `InvestmentPosition` com `evaluate` e `VariationPercent` em `backend/domain/src/main/kotlin/com/bitcoins/domain/trading/InvestmentPosition.kt` e `VariationPercent.kt`
- [X] T114 [US5] Implementar o caso de uso `GetPosition` (investimentos abertos em FIFO, cotação pelo caminho de telas com fallback) e a consulta `findOpenInFifoOrder(customerId)` no repositório (já existia como `findOpen(customerId)`, criada e testada em T105 com a mesma ordem FIFO; reaproveitada sem renomear) em `backend/application/src/main/kotlin/com/bitcoins/application/trading/GetPosition.kt` e `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/trading/JpaInvestmentRepository.kt`
- [X] T115 [US5] Implementar os DTOs `PositionResponse` e `InvestmentResponse` e o endpoint `GET /investments/position` em `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/TradingContracts.kt` e `backend/api/src/main/kotlin/com/bitcoins/api/trading/InvestmentController.kt`
- [X] T116 [US5] Implementar `PositionViewModel`, a chamada em `TradingApi` e a tela de posição (lista, selo de variação, aviso de defasagem, estado vazio) em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/trading/PositionViewModel.kt`, `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/TradingApi.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/trading/PositionScreen.kt`

**Checkpoint**: posição visível e correta.

---

## Phase 8: User Story 6 - Venda de bitcoin (Priority: P3)

**Goal**: resgatar um valor em reais liquidando investimentos em FIFO, com reinvestimento da sobra.

**Independent Test**: com investimentos em datas e preços conhecidos, vender valores que exigem liquidação total, parcial e acima da posição (quickstart.md 5.3).

**Depends on**: US4 e US5.

### Tests for User Story 6 ⚠️

- [X] T117 [P] [US6] Testes unitários de `InvestmentPosition.executeLiquidation` com os cenários 1, 2, 3, 4 e 7 da spec e os casos de borda (sobra zero, valor creditado menor que o pedido, quantidade vendida zero; data-model.md seção 2.4, regra de venda; research.md R-16 D-2 e D-3) em `backend/domain/src/test/kotlin/com/bitcoins/domain/trading/InvestmentLiquidationTest.kt`
- [X] T118 [P] [US6] Testes do caso de uso `SellBitcoin` com portas falsas (cotação ao vivo, cotação recebida há mais de 5 s na efetivação recusada como `QuoteUnavailable` (FR-031), conta liberada após espera que deixa a cotação com mais de 5 s vira `QuoteUnavailable` sem nova consulta à fonte, `AmountExceedsPosition`, `QuoteUnavailable`, um lançamento por resgate com mesma data, hora e cotação, lançamento de reinvestimento, evento) em `backend/application/src/test/kotlin/com/bitcoins/application/trading/SellBitcoinTest.kt`
- [X] T119 [P] [US6] Teste de contrato HTTP de `POST /investments/sales` (cada linha da operação em contracts/errors.md, email de venda, com SMTP parado a venda continua válida e surge a linha em `notification_failure` (SC-008), duas vendas simultâneas de toda a posição com exatamente uma aceita e nenhum investimento liquidado duas vezes) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/trading/SaleApiTest.kt`
- [X] T120 [P] [US6] Teste do `SaleViewModel` (mostra cotação e saldo, exibe valor efetivamente resgatado e reinvestimento da resposta, trata cada erro) em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/trading/SaleViewModelTest.kt`

### Implementation for User Story 6

- [X] T121 [US6] Implementar `executeLiquidation`, `Redemption` e `Reinvestment` em `InvestmentPosition` e a transição `OPEN` para `LIQUIDATED` em `Investment` (data-model.md `Investment.status`, `Investment.liquidatedAt`, `Investment.sourceInvestmentId`) em `backend/domain/src/main/kotlin/com/bitcoins/domain/trading/InvestmentPosition.kt` e `Investment.kt` (`executeLiquidation` recebe também a fábrica do identificador do reinvestimento, chamada só quando há sobra; `Reinvestment` é o próprio `Investment` com `origin = REINVESTMENT`, exposto em `Liquidation.reinvestment`)
- [X] T122 [US6] Implementar o caso de uso `SellBitcoin` (fluxo "Venda" de plan.md, incluindo a conferência da idade da cotação após travar a conta) e a atualização dos investimentos liquidados no repositório em `backend/application/src/main/kotlin/com/bitcoins/application/trading/SellBitcoin.kt` e `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/trading/JpaInvestmentRepository.kt` (porta `InvestmentRepository.liquidate`, com teste de integração em `JpaInvestmentRepositoryTest.kt`)
- [X] T123 [US6] Implementar o DTO `SaleResponse`, o endpoint `POST /investments/sales` (gera o `OperationId`, grava no MDC e o passa ao caso de uso), os erros de venda no `ErrorResponseMapper` e o modelo de email de venda em `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/TradingContracts.kt`, `backend/api/src/main/kotlin/com/bitcoins/api/trading/InvestmentController.kt` e `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/notification/EmailTemplates.kt` (o modelo de email de venda já existia desde a US2, com teste em `EmailTemplatesTest.kt`; os beans de venda ficam em `TradingConfig.kt`)
- [X] T124 [US6] Implementar `SaleViewModel`, a chamada em `TradingApi` e a tela de venda em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/trading/SaleViewModel.kt`, `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/TradingApi.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/trading/SaleScreen.kt` (partes comuns com a compra extraídas para `TradingSupport.kt`; rota e botão "Vender bitcoin" no início)

- [X] T174 [US6] Aplicar a `Idempotency-Key` à venda (FR-055; data-model.md seção 2.9): testes do caso de uso e do contrato como em T164 e T165 em `SellBitcoinTest.kt` e `SaleApiTest.kt`; `IdempotencyStore<SaleResult>` com codec JSON (`SaleResultCodec.kt`, testado em `JpaIdempotencyStoreTest.kt`); cabeçalho no `InvestmentController`; chave gerida no `SaleViewModel` como em T172

**Checkpoint**: ciclo completo de investimento (depositar, comprar, acompanhar, vender).

---

## Phase 9: User Story 7 - Extrato (Priority: P3)

**Goal**: listar as movimentações com filtro de período e paginação.

**Independent Test**: gerar movimentações de cada tipo em datas distintas e conferir a listagem padrão de 90 dias, o filtro customizado e a paginação (quickstart.md 5.4).

**Depends on**: US2 (lançamentos); os tipos de compra, resgate e reinvestimento aparecem conforme US4 e US6 existirem.

### Tests for User Story 7 ⚠️

- [X] T125 [P] [US7] Testes do caso de uso `GetStatement` com portas falsas (padrão de 90 dias no calendário de São Paulo, só `from`, só `to`, `InvalidPeriod`, paginação padrão 20 e máxima 100) em `backend/application/src/test/kotlin/com/bitcoins/application/account/GetStatementTest.kt` ("últimos 90 dias" = 90 dias civis com hoje incluído, de `hoje − 89` até hoje; só `from` no futuro é `InvalidPeriod`, pois o fim assume hoje)
- [X] T126 [P] [US7] Teste de contrato HTTP de `GET /statement` (ordem, campos por tipo conforme data-model.md seção 2.5, `totalItems`, `INVALID_PERIOD`, códigos de campo de `from`, `to`, `page` e `size`, isolamento entre clientes) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/account/StatementApiTest.kt`
- [X] T127 [P] [US7] Teste do `StatementViewModel` (período padrão, filtro, troca de página, período inválido) em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/account/StatementViewModelTest.kt`

### Implementation for User Story 7

- [X] T128 [US7] Implementar o caso de uso `GetStatement` e a leitura paginada em `FinancialLedger` (ordem `occurredAt DESC, sequence DESC`) em `backend/application/src/main/kotlin/com/bitcoins/application/account/GetStatement.kt` e `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/account/JpaFinancialLedger.kt` (período e `InvalidPeriod` no domínio em `StatementPeriod.kt`; porta `FinancialLedger.findPage`; reconstrução por tipo em `LedgerEntryMapper.kt`, com teste de integração em `JpaFinancialLedgerTest.kt`)
- [X] T129 [US7] Implementar os DTOs `StatementResponse` e `LedgerEntryResponse`, a validação de datas e paginação em `/shared/validation`, o endpoint `GET /statement` e o erro `InvalidPeriod` no `ErrorResponseMapper` em `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/AccountContracts.kt`, `shared/src/commonMain/kotlin/com/bitcoins/shared/validation/StatementValidation.kt` e `backend/api/src/main/kotlin/com/bitcoins/api/account/StatementController.kt` (testes em `StatementValidationTest.kt`; constraints dos parâmetros em `StatementConstraints.kt`, convertidas pelo `GlobalExceptionHandler` a partir de `HandlerMethodValidationException`; tamanhos de página conferidos entre `/shared` e `GetStatement` em `StatementPagingConsistencyTest.kt`)
- [X] T130 [US7] Implementar `StatementViewModel`, a chamada em `AccountApi` e a tela de extrato (filtro de período, lista por tipo, paginação) em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/StatementViewModel.kt`, `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/AccountApi.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/account/StatementScreen.kt` (datas digitadas em `AAAA-MM-DD`, o mesmo formato validado por `/shared`; rota e botão "Extrato" no início)

**Checkpoint**: extrato auditável pela API e pela tela.

---

## Phase 10: User Story 8 - Volume do dia (Priority: P3)

**Goal**: mostrar o total de bitcoin comprado e vendido na plataforma no dia corrente.

**Independent Test**: compras e vendas de clientes distintos hoje e ontem; só as de hoje somam e o reinvestimento não conta (quickstart.md 5.4).

**Depends on**: US4 e US6 para haver volume; sem eles os totais são zero.

### Tests for User Story 8 ⚠️

- [X] T131 [P] [US8] Teste de contrato HTTP de `GET /market/daily-volume` com os cenários 1 a 5 da spec (soma entre clientes, reinvestimento fora, virada do dia em America/Sao_Paulo, zeros, 401) em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/trading/DailyVolumeApiTest.kt` (a virada do dia usa lançamentos às 23:59:59 de ontem e às 00:00 de hoje no relógio real do servidor; o cenário 2 faz depósito, compra e venda parcial pela API)
- [X] T161 [P] [US8] Testes do caso de uso `GetDailyVolume` com portas falsas (limites do dia civil em America/Sao_Paulo passados à consulta, totais zero sem operações) em `backend/application/src/test/kotlin/com/bitcoins/application/trading/GetDailyVolumeTest.kt`
- [X] T132 [P] [US8] Teste do `HomeViewModel` para o volume do dia em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/home/HomeVolumeStateTest.kt`

### Implementation for User Story 8

- [X] T133 [US8] Implementar `DailyVolume`, o caso de uso `GetDailyVolume` e a consulta agregada sem `customerId` (única exceção, data-model.md seção 2.7) em `backend/domain/src/main/kotlin/com/bitcoins/domain/trading/DailyVolume.kt`, `backend/application/src/main/kotlin/com/bitcoins/application/trading/GetDailyVolume.kt` e `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/account/JpaFinancialLedger.kt` (`TradingDay` no mesmo arquivo do domínio; porta `DailyVolumeReader` em `GetDailyVolume.kt`, implementada pelo mesmo bean `JpaFinancialLedger` do extrato; tipos literais na consulta para casar com o índice parcial `ix_ledger_entry_daily_volume`; teste de integração em `JpaFinancialLedgerTest.kt`)
- [X] T134 [US8] Implementar o DTO `DailyVolumeResponse` e o endpoint `GET /market/daily-volume` em `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/TradingContracts.kt` e `backend/api/src/main/kotlin/com/bitcoins/api/trading/MarketController.kt` (erro `GetDailyVolumeError` no `ErrorResponseMapper`; bean `getDailyVolume` em `TradingConfig.kt`)
- [X] T135 [US8] Acrescentar o volume do dia ao `HomeViewModel`, a `TradingApi` e à tela inicial em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/home/HomeViewModel.kt`, `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/TradingApi.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/home/HomeScreen.kt` (estado `VolumeUiState`; o volume anterior é mantido em qualquer falha, pois traz a data; `brDate` do extrato movido para `frontend/state/.../IsoDates.kt`)

**Checkpoint**: tela inicial completa (saldo, cotação, volume).

---

## Phase 11: User Story 9 - Histórico de cotações (Priority: P3)

**Goal**: coletar a cotação a cada 10 minutos, servir as últimas 24 horas e expurgar pontos com mais de 90 dias.

**Independent Test**: observar coletas nas marcas, consultar o histórico com um ponto ausente por falha e verificar o expurgo.

**Depends on**: US3 (fonte de cotação).

### Tests for User Story 9 ⚠️

- [X] T136 [P] [US9] Testes unitários de `TenMinuteMark` (truncamento em America/Sao_Paulo, coleta atrasada cai na própria marca) e de `QuoteHistoryPoint` (data-model.md `QuoteHistoryPoint.markAt`) em `backend/domain/src/test/kotlin/com/bitcoins/domain/quotation/TenMinuteMarkTest.kt`
- [X] T162 [P] [US9] Testes dos casos de uso `CollectQuote` (grava o ponto na marca do instante da coleta; falha da fonte não grava ponto), `GetQuoteHistory` (janela das últimas 24 horas, ordem cronológica) e `PurgeQuoteHistory` (corte de 90 dias) com portas falsas em `backend/application/src/test/kotlin/com/bitcoins/application/quotation/CollectQuoteTest.kt`, `GetQuoteHistoryTest.kt` e `PurgeQuoteHistoryTest.kt`
- [X] T137 [P] [US9] Testes de integração do histórico: duas coletas da mesma marca gravam um ponto, falha da fonte não grava ponto, expurgo remove só pontos com mais de 90 dias, `GET /quotes/history` devolve as últimas 24 horas em ordem cronológica, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/quotation/QuoteHistoryTest.kt`
- [X] T138 [P] [US9] Teste do `QuoteHistoryViewModel` (pontos, lista parcial, vazio) em `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state/quotation/QuoteHistoryViewModelTest.kt`

### Implementation for User Story 9

- [X] T139 [US9] Implementar `TenMinuteMark` e `QuoteHistoryPoint` (data-model.md seção 1: `TenMinuteMark`; seção 2.6: `QuoteHistoryPoint.markAt`, `QuoteHistoryPoint.buyPrice`, `QuoteHistoryPoint.sellPrice`, `QuoteHistoryPoint.quotedAt`), a porta `QuoteHistoryRepository` e os casos de uso `CollectQuote`, `GetQuoteHistory` e `PurgeQuoteHistory` em `backend/domain/src/main/kotlin/com/bitcoins/domain/quotation/TenMinuteMark.kt`, `QuoteHistoryPoint.kt` e `backend/application/src/main/kotlin/com/bitcoins/application/quotation/`
- [X] T140 [US9] Criar a migration de `quote_history_point` (data-model.md seção 3: `mark_at` como chave e `CHECK` de marca de 10 minutos) e implementar `JpaQuoteHistoryRepository` com `ON CONFLICT DO NOTHING` em `backend/infrastructure/src/main/resources/db/migration/V4__quote_history.sql` e `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/quotation/JpaQuoteHistoryRepository.kt`
- [X] T141 [US9] Implementar os agendadores de coleta (cron de 10 minutos em America/Sao_Paulo) e de expurgo diário (histórico com mais de 90 dias), o DTO `QuoteHistoryResponse` e o endpoint `GET /quotes/history` em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/scheduling/QuoteSchedulers.kt`, `shared/src/commonMain/kotlin/com/bitcoins/shared/contracts/QuotationContracts.kt` e `backend/api/src/main/kotlin/com/bitcoins/api/quotation/QuoteController.kt`
- [X] T142 [US9] Implementar `QuoteHistoryViewModel`, a chamada em `QuotationApi` e a tela de histórico (gráfico de linha em `Canvas` e tabela dos pontos) em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/quotation/QuoteHistoryViewModel.kt`, `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/QuotationApi.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/quotation/QuoteHistoryScreen.kt`

**Checkpoint**: todas as user stories funcionais.

---

## Phase 12: Polish & Cross-Cutting Concerns

**Purpose**: testes obrigatórios de sistema, carga, documentação e entrega.

- [X] T143 Acrescentar a `backend.yml` e `frontend.yml` a construção e publicação das imagens no GitHub Container Registry na `main` (com `shared` como contexto nomeado) e o acionamento manual da simulação de carga (depende de T151) em `.github/workflows/backend.yml` e `.github/workflows/frontend.yml`
- [X] T144 [P] Teste de sistema de SC-002 e SC-003: sequências geradas de depósitos, compras e vendas, sequenciais e simultâneas, verificando as duas identidades ao final, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/system/LedgerInvariantsTest.kt`
- [X] T145 [P] Teste de sistema de SC-004: dois clientes; toda consulta e operação de um nunca devolve nem altera dados do outro, em todas as rotas de contracts/openapi.yaml, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/system/TenantIsolationTest.kt`
- [X] T146 [P] Teste de sistema de FR-052: depósito com compra, compra com venda e duas vendas simultâneas do mesmo cliente, em que cada operação é aceita ou recusada com `OPERATION_IN_PROGRESS` ou `QUOTE_UNAVAILABLE`, e o estado final é igual ao da execução sequencial das operações aceitas, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/system/ConcurrentOperationsTest.kt`
- [X] T147 [P] Teste de sistema de SC-006: com a fonte fora do ar, 100% das compras e vendas recusadas e cotação e posição servidas como defasadas, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/system/QuoteSourceDownTest.kt`
- [X] T149 [P] Teste na `api` que verifica que o `ErrorResponseMapper` cobre todos os valores de `ErrorCode`, em `backend/api/src/test/kotlin/com/bitcoins/api/error/ContractConsistencyTest.kt`
- [X] T150 Criar o simulador da fonte de cotação (resposta fixa no formato do ticker) e o serviço `quote-stub` em `deploy/quote-stub/` e `docker-compose.yml`
- [X] T151 Criar o módulo `backend/load-tests` com a simulação Gatling de 1.000 clientes, a asserção de p95 abaixo de 2 s para as consultas e a verificação final de SC-002 e SC-003 em `backend/settings.gradle.kts` (inclusão do módulo), `backend/load-tests/build.gradle.kts` e `backend/load-tests/src/gatling/kotlin/com/bitcoins/loadtests/PlatformSimulation.kt` (research.md R-14)
- [X] T152 [P] Escrever `README.md` na raiz com pré-requisitos, variáveis de ambiente, execução com Docker e testes no Linux, a partir de quickstart.md
- [X] T153 [P] Escrever os ADRs listados em plan.md (camadas, três builds, outbox e Kafka, portão de cotação ao vivo, alinhamento do Kotlin, detekt alpha, termos de uso da fonte) em `docs/adr/`
- [X] T154 Executar a validação completa de quickstart.md (seções 3 a 7) com `docker compose up --build` e 2 réplicas, registrando o resultado da simulação de carga, e registrar cada falha como nova tarefa de correção neste arquivo
  - Resultado (2026-12-07, projeto Compose `bitcoins-validacao`, fonte = `quote-stub`, backend ×2): seção 3, 9 serviços saudáveis; seção 4, `backend check` com 448 testes e 0 falhas, versões alinhadas; seção 5, 44 de 44 verificações pela API (5.1 a 5.7), histórico com o ponto da marca de 20:10 sem duplicata entre réplicas; seção 6, telas carregam em pt-BR sem erro no console (fluxo completo pelas telas, SC-001, pendente de validação manual); seção 7, 1.000 clientes, 200.568 requisições, 0 KO, p95 saldo 736 ms, cotação 508 ms, posição 484 ms, extrato 484 ms, SC-002 e SC-003 sem falha, 3.823 compras e 2.387 resgates efetivados.
- [X] T175 Correção de T154: `gatlingRun` executava a simulação na JVM do daemon do Gradle (Java 21 na máquina local), sem o toolchain 25 com que `load-tests` e `/shared` são compilados (`UnsupportedClassVersionError`); fixar o daemon do build `backend` em JDK 25 com `backend/gradle/gradle-daemon-jvm.properties` (`updateDaemonJvm --jvm-version=25`)
- [X] T176 Correção de T154: `-Dusers`, `-DrampSeconds`, `-DdurationSeconds` e `-DbaseUrl` quebravam a configuração de `gatlingRun` (`systemProperties` nulo); atribuir o mapa inteiro em `backend/load-tests/build.gradle.kts`
- [X] T177 Correção de T154: o Gatling registrava cada requisição em DEBUG (5,3 milhões de linhas com 1.000 clientes); `backend/load-tests/src/gatling/resources/logback-test.xml` com nível WARN
- [X] T178 Correção de T154: `docker compose up` falha com `password authentication failed` quando o volume `postgres-data` já existe com outra `POSTGRES_PASSWORD`; documentar no `README.md`
- [X] T179 Validação manual de SC-001 e quickstart.md seção 6: fluxo completo pelas telas (cadastrar, entrar, depositar, comprar, ver a posição, vender e abrir o extrato) em menos de 10 minutos, com formatos `R$ 1.234,56`, `0,00100000 BTC` e `07/12/2026 14:30` (validado manualmente pelo usuário em 2026-12-07)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sem dependências.
- **Foundational (Phase 2)**: depende do Setup; bloqueia todas as user stories.
- **User Stories (Phases 3 a 11)**: dependem da Phase 2 e das stories indicadas abaixo.
- **Polish (Phase 12)**: depende de todas as stories.

### User Story Dependencies

```text
US1 ─▶ US2 ─┬─▶ US4 ─▶ US5 ─▶ US6
            │    ▲
US1 ─▶ US3 ─┴────┘      (frontend de US3, T087 e T096, depende de T080 e T081 de US2)
US3 ─▶ US9
US2 ─▶ US7   (tipos de compra e venda aparecem após US4 e US6)
US4 + US6 ─▶ US8   (sem eles, os totais são zero)
```

- **US1 (P1)**: só depende da Phase 2.
- **US2 (P1)**: usa a conta criada no cadastro (US1).
- **US3 (P2)**: precisa de autenticação (US1). O backend (T082 a T094) é independente de US2; o frontend (T087, T095, T096) altera `HomeViewModel.kt` e `HomeScreen.kt`, criados em US2 (T080, T081).
- **US4 (P2)**: precisa de US2 e US3.
- **US5 (P2)**: precisa de US4.
- **US6 (P3)**: precisa de US4 e US5.
- **US7 (P3)**: precisa de US2.
- **US8 (P3)**: precisa de US2; ganha conteúdo com US4 e US6.
- **US9 (P3)**: precisa de US3.

### Within Each User Story

- Testes primeiro, falhando; depois domínio, aplicação, infraestrutura, API, frontend.
- Tarefas que tocam o mesmo arquivo (`ErrorResponseMapper.kt`, `InvestmentController.kt`, `HomeViewModel.kt`, `HomeScreen.kt`, `TradingContracts.kt`, `docker-compose.yml`) nunca rodam em paralelo.

### Parallel Opportunities

- Phase 1: T004 a T008 e T010 em paralelo após T001 a T003.
- Phase 2: núcleo do backend (T011 a T016), `/shared` (T017 a T022) e casca do frontend (T036 a T040) são três frentes independentes.
- Após US1: US2 e o backend de US3 em paralelo, exceto T077 e T094, que editam `ErrorResponseMapper.kt`; o frontend de US3 começa depois de T081. Após US3: US9 em paralelo com US4. Após US2: US7 em paralelo.
- Em cada story, todas as tarefas de teste marcadas com [P] rodam juntas, e backend e frontend avançam em paralelo depois que os DTOs de `/shared` existem.
- Phase 12: T144 a T147, T149, T152 e T153 em paralelo; T143 depois de T151.

---

## Parallel Example: User Story 1

```bash
# Testes de US1 juntos:
Task: "T043 Testes unitários de EmailAddress e Customer"
Task: "T044 Testes de RegisterCustomer e Login com portas falsas"
Task: "T045 Testes de contrato HTTP de /customers e /auth/login"
Task: "T046 Testes de validação de identidade em /shared"
Task: "T047 Testes dos ViewModels de cadastro e login"
Task: "T148 Teste de segurança do log de cadastro e login"

# Depois, em arquivos independentes:
Task: "T048 Customer, EmailAddress, PasswordHash"
Task: "T049 Validação de identidade em /shared"
Task: "T050 DTOs de identidade"
Task: "T054 Argon2PasswordHasher"
Task: "T055 JwtAccessTokenIssuer"
Task: "T056 RedisLoginAttemptTracker"
```

---

## Implementation Strategy

### MVP First (US1 + US2)

1. Phase 1 e Phase 2.
2. US1: conta e acesso. **Parar e validar** (quickstart.md 5.1).
3. US2: depósito e saldo. **Parar e validar** (quickstart.md 5.2 e 5.6).
4. O MVP já é verificável e auditável: cadastro, login, depósito, saldo e notificação.

### Incremental Delivery

1. MVP (US1 + US2).
2. US3, depois US4 e US5: a plataforma passa a investir e acompanhar.
3. US6: fecha o ciclo com a venda.
4. US7, US8 e US9: auditoria e informação.
5. Phase 12: invariantes de sistema, carga, documentação.

### Parallel Team Strategy

Depois da Phase 2 e de US1: uma pessoa em US2 e depois US7; outra em US3 e depois US9; a
terceira no frontend, acompanhando cada story. US4, US5 e US6 seguem em sequência quando US2 e
US3 terminarem.

---

## Notes

- Toda tarefa termina com `./gradlew check` passando no build afetado (testes, ktlint e detekt).
- Nenhuma exceção atravessa camadas: cada adaptador novo converte as falhas da sua tecnologia em `Outcome`.
- Todo método novo de repositório de dados de cliente recebe `customerId`.
- Commit ao fim de cada tarefa ou grupo lógico; parar em cada checkpoint para validar a story.

---

## Phase 13: Convergence

- [X] T180 CRITICAL: capturar em `OutboxRelay.send` a `org.springframework.kafka.KafkaException` lançada por `KafkaTemplate.send` (hoje só `org.apache.kafka.common.KafkaException` é capturada), para que a falha do Kafka não atravesse o `TransactionTemplate` até o `@Scheduled` nem desfaça a marcação dos eventos já confirmados no lote (email duplicado), com teste de Kafka indisponível no envio em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/notification/OutboxRelay.kt` e `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/notification/OutboxRelayTest.kt` per Constitution III, FR-050 (contradicts)
- [X] T181 CRITICAL: trocar os `error()` de `toDomain` e `price` em `JpaQuoteHistoryRepository` por conversão em `Outcome` (ou capturar `IllegalStateException` no `guarded`), para que um ponto inconsistente não escape como exceção até a API (500), com teste de integração, em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/quotation/JpaQuoteHistoryRepository.kt` per Constitution III (contradicts)
- [X] T182 CRITICAL: remover `StatementValidation.isInvertedPeriod` de `/shared` e seu uso no `StatementViewModel`, deixando a recusa de período invertido só no domínio (`INVALID_PERIOD` da API, já exibido pela tela), e ajustar os testes, em `shared/src/commonMain/kotlin/com/bitcoins/shared/validation/StatementValidation.kt` e `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/StatementViewModel.kt` per Constitution II, FR-039 (contradicts)
- [X] T183 CRITICAL: remover o `pg_try_advisory_xact_lock` do `OutboxRelay` (o plano prevê só `FOR UPDATE SKIP LOCKED`, "sem lock distribuído, sem eleição de líder") ou, se a ordem dos eventos por cliente exigir o lock, registrar a necessidade em Complexity Tracking de plan.md e em `docs/adr/0003-outbox-e-kafka-para-notificacoes.md` e corrigir o comentário de `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/NotificationConfig.kt`, em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/notification/OutboxRelay.kt` per Constitution V, plan: Notificações (contradicts)
- [X] T184 CRITICAL: tratar explicitamente os erros hoje descartados em silêncio: o `Outcome` de `passwordHasher.matches` contra o hash fictício em `backend/application/src/main/kotlin/com/bitcoins/application/identity/Login.kt` (linha 64) e os resultados de `cache.storeCurrent` e das leituras do cache convertidas em `null` sem registro em `backend/application/src/main/kotlin/com/bitcoins/application/quotation/GetCurrentQuote.kt` (linhas 31, 43 e 45), repassando-os ou registrando-os conforme o contrato, com testes per Constitution III (partial)
- [X] T185 CRITICAL: remover do código de produção o que só os testes usam (`TenMinuteMark.next`, `QuoteHistoryWindow.contains` e `MAX_POINTS`, `TradingDay.contains`, `DailyVolume.empty`, `StatementPeriod.contains`, `InvestmentId.random`), movendo para os fakes e fixtures de teste o que ainda for necessário, em `backend/domain/src/main/kotlin/com/bitcoins/domain/quotation/TenMinuteMark.kt`, `QuoteHistoryPoint.kt`, `backend/domain/src/main/kotlin/com/bitcoins/domain/trading/DailyVolume.kt`, `backend/domain/src/main/kotlin/com/bitcoins/domain/account/StatementPeriod.kt` e `backend/domain/src/main/kotlin/com/bitcoins/domain/shared/Identifiers.kt` per Constitution Engineering Standards: Clean Code (contradicts)
- [X] T186 Garantir que a repetição de compra ou venda com a mesma `Idempotency-Key` devolva o resultado gravado mesmo quando a fonte de cotação falha: em falha de `fetchLive`, procurar a chave do cliente antes de recusar com `QUOTE_UNAVAILABLE` (hoje a repetição recebe 503, o frontend descarta a chave como recusa e a nova tentativa gera chave nova, permitindo operação duplicada), com testes de caso de uso e de contrato em `backend/application/src/main/kotlin/com/bitcoins/application/trading/PurchaseBitcoin.kt`, `SellBitcoin.kt`, `PurchaseBitcoinTest.kt`, `SellBitcoinTest.kt`, `PurchaseApiTest.kt` e `SaleApiTest.kt` per FR-055, US2/AC8 (partial)
- [X] T187 Aceitar nas telas a entrada no formato brasileiro (valor `1.234,56`, datas do extrato `dd/MM/aaaa`) e convertê-la para a representação neutra antes da chamada à API, ajustando placeholder e texto de apoio do campo de valor ("Use ponto como separador decimal.") e o campo de data do extrato ("AAAA-MM-DD"), com testes de ViewModel, em `frontend/core/src/commonMain/kotlin/com/bitcoins/frontend/core/components/Components.kt`, `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/account/StatementScreen.kt` e nos ViewModels de depósito, compra, venda e extrato per FR-054 (partial)
- [X] T188 Proteger em `QuoteHistoryViewModel` a leitura de `Instant.parse(markAt)` (linha 106) e de `buyPrice.toDouble()`/`sellPrice.toDouble()` (linhas 142-143), convertendo valor fora do formato em estado de resposta inesperada em vez de exceção no `viewModelScope`, com teste em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/quotation/QuoteHistoryViewModel.kt` e `QuoteHistoryViewModelTest.kt` per Constitution III, plan: Frontend (partial)
- [X] T189 Eliminar os lançamentos de exceção do domínio e da aplicação de negociação: `InvestmentPosition` aceitar só investimentos abertos na construção (fábrica com `Outcome`), e substituir `check(status == OPEN)` em `Investment.kt:54`, os `error()` de `InvestmentPosition.kt:141` e `:144` e os `checkNotNull` de `SellBitcoin.kt:241` e `:268` por tipos ou resultados explícitos, com testes, em `backend/domain/src/main/kotlin/com/bitcoins/domain/trading/Investment.kt`, `InvestmentPosition.kt` e `backend/application/src/main/kotlin/com/bitcoins/application/trading/SellBitcoin.kt` per Constitution III (partial)
- [X] T190 Manter `customerId` e `operationId` no MDC até o log de falha inesperada do `GlobalExceptionHandler` (hoje o `MDC.putCloseable(...).use {}` dos controllers limpa antes), limpando o MDC num filtro ou interceptor ao fim da requisição, com teste de log, em `backend/api/src/main/kotlin/com/bitcoins/api/account/AccountController.kt`, `StatementController.kt`, `backend/api/src/main/kotlin/com/bitcoins/api/trading/InvestmentController.kt` e `backend/api/src/main/kotlin/com/bitcoins/api/error/GlobalExceptionHandler.kt` per plan: Segurança e isolamento (logs) (partial)
- [X] T191 Teste de integração: repetir depósito, compra e venda com a mesma `Idempotency-Key` enquanto a primeira execução ainda segura a conta responde `OPERATION_IN_PROGRESS` sem alterar nada, e a repetição posterior devolve o resultado original, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/account/DepositIdempotencyApiTest.kt`, `PurchaseApiTest.kt` e `SaleApiTest.kt` per FR-055, Constitution IV (missing)
- [X] T192 Remover da tela de histórico o aviso de marcas faltantes (`missingMarks`, `gapDescription`) e a constante `MARK_MINUTES = 10` que refaz na UI a regra de coleta de 10 minutos, segmentando o gráfico sem depender dessa regra (ou justificar e registrar o acréscimo), em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/quotation/QuoteHistoryViewModel.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/quotation/QuoteHistoryScreen.kt` per Constitution II, FR-044 (unrequested)
- [X] T193 Substituir os ramos `else ->` genéricos por tratamento explícito de cada `ErrorCode` possível em `LoginViewModel`, `RegisterViewModel`, `DepositViewModel`, `PurchaseViewModel` e `SaleViewModel`, e despachar por código em `HomeViewModel`, `PositionViewModel`, `StatementViewModel` e `QuoteHistoryViewModel`, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/` per plan: Frontend (estados transversais), SC-007 (partial)
- [X] T194 Exibir `fields[].message` quando `VALIDATION_FAILED` aponta campo que não é entrada da tela (`Idempotency-Key` em depósito, compra e venda; `page` e `size` no extrato), em vez do genérico "Há campos inválidos na requisição.", com testes de ViewModel, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/DepositViewModel.kt`, `StatementViewModel.kt` e `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/trading/PurchaseViewModel.kt` e `SaleViewModel.kt` per FR-051 (partial)
- [X] T195 Restaurar como `SessionState.Expired` (e não `Anonymous`) a sessão salva cujo token já venceu ao recarregar a página, para que o login mostre "Sua sessão expirou", ajustando `storedSessionAlreadyExpiredIsNotRestored`, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/session/SessionStore.kt` e `SessionStoreTest.kt` per Edge Cases: token expirado no meio de uma sessão (partial)
- [X] T196 Ajustar o texto de `StaleQuoteNotice` para sinalizar explicitamente que a cotação e os valores podem estar defasados, mantendo a data e hora da cotação, em `frontend/core/src/commonMain/kotlin/com/bitcoins/frontend/core/components/Components.kt` per FR-018, FR-029, US3/AC2, US5/AC5 (partial)
- [X] T197 Exibir na tela de extrato a identificação do investimento de origem nos resgates (`investmentId`) e nos reinvestimentos (`sourceInvestmentId`), hoje descartados por `StatementItem` e `toItem`, com teste de ViewModel, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/StatementViewModel.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/account/StatementScreen.kt` per FR-036, FR-038 (partial)
- [X] T198 Conferir preço zero, negativo e `buy > sell` com os valores crus da fonte antes do corte para 2 casas (hoje buy 100,009 e sell 100,001 são aceitos como 100,00 e 100,00), com teste em `MercadoBitcoinQuoteProviderTest.kt`, em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/quotation/MercadoBitcoinQuoteProvider.kt` per FR-019 (partial)
- [X] T199 Separar no domínio o nome vazio do nome acima de 120 caracteres e mapear este para `TOO_LONG` (hoje `RegisterCustomerError.InvalidName` vira sempre `REQUIRED`), com teste, em `backend/domain/src/main/kotlin/com/bitcoins/domain/identity/Customer.kt` e `backend/api/src/main/kotlin/com/bitcoins/api/error/ErrorResponseMapper.kt` per FR-003 (partial)
- [X] T200 Revisar o botão "Sair" e `SessionStore.logout`, não previstos na spec nem no plano: remover ou registrar a justificativa, em `frontend/app/src/wasmJsMain/kotlin/com/bitcoins/frontend/app/AppNavigation.kt` e `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/session/SessionStore.kt` per FR-053 (unrequested)
- [X] T201 Eliminar conhecimento duplicado: `brDate` de `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/IsoDates.kt` (usar `BrFormat.date` de `/shared`), `isInconclusive` repetido em `DepositViewModel.kt` e `TradingSupport.kt`, e o fuso America/Sao_Paulo definido em `TradingDay.ZONE`, `TenMinuteMark.ZONE` e `QuoteSchedulers.ZONE` (uma única definição no domínio) per Constitution II, FR-048 (partial)

---

## Phase 14: Convergence

- [X] T202 CRITICAL: impedir que exceções escapem dos adaptadores para a `application`: em `RedisLoginAttemptTracker.recordFailure` o `checkNotNull(count)` lança `IllegalStateException`, mas `redisCall` só captura `DataAccessException` (login responde 500); em `JpaIdempotencyStore.toRecord`, `IdempotentOperation.valueOf(...)` e `(Money.of(...) as Outcome.Success)` lançam `IllegalArgumentException`/`ClassCastException` fora do que `guarded` captura; em `Argon2PasswordHasher.hash`, `checkNotNull(encoder.encode(...))` dentro de `withPermit`, que não captura. Converter cada caso em `DependencyUnavailable` registrado, com testes, em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/identity/RedisLoginAttemptTracker.kt`, `Argon2PasswordHasher.kt` e `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/idempotency/JpaIdempotencyStore.kt` per Constitution III (contradicts)
- [X] T203 CRITICAL: parar de usar `Outcome.Failure` como controle de fluxo e de descartá-lo em silêncio em `InvestmentPosition.executeLiquidation`: `(remaining - whole) as? Outcome.Success` (linha 145) troca a pergunta "cabe inteiro?" por uma falha `Negative`, e `(investment.quantity - sold) as? Outcome.Success` (linha 154) pula o investimento sem sinal quando a subtração falha. Usar comparação explícita (`whole <= remaining`) e tratar ou propagar a falha restante, com teste, em `backend/domain/src/main/kotlin/com/bitcoins/domain/trading/InvestmentPosition.kt` per Constitution III (contradicts)
- [X] T204 CRITICAL: levar `response.bodyAsText()` para dentro do `try` de `ApiClient.read` e converter qualquer falha de leitura do corpo em `ApiResult.NetworkFailure` ou `UnexpectedResponse`, para que nenhuma exceção chegue ao `viewModelScope`, com teste no motor falso do Ktor, em `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data/ApiClient.kt` e `ApiClientTest.kt` per Constitution III, plan: Frontend (Dados) (contradicts)
- [X] T205 CRITICAL: tratar `HttpMediaTypeNotAcceptableException` (cabeçalho `Accept` sem JSON), que hoje cai no `@ExceptionHandler(Exception::class)` e responde 500 `INTERNAL_ERROR` com log de erro falso; um erro do cliente não pode sair como falha do servidor. Responder em JSON pelo `ErrorResponseMapper` sem usar código fora de contracts/errors.md, com teste em `FrameworkErrorMappingTest.kt`, em `backend/api/src/main/kotlin/com/bitcoins/api/error/GlobalExceptionHandler.kt` per Constitution Engineering Standards: Semântica HTTP (contradicts)
- [X] T206 CRITICAL: remover código e dependências sem uso: `TenMinuteMark.INTERVAL` (só os testes usam) e `Comparable`/`compareTo` de `VariationPercent` em `backend/domain/src/main/kotlin/com/bitcoins/domain/`; `ktor-client-content-negotiation` e `ktor-serialization-kotlinx-json` em `frontend/data/build.gradle.kts` (o `ApiClient` serializa com `ApiJson`); `api(libs.shared)` em `frontend/core/build.gradle.kts` (nenhum arquivo de `core` usa `/shared`); e `turbine` em `frontend/state/build.gradle.kts`, que deve ser usado nos testes de ViewModel como o plano prevê ou removido per Constitution Engineering Standards: Clean Code (unrequested)
- [X] T207 Manter a `Idempotency-Key` pendente de depósito, compra e venda fora do ciclo de vida da tela: hoje `pendingKey` vive só no ViewModel, que é destruído por `backToHome()`/`popBackStack` ou pelo recarregamento da página. Depois de uma falha de rede, o cliente que sai e volta para repetir o pedido envia uma chave nova e pode duplicar a operação, embora a mensagem prometa "não será feito outra vez". Guardar a chave pendente (com tipo e valor) num armazenamento da sessão que sobreviva à navegação e ao recarregamento, e reaproveitá-la quando o mesmo pedido for repetido. Também não descartar a chave quando o valor é apagado e redigitado igual. Com testes de ViewModel, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/DepositViewModel.kt`, `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/trading/PurchaseViewModel.kt`, `SaleViewModel.kt` e `frontend/app/src/wasmJsMain/kotlin/com/bitcoins/frontend/app/AppNavigation.kt` per FR-055, US2/AC8 (partial)
- [X] T208 Na repetição de compra ou venda com a fonte de cotação fora do ar, distinguir "primeira execução ainda em andamento" de "nunca executada": hoje `replayWithoutQuote` lê a chave sem travar a conta; se a primeira execução ainda não confirmou, a repetição recebe `QUOTE_UNAVAILABLE`, o frontend trata isso como recusa e descarta a chave, e o próximo envio sai com chave nova. Ler a chave depois de travar a conta (com o mesmo limite de 5 s e `OPERATION_IN_PROGRESS`), com testes de caso de uso e de contrato, em `backend/application/src/main/kotlin/com/bitcoins/application/trading/PurchaseBitcoin.kt`, `SellBitcoin.kt`, `PurchaseBitcoinTest.kt`, `SellBitcoinTest.kt`, `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/trading/PurchaseApiTest.kt` e `SaleApiTest.kt` per FR-055, Edge Cases: pedido repetido após resposta perdida (partial)
- [X] T209 Contar as falhas de login numa janela deslizante dos últimos 15 minutos, e não numa janela fixa que começa na primeira falha e zera depois de 15 minutos. Hoje 1 falha em t=0, 3 em t=14min e 4 em t=15min01s somam 7 falhas em pouco mais de 1 minuto sem bloqueio. Ajustar o contrato de `LoginAttemptTracker.recordFailure`, o script do Redis e o teste "falhas fora da janela de 15 minutos nao somam", em `backend/application/src/main/kotlin/com/bitcoins/application/identity/IdentityPorts.kt`, `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/identity/RedisLoginAttemptTracker.kt`, `LoginTest.kt` e `RedisLoginAttemptTrackerTest.kt` per FR-005, US1/AC7 (partial)
- [X] T210 Esquecer a chave de idempotência assim que ela passar de 24 horas: hoje `JpaIdempotencyStore.find` não filtra por `created_at` e o expurgo roda de hora em hora, de modo que entre 24 h e cerca de 25 h a chave ainda devolve repetição ou `IDEMPOTENCY_KEY_REUSED`. Ignorar na leitura as chaves com mais de 24 h (e substituí-las na gravação), com teste de integração, em `backend/application/src/main/kotlin/com/bitcoins/application/shared/Idempotency.kt`, `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/persistence/idempotency/JpaIdempotencyStore.kt` e `JpaIdempotencyStoreTest.kt` per Edge Cases: pedido repetido após resposta perdida, FR-055 (partial)
- [X] T211 Usar `LogContext.withCustomer` (e `LogContext.CUSTOMER_ID`) em `QuoteController` e `MarketController`, no lugar de `MDC.putCloseable(...).use {}` e das constantes `CUSTOMER_ID` duplicadas, para que o `customerId` continue no MDC até o log de falha inesperada do `GlobalExceptionHandler`, com teste de log, em `backend/api/src/main/kotlin/com/bitcoins/api/quotation/QuoteController.kt` e `backend/api/src/main/kotlin/com/bitcoins/api/trading/MarketController.kt` per plan: Segurança e isolamento (logs) (partial)
- [X] T212 Completar as respostas de erro do framework: incluir o cabeçalho `Allow` no 405 `METHOD_NOT_ALLOWED` (a partir de `supportedHttpMethods`) e garantir o corpo `ErrorResponse` (`code`, `message`, `requestId`) nos erros que passam pelo dispatch de erro do servlet, por exemplo a URL rejeitada pelo firewall do Spring Security, que hoje sai no formato do `BasicErrorController`. Com testes em `FrameworkErrorMappingTest.kt` e `SecurityBaselineTest.kt`, em `backend/api/src/main/kotlin/com/bitcoins/api/error/GlobalExceptionHandler.kt` e `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/` per contracts/errors.md (Corpo de erro), Constitution Engineering Standards: Semântica HTTP (partial)
- [X] T213 Validar o nome (`Customer.register`) antes de calcular o hash da senha em `RegisterCustomer`, para que um nome vazio ou com mais de 120 caracteres seja recusado com o campo e a causa mesmo com o hasher indisponível (hoje vira `ServiceUnavailable`), com teste, em `backend/application/src/main/kotlin/com/bitcoins/application/identity/RegisterCustomer.kt` e `RegisterCustomerTest.kt` per FR-003 (partial)
- [X] T214 Formatar no padrão brasileiro o total de movimentações do extrato (hoje `${state.totalItems}` mostra `1234` em vez de `1.234`), com teste de ViewModel, em `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/account/StatementScreen.kt` e `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/StatementViewModel.kt` per FR-054 (partial)
- [X] T215 Resolver a divergência sobre a ordem dos eventos por cliente: data-model.md seção 5 afirma que a chave `customerId` "preserva a ordem por cliente", mas desde T183 duas réplicas do `OutboxRelay` publicam lotes disjuntos em paralelo e um evento posterior pode sair antes de um anterior. Garantir a ordem sem lock distribuído ou registrar em `docs/adr/0003-outbox-e-kafka-para-notificacoes.md` que a ordem entre réplicas não é garantida e que isso é aceitável para emails informativos, em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/notification/OutboxRelay.kt` per plan: Notificações, data-model: evento de notificação (partial)
- [X] T216 Tirar do `SaleViewModel` a interpretação do resultado da venda (`redeemedLessThanRequested = redeemedAmount != requestedAmount`) e da `SaleScreen` a explicação da causa ("O arredondamento para baixo… creditou um pouco menos"), mostrando apenas o valor efetivamente resgatado vindo da API, ou trazer essa informação pronta da API, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/trading/SaleViewModel.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/trading/SaleScreen.kt` per Constitution II, Edge Cases: valor resgatado abaixo do pedido (unrequested)
- [X] T217 Teste de integração: `POST /api/v1/auth/login` e `POST /api/v1/customers` com um `Authorization: Bearer` vencido ou inválido devem ser processados como rotas públicas, e não recusados com 401 `UNAUTHENTICATED` pelo `BearerTokenAuthenticationFilter`; se o teste falhar, ignorar o token nas rotas públicas, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/SecurityBaselineTest.kt` e `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/SecurityConfig.kt` per FR-006, plan: Segurança e isolamento (partial)

---

## Phase 15: Convergence

- [X] T218 CRITICAL: remover do código de produção o que ficou sem uso depois da T203 ou só os testes usam: `BitcoinAmount.minus`, `Comparable<BitcoinAmount>` e `compareTo` em `backend/domain/src/main/kotlin/com/bitcoins/domain/shared/BitcoinAmount.kt`, e `Account.open` em `backend/domain/src/main/kotlin/com/bitcoins/domain/account/Account.kt`. Mover para `backend/application/src/test/kotlin/com/bitcoins/application/account/AccountFakes.kt` e para as fixtures de teste do domínio o que os testes ainda precisarem, e ajustar `MonetaryValuesTest.kt` e `AccountTest.kt` per Constitution Engineering Standards: Clean Code (contradicts)
- [X] T219 CRITICAL: remover dependências declaradas e não usadas: `implementation(libs.androidx.lifecycle.viewmodel.compose)` em `frontend/ui/build.gradle.kts` (nenhum arquivo de `ui/src` importa `androidx.lifecycle`), e os blocos `commonTest.dependencies { implementation(kotlin("test")) }` em `frontend/ui/build.gradle.kts` e `frontend/core/build.gradle.kts` (os módulos não têm `commonTest` e o `wasmJsNodeTest` está desligado) per Constitution Engineering Standards: Clean Code (unrequested)
- [X] T220 CRITICAL: trocar o `(getCurrentQuote() as? Outcome.Success)?.value` de `GetPosition` (linha 47) por um `when` exaustivo sobre `GetCurrentQuoteError`, para que nenhuma falha seja descartada em silêncio e um caso de erro novo obrigue a decidir o tratamento (hoje `QuoteUnavailable` vira "sem cotação", o que mantém FR-029). Com teste, em `backend/application/src/main/kotlin/com/bitcoins/application/trading/GetPosition.kt` e `GetPositionTest.kt` per Constitution III, FR-029 (contradicts)
- [X] T221 CRITICAL: cobrir com testes de integração o caminho em que nem a falha de notificação pode ser registrada. (a) O `NotificationConsumer` lança `NotificationNotRecordedException` quando `SendNotification` devolve `Failure`. (b) O `notificationErrorHandler` de `NotificationConfig` está ligado à fábrica de listeners e reentrega a mensagem sem confirmar o offset (banco fora do ar durante o registro da falha). (c) A reentrega do mesmo evento não duplica `notification_failure` (`ON CONFLICT (event_id) DO NOTHING`). Arquivos: `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/notification/NotificationConsumer.kt`, `JpaNotificationFailureRepository.kt` e `backend/bootstrap/src/main/kotlin/com/bitcoins/bootstrap/config/NotificationConfig.kt`, com testes em `backend/infrastructure/src/test/kotlin/com/bitcoins/infrastructure/notification/` e `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/notification/` per Constitution IV, FR-050, SC-008 (missing)
- [X] T222 Guardar em `PendingRequests` uma chave pendente por tipo de operação e valor, e não uma única por tipo. Hoje um pedido com outro valor sobrescreve a chave pendente. Exemplo: o depósito de R$ 100,00 cai na rede; o cliente deposita R$ 200,00 com sucesso; ao repetir os R$ 100,00 recebe chave nova, e o depósito pode ser feito duas vezes. A conclusão (`conclude`) passa a descartar só a chave do pedido concluído. Com testes em `PendingRequestsTest.kt` e nos testes de ViewModel de depósito, compra e venda, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/session/PendingRequests.kt`, `DepositViewModel.kt`, `PurchaseViewModel.kt` e `SaleViewModel.kt` per FR-055, US2/AC8 (partial)
- [X] T223 Tratar como inconclusivas, mantendo a `Idempotency-Key` pendente, as respostas `INTERNAL_ERROR` (500) e `SERVICE_UNAVAILABLE` (503) de depósito, compra e venda. Elas não são recusa de regra, e a operação pode ter sido gravada antes da falha (por exemplo, conexão perdida no commit). Hoje `isInconclusive` as trata como conclusivas e a repetição sai com chave nova. Manter a chave é sempre seguro, porque um pedido que não foi gravado é processado como novo. Com testes de ViewModel, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/ApiValues.kt` e nos ViewModels de depósito, compra e venda per FR-055, plan: Frontend (Idempotência) (partial)
- [X] T224 Registrar para diagnóstico, com identificação da operação, o evento de notificação que não pode ser decodificado. Hoje `NotificationConsumer` o descarta só com "Evento de notificação ilegível descartado", sem `eventId`, sem `operationId` e sem linha em `notification_failure`. Ler `eventId` e `operationId` do JSON bruto quando possível e registrá-los no log, ou em `notification_failure`. Com teste, em `backend/infrastructure/src/main/kotlin/com/bitcoins/infrastructure/notification/NotificationConsumer.kt` e `NotificationEventCodec.kt` per FR-050, SC-008, Constitution III (partial)
- [X] T225 Exibir nas telas o `requestId` do `ErrorResponse` quando o erro for `INTERNAL_ERROR`, já que a mensagem pede "Informe o código da requisição ao suporte" e hoje nenhuma tela mostra esse código. Com testes de ViewModel, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/UiMessages.kt` e nos ViewModels que mostram `error.message` (login, cadastro, depósito, compra, venda e consultas) per FR-051, SC-007 (partial)
- [X] T226 Teste de contrato de ponta a ponta: com o PostgreSQL (e, em outro cenário, o Redis) fora do ar, uma operação e uma consulta (por exemplo depósito, saldo e login) respondem 503 `SERVICE_UNAVAILABLE` com o corpo `ErrorResponse`, e não 500 `INTERNAL_ERROR`, em `backend/bootstrap/src/test/kotlin/com/bitcoins/bootstrap/` per contracts/errors.md (SERVICE_UNAVAILABLE), plan: Estratégia de testes (bootstrap: cada linha de errors.md) (missing)
- [X] T227 Substituir o ramo `else ->` de `StatementViewModel.withApiError` (linha 211) por tratamento explícito de cada `ErrorCode`, concluindo o que a T193 pediu, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/StatementViewModel.kt` per plan: Frontend (Estados transversais), SC-007 (partial)
- [X] T228 Corrigir o KDoc de `AuthenticationPolicy.FAILED_ATTEMPTS_WINDOW` ("a partir da primeira") para descrever a janela deslizante dos últimos 15 minutos adotada na T209, em `backend/domain/src/main/kotlin/com/bitcoins/domain/identity/AuthenticationPolicy.kt` per FR-005, US1/AC7 (partial)
- [X] T229 Não ligar com linha contínua, no gráfico do histórico, pontos separados por uma coleta ausente, pois a linha sugere um valor numa marca que não foi coletada. Alternativas: desenhar só os pontos, ou segmentar a linha a partir da sequência de marcas devolvida pela API sem refazer a regra de 10 minutos na UI. Se a linha contínua for mantida, registrar a justificativa. Arquivo: `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/quotation/QuoteHistoryScreen.kt` per US9/AC3, FR-045 (partial)

---

## Phase 16: Convergence

- [X] T230 Separar por cliente as chaves pendentes de `PendingRequests`. Hoje o slot (`pending.<OPERAÇÃO>.<valor>`) é o mesmo para qualquer cliente da aba, e o `sessionStorage` sobrevive ao "Sair" e ao login de outro cliente. Exemplo: o depósito de R$ 100,00 de A fica sem resposta conclusiva (mas foi gravado); A sai; B entra e deposita R$ 100,00, reaproveitando a chave de A (o backend separa as chaves por cliente e executa para B) e concluindo-a; A volta, repete os R$ 100,00 com chave nova e o depósito é feito duas vezes. Incluir no slot uma identificação do cliente que a sessão conheça (por exemplo, o email normalizado usado no login, guardado pelo `SessionStore`), sem apagar as chaves pendentes no "Sair", para que o mesmo cliente ainda possa repetir o pedido depois de entrar de novo. Com testes em `PendingRequestsTest.kt`, `SessionStoreTest.kt` e nos testes de ViewModel de depósito, compra e venda, em `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/session/PendingRequests.kt`, `SessionStore.kt`, `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/identity/LoginViewModel.kt` e `frontend/app/src/wasmJsMain/kotlin/com/bitcoins/frontend/app/Main.kt` per FR-055, US2/AC8, Edge Cases: pedido repetido após resposta perdida (partial)
