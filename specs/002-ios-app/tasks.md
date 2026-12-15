---

description: "Tarefas de implementação do aplicativo iOS da plataforma Bitcoins"
---

# Tasks: Aplicativo iOS da Plataforma Bitcoins

**Input**: Design documents from `/specs/002-ios-app/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [quickstart.md](./quickstart.md). Não há `contracts/`: o contrato
é o da 001 ([openapi.yaml](../001-bitcoin-investment-platform/contracts/openapi.yaml),
[errors.md](../001-bitcoin-investment-platform/contracts/errors.md)), inalterado (FR-002).

**Tests**: incluídos. A Constitution IV exige teste antes de cada comportamento novo, e o plano
(Estratégia de testes) fixa a ordem: `commonTest` antes de cada mudança em `state` e `data`,
`ContrastTest` antes do esquema escuro, os dois testes de UI em `ios-ui`. Todo teste de
`commonTest` roda localmente em `wasmJsNodeTest` (`./gradlew check` em `frontend/`) e no CI também
em `iosSimulatorArm64Test`; `core` e `ios-ui` só têm execução em `iosSimulatorArm64Test` (CI ou Mac
Apple Silicon). **O Mac de desenvolvimento é Intel**: nele o aplicativo roda só no aparelho físico
(research.md R-01; quickstart, seção 5).

**Organization**: tarefas agrupadas por user story, para que cada história possa ser implementada e
validada de forma independente.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: pode rodar em paralelo (arquivos diferentes, sem dependência de tarefa incompleta)
- **[Story]**: história a que a tarefa pertence (US1 a US6)
- Todo caminho é relativo à raiz do repositório

## Path Conventions

- Builds Gradle autônomos: `shared/` e `frontend/` (o iOS vive dentro de `frontend`, ADR 0008)
- Pacotes: `com.bitcoins.frontend.core`, `.data`, `.state` (existentes); `com.bitcoins.frontend.iosui`
  (`frontend/ios-ui`, novo) e `com.bitcoins.frontend.iosapp` (`frontend/ios-app`, novo)
- Abreviações usadas abaixo: `STATE` = `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state`,
  `STATE_TEST` = `frontend/state/src/commonTest/kotlin/com/bitcoins/frontend/state`,
  `DATA` = `frontend/data/src/commonMain/kotlin/com/bitcoins/frontend/data`,
  `CORE` = `frontend/core/src/commonMain/kotlin/com/bitcoins/frontend/core`,
  `CORE_TEST` = `frontend/core/src/commonTest/kotlin/com/bitcoins/frontend/core`,
  `IOSUI` = `frontend/ios-ui/src/commonMain/kotlin/com/bitcoins/frontend/iosui`,
  `IOSUI_TEST` = `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui`,
  `IOSAPP` = `frontend/ios-app/src/iosMain/kotlin/com/bitcoins/frontend/iosapp`,
  `XCODE` = `frontend/iosApp`

---

## Phase 1: Setup (alvos iOS, módulos novos, CI)

**Purpose**: declarar os alvos `iosArm64` e `iosSimulatorArm64`, criar os módulos `ios-ui` e
`ios-app` vazios e provar que tudo compila, local e no CI, antes de qualquer comportamento novo.

- [X] T001 Acrescentar ao catálogo `frontend/gradle/libs.versions.toml` as coordenadas da tabela final de research.md: `compose-material3-adaptive-navigation-suite` (`org.jetbrains.compose.material3:material3-adaptive-navigation-suite` 1.13.0), `compose-material3-adaptive` (`org.jetbrains.compose.material3.adaptive:adaptive` 1.2.0), `androidx-navigationevent-compose` (`org.jetbrains.androidx.navigationevent:navigationevent-compose` 1.1.0), `androidx-lifecycle-runtime-compose` (`org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose` 2.11.0) e `ktor-client-darwin` (`io.ktor:ktor-client-darwin`, `version.ref = "ktor"`); nenhuma chave de versão compartilhada com os outros builds muda
- [X] T002 [P] Acrescentar `kotlin.native.ignoreDisabledTargets=true` em `frontend/gradle.properties` e em `shared/gradle.properties` (research.md R-12: suprime o aviso dos alvos Apple em Linux)
- [X] T003 [P] Acrescentar ao `.gitignore` da raiz a seção "Xcode" com `frontend/iosApp/Configuration/Local.xcconfig`, `xcuserdata/`, `*.xcuserstate` e `DerivedData/`
- [X] T004 Em `frontend/settings.gradle.kts`, trocar `include("core", "data", "state", "ui", "app")` por `include("core", "data", "state", "ui", "app", "ios-ui", "ios-app")`
- [X] T005 Em `frontend/build.gradle.kts` (bloco `subprojects`), declarar alvos por módulo conforme plan.md Structure Decision: `wasmJs` em `core`, `data`, `state`, `ui`, `app`; `iosArm64()` e `iosSimulatorArm64()` em `core`, `data`, `state`, `ios-ui`, `ios-app`; nenhum `iosX64` (R-01); configurar `tasks.withType<KotlinNativeSimulatorTest> { device.set(providers.gradleProperty("iosSimulatorDevice").orElse("iPhone 17")) }` (R-07); atualizar o comentário "Alvo único: wasmJs"
- [X] T006 [P] Em `shared/build.gradle.kts`, acrescentar `iosArm64()` e `iosSimulatorArm64()` ao bloco `kotlin {}` e criar `shared/src/iosMain/kotlin/com/bitcoins/shared/formatting/TimeZoneInit.kt` com `internal actual fun ensureTimeZoneDatabase() = Unit` (R-17), espelhando `shared/src/jvmMain/.../TimeZoneInit.kt`
- [X] T007 [P] Em `frontend/core/build.gradle.kts`, acrescentar `commonTest.dependencies { implementation(kotlin("test")) }` e ajustar o comentário: o teste Wasm de `core` continua desabilitado, mas `iosSimulatorArm64Test` passa a rodar `ContrastTest` e `SpokenValuesTest` (plan.md Estratégia de testes)
- [X] T008 [P] Em `frontend/data/build.gradle.kts`, acrescentar `iosMain.dependencies { implementation(libs.ktor.client.darwin) }` com comentário referenciando research.md R-09 e R-13
- [X] T009 [P] Criar `frontend/ios-ui/build.gradle.kts` (plugins `kotlin.multiplatform`, `kotlin.compose`, `compose.multiplatform`, `kotlin.serialization`): `commonMain` com `api(project(":core"))`, `api(project(":state"))`, `implementation` de `androidx.navigation.compose`, `androidx.lifecycle.viewmodel.compose`, `androidx.lifecycle.runtime.compose`, `androidx.navigationevent.compose`, `compose.material3.adaptive.navigation.suite`, `compose.material3.adaptive`, `kotlinx.serialization.json`; `commonTest` com `kotlin("test")`, `compose.ui.test`, `kotlinx.coroutines.test`; cabeçalho de comentário "Telas iOS em Material 3 (plan.md, ADR 0008); código em commonMain, alvos só iOS"
- [X] T010 [P] Criar `frontend/ios-app/build.gradle.kts` (plugins `kotlin.multiplatform`, `kotlin.compose`, `compose.multiplatform`): para `iosArm64` e `iosSimulatorArm64`, `binaries.framework { baseName = "BitcoinsApp"; isStatic = true }` (R-03); `iosMain.dependencies { implementation(project(":ios-ui")) }`; comentário "Framework estático consumido por frontend/iosApp; composição manual, UIKit e Network.framework só aqui (Constitution I)"
- [X] T011 Verificar a compilação dos alvos iOS em `frontend/`: `./gradlew :core:compileKotlinIosArm64 :data:compileKotlinIosArm64 :state:compileKotlinIosArm64 :ios-ui:compileKotlinIosArm64 :ios-app:linkDebugFrameworkIosArm64` e `(cd ../shared && ./gradlew compileKotlinIosArm64)`; confirmar que `check` do web continua verde (`./gradlew check`); resolver o item **A VERIFICAR** de R-04: se `adaptive:1.2.0` falhar na resolução contra o Compose 1.13.0, subir só esse artefato para `1.4.0-alpha01` em `frontend/gradle/libs.versions.toml` e registrar a exceção em `specs/002-ios-app/plan.md` (Complexity Tracking) e `specs/002-ios-app/research.md` (R-04)
- [X] T012 Acrescentar o job `ios` em `.github/workflows/frontend.yml` conforme research.md R-12: `runs-on: macos-latest`, `sudo xcode-select -s /Applications/Xcode_26.3.app`, `actions/setup-java@v6` (temurin 25), `gradle/actions/setup-gradle@v6`, `working-directory: frontend`, passos `./gradlew ktlintCheck detekt`, `./gradlew :core:iosSimulatorArm64Test :data:iosSimulatorArm64Test :state:iosSimulatorArm64Test :ios-ui:iosSimulatorArm64Test --device "iPhone 17"`, `(cd ../shared && ./gradlew iosSimulatorArm64Test)` e `./gradlew :ios-app:linkDebugFrameworkIosSimulatorArm64`; o passo `xcodebuild` entra em T050, quando o projeto Xcode existir; o job `build` (Ubuntu) e o job `image` não mudam

**Checkpoint**: módulos compilam para iOS no Mac Intel (`linkDebugFrameworkIosArm64`) e o job `ios` roda no CI.

---

## Phase 2: Foundational (data, state, core, ios-app e projeto Xcode)

**Purpose**: tudo que toda história precisa: causa da falha de rede, portas de plataforma, sessão e
cache em memória, esquema escuro, valores falados, adaptadores iOS e um aplicativo que abre no
aparelho. Nenhuma tela de história começa antes desta fase.

**⚠️ CRITICAL**: fase bloqueante. Testes antes do código em cada bloco (Constitution IV).

### 2a. `data`: causa da falha de rede, `baseUrl`, tempo de espera, motor Darwin

- [X] T013 Estender `frontend/data/src/commonTest/kotlin/com/bitcoins/frontend/data/ApiClientTest.kt` com `ktor-client-mock`: (a) exceção do motor com `networkAvailable = { false }` → `ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)`; (b) com `networkAvailable = { true }` → `NetworkFailure(PLATFORM_UNAVAILABLE)`; (c) `HttpRequestTimeoutException` com rede → `PLATFORM_UNAVAILABLE`; (d) a URL da requisição é `baseUrl + path` com `baseUrl = "http://localhost:8080/api/v1"`; (e) cabeçalho `Idempotency-Key` e `UNAUTHENTICATED → onSessionExpired()` continuam como hoje (data-model.md §3.1 `NetworkFailure.cause`)
- [X] T014 Em `DATA/ApiResult.kt`, trocar `data object NetworkFailure` por `data class NetworkFailure(val cause: NetworkFailureCause)` e criar `enum class NetworkFailureCause { OFFLINE, PLATFORM_UNAVAILABLE }` com KDoc citando data-model.md §3.1 (`NetworkFailure.cause`) e research.md R-09
- [X] T015 Em `DATA/ApiClient.kt`, acrescentar os parâmetros `baseUrl: String` e `networkAvailable: () -> Boolean` ao construtor, instalar `HttpTimeout { requestTimeoutMillis = 15_000; socketTimeoutMillis = 15_000 }` (R-09; sem `connectTimeoutMillis`), usar `url(baseUrl + path)` em `route()` e, no `catch` de `execute`, devolver `NetworkFailure(if (networkAvailable()) PLATFORM_UNAVAILABLE else OFFLINE)`; atualizar o KDoc (deixa de ser "mesma origem")
- [X] T016 Em `frontend/data/src/wasmJsMain/kotlin/com/bitcoins/frontend/data/BrowserApiClient.kt`, passar `baseUrl = ApiRoutes.BASE` e `networkAvailable = { true }` (data-model.md §3.2: a web não usa `Connectivity`)
- [X] T017 Criar `frontend/data/src/iosMain/kotlin/com/bitcoins/frontend/data/DarwinApiClient.kt` com `fun darwinApiClient(baseUrl: String, networkAvailable: () -> Boolean, tokenProvider: () -> String?, onSessionExpired: () -> Unit): ApiClient` usando `Darwin.create { configureSession { URLCache = null; HTTPCookieStorage = null; URLCredentialStorage = null; requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData } }` (research.md R-13; `usePreconfiguredSession` não é usado)
- [X] T018 Atualizar todos os `when` exaustivos e comparações `ApiResult.NetworkFailure` para `is ApiResult.NetworkFailure` em `STATE/ApiValues.kt`, `STATE/UiMessages.kt`, `STATE/home/HomeViewModel.kt`, `STATE/identity/LoginViewModel.kt`, `STATE/identity/RegisterViewModel.kt`, `STATE/account/DepositViewModel.kt`, `STATE/account/StatementViewModel.kt`, `STATE/quotation/QuoteHistoryViewModel.kt`, `STATE/trading/TradingSupport.kt`, `STATE/trading/PositionViewModel.kt`, `STATE/trading/PurchaseViewModel.kt`, `STATE/trading/SaleViewModel.kt` e nos testes correspondentes em `STATE_TEST` (os 12 arquivos que constroem `NetworkFailure` passam a usar `NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)` onde a causa não importa)
- [X] T019 Rodar `./gradlew check` em `frontend/` e confirmar todos os testes existentes mais os de T013 verdes em `wasmJsNodeTest`; rodar `:data:compileKotlinIosArm64` para validar `DarwinApiClient.kt`

### 2b. `state`: sessão em memória, cache, portas de plataforma, gatilhos, entrada de valor

- [X] T020 [P] Criar `STATE_TEST/session/InMemorySessionStorageTest.kt`: `read` devolve `null` para chave ausente, `write`/`read`/`remove` por chave, `clear()` apaga todas as chaves de uma vez (data-model.md §1.2)
- [X] T021 [P] Criar `STATE_TEST/cache/ReadCacheTest.kt`: `put`/`get` por chave tipada (`balance`, `quote`, `dailyVolume`, `position`, `statement(filter, page)`, `quoteHistory`), `CachedValue.value` devolvido sem reinterpretação e `CachedValue.fetchedAt` igual ao instante do relógio injetado, `clear()` esvazia tudo, `statement` indexado por `(from, to, page)` (data-model.md §2.1 `CachedValue.value`, `CachedValue.fetchedAt`; §2.2 chaves)
- [X] T022 [P] Criar `STATE_TEST/platform/RefreshTriggersTest.kt` com Turbine e fluxos falsos: emite `FOREGROUND` a cada emissão de `AppLifecycle.foreground`; emite `NETWORK_RESTORED` só na transição `false → true` de `Connectivity.online` (não no valor inicial `true`, não em `true → true`); nada é emitido sem evento (FR-011a; data-model.md §3.4)
- [X] T023 [P] Criar `STATE_TEST/session/SessionScopeTest.kt`: com `SessionStore` ativo, `logout()` e `expire()` provocam `InMemorySessionStorage.clear()` e `ReadCache.clear()`, inclusive apagando um slot `pending.<email>.<operation>.<amount>` gravado por `PendingRequests` (data-model.md §4 e §5 `slot`; FR-019)
- [X] T024 [P] Criar `STATE_TEST/session/SessionExpiryWatcherTest.kt` com `kotlinx-coroutines-test` (tempo virtual) e relógio injetado: com sessão `Active` e `expiresAt = now + 2h`, avançar o tempo até `expiresAt` deixa o estado `Expired` sem nenhuma chamada à API; um evento de `AppLifecycle.foreground` com relógio já além de `expiresAt` também expira; antes de `expiresAt` nada muda; nova sessão reagenda (data-model.md §1.1 `SessionState.Active.expiresAt`, §1.3; FR-017b); estender `STATE_TEST/session/SessionStoreTest.kt`: `expire(notice = "x")` deixa `Expired(notice = "x")`, `expire()` deixa `Expired(notice = null)` e `expire()` seguido de `expire(notice = "x")` deixa `Expired("x")` (data-model.md §1.1 `SessionState.Expired.notice`)
- [X] T025 [P] Criar `STATE_TEST/AmountEntryTest.kt`: `normalize("1000") == "1.000"`, `normalize("1000,5") == "1.000,5"`, `normalize("1000.50") == "1.000,50"` (`.` digitado vira separador decimal), `normalize("1,234") == "1,23"` (limita a 2 casas), `normalize("") == ""`, caracteres não numéricos ignorados; a saída é aceita por `BrInput.amount` (research.md R-11 D-9; data-model.md §7)
- [X] T026 Criar `STATE/session/InMemorySessionStorage.kt`: `class InMemorySessionStorage : SessionStorage` sobre `MutableMap<String, String>` com `clear()` (data-model.md §1.2)
- [X] T027 Criar `STATE/cache/ReadCache.kt` (`data class CachedValue<T>(val value: T, val fetchedAt: Instant)`, `class ReadCache(private val now: () -> Instant)` com `balance`, `quote`, `dailyVolume`, `position`, `quoteHistory` e `statement(from: String?, to: String?, page: Int)`, `clear()`) e `STATE/cache/Freshness.kt` (`sealed interface Freshness { Fresh; Stale(fetchedAt: String, cause: StaleCause); Unavailable(cause: StaleCause) }`, `enum class StaleCause { OFFLINE, PLATFORM_UNAVAILABLE }`, `fun NetworkFailureCause.toStaleCause()`, `fun Instant.asFetchedAt(): String` no formato `dd/MM/yyyy HH:mm` em America/Sao_Paulo) conforme data-model.md §2.1 `CachedValue.value` e `CachedValue.fetchedAt`, §2.2 chaves, §2.3 `Freshness.Stale.fetchedAt`, `Freshness.Stale.cause`, `Freshness.Unavailable.cause` e `StaleCause`
- [X] T028 Criar `STATE/platform/Connectivity.kt` (`interface Connectivity { val online: StateFlow<Boolean> }`), `STATE/platform/AppLifecycle.kt` (`interface AppLifecycle { val foreground: Flow<Unit> }`) e `STATE/platform/RefreshTriggers.kt` (`enum class RefreshReason { FOREGROUND, NETWORK_RESTORED }`, `fun refreshTriggers(lifecycle: AppLifecycle, connectivity: Connectivity): Flow<RefreshReason>` usando `merge` e `distinctUntilChanged`/`zipWithNext` para a borda `false → true`) conforme data-model.md §3.2 e §3.4
- [X] T029 Em `STATE/session/SessionStore.kt`, expor `fun checkExpiry()` (o corpo atual de `currentToken()` que expira se `now() >= expiresAt`; `currentToken()` passa a chamá-lo) e criar `STATE/session/SessionExpiryWatcher.kt`: `class SessionExpiryWatcher(store, lifecycle: AppLifecycle, now: () -> Instant, scope: CoroutineScope)` que, a cada `Active`, agenda `delay(expiresAt - now())` → `checkExpiry()` (cancelando o agendamento anterior) e chama `checkExpiry()` a cada `lifecycle.foreground` (data-model.md §1.1 `SessionState.Active.expiresAt`: instante vindo de `LoginResponse.expiresAt`, 2 horas; §1.3); em `STATE/session/SessionState.kt`, `Expired` vira `data class Expired(val notice: String? = null)` e `SessionStore.expire(notice: String? = null)` o preenche, sobrescrevendo um `Expired(null)` anterior; `checkExpiry()` e o `ApiClient` chamam `expire()` sem motivo; comparações `== SessionState.Expired` passam a `is SessionState.Expired` em `state` e `frontend/app` (data-model.md §1.1 `SessionState.Expired.notice`)
- [X] T030 Criar `STATE/session/SessionScope.kt`: `class SessionScope(store: SessionStore, storage: InMemorySessionStorage, cache: ReadCache, scope: CoroutineScope)` que coleta `store.state` e, em toda transição para `Anonymous` ou `Expired`, chama `storage.clear()` e `cache.clear()` (data-model.md §4)
- [X] T031 Criar `STATE/AmountEntry.kt` com `object AmountEntry { fun normalize(typed: String): String }` (D-9), com KDoc explicando que o teclado decimal do iOS mostra o separador da região do aparelho (CMP-3562) e que a saída é o texto pt-BR que `BrInput.amount` já aceita
- [X] T032 Em `STATE/UiMessages.kt`, acrescentar as mensagens do modo somente leitura e da rede, em pt-BR e com o vocabulário da 001 (FR-004, FR-005, FR-024): `offline` = "Sem rede no aparelho.", `platformUnavailable` = "Plataforma indisponível.", `operationRequiresNetwork` = "Esta operação exige rede.", `noDataOffline` = "Não há dados disponíveis sem rede.", `noDataPlatformUnavailable` = "Plataforma indisponível; não há dados para mostrar.", `stale(fetchedAt, cause)` = "Possivelmente defasado, obtido em {fetchedAt} ({causa})", `nextPageUnavailable` = "Próxima página indisponível até a rede voltar.", `expiredWithPendingOperation` = "Sua sessão expirou durante uma operação. Confira o extrato antes de repetir."; `transportFailure()` passa a distinguir a causa de `NetworkFailure`; `UNCONFIRMED` das operações ganha a orientação "confira o extrato antes de repetir" (FR-026)
- [X] T033 Rodar `./gradlew :state:check` em `frontend/` com todos os testes de 2b verdes em `wasmJsNodeTest`

### 2c. `core`: esquema escuro medido, valores falados e gráfico

- [X] T034 [P] Criar `CORE_TEST/theme/ContrastTest.kt`: função de luminância relativa e razão WCAG 2.x; para cada esquema (`lightColorScheme` e `darkColorScheme` de `BitcoinsTheme`) verifica ≥ 4,5:1 nos pares de texto (`onBackground/background`, `onSurface/surface`, `onSurfaceVariant/surface`, `onPrimary/primary`, `onPrimaryContainer/primaryContainer`, `onSecondaryContainer/secondaryContainer`, `onErrorContainer/errorContainer`, `onSellContainer/sellContainer`) e ≥ 3:1 nos pares de ícone, variação e linhas do gráfico (`primary/surface`, `error/surface`, `sell/surface`, `outline/surface`, cores das duas séries do gráfico sobre `surface`) (SC-008; research.md R-06)
- [X] T035 [P] Criar `CORE_TEST/accessibility/SpokenValuesTest.kt`: `currency("R$ 1.234,56") == "mil duzentos e trinta e quatro reais e cinquenta e seis centavos"`, `currency("R$ 0,00") == "zero reais"`, `currency("R$ 10.000.000,00") == "dez milhões de reais"`, `percent("-5,18%") == "menos cinco vírgula dezoito por cento"`, `percent("+12,00%") == "mais doze por cento"`, `percent("−100,00%")` com sinal tipográfico, `bitcoin("0,00100000 BTC") == "zero vírgula zero zero um bitcoin"`, `bitcoin("0,00000001 BTC")` com oito zeros e um, `dateTime("07/12/2026 14:30") == "7 de dezembro de 2026 às 14 horas e 30 minutos"`, `date("07/12/2026") == "7 de dezembro de 2026"` (FR-014; US6 cenário 4)
- [X] T036 Em `CORE/theme/Theme.kt`, criar `darkColorScheme` derivado da paleta clara (inclusive variantes escuras de `sell`, `sellContainer`, `onSellContainer` e das cores de ganho/perda e das séries do gráfico), expor `object BitcoinsExtraColors` com as cores extras por esquema via `CompositionLocal`, e mudar a assinatura para `fun BitcoinsTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)`; ajustar as cores até `ContrastTest` passar; na web, `frontend/app/src/wasmJsMain/kotlin/com/bitcoins/frontend/app/AppNavigation.kt` linha 109 passa a chamar `BitcoinsTheme(darkTheme = false)` (R-08: a web continua clara)
- [X] T037 Criar `CORE/accessibility/SpokenValues.kt` (`object SpokenValues { fun currency(formatted: String): String; fun bitcoin(formatted: String): String; fun percent(formatted: String): String; fun dateTime(formatted: String): String; fun date(formatted: String): String }`), Kotlin puro, números por extenso em pt-BR até dez milhões (teto de FR-003 da 001), zeros finais omitidos na fala do bitcoin (R-06)
- [X] T038 Garantir que `ErrorNotice`, `StaleQuoteNotice` e `LoadingState` em `CORE/components/Components.kt` tenham `liveRegion = LiveRegionMode.Polite` e `contentDescription` adequados (R-06: `liveRegion` → `UIAccessibilityAnnouncementNotification`); mover `LabeledValue` de `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/PageLayout.kt` para `CORE/components/Components.kt`, torná-lo público e atualizar os imports em `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/quotation/QuoteHistoryScreen.kt` e `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/account/StatementScreen.kt` (R-08: mover, nunca copiar; `StatCard`, `PillBadge` e `ValueRow` ficam em `ui` enquanto nenhuma tela iOS os usar); compilar `core` para `iosArm64` e rodar `./gradlew check` da web para confirmar que nada quebrou
- [X] T038a Criar `CORE/components/DotChart.kt` com `data class DotChartPoint(val x: Int, val buy: Double, val sell: Double)`, `data class DotChartData(val points: List<DotChartPoint>, val spanMinutes: Int, val minValue: Double, val maxValue: Double, val minLabel: String, val maxLabel: String)` e o composable público `QuoteDotChart(data: DotChartData, contentDescription: String, modifier, height, timeRange: QuoteChartTimeRange?)` movido de `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/quotation/QuoteDotChart.kt` (junto com `QuoteChartTimeRange`, público), aplicando `contentDescription` ao `Canvas` e usando as cores das séries de `BitcoinsExtraColors` (3:1 nos dois esquemas, T034; depois de T036); `core` não conhece `state`, por isso o tipo de entrada é próprio: em `frontend/ui/src/commonMain/kotlin/com/bitcoins/frontend/ui/quotation/QuoteHistoryScreen.kt` criar `internal fun QuoteChart.toDotChartData()` e usá-lo (a mesma extensão de seis linhas é repetida em `ios-ui`, T087, única duplicação admitida); apagar o arquivo de `ui`; `./gradlew check` da web continua verde (R-08)

### 2d. `ios-app`: adaptadores, composição e `MainViewController`

- [X] T039 [P] Criar `IOSAPP/AppConfig.kt`: `object AppConfig { val apiBaseUrl: String }` lido de `NSBundle.mainBundle.objectForInfoDictionaryKey("ApiBaseUrl") as? String`, com `error("ApiBaseUrl ausente no Info.plist")` se vazio (R-10: falha explícita de configuração, não é fluxo do cliente)
- [X] T040 [P] Criar `IOSAPP/NetworkPathConnectivity.kt`: `class NetworkPathConnectivity : Connectivity` com `nw_path_monitor_create()`, `nw_path_monitor_set_queue(monitor, dispatch_get_global_queue(...))`, `nw_path_monitor_set_update_handler { path -> online.value = nw_path_get_status(path) == nw_path_status_satisfied }`, `nw_path_monitor_start()`; `@OptIn(ExperimentalForeignApi::class)` (R-09; data-model.md §3.2 `Connectivity.online`)
- [X] T041 [P] Criar `IOSAPP/UiApplicationLifecycle.kt`: `class UiApplicationLifecycle : AppLifecycle` com `foreground` alimentado por `NSNotificationCenter.defaultCenter` em `UIApplicationDidBecomeActiveNotification` (`MutableSharedFlow<Unit>`), e `val inactive: StateFlow<Boolean>` alimentado por `UIApplicationWillResignActiveNotification`/`DidBecomeActive` para a cobertura de privacidade (data-model.md §3.2 `AppLifecycle.foreground`: emite a cada volta ao primeiro plano; R-11 D-5; R-14)
- [X] T042 [P] Criar `IOSUI_TEST/common/PrivacyCoverTest.kt` com `runComposeUiTest` (R-07): com `inactive = false` o conteúdo está na árvore semântica; com `inactive = true` o conteúdo não está e a marca "Bitcoins" está; em seguida criar `IOSUI/common/PrivacyCover.kt` (em `ios-ui`, para ser testável sem UIKit): composable `PrivacyCover(inactive: Boolean, content)` que, com `inactive = true`, sobrepõe uma superfície opaca com a marca "Bitcoins" (`BitcoinsIcons` e cor `primary` do tema) sobre o conteúdo, para que a captura do seletor de apps não contenha dados do cliente (R-14; SC-006; Constitution IV)
- [X] T043 Criar `IOSAPP/AppDependencies.kt`: `class IosAppDependencies` montada manualmente, espelhando `frontend/app/src/wasmJsMain/kotlin/com/bitcoins/frontend/app/Main.kt`: `InMemorySessionStorage`, `SessionStore(storage) { Clock.System.now() }`, `ReadCache`, `PendingRequests(storage, sessionStore::customerEmail) { Uuid.random().toString() }` (D-10), `NetworkPathConnectivity`, `UiApplicationLifecycle`, `darwinApiClient(AppConfig.apiBaseUrl, { connectivity.online.value }, sessionStore::currentToken, sessionStore::expire)`, `HttpIdentityApi`/`HttpAccountApi`/`HttpQuotationApi`/`HttpTradingApi`, `refreshTriggers(lifecycle, connectivity)`, e um `CoroutineScope(Dispatchers.Main + SupervisorJob())` do aplicativo em que `SessionScope` e `SessionExpiryWatcher` são iniciados; nenhum tipo de `platform.*` escapa desta classe; a projeção para `ios-ui` (`forUi()`) entra em T062
- [X] T044 Criar `IOSAPP/MainViewController.kt`: `fun MainViewController(): UIViewController = ComposeUIViewController { BitcoinsTheme { PrivacyCover(inactive) { LoadingState() } } }` com a configuração padrão do `ComposeUIViewController` (R-05); o conteúdo real (`BitcoinsApp`) entra em T062
- [X] T045 [P] Criar `XCODE/Configuration/Debug.xcconfig` (`API_BASE_URL = http:/$()/localhost:8080/api/v1`, `BUNDLE_ID = com.bitcoins.ios`, `APP_NAME = Bitcoins`, `ATS_LOCAL = YES`, `#include? "Local.xcconfig"` no fim), `XCODE/Configuration/Release.xcconfig` (sem `ATS_LOCAL`, `API_BASE_URL` vazia) e `XCODE/Configuration/Local.xcconfig.example` (`API_BASE_URL = http:/$()/192.168.0.10:8080/api/v1`, `BUNDLE_ID = com.bitcoins.ios.seunome`, `DEVELOPMENT_TEAM = ABCDE12345`) com comentários sobre o `$()` (R-10, R-16) e, em `Release.xcconfig`, o comentário de que a configuração não é executável nesta versão (FR-028, R-10)
- [X] T046 [P] Criar `XCODE/iosApp/iOSApp.swift` (`@main struct iOSApp: App { WindowGroup { ContentView().ignoresSafeArea() } }`) e `XCODE/iosApp/ContentView.swift` (`UIViewControllerRepresentable` que devolve `MainViewControllerKt.MainViewController()` do framework `BitcoinsApp`), sem nenhuma outra lógica Swift (plan.md Constitution Check V)
- [X] T047 [P] Criar `XCODE/iosApp/Info.plist` com `CFBundleDisplayName = $(APP_NAME)`, `CFBundleIdentifier = $(BUNDLE_ID)`, `ApiBaseUrl = $(API_BASE_URL)`, `NSLocalNetworkUsageDescription` em pt-BR, `UISupportedInterfaceOrientations` (retrato e paisagem no iPhone) e `UISupportedInterfaceOrientations~ipad` (as quatro) (D-15), `UILaunchScreen` com `UIColorName = LaunchColor`, e o bloco `#if DEBUG` / `#endif` com `NSAppTransportSecurity { NSAllowsLocalNetworking = true }` (R-10; sem `NSAllowsArbitraryLoads`); nenhuma chave de push ou background modes (FR-027)
- [X] T048 [P] Criar `XCODE/iosApp/Assets.xcassets` com `AppIcon.appiconset` (ícone único 1024×1024 com a marca), `LaunchColor.colorset` e `AccentColor.colorset` (cor `primary` do tema), cada um com `Contents.json`
- [X] T049 Criar `XCODE/iosApp.xcodeproj/project.pbxproj` a partir do template oficial KMP-App-Template (R-03): target `iosApp`, configurações Debug/Release apontando para os `xcconfig` de T045, fase Run Script "Compile Kotlin Framework" antes de Compile Sources (script de R-03, "Based on dependency analysis" desmarcado), `ENABLE_USER_SCRIPT_SANDBOXING = NO`, `FRAMEWORK_SEARCH_PATHS = $(inherited) $(SRCROOT)/../ios-app/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)`, `IPHONEOS_DEPLOYMENT_TARGET = 17.0`, `TARGETED_DEVICE_FAMILY = 1,2`, `CODE_SIGN_STYLE = Automatic`, `INFOPLIST_PREPROCESS = YES` e `INFOPLIST_PREPROCESSOR_DEFINITIONS = DEBUG=1` só em Debug, `INFOPLIST_OTHER_PREPROCESSOR_FLAGS = -traditional`, scheme compartilhado `iosApp` em `xcshareddata/xcschemes/iosApp.xcscheme`; abrir no Xcode 26.3 e aceitar a atualização de formato se oferecida (**A VERIFICAR** de R-03), registrando o resultado em research.md
- [X] T050 Acrescentar ao job `ios` de `.github/workflows/frontend.yml` o passo `xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build` após o `linkDebugFrameworkIosSimulatorArm64` (R-12, R-16)
- [X] T051 Validar no aparelho (`specs/002-ios-app/quickstart.md`, seções 3 e 5): criar `Local.xcconfig` com IP do Mac, `BUNDLE_ID` e `DEVELOPMENT_TEAM`, Run no iPhone com Modo Desenvolvedor; o aplicativo abre com o tema (claro e escuro) e o indicador de `LoadingState`; ao ir ao seletor de apps, a cobertura da marca aparece; `./gradlew :ios-app:linkDebugFrameworkIosArm64` verde em `frontend/`

**Checkpoint**: fundação pronta. O aplicativo instala no aparelho, o CI compila para simulador e todos os testes de `data`, `state` e `core` passam.

---

## Phase 3: User Story 1 - Entrar e ver a tela inicial no aparelho (Priority: P1) 🎯 MVP

**Goal**: login, cadastro com login automático, moldura de quatro abas, tela Início com saldo,
cotação e volume (puxar para atualizar e voltar do segundo plano), expiração local e Sair sem rastro.

**Independent Test**: instalar no aparelho, cadastrar um cliente novo, cair direto no Início com
saldo `R$ 0,00`, cotação e volume; puxar para atualizar; voltar do segundo plano; provocar a
expiração (relógio adiantado) e ver "sessão expirou"; Sair e confirmar que o login não mostra nada
do cliente (quickstart 7.1, 7.9, 7.10).

### Tests for User Story 1

- [X] T052 [US1] Estender `STATE_TEST/identity/RegisterViewModelTest.kt` com `IdentityTestSupport` e `SessionStore` sobre `InMemorySessionStorage`: cadastro ok seguido de `login` ok → `SessionStore.state` é `Active` com nome e email, `state.registered = true` e `state.password == ""`; cadastro ok e login recusado (`INVALID_CREDENTIALS`) ou `NetworkFailure` → `state.autoLoginFailure` com a mensagem da causa e `state.email` preenchido, `state.password == ""` e sessão `Anonymous`; com `sessionStore = null` (web) o comportamento atual não muda (FR-015a; D-7)

### Implementation for User Story 1

- [X] T053 [US1] Em `STATE/identity/RegisterViewModel.kt`, acrescentar `sessionStore: SessionStore? = null` ao construtor e `autoLoginFailure: String? = null` ao `RegisterUiState`; após `Success` do cadastro e com `sessionStore` presente, chamar `api.login(LoginRequest(email, password))` com a senha lida do estado e, **assim que a resposta chegar** (sucesso ou falha), limpar `password` do `RegisterUiState`; em sucesso, `sessionStore.start(...)`; em falha, preencher `autoLoginFailure` e manter `email`; a senha não é guardada em nenhum outro campo (FR-015a: credenciais só até a resposta; D-7)
- [X] T054 [P] [US1] Criar `IOSUI/Routes.kt` com rotas `@Serializable`: `Login(expired: Boolean = false, email: String? = null, notice: String? = null)`, `Register`, `HomeTab`, `PositionTab`, `StatementTab`, `QuotesTab`, `Deposit`, `Purchase`, `Sale`, `InvestmentDetail(id: String)`, `EntryDetail(id: String)`; e `enum class Tab(route, label, icon)` com Início, Posição, Extrato, Cotações nesta ordem (FR-006a; R-05)
- [X] T055 [P] [US1] Criar `IOSUI/common/SpokenText.kt`: composables `CurrencyText`, `BitcoinText`, `PercentText`, `DateTimeText` que exibem o texto formatado da 001 com `tabular()` e `semantics { contentDescription = SpokenValues.x(texto) }`, sem `maxLines = 1` (FR-013, FR-014; R-06)
- [X] T056 [P] [US1] Criar `IOSUI/common/RefreshOnTriggers.kt`: `@Composable fun RefreshOnTriggers(triggers: Flow<RefreshReason>, onRefresh: () -> Unit)` com `collectAsStateWithLifecycle`/`repeatOnLifecycle(STARTED)` para que só o destino visível reaja a `FOREGROUND` e `NETWORK_RESTORED` (FR-011a, FR-023; plan.md Complexity Tracking `lifecycle-runtime-compose`)
- [X] T057 [P] [US1] Criar `IOSUI/identity/LoginScreen.kt`: `TextInputField` de email com `KeyboardType.Email`, `PasswordField` com revelar, `PrimaryButton` "Entrar", `TextButton` "Cadastre-se"; aviso "Sua sessão expirou. Entre novamente." quando `Login.expired` (D-13) e `notice` do login automático recusado com email preenchido (FR-015a); erros de campo e de API via `ErrorNotice` com `liveRegion` (FR-003); layout em `Column` com rolagem, sem `LoginBrandPanel` da web (FR-006)
- [X] T058 [P] [US1] Criar `IOSUI/identity/RegisterScreen.kt`: nome, email, senha com os mesmos componentes, "Criar conta"; em `registered && autoLoginFailure == null` navega para `HomeTab`; em `autoLoginFailure` navega para `Login(email = state.email, notice = failure)`; erros de campo junto ao campo, demais campos preservados (US1 cenário 3)
- [X] T059 [P] [US1] Criar `IOSUI/home/HomeScreen.kt` com `HomeViewModel`: `PullToRefreshBox` sobre `Column` com `BitcoinsCard` de saldo (`CurrencyText`, cabeçalho `heading()`), cartão de cotação (preço de compra, preço de venda, `quotedAt` em `DateTimeText`, `StaleQuoteNotice` quando `stale`), cartão de volume do dia (comprado e vendido em `BitcoinText`, data), ações "Depositar" e "Comprar" (`FlowRow`; navegam para `Deposit` e `Purchase`, telas de US2) e "Sair" sem confirmação, como na web (FR-001); `refresh()` ao entrar e via `RefreshOnTriggers`; sem temporizador (FR-011a; US1 cenário 8)
- [X] T060 [US1] Criar `IOSUI/shell/TabsShell.kt`: `NavigationSuiteScaffold` com os quatro itens de `Tab` (`enabled = !operationInFlight`, `Role.Tab`, `selected` pela rota atual), troca de aba com `popUpTo(graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true` (R-05), nome do cliente em `TopAppBar` do destino de topo; `operationInFlight: Boolean` hoisted como parâmetro (data-model.md §6; FR-026a; D-12)
- [X] T061 [US1] Criar `IOSUI/BitcoinsApp.kt`: `@Composable fun BitcoinsApp(deps: IosUiDependencies)` com um único `NavHost` sem `enterTransition`/`exitTransition` (transições padrão do iOS, R-05), `startDestination = Login`, destinos `Login`, `Register`, e dentro de `TabsShell` os destinos `HomeTab` (T059) e, por ora, `PositionTab`, `StatementTab`, `QuotesTab`, `Deposit` e `Purchase` exibindo `LoadingState` até US2/US3/US4 (nenhuma rota alcançável pela interface fica sem destino registrado); `FollowSession` (como em `frontend/app/.../AppNavigation.kt`) leva a `HomeTab` ao entrar e a `Login(expired = true, notice = state.notice)` em `Expired` ou `Login()` em `Anonymous`, limpando o histórico; é o **único** ponto que navega para `Login` (data-model.md §1.1 `SessionState.Expired.notice`); ViewModels criados com `viewModel { }` por destino (R-18); definir `data class IosUiDependencies` com `sessionStore`, `pendingRequests`, `readCache`, `connectivity`, `refreshTriggers`, as quatro APIs, sem tipos de `platform.*`
- [X] T062 [US1] Em `IOSAPP/AppDependencies.kt`, criar `fun IosAppDependencies.forUi(): IosUiDependencies` (tipo de T061); em `IOSAPP/MainViewController.kt`, substituir o `LoadingState` por `BitcoinsApp(dependencies.forUi())`, com `PrivacyCover` por fora; confirmar `./gradlew :ios-app:linkDebugFrameworkIosArm64` e `./gradlew ktlintCheck detekt` verdes em `frontend/`
- [X] T063 [US1] Validar no aparelho os cenários 1 a 8 da US1 (`specs/002-ios-app/quickstart.md`, passos 7.1, 7.9, 7.10): login sem dados anteriores; cadastro → Início sem redigitar; recusas com a mensagem da 001 junto ao campo; SC-002 medido: 20 logins cronometrados do toque em Entrar até saldo e cotação visíveis (`NSLog` com timestamp em `SessionStore.start()` e na primeira composição de `HomeScreen` com dados, lidos no console do Xcode), p95 < 3 s registrado no PR; formatos da 001 e as quatro abas; expiração local com relógio adiantado ao voltar do segundo plano sem chamada à API (`docker compose logs backend`); Sair → login limpo; fechar e reabrir exige login — validado no iPhone em 2026-12-09 (cenários 1 a 8 ok); SC-002 medido com marcações `[SC-002]` (Debug, saída padrão em vez de `NSLog`, que travava): 26 logins, mediana 255 ms, p95 531 ms (nearest-rank), máximo 610 ms

**Checkpoint**: US1 funciona de ponta a ponta no aparelho. Marco interno (MVP de desenvolvimento): a entrega ao cliente exige paridade total e só ocorre após US4 (FR-001).

---

## Phase 4: User Story 2 - Depositar e comprar pelo aparelho (Priority: P1)

**Goal**: telas de depósito e compra com teclado decimal, formatação ao digitar, folha de
confirmação, bloqueio de saída durante o envio, resultado, recusas da 001 e "Tentar de novo" com a
mesma chave.

**Independent Test**: com um cliente novo, depositar valores válidos e inválidos, comprar dentro e
acima do saldo, pausar a API após confirmar e repetir; conferir saldo, posição, extrato e que a API
recebeu uma única operação por intenção (quickstart 7.2, 7.3, 7.6).

### Tests for User Story 2

- [X] T064 [P] [US2] Criar `IOSUI_TEST/FakeApis.kt` com `FakeIdentityApi`, `FakeAccountApi`, `FakeQuotationApi`, `FakeTradingApi` em memória (respostas configuráveis, registro das chaves `Idempotency-Key` recebidas, `CompletableDeferred` para segurar uma resposta) e `fakeDependencies()` que monta `IosUiDependencies` com `InMemorySessionStorage`, `ReadCache` e `Connectivity`/`AppLifecycle` falsos
- [X] T065 [P] [US2] Criar `IOSUI_TEST/ExitBlockedWhileSubmittingTest.kt` com `runComposeUiTest` (R-07): entra, abre Depositar, digita `1000`, Avançar, Confirmar com a resposta segura; verifica que o item de aba "Posição" está `NotEnabled`, que o indicador "Enviando…" está presente com `liveRegion`, e que o `testTag("back-blocked")` do `NavigationBackHandler` habilitado existe; libera a resposta e verifica que a aba volta a estar habilitada e o resultado é exibido (FR-026a). Falha até T073
- [X] T065a [P] [US2] Criar `IOSUI_TEST/Sc001FlowTest.kt` com a primeira parte do fluxo SC-001: cadastro → login automático → Início com saldo, cotação e volume → Depositar `1000` → Avançar → folha "Depositar R$ 1.000,00" → Confirmar → resultado → Comprar `500` → Confirmar; verifica textos pt-BR nos formatos da 001 e que, segurando uma resposta e repetindo, a chave `Idempotency-Key` recebida pelo fake é a mesma (FR-025). Falha até T073
- [X] T066 [P] [US2] Revisar `STATE_TEST/account/DepositViewModelTest.kt` e `STATE_TEST/trading/PurchaseViewModelTest.kt` e acrescentar, se ausentes: resposta inconclusiva (`NetworkFailure`, `UnexpectedResponse`, `OPERATION_IN_PROGRESS`, `SERVICE_UNAVAILABLE`) mantém o estado "não confirmada" e `submit()` seguinte reenvia **a mesma** chave e o mesmo valor; após `Success` ou recusa conclusiva, uma nova intenção com o mesmo valor recebe chave **nova** (FR-025, FR-026; data-model.md §5)

### Implementation for User Story 2

- [X] T067 [P] [US2] Criar `IOSUI/common/CurrencyField.kt`: `OutlinedTextField` com prefixo "R$", `KeyboardType.Decimal`, `onValueChange = { onChange(AmountEntry.normalize(it)) }`, `contentDescription` com `SpokenValues.currency`, erro de campo em `supportingText` com `liveRegion`, `imeAction = Done` (FR-008; D-9)
- [X] T068 [P] [US2] Criar `IOSUI/common/ConfirmationSheet.kt`: `ModalBottomSheet` com título "{Depositar|Comprar|Vender} R$ 1.000,00" (`heading()`, `contentDescription` falado), botões "Confirmar" (`PrimaryButton`) e "Cancelar" (`TextButton`); só `onConfirm` dispara; `onDismissRequest` = cancelar (FR-008a; D-11)
- [X] T069 [P] [US2] Criar `IOSUI/common/SubmittingIndicator.kt`: `LinearProgressIndicator` + texto "Enviando… aguarde a resposta" com `liveRegion = Assertive` e `testTag("submitting")` (FR-026a; D-12)
- [X] T070 [US2] Criar `IOSUI/common/OperationScaffold.kt`: fluxo comum das três operações (data-model.md §5): `CurrencyField` → "Avançar" (habilitado com valor não vazio; verifica `connectivity.online.value`: se `false`, mostra `UiMessages.operationRequiresNetwork` em `ErrorNotice` e **não** abre a folha, FR-021/FR-008a) → `ConfirmationSheet` → `onConfirm = viewModel.submit()` → durante `submitting`: `SubmittingIndicator`, `NavigationBackHandler(isBackEnabled = true) {}` com `testTag("back-blocked")` e `onInFlightChange(true)` → resultado: cartão de confirmação (`Confirmed`), `ErrorNotice` da recusa com o valor preservado (`Refused`), ou aviso "a operação pode ter sido efetivada" com botões "Tentar de novo" (mesma chave) e "Conferir extrato" (navega para `StatementTab`) (`Unconfirmed`); se o envio terminar com `ApiFailure(UNAUTHENTICATED)`, chamar `sessionStore.expire(notice = UiMessages.expiredWithPendingOperation)` e **não navegar**: `FollowSession` (T061) leva ao login com o aviso (data-model.md §1.1 `SessionState.Expired.notice`, §5; Edge Cases: sessão expira durante uma operação em voo); rede recuperada remove o aviso sem apagar o valor digitado (Edge Cases)
- [X] T071 [P] [US2] Criar `IOSUI/account/DepositScreen.kt` com `DepositViewModel` sobre `OperationScaffold` (`operation = DEPOSIT`, título "Depositar", saldo atual em `CurrencyText`; confirmação com valor, novo saldo e data e hora) (US2 cenário 1)
- [X] T072 [P] [US2] Criar `IOSUI/trading/PurchaseScreen.kt` com `PurchaseViewModel` sobre `OperationScaffold` (`operation = PURCHASE`, saldo e cotação de referência com `StaleQuoteNotice`; confirmação com valor investido, quantidade em `BitcoinText` e cotação usada) (US2 cenários 3 e 4)
- [X] T073 [US2] Em `IOSUI/BitcoinsApp.kt`, substituir os `LoadingState` de `Deposit` e `Purchase` (T061) por `DepositScreen` e `PurchaseScreen`, empilhados sob `HomeTab`, hoistear `operationInFlight` (`rememberSaveable`) até `TabsShell` e passar `onInFlightChange`; após `Confirmed`, `HomeScreen` e as telas de operação pedem `refresh()` ao voltar; rodar `./gradlew ktlintCheck detekt :state:check` em `frontend/` e confirmar que T065 e T065a passam no CI (job `ios`) — código e `ktlintCheck detekt :state:check` verdes em 2026-12-09 (`OperationOutcome` acrescentado a `DepositUiState`/`PurchaseUiState` para a tela distinguir confirmada, recusada, não confirmada e sessão expirada); T065 e T065a verdes no job `ios` do CI em 2026-12-09 (run 48360092466, `macos-15`), depois de corrigir o título da folha sem centavos (`AmountEntry.display`)
- [X] T074 [US2] Validar no aparelho (`specs/002-ios-app/quickstart.md`, passos 7.2, 7.3, 7.6): teclado decimal e `1.000,00` ao digitar; Cancelar não envia (`docker compose logs backend`); depósito e email no Mailpit; compra com saldo insuficiente mostra "Saldo insuficiente para esta compra." (SC-003); `docker compose pause backend` + Confirmar → saída bloqueada por 15 s → "Tentar de novo" com `unpause` → mesma chave, saldo muda uma vez, uma movimentação (SC-005); giro do aparelho e segundo plano preservam valor e estado (US2 cenário 7) — validado no aparelho em 2026-12-09 (passos 7.2, 7.3 e 7.6 OK), depois da correção do teclado que cobria Avançar e o Voltar (`OnFocusBehavior.DoNothing`, `imePadding`, toque fora fecha o teclado)

**Checkpoint**: US1 e US2 completas: o cliente entra, deposita e compra pelo aparelho com idempotência garantida.

---

## Phase 5: User Story 3 - Acompanhar a posição e vender (Priority: P2)

**Goal**: lista de investimentos abertos com variação distinguível sem cor, aviso de cotação
defasada, detalhe do investimento, venda com confirmação e estado vazio com caminho para comprar.

**Independent Test**: com um cliente com investimentos, abrir Posição, puxar para atualizar, abrir
um investimento, vender valor parcial, total e acima da posição; conferir saldo, posição e extrato
(quickstart 7.4).

### Implementation for User Story 3

- [X] T075 [P] [US3] Criar `IOSUI/trading/PositionScreen.kt` com `PositionViewModel`: `PullToRefreshBox` sobre `LazyColumn` (ordem da API, do mais antigo para o mais recente); cada item em `BitcoinsCard` com data da compra (`DateTimeText`), valor investido, preço de compra, variação em `PercentText` com sinal `+`/`−` **e** ícone `BitcoinsIcons` com `contentDescription` "ganho"/"perda" (FR-015), valor bruto atual; totais da posição (`PositionTotals`); `StaleQuoteNotice` com data e hora quando a API sinaliza cotação defasada (US3 cenário 3); estado vazio "Você ainda não tem investimentos" com botão "Comprar" que seleciona a aba Início e empilha `Purchase` nela (a compra continua pertencendo à aba de origem, FR-006a; US3 cenário 2); toque no item navega para `InvestmentDetail(id)`
- [X] T076 [P] [US3] Criar `IOSUI/trading/InvestmentDetail.kt`: todos os campos do investimento em `LabeledValue` falados, ação "Vender" (navega para `Sale`); reutilizável tanto como destino empilhado quanto como painel direito do `TwoPaneLayout` (US6)
- [X] T077 [P] [US3] Criar `IOSUI/trading/SaleScreen.kt` com `SaleViewModel` sobre `OperationScaffold` (`operation = SALE`, título "Vender", valor da posição e cotação de referência; confirmação com quantidade vendida em `BitcoinText`, valor efetivamente resgatado e, quando houver, reinvestimento residual) (US3 cenários 4, 5, 6, 8)
- [X] T078 [US3] Em `IOSUI/BitcoinsApp.kt`, substituir o `LoadingState` de `PositionTab` por `PositionScreen` e registrar `InvestmentDetail` e `Sale` sob `PositionTab`; após `Confirmed` da venda, voltar à posição com `refresh()`; estender `IOSUI_TEST/Sc001FlowTest.kt` com aba Posição → detalhe → Vender `100` → Confirmar; `ktlintCheck detekt` verdes — código, `ktlintCheck detekt :state:check` e `:ios-app:linkDebugFrameworkIosArm64` verdes em 2026-12-09 (`outcome` acrescentado a `SaleUiState`, com testes em `SaleViewModelTest` antes; `PositionViewModel` único na entrada de `PositionTab`, compartilhado por detalhe e venda; venda confirmada atualiza a posição e oferece "Ver posição"; ícones `BitcoinsIcons.gain`/`loss`); `Sc001FlowTest` estendido compila, mas só roda no job `ios` do CI (Mac Intel)
- [X] T079 [US3] Validar no aparelho (`specs/002-ios-app/quickstart.md`, passo 7.4): lista com sinal e ícone; puxar para atualizar; detalhe → Vender → `100` → Confirmar; recusa acima da posição com a mensagem da 001; saldo, posição e extrato refletem a venda — validado no aparelho em 2026-12-09 (passo 7.4 OK)

**Checkpoint**: o ciclo completo de investimento (depositar, comprar, acompanhar, vender) está no aparelho.

---

## Phase 6: User Story 4 - Consultar extrato e histórico de cotações (Priority: P2)

**Goal**: extrato com seletor de datas do sistema, período invertido recusado localmente com a
mensagem da 001, rolagem infinita com total, detalhe da movimentação; aba Cotações com gráfico
acessível e lista equivalente.

**Independent Test**: com movimentações de todos os tipos em datas distintas, filtrar por período,
tentar período invertido (nenhum `GET /statement` nos logs), rolar até carregar a próxima página,
abrir um detalhe; abrir Cotações e obter cada ponto no gráfico e na lista (quickstart 7.5).

### Tests for User Story 4

- [X] T080 [P] [US4] Estender `STATE_TEST/account/StatementViewModelTest.kt` com `FakeAccountApi`: `applyFilter()` com `from = "2026-12-08"`, `to = "2026-12-01"` deixa `state.error == ErrorCode.INVALID_PERIOD.message` (ou `fromError`) e **não** chama a API (contador do fake em zero) (D-8; data-model.md §7); `appendNextPage()` concatena os itens da página seguinte aos atuais, atualiza `page`/`totalPages`/`totalItems`, não repete itens e não faz nada quando `hasNext == false` (D-14; FR-010) — verde em 2026-12-09 (`wasmJsNodeTest`); o teste antigo "período invertido decidido pela API" passou a exigir a recusa local; acrescentados `setPeriod`, `refreshFromStart` e `appending`
- [X] T081 [P] [US4] Criar `IOSUI_TEST/quotation/QuoteSummaryTest.kt` (kotlin-test puro, roda em `iosSimulatorArm64Test`): `quoteChartSummary(items: List<QuoteHistoryItem>)` produz "Histórico das últimas 24 horas: {n} pontos; primeiro às {hora}, compra {x}, venda {y}; último às {hora} …; maior preço de venda {…}; menor preço de venda {…}" com `SpokenValues`, e "Sem pontos nas últimas 24 horas" para lista vazia (Edge Cases: leitor de tela e gráfico) — escrito em 2026-12-09; compila (`compileTestKotlinIosArm64`), roda só no job `ios` do CI (Mac Intel)

### Implementation for User Story 4

- [X] T083 [US4] Em `STATE/account/StatementViewModel.kt`: `applyFilter()` recusa `from > to` (comparação lexicográfica de `AAAA-MM-DD`) com `ErrorCode.INVALID_PERIOD.message` sem chamar a API (D-8); criar `appendNextPage()` que busca `page + 1` com o filtro aplicado e concatena em `items` (a web continua usando a troca de página existente) (D-14); acrescentar `setPeriod(from: String?, to: String?)` recebendo datas já em ISO vindas do seletor (data-model.md §7 período invertido: comparação lexicográfica de `AAAA-MM-DD`, mensagem `ErrorCode.INVALID_PERIOD.message`) — feito em 2026-12-09: `StatementPeriodFilter.inverted` checado em `load` (vale para a web também), `appendNextPage()` sem repetir itens, `setPeriod()`, `refreshFromStart()` (puxar a lista no iOS volta à primeira página) e `appending` em `StatementUiState`
- [X] T083a [P] [US4] Criar `IOSUI_TEST/account/PeriodPickerDialogTest.kt` com `runComposeUiTest` (R-07): "Últimos 90 dias" devolve `(null, null)`; "Cancelar" não chama `onApply`; com um intervalo selecionado, "Aplicar" devolve `(fromIso, toIso)` em `AAAA-MM-DD`; todos os textos visíveis estão em pt-BR (FR-004, FR-008; Constitution IV). Falha até T084 — escrito em 2026-12-09, com o período invertido escolhível, o mês em pt-BR e a conversão milissegundos ↔ `AAAA-MM-DD`; compila, roda só no job `ios` do CI
- [X] T084 [P] [US4] Criar `IOSUI/account/PeriodPickerDialog.kt`: `DatePickerDialog` com `DateRangePicker` em modo calendário (sem entrada de texto, CMP-8938), `rememberDateRangePickerState(locale = Locale("pt-BR"))` (**A VERIFICAR** de R-06: se os rótulos internos seguirem o idioma do aparelho (CMP-7870), **não aceitar**: substituir por dois `DatePicker` em modo calendário com cabeçalhos e botões próprios em pt-BR, ou ocultar os rótulos internos com título próprio; FR-004 não admite outro idioma; registrar o desfecho em research.md R-06), botões "Aplicar", "Cancelar" e "Últimos 90 dias" (período padrão da 001); devolve `(fromIso, toIso)` — feito em 2026-12-09 com **dois `DatePicker`** (desfecho registrado em research.md R-06): o `DateRangePicker` não permite o período invertido que a US4 cenário 2 manda recusar com a mensagem da 001; `locale = NSLocale("pt_BR")`
- [X] T085 [P] [US4] Criar `IOSUI/account/StatementScreen.kt` com `StatementViewModel`: cabeçalho com `periodDescription` em texto (lido pelo VoiceOver) e botão "Período" que abre `PeriodPickerDialog`; `ErrorNotice` do período invertido; `LazyColumn` com um `BitcoinsCard` por `StatementItem` (tipo, data e hora falada, valores do tipo em `CurrencyText`/`BitcoinText`), `totalItemsDescription` no topo, observação do último item visível (`LazyListState`) chamando `appendNextPage()` quando `hasNext`, indicador de carregamento no rodapé; toque navega para `EntryDetail(id)`; `PullToRefreshBox` — feito em 2026-12-09; "Carregar mais" no rodapé (VoiceOver e depois de falha) e "Fim do extrato no período."
- [X] T086 [P] [US4] Criar `IOSUI/account/EntryDetail.kt`: todos os dados da movimentação em `LabeledValue` falados, inclusive `originInvestmentId` quando houver (US4 cenário 4); reutilizável como painel direito (US6) — feito em 2026-12-09
- [X] T087 [P] [US4] Criar `IOSUI/quotation/QuotesScreen.kt` com `QuoteHistoryViewModel`: `PullToRefreshBox`; `QuoteDotChart` de `core` (T038a) recebendo `state.chart.toDotChartData()` (extensão `internal` em `IOSUI/quotation/QuotesScreen.kt`, espelho da de `ui`) com `contentDescription = quoteChartSummary(state.items)`, função definida em `IOSUI/quotation/QuoteSummary.kt`; lacunas nos pontos ausentes (FR-011; US4 cenário 6); abaixo, `LazyColumn` "Lista de cotações" com cada ponto (hora em `DateTimeText`, compra e venda em `CurrencyText`) como forma de navegação ponto a ponto (US4 cenário 5) — feito em 2026-12-09
- [X] T088 [US4] Em `IOSUI/BitcoinsApp.kt`, substituir os `LoadingState` de `StatementTab` e `QuotesTab` por `StatementScreen` e `QuotesScreen`, registrar `EntryDetail` sob `StatementTab`; estender `IOSUI_TEST/Sc001FlowTest.kt` com aba Extrato exibindo as três movimentações (SC-001 completo); `ktlintCheck detekt :state:check` verdes — código, `ktlintCheck detekt :state:check :ui:check` e `:ios-app:linkDebugFrameworkIosArm64` verdes em 2026-12-09; `StatementViewModel` único na entrada de `StatementTab`, compartilhado com o detalhe; `Sc001FlowTest` estendido (Extrato com depósito, compra, resgate e reinvestimento; detalhe do resgate com o investimento de origem) compila, mas só roda no job `ios` do CI
- [X] T089 [US4] Validar no aparelho (`specs/002-ios-app/quickstart.md`, passo 7.5): filtro pelo seletor; período invertido recusado com "A data inicial não pode ser posterior à data final." e nenhum `GET /statement` em `docker compose logs backend`; rolagem carrega a próxima página com total; detalhe com investimento de origem; Cotações com gráfico, resumo e lista — validado no aparelho em 2026-12-09 (passo 7.5 OK)

**Checkpoint**: todas as funcionalidades da FR-053 da 001 estão no aparelho (FR-001).

---

## Phase 7: User Story 5 - Usar sem rede em modo somente leitura (Priority: P2)

**Goal**: cache em memória por consulta com "possivelmente defasado, obtido em …" e a causa ("sem
rede" × "plataforma indisponível"), "não há dados disponíveis sem rede" em telas nunca abertas,
operações recusadas antes da folha, atualização automática ao recuperar a rede, nada do cliente
anterior após Sair.

**Independent Test**: entrar com rede, visitar as telas, desligar o Wi-Fi do Mac, percorrer cada
tela e tentar operar; religar e ver a tela em uso atualizar; `docker compose stop nginx` para a
causa "plataforma indisponível"; Sair e entrar com outra conta (quickstart 7.7, 7.8, 7.10, seção 8).

### Tests for User Story 5

- [X] T090 [P] [US5] Estender `STATE_TEST/home/HomeViewModelTest.kt` (e `HomeQuoteStateTest.kt`, `HomeVolumeStateTest.kt`) com `ReadCache`: `Success` grava `balance`, `quote`, `dailyVolume` com `fetchedAt` do relógio injetado e `freshness == Fresh`; novo ViewModel com cache preenchido inicia já com os valores e pede `refresh()`; `refresh()` com `NetworkFailure(OFFLINE)` mantém os valores e `freshness == Stale(fetchedAt, OFFLINE)`; com `PLATFORM_UNAVAILABLE`, `UnexpectedResponse` ou `SERVICE_UNAVAILABLE`/`INTERNAL_ERROR` → `Stale(…, PLATFORM_UNAVAILABLE)`; sem cache → `Unavailable(cause)`; recusa da API nunca grava (data-model.md §2.2 regras, §2.3 `Freshness`) — verde em 2026-12-09 (`wasmJsNodeTest`); `TestCache` (relógio e cache dos testes) em `STATE_TEST/cache`; o "obtido em" do Início é o do valor mais antigo exibido
- [X] T091 [P] [US5] Estender `STATE_TEST/trading/PositionViewModelTest.kt` e `STATE_TEST/quotation/QuoteHistoryViewModelTest.kt` com os mesmos casos para as chaves `position` e `quoteHistory` (data-model.md §2.2) — verde em 2026-12-09; histórico com ponto ilegível não é gravado e conta como plataforma indisponível
- [X] T092 [P] [US5] Estender `STATE_TEST/account/StatementViewModelTest.kt`: cada página gravada em `statement(from, to, page)`; sem rede, as páginas já em cache continuam em `items` e `appendNextPage()` deixa `state.nextPageUnavailable = true` com a mensagem `UiMessages.nextPageUnavailable`; filtro novo sem cache → `Unavailable` (data-model.md §2.2 "Páginas do extrato") — verde em 2026-12-09; acrescentados: página seguinte já lida vem do cache sem rede, período já visto vem do cache, novo ViewModel começa pela primeira página dos 90 dias (só a primeira, para a web continuar começando pela página 1)
- [X] T093 [P] [US5] Estender `STATE_TEST/account/DepositViewModelTest.kt`, `STATE_TEST/trading/PurchaseViewModelTest.kt` e `STATE_TEST/trading/SaleViewModelTest.kt`: `Success` de operação grava `balance` (e `quote` em compra e venda) no `ReadCache`; a operação **nunca** lê o cache: sem resposta da API o estado é "não confirmada", não um valor em cache (data-model.md §2.2 "Operações nunca leem o cache") — verde em 2026-12-09
- [X] T094 [P] [US5] Estender `STATE_TEST/identity/LoginViewModelTest.kt`: `NetworkFailure(OFFLINE)` mostra `UiMessages.offline` e `PLATFORM_UNAVAILABLE` mostra `UiMessages.platformUnavailable` (FR-024 em todas as telas) — verde em 2026-12-09; `UiMessages.NETWORK_FAILURE` passou a começar por "Plataforma indisponível." (a web, que sempre informa `PLATFORM_UNAVAILABLE`, recebe a mesma frase)

### Implementation for User Story 5

- [X] T095 [US5] Em `STATE/home/HomeViewModel.kt`, acrescentar `cache: ReadCache` ao construtor e `freshness: Freshness = Freshness.Fresh` a `HomeUiState`; iniciar o estado com os valores em cache; gravar em `Success`; em falha de transporte ou de servidor, manter os valores e calcular `freshness` por `NetworkFailureCause.toStaleCause()` / `PLATFORM_UNAVAILABLE` (data-model.md §2.2, §2.3) — feito em 2026-12-09 (`staleCause()` e `freshnessAfterFailure()` em `STATE/cache/Freshness.kt`)
- [X] T096 [P] [US5] Idem em `STATE/trading/PositionViewModel.kt` (chave `position`) e `STATE/quotation/QuoteHistoryViewModel.kt` (chave `quoteHistory`) — feito em 2026-12-09
- [X] T097 [P] [US5] Em `STATE/account/StatementViewModel.kt`: gravar cada página em `statement(from, to, page)`; em falha com páginas em cache, manter `items` e marcar `nextPageUnavailable`; `freshness` no `StatementUiState` — feito em 2026-12-09; lógica do cache do extrato em `StatementPages` (mesmo arquivo); período nunca lido sem rede → lista vazia do novo período e `Unavailable`
- [X] T098 [P] [US5] Em `STATE/account/DepositViewModel.kt`, `STATE/trading/PurchaseViewModel.kt`, `STATE/trading/SaleViewModel.kt` (e `STATE/trading/TradingSupport.kt`), acrescentar `cache: ReadCache` e gravar `balance`/`quote` em `Success` de consulta e de operação; nenhuma leitura do cache — feito em 2026-12-09
- [X] T099 [US5] Atualizar a composição da web em `frontend/app/src/wasmJsMain/kotlin/com/bitcoins/frontend/app/Main.kt` e `AppNavigation.kt` para criar um `ReadCache` e passá-lo aos ViewModels (a web não exibe `freshness`; os campos novos têm valor padrão); `./gradlew check` verde em `frontend/` — feito em 2026-12-09; `ReadCache` esvaziado na web ao sair e ao expirar (coleta de `SessionStore.state` em `Main.kt`); `./gradlew check` verde
- [X] T099a [P] [US5] Criar `IOSUI_TEST/common/FreshnessNoticeTest.kt` com `runComposeUiTest` (R-07): `Fresh` não exibe nada; `Stale("07/12/2026 14:30", OFFLINE)` exibe `UiMessages.stale(...)` com ícone e `liveRegion`; `Unavailable(OFFLINE)` exibe `UiMessages.noDataOffline` e `Unavailable(PLATFORM_UNAVAILABLE)` exibe `noDataPlatformUnavailable`, sem `ErrorNotice` (FR-015, SC-009; data-model.md §2.3 `Freshness`; Constitution IV). Falha até T100 — escrito em 2026-12-09; compila (`compileTestKotlinIosArm64`), roda só no job `ios` do CI
- [X] T100 [P] [US5] Criar `IOSUI/common/FreshnessNotice.kt`: `@Composable fun FreshnessNotice(freshness: Freshness)`: `Fresh` → nada; `Stale` → faixa `secondaryContainer` com ícone e texto `UiMessages.stale(fetchedAt, cause)` com `liveRegion = Polite` (FR-015: texto e ícone, não só cor); `Unavailable` → `UiMessages.noDataOffline` ou `noDataPlatformUnavailable` em destaque, sem `ErrorNotice` genérico (SC-009; US5 cenário 3) — feito em 2026-12-09
- [X] T101 [US5] Em `IOSUI/home/HomeScreen.kt`, `IOSUI/trading/PositionScreen.kt`, `IOSUI/account/StatementScreen.kt` e `IOSUI/quotation/QuotesScreen.kt`, exibir `FreshnessNotice(state.freshness)` no topo; no extrato, rodapé `UiMessages.nextPageUnavailable` quando `nextPageUnavailable`; todos já coletam `RefreshOnTriggers`, de modo que `NETWORK_RESTORED` dispara `refresh()` e remove o aviso (FR-023) — feito em 2026-12-09; o erro genérico que levou ao modo somente leitura não se repete junto do aviso (`UiMessages.errorBesides`, com `UiMessagesTest`), as demais recusas continuam; o extrato relê da API na primeira exibição mesmo começando pelo cache
- [X] T102 [US5] Em `IOSUI/common/OperationScaffold.kt`, observar `connectivity.online` como estado: com `false`, "Avançar" mostra `operationRequiresNetwork` e não abre a folha (já em T070); quando volta a `true`, o aviso desaparece sem apagar o valor digitado (Edge Cases); em `Unconfirmed` o botão "Sair" (voltar) mostra `AlertDialog` "A operação pode ter sido efetivada. Confira saldo e extrato antes de repetir." (FR-026); `ktlintCheck detekt :state:check` verdes — feito em 2026-12-09: `ExitGuard` (barra e gesto de voltar) com `AlertDialog` "Sair"/"Ficar" e `UnconfirmedExitTest` (compila, roda só no CI); `ktlintCheck detekt :state:check :ui:check`, `./gradlew check` e `:ios-app:linkDebugFrameworkIosArm64` verdes
- [X] T103 [US5] Validar no aparelho (`specs/002-ios-app/quickstart.md`, passos 7.7, 7.8, 7.10 e seção 8): Wi-Fi do Mac desligado → cada tela visitada com "possivelmente defasado, obtido em …" (SC-009), tela nunca aberta com "não há dados disponíveis sem rede", Depositar/Comprar/Vender recusados antes da folha sem linha nova em `docker compose logs backend` (SC-004); rede volta → tela em uso atualiza sozinha; `docker compose stop nginx` → causa "plataforma indisponível"; Sair → login de outra conta sem nenhum valor anterior; inspeção do contêiner por Xcode → Devices → Download Container: nenhum `Cache.db`, nenhum `defaults`, `grep` de `accessToken`/`customerName`/`balance` vazio, captura do seletor com a cobertura (SC-006) — validado no aparelho em 2026-12-09 (passos 7.7, 7.8, 7.10 e seção 8 OK)

**Checkpoint**: o aplicativo é útil sem rede e não deixa rastro ao sair.

---

## Phase 8: User Story 6 - iPhone e iPad, orientações e preferências do sistema (Priority: P2)

**Goal**: iPad com barra lateral e lista e detalhe lado a lado; retrato e paisagem; modo escuro
medido; maior Dynamic Type sem truncamento; VoiceOver completo em todas as telas.

**Independent Test**: percorrer todas as telas em iPhone e iPad, nas duas orientações, alternando
claro e escuro, no maior tamanho de fonte, e completar o fluxo da SC-001 só com o leitor de tela
(quickstart seção 9; simulador no CI ou Mac Apple Silicon, aparelho no Mac Intel).

### Tests for User Story 6

- [X] T103a [US6] Criar `IOSUI_TEST/shell/TwoPaneLayoutTest.kt` com `runComposeUiTest` e tamanho de janela controlado (`Modifier.size` em `setContent`): em largura ≥ 840 dp exibe lista e `placeholder` lado a lado e, após `onSelect`, o detalhe; em largura compacta exibe só a lista e `onSelect` chama o callback de navegação (FR-007; R-04; Constitution IV). Falha até T104 — escrito em 2026-12-09; três casos (expandida, compacta e giro com a seleção mantida), com `requiredSize` e densidade 1 para não depender da janela do simulador; compila (`compileTestKotlinIosArm64`), roda só no job `ios` do CI

### Implementation for User Story 6

- [X] T104 [US6] Criar `IOSUI/shell/TwoPaneLayout.kt`: `@Composable fun <T> TwoPaneLayout(selected: T?, list: @Composable (onSelect: (T) -> Unit) -> Unit, detail: @Composable (T) -> Unit, placeholder: @Composable () -> Unit)`: com `currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass == EXPANDED` (≥ 840 dp), `Row` com lista à esquerda (peso 2) e detalhe ou `placeholder` ("Selecione um investimento"/"Selecione uma movimentação") à direita (peso 3); abaixo disso, só a lista, e a seleção navega para o destino empilhado (R-04; D-15; FR-007) — feito em 2026-12-09: a largura é a disponível ao layout (`BoxWithConstraints`), não a da janela (R-04, nota de implementação); assinatura com `onSelect` (painel) e `onOpen` (navegação), e a lista recebe o item marcado; `TwoPanePlaceholder` no mesmo arquivo
- [X] T105 [US6] Usar `TwoPaneLayout` em `IOSUI/trading/PositionScreen.kt` (detalhe = `InvestmentDetail`) e `IOSUI/account/StatementScreen.kt` (detalhe = `EntryDetail`), com a seleção em `rememberSaveable` para sobreviver ao giro; em largura compacta o comportamento de US3/US4 (navegação para `InvestmentDetail`/`EntryDetail`) não muda; `NavigationSuiteScaffold` já troca para barra lateral em largura expandida (R-04) — feito em 2026-12-09; seleção limpa quando o item sai da lista; item do painel destacado e anunciado como selecionado; `LazyListState` da Posição içado para a rolagem sobreviver ao giro
- [X] T106 [P] [US6] Revisão de Dynamic Type em todas as telas de `IOSUI` (`identity/*`, `home/*`, `account/*`, `trading/*`, `quotation/*`, `common/*`, `shell/*`): nenhum `maxLines = 1` nem `overflow = Ellipsis` em valores; quebra antes da unidade (`R$`, `BTC`, `%`) via `softWrap` e `Text` em `Column`; botões em `FlowRow`; alturas mínimas `MinTouchTarget`; nada em `Row` fixa que corte `R$ 10.000.000,00`, `−100,00%` ou `0,00000001 BTC`; nenhuma redução automática do tamanho da fonte (FR-013; SC-007; Edge Cases "Valores extremos") — revisado em 2026-12-09: nenhum `maxLines`/`Ellipsis`/tamanho fixo em valores; corrigido o `Row` dos botões do seletor de período, que impedia a quebra da fileira do diálogo; `MinTouchTarget` nos links de login e cadastro e nos botões do seletor
- [X] T107 [P] [US6] Revisão de acessibilidade em todas as telas de `IOSUI`: todo valor por `SpokenText` (FR-014), títulos com `heading()`, botões e abas com nome e papel, campos com `contentDescription` e erro em `supportingText`, avisos com `liveRegion`, variação e defasagem com texto ou ícone além da cor (FR-015), `isTraversalGroup` nos cartões, `testTag` nos elementos usados pelos testes de UI; nenhum `Checkbox`/`RadioButton` (R-06); auditoria de FR-004 com o aparelho em `en-US`: toda string interna do Material 3 que apareça ou seja falada (`ModalBottomSheet`, `PullToRefreshBox`, `TopAppBar`, `NavigationSuiteScaffold`, revelar senha, `DatePicker`) recebe rótulo ou `contentDescription` próprio em pt-BR; registrar o desfecho em research.md R-06 — revisado em 2026-12-09 (código): `isTraversalGroup` no `BitcoinsCard` e nos painéis; alça própria na folha de confirmação; desfecho e pendências do aparelho em `en-US` registrados em R-06
- [X] T108 [P] [US6] Revisão do esquema escuro em todas as telas de `IOSUI`: nenhuma cor literal fora de `MaterialTheme.colorScheme` e `BitcoinsExtraColors`; ícones de ganho/perda, `sell*` e séries do gráfico vêm das cores por esquema de T036; `ContrastTest` cobre cada par usado (acrescentar pares novos ao teste se alguma tela introduzir combinação nova) (FR-012; SC-008) — revisado em 2026-12-09: nenhuma cor literal em `ios-ui`; 11 pares novos no `ContrastTest` (aviso sem dados, capa, textos secundários sobre o fundo, rótulos em cartão destacado, variação em texto, diálogo e folha), todos ≥ 4,5:1 calculados localmente nos dois esquemas; roda no job `ios` do CI
- [X] T109 [US6] Validar (`specs/002-ios-app/quickstart.md`, seção 9) no simulador do CI ou de um Mac Apple Silicon e no aparelho: Toggle Appearance sem perder estado (FR-009); maior Dynamic Type com `R$ 10.000.000,00` e `0,00000001 BTC` inteiros; Accessibility Inspector → Inspection (anúncios por extenso, datas faladas, avisos anunciados) e Audit sem "no description", "hit area too small" ou "insufficient contrast"; iPad retrato e paisagem com barra lateral e lista e detalhe lado a lado; fluxo da SC-001 completo só com VoiceOver no aparelho (SC-007) — validado em 2026-12-09 (seção 9 do quickstart OK)

**Checkpoint**: todas as histórias independentes e verificadas em iPhone e iPad.

---

## Phase 9: Polish & Cross-Cutting Concerns

**Purpose**: teste de UI do fluxo completo, documentação, lint, verificações de arquitetura e a
execução integral do quickstart.

- [X] T110 Revisar `IOSUI_TEST/Sc001FlowTest.kt` completo (criado em T065a, estendido em T078 e T088; R-07): asserções de formato da 001 em cada tela (`R$ 1.234,56`, `0,00100000 BTC`, `dd/MM/yyyy HH:mm`), chave `Idempotency-Key` idêntica na repetição, nenhuma espera fixa (`waitUntil` em vez de `delay`); confirmar verde em `:ios-ui:iosSimulatorArm64Test` no CI (SC-001, FR-025) — revisado em 2026-12-09: asserção de data e hora `09/12/2026 10:00` no recibo do depósito, no detalhe do investimento e no detalhe do resgate; parte do extrato extraída para `checkStatement` (detekt `LongMethod`); só `waitForIdle`, nenhuma espera fixa; compila (`compileTestKotlinIosArm64`); o verde no simulador sai do job `ios` do PR (T114)
- [X] T111 [P] Acrescentar ao `README.md` a seção "Aplicativo iOS (macOS)" após "Testes e lint": pré-requisitos (macOS 15.6+, Xcode 26.3, Apple ID, JDK 21+), aviso de Mac Intel × Apple Silicon, comandos de `frontend/` (`linkDebugFrameworkIosArm64`, `iosSimulatorArm64Test`), link para `specs/002-ios-app/quickstart.md`; atualizar a seção "CI" com o job `ios` e a "Documentação" com o ADR 0008 — feito em 2026-12-09: seção "Aplicativo iOS (macOS)" entre "Testes e lint" e "Teste de carga"; job `ios` na seção "CI"; quickstart da 002 e ADR 0008 na "Documentação"
- [X] T112 [P] Rodar `./gradlew ktlintCheck detekt` em `frontend/` e corrigir todas as ocorrências em `ios-ui` e `ios-app` com a configuração existente (`frontend/config/detekt/detekt.yml`, compose-rules 0.6.10); nenhuma regra é desligada sem justificativa em comentário (Engineering Standards: Padronização) — feito em 2026-12-09: `ktlintCheck detekt` verde; única ocorrência foi o `LongMethod` do `Sc001FlowTest` (corrigido em T110), nenhuma regra desligada
- [X] T113 [P] Verificar as fronteiras da Constitution I por `grep -rn "import platform\." frontend/core frontend/state frontend/ios-ui frontend/data/src/commonMain` (deve ser vazio; só `frontend/data/src/iosMain/.../DarwinApiClient.kt` e `frontend/ios-app` importam `platform.*`) e `grep -rn "import androidx.compose" frontend/state frontend/data` (vazio); registrar o resultado no PR — executado em 2026-12-09: `import androidx.compose` em `state`/`data` vazio; `import platform.` tem **uma** ocorrência fora do permitido: `ios-ui/.../account/PeriodPickerDialog.kt` (`NSLocale("pt_BR")` do `DatePickerState`, decisão de T084 em R-06). Não há API pública do Compose que produza o `CalendarLocale` sem `NSLocale` (`Locale.platformLocale` é `internal`). Decisão (2026-12-09): aceita como exceção documentada em plan.md (Complexity Tracking e regra de fronteiras)
- [X] T114 Rodar a seção 10 de `specs/002-ios-app/quickstart.md`: `.github/scripts/check-version-alignment.sh`, `(cd frontend && ./gradlew ktlintCheck detekt check)`, `(cd frontend && ./gradlew :ios-app:linkDebugFrameworkIosArm64)`, `(cd shared && ./gradlew check)`; abrir o PR e confirmar os jobs `build` e `ios` verdes (inclusive `:core:`, `:data:`, `:state:`, `:ios-ui:iosSimulatorArm64Test`, `shared iosSimulatorArm64Test` e `xcodebuild`) — local em 2026-12-09 (Mac Intel): alinhamento de versões, `ktlintCheck detekt check` do `frontend`, `:ios-app:linkDebugFrameworkIosArm64` e `check` do `shared` verdes. PR aberto e jobs `build` e `ios` verdes, confirmados em 2026-12-09
- [X] T115 Executar o quickstart inteiro (seções 2 a 9) no aparelho e registrar em `specs/002-ios-app/quickstart.md` qualquer passo que divergiu; atualizar `specs/002-ios-app/research.md` com o desfecho dos três itens **A VERIFICAR** (R-03 formato do projeto, R-04 `adaptive` 1.2.0, R-06 locale do seletor) e `specs/002-ios-app/plan.md` (Complexity Tracking) se alguma alternativa foi adotada — executado no aparelho em 2026-12-09, sem divergências; desfechos: R-03 em T049, R-04 (`adaptive` 1.2.0 mantido), R-06 em T084 e T119; nenhuma alternativa nova no Complexity Tracking
- [X] T116 Confirmar que a web não mudou de comportamento: `./gradlew :app:wasmJsBrowserDistribution` em `frontend/` e navegação pelas 9 telas da web com o `docker compose` da raiz (tema claro, `QuoteDotChart` vindo de `core`, mensagens de falha de rede inalteradas) — feito em 2026-12-09: `:app:wasmJsBrowserDistribution` verde; com `docker compose` (cotação do simulador), login, Dashboard, Depositar, Comprar, Vender, Meus investimentos, Extrato e Histórico em tema claro, `QuoteDotChart` de `core` no Dashboard e no Histórico. Com o NGINX parado, o depósito fica com o indicador de envio sem mensagem (o Ktor/Wasm lança `Error("Fail to fetch")`, que não é `Exception` e escapa do `catch` do `ApiClient`); o mesmo acontece com a imagem da `main`, portanto é defeito anterior à 002, não regressão

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sem dependências; T001 a T010 podem começar juntos (exceto T004 → T005 →
  T011, e T012 depois de T011)
- **Foundational (Phase 2)**: depende de Phase 1 e **bloqueia todas as histórias**
  - 2a (`data`) antes de 2b (`state`): `NetworkFailureCause` é usado por `Freshness`
  - 2b antes de 2d: `AppDependencies` compõe `InMemorySessionStorage`, `ReadCache`, `SessionScope`,
    `SessionExpiryWatcher`, `RefreshTriggers`
  - 2c (`core`) independente de 2a e 2b; antes de 2d (tema no `MainViewController`)
  - 2d: T039 a T042 e T045 a T048 em paralelo; T043 depende de T039 a T041; T044 de T042 e T043;
    T049 de T045 a T048; T050 de T049; T051 de T044 e T049
- **User Stories (Phase 3 a 8)**: todas dependem da Phase 2
  - **US1 (P1)**: primeira; cria `Routes`, `TabsShell` e `BitcoinsApp`, que as demais estendem
  - **US2 (P1)**: depende de US1 (`HomeScreen` com Depositar/Comprar, `BitcoinsApp`)
  - **US3 (P2)**: depende de US1 (moldura) e de US2 (`OperationScaffold`, `CurrencyField`,
    `ConfirmationSheet`, `SubmittingIndicator`)
  - **US4 (P2)**: depende de US1 (moldura); independente de US2 e US3
  - **US5 (P2)**: depende de US1 a US4 (acrescenta `freshness` às telas existentes); as tarefas de
    `state` (T090 a T099) dependem só da Phase 2
  - **US6 (P2)**: depende de US3 e US4 (`TwoPaneLayout` em Posição e Extrato) e revisa todas as
    telas; T103a antes de T104; T106 a T108 podem começar assim que cada tela existir
- **Polish (Phase 9)**: depende de todas as histórias desejadas; T110 exige US1 a US4

### User Story Dependencies

```text
Phase 1 ──▶ Phase 2 ──▶ US1 ──▶ US2 ──▶ US3 ──┐
                         │                      ├──▶ US5 ──▶ US6 ──▶ Polish
                         └──────▶ US4 ─────────┘
```

### Within Each User Story

- Testes (`commonTest`, `ui-test`) escritos e **falhando** antes da implementação correspondente
- `state`/`data` antes das telas; componentes comuns (`common/`) antes das telas que os usam
- Telas antes do registro em `BitcoinsApp.kt`; registro antes da validação no aparelho
- A validação no aparelho fecha a história (checkpoint)

### Parallel Opportunities

- Phase 1: T002, T003, T006, T007, T008, T009, T010 em paralelo após T001
- Phase 2a: só T013 em paralelo com nada (altera o mesmo módulo em sequência)
- Phase 2b: T020 a T025 (seis testes) em paralelo; T026 a T031 em paralelo após os testes
- Phase 2c: T034 e T035 em paralelo; T036 e T037 em paralelo; T038a após T036 e T038
- Phase 2d: T039, T040, T041, T042, T045, T046, T047, T048 em paralelo
- US1: T054 a T059 em paralelo após T053
- US2: T064, T065, T065a, T066 em paralelo; T067, T068, T069 em paralelo; T071 e T072 em paralelo após T070
- US3: T075, T076, T077 em paralelo
- US4: T080, T081 e T083a em paralelo; T084 a T087 em paralelo após T038a e T083
- US5: T090 a T094 e T099a em paralelo; T096, T097, T098 em paralelo após T095; T100 em paralelo com eles
- US6: T106, T107, T108 em paralelo após T105
- Polish: T111, T112, T113 em paralelo

---

## Parallel Example: Phase 2b (`state`)

```bash
# Seis testes em paralelo (arquivos distintos, todos falhando):
Task: "Criar STATE_TEST/session/InMemorySessionStorageTest.kt"
Task: "Criar STATE_TEST/cache/ReadCacheTest.kt"
Task: "Criar STATE_TEST/platform/RefreshTriggersTest.kt"
Task: "Criar STATE_TEST/session/SessionScopeTest.kt"
Task: "Criar STATE_TEST/session/SessionExpiryWatcherTest.kt"
Task: "Criar STATE_TEST/AmountEntryTest.kt"

# Depois, as implementações em paralelo:
Task: "Criar STATE/session/InMemorySessionStorage.kt"
Task: "Criar STATE/cache/ReadCache.kt e STATE/cache/Freshness.kt"
Task: "Criar STATE/platform/Connectivity.kt, AppLifecycle.kt e RefreshTriggers.kt"
Task: "Criar STATE/session/SessionExpiryWatcher.kt (+ SessionStore.checkExpiry)"
Task: "Criar STATE/session/SessionScope.kt"
Task: "Criar STATE/AmountEntry.kt"
```

## Parallel Example: User Story 1

```bash
# Após T053 (RegisterViewModel com login automático):
Task: "Criar IOSUI/Routes.kt"
Task: "Criar IOSUI/common/SpokenText.kt"
Task: "Criar IOSUI/common/RefreshOnTriggers.kt"
Task: "Criar IOSUI/identity/LoginScreen.kt"
Task: "Criar IOSUI/identity/RegisterScreen.kt"
Task: "Criar IOSUI/home/HomeScreen.kt"
# Em seguida, em sequência: T060 TabsShell → T061 BitcoinsApp → T062 MainViewController → T063 aparelho
```

---

## Implementation Strategy

### MVP First (User Story 1)

1. Phase 1: alvos iOS, módulos vazios, job `ios` no CI (T001 a T012)
2. Phase 2: `data`, `state`, `core`, `ios-app`, projeto Xcode; o aplicativo abre no aparelho (T013 a T051)
3. Phase 3: US1 (T052 a T063)
4. **PARAR E VALIDAR**: cenários 1 a 8 da US1 no aparelho, SC-002
5. Demonstrar internamente: login, cadastro com login automático, Início com saldo, cotação e volume, Sair limpo. Não é entregável ao cliente: FR-001 exige paridade total, alcançada só após US4

### Incremental Delivery

1. Setup + Foundational → aplicativo instalado com tema e cobertura de privacidade
2. US1 → acesso e tela inicial (MVP)
3. US2 → depósito e compra com idempotência (SC-003, SC-005)
4. US3 → posição e venda (ciclo completo, SC-001 manual)
5. US4 → extrato e cotações (paridade total com a web, FR-001)
6. US5 → modo somente leitura (SC-004, SC-006, SC-009)
7. US6 → iPad, orientações, escuro, Dynamic Type, VoiceOver (SC-007, SC-008)
8. Polish → `Sc001FlowTest`, README, lint, fronteiras, quickstart completo

### Parallel Team Strategy

Com mais de uma pessoa, após a Phase 2:

- Pessoa A: US1 → US2 → US3 (trilha de operações)
- Pessoa B: US4 (assim que `Routes` e `BitcoinsApp` de US1 existirem) e, em paralelo, as tarefas
  de `state` de US5 (T090 a T099), que não dependem de telas
- Depois: US5 (telas) e US6 juntas; Polish

---

## Notes

- `[P]` = arquivos diferentes, sem dependência de tarefa incompleta
- `[Story]` liga a tarefa à história para rastreabilidade
- Todo teste de `commonTest` roda localmente em `wasmJsNodeTest` (`./gradlew check` em `frontend/`);
  `core` (`ContrastTest`, `SpokenValuesTest`) e `ios-ui` (`Sc001FlowTest`, `ExitBlockedWhileSubmittingTest`,
  `QuoteSummaryTest` e os testes de componentes `PrivacyCoverTest`, `PeriodPickerDialogTest`,
  `FreshnessNoticeTest`, `TwoPaneLayoutTest`) só rodam em `iosSimulatorArm64Test`, no CI ou em Mac Apple Silicon. No Mac Intel, confie no job `ios`
- Validação em aparelho: quickstart seções 3 e 5 (Mac Intel); simulador: seção 4 (Apple Silicon/CI)
- Os três itens **A VERIFICAR** (R-03 em T049, R-04 em T011, R-06 em T084) têm alternativa decidida
  em research.md; o desfecho é registrado em T115
- Commit após cada tarefa ou grupo lógico; parar em qualquer checkpoint para validar a história
- Evitar: tarefas vagas, dois agentes no mesmo arquivo, dependência cruzada que quebre a independência

---

## Phase 10: Convergence

- [X] T117 CRITICAL: impedir que o estado salvo das abas de um cliente sobreviva ao fim da sessão. Hoje `openTab` em `IOSUI/BitcoinsApp.kt` salva a pilha de cada aba (`popUpTo(HomeTab) { saveState = true }`), e `navigateClearingHistory` (usado por `FollowSession` ao sair e ao expirar) faz `popUpTo(graph.id) { inclusive = true }` sem descartar esses estados salvos: o `NavController` mantém as entradas e os `ViewModelStore` das abas deixadas (`PositionViewModel` e `StatementViewModel` com os itens do cliente anterior, e o `rememberSaveable` `read` que faz o `StatementScreen` não reler). Um novo login no mesmo processo que abra Posição ou Extrato recebe os dados do cliente anterior (sem rede, marcados como "possivelmente defasados"). Primeiro escrever em `IOSUI_TEST/` um `runComposeUiTest` que falhe (cliente A entra, abre Posição e Extrato, volta ao Início, Sair; cliente B entra com a resposta do fake segurada e abre Posição e Extrato: nenhum valor de A aparece; idem após expiração); depois descartar os estados salvos de todas as abas ao deixar a área logada (por exemplo `clearBackStack` de `HomeTab`, `PositionTab`, `StatementTab` e `QuotesTab` em `FollowSession`, ou um `NavController` novo por sessão) per Constitution Engineering Standards (isolamento entre tenants), FR-019, US5/AC6, Edge Cases "Troca de cliente no mesmo aparelho" (contradicts)
- [X] T118 Descartar a chave de idempotência do pedido abandonado: hoje "Sair" no aviso de operação não confirmada (`GuardUnconfirmedExit` em `IOSUI/common/OperationScaffold.kt` → `OperationCallbacks.onExit`) só fecha a tela, e a chave continua no slot `pending.<email>.<operação>.<valor>` de `PendingRequests`; uma nova intenção com o mesmo valor na mesma sessão reenvia a chave antiga, e a API devolve o resultado da primeira execução em vez de executar a nova. Teste antes em `STATE_TEST/account/DepositViewModelTest.kt`, `STATE_TEST/trading/PurchaseViewModelTest.kt` e `STATE_TEST/trading/SaleViewModelTest.kt` (resposta inconclusiva → `abandon()` → novo `submit()` com o mesmo valor envia chave nova) e em `IOSUI_TEST/UnconfirmedExitTest.kt` (após "Sair", nova operação com o mesmo valor chega ao fake com outra `Idempotency-Key`); depois acrescentar `abandon()` aos três ViewModels de operação (descarta a chave pendente com `PendingRequests.conclude`) e chamá-lo no "Sair" do aviso, antes de `onExit` per FR-025, Key Entities "Pedido pendente", Edge Cases "Cliente tenta sair da tela durante o envio" (contradicts)
- [X] T119 Resolver os textos internos do Material 3 que podem ser exibidos ou falados em inglês com o aparelho em `en-US` (research.md R-06, "A VERIFICAR no aparelho em `en-US`": véu "Close sheet" e título "Bottom Sheet" da `ModalBottomSheet` de `IOSUI/common/ConfirmationSheet.kt`; setas de mês e seletor de ano do `DatePicker` de `IOSUI/account/PeriodPickerDialog.kt`): conferir com VoiceOver no aparelho em `en-US` e, para cada texto em inglês, trocar pelo componente com rótulo próprio em pt-BR (por exemplo a folha por um diálogo próprio, alternativa prevista em R-06), com teste em `IOSUI_TEST/` que falhe antes; se algum não tiver saída, registrar a exceção em `specs/002-ios-app/plan.md` (Complexity Tracking); registrar o desfecho em research.md R-06 per FR-004, FR-014 (partial)
- [X] T120 Rever a instrumentação do SC-002 que ficou no código de produção depois da medição de T063 (`IOSUI/common/LoginTiming.kt`, parâmetro `timing` de `LoginScreen` e `HomeScreen`, campo `loginTiming` de `IosUiDependencies` e `debugLoginTiming()` em `IOSAPP/IosAppDependencies.kt`): remover, ou justificar a permanência em `specs/002-ios-app/plan.md` (Complexity Tracking) per Constitution V, plan: Complexity Tracking (unrequested)

---

## Phase 11: Convergence

- [X] T121 CRITICAL: impedir que a falha de rede do motor Ktor na web escape do `ApiClient` como exceção. Hoje `execute` em `DATA/ApiClient.kt` só converte `Exception` em `ApiResult.NetworkFailure`, mas o motor Ktor em Wasm sinaliza a rede indisponível com `kotlin.Error("Fail to fetch")`, que não é `Exception`: o erro atravessa `data` e `state` sem virar resultado, e a tela de depósito fica presa no indicador de envio sem mensagem (observado em T116 com o NGINX parado). Primeiro estender `frontend/data/src/commonTest/kotlin/com/bitcoins/frontend/data/ApiClientTest.kt` com um `MockEngine` que lança `Error("Fail to fetch")` e esperar `NetworkFailure(PLATFORM_UNAVAILABLE)` com `networkAvailable = { true }` (e `OFFLINE` com `{ false }`), com `CancellationException` ainda repassada; depois converter também esse `Error` do motor na fronteira, sem descartar a falha em silêncio, e confirmar `./gradlew check` verde em `frontend/` per Constitution III, plan: Constitution Check III (`ApiClient` converte a falha do motor na fronteira), FR-024 (contradicts)

---

## Phase 12: Convergence

- [X] T122 Descartar as chaves de idempotência criadas na tela de operação quando o cliente sai dela, por qualquer caminho, e avisar antes de sair enquanto houver pedido sem resposta conclusiva. Hoje `onAmountChange` em `STATE/account/DepositViewModel.kt`, `STATE/trading/PurchaseViewModel.kt` e `STATE/trading/SaleViewModel.kt` zera `unconfirmedKey` sem descartar a chave guardada em `PendingRequests`. A edição também limpa o resultado "não confirmada", e com isso a `ExitGuard` de `IOSUI/common/OperationScaffold.kt` se desarma. Assim, depois de uma resposta inconclusiva, basta o cliente editar o valor e voltar: sai sem o aviso "A operação pode ter sido efetivada", e `abandon()` não descarta nada. A chave fica no slot `pending.<email>.<operação>.<valor>` até o fim da sessão. Uma nova intenção com o mesmo valor, aberta depois numa tela nova, reenvia essa chave antiga, e a API devolve o resultado da primeira execução em vez de executar a nova. O mesmo vale para as chaves de outros valores enviados na mesma tela (`anotherAmountDoesNotOverwriteThePendingKey`). Primeiro escrever os testes que falham. Em `STATE_TEST/account/DepositViewModelTest.kt`, `STATE_TEST/trading/PurchaseViewModelTest.kt` e `STATE_TEST/trading/SaleViewModelTest.kt`: resposta inconclusiva → `onAmountChange` com outro valor → `abandon()` (ou `onCleared`) → um ViewModel novo envia o mesmo valor com chave nova. Em `IOSUI_TEST/UnconfirmedExitTest.kt`: resposta inconclusiva → editar o valor → voltar mostra o aviso; ao confirmar "Sair", a nova operação com o mesmo valor chega ao fake com outra `Idempotency-Key`. Depois, cada ViewModel de operação deve guardar as chaves que ainda estão pendentes e descartar todas com `PendingRequests.conclude` em `abandon()` e ao ser limpo (`onCleared`). A guarda de saída deve ficar armada enquanto alguma delas estiver pendente. Repetir o mesmo valor sem sair da tela continua reenviando a mesma chave per FR-025, FR-026, Key Entities "Pedido pendente", Assumptions "Pedido pendente" (só enquanto o cliente permanece na tela da operação), Edge Cases "Cliente tenta sair da tela durante o envio" (contradicts)

---

## Phase 13: Convergence

- [X] T123 Reler a primeira página do extrato sempre que a aba Extrato volta a ser exibida, inclusive por "Conferir extrato" e pela troca de aba, e manter as páginas acrescentadas e a rolagem só na volta do detalhe da movimentação. Hoje `StatementScreen` em `IOSUI/account/StatementScreen.kt` só chama `refreshFromStart()` quando `read` (`rememberSaveable`) é falso ou nada foi carregado. Como `openTab` em `IOSUI/BitcoinsApp.kt` guarda e restaura a pilha da aba (`saveState`/`restoreState`), o `StatementViewModel` e `read = true` voltam junto com ela. Resultado: o cliente que já abriu o Extrato nesta sessão e depois deposita, compra ou vende vê a lista antiga ao voltar à aba. Isso vale também para "Conferir extrato" no aviso de operação não confirmada, até ele puxar a lista. O extrato não mostra a movimentação recém-efetivada, e o cliente pode concluir que a operação não ocorreu e repeti-la com chave nova. Primeiro escrever em `IOSUI_TEST/` um `runComposeUiTest` que falhe: entrar, abrir Extrato (sem movimentações), ir ao Início, depositar `1000` com sucesso, voltar ao Extrato pela aba e ver o depósito sem puxar a lista. Repetir o caso com resposta inconclusiva seguida de "Conferir extrato", com o fake já tendo registrado o depósito. Depois disso, fazer `StatementScreen` reler ao voltar a ser exibida pela aba e preservar a lista acrescentada apenas na volta de `EntryDetail`. Sem rede, a cópia local continua valendo com o aviso de defasagem (FR-022) per FR-026, US2/AC1, US3/AC4, Edge Cases "Rede cai entre o envio e a resposta" (partial) — feito em 2026-12-10: `StatementRereadTest` (aba trocada depois do depósito; "Conferir extrato" depois de resposta perdida com o depósito efetivado no fake; volta do detalhe sem nova leitura); `BitcoinsApp` conta as trocas de aba da passagem (`TabNavigation`, usada pelas abas, por "Conferir extrato" e pelo atalho "Comprar" da Posição) e o Extrato fixa esse número ao entrar na composição (`tabVisit`), relendo a primeira página quando ele muda; `ktlintCheck detekt check`, `:ios-ui:compileTestKotlinIosArm64` e `:ios-app:linkDebugFrameworkIosArm64` verdes; o teste de interface roda só no job `ios` do CI (Mac Intel)
