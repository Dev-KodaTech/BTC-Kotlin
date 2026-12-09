# Implementation Plan: Aplicativo iOS da Plataforma Bitcoins

**Branch**: `002-ios-app` | **Date**: 2026-12-08 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/002-ios-app/spec.md`

**Constitution**: este plano está conforme a **Bitcoins Constitution versão 1.0.0**.

## Summary

Aplicativo para iPhone e iPad com todas as funcionalidades do cliente da web (cadastro, login,
início, depósito, compra, posição, venda, extrato e histórico de 24 horas), consumindo
exclusivamente a API da 001 sem alterar o contrato, com modo somente leitura sem rede, sessão e
cache apenas em memória, quatro abas, folha de confirmação nas operações e acessibilidade completa
nos modos claro e escuro.

Abordagem técnica: Compose Multiplatform 1.13.0 com Material 3, **dentro do build `frontend`**
(ADR 0008). Os módulos `core`, `data` e `state` ganham os alvos `iosArm64` e `iosSimulatorArm64` e
são reaproveitados inteiros (tema, componentes, cliente HTTP, todos os ViewModels, `PendingRequests`,
`SessionStore`); `/shared` ganha os mesmos alvos. Dois módulos novos só iOS: `ios-ui` (telas em
Material 3, sem reproduzir o layout web) e `ios-app` (framework estático `BitcoinsApp`, composição
manual sem biblioteca de DI, adaptadores de rede e ciclo de vida). O projeto Xcode em
`frontend/iosApp` consome o framework por integração direta. Sem Cupertino: a experiência iOS vem dos
padrões (pilha com gesto de voltar, puxar para atualizar, teclado decimal, folha modal, diálogos).

**Restrição descoberta na pesquisa** (research.md, Pontos de atenção 1): o Mac de desenvolvimento é
Intel e o Compose Multiplatform 1.13.0 não publica `iosX64`. Neste Mac o aplicativo roda **no
aparelho físico** (FR-028); simulador, testes de UI e testes nativos rodam no job de CI em runner
macOS Apple Silicon ou em qualquer Mac Apple Silicon.

## Technical Context

**Language/Version**: Kotlin 2.4.21 (mesmo dos três builds); JDK 25 via toolchain (Gradle inicia
com qualquer JDK 21+); Gradle 9.7.1 (Kotlin DSL); Kotlin/Native com host macOS x86_64 ou ARM64

**Primary Dependencies** (versões iguais às da web; acréscimos em research.md, tabela final):
Compose Multiplatform 1.13.0 (`runtime`, `foundation`, `ui`, `components-resources`), Material 3
1.13.0, `material3-adaptive-navigation-suite` 1.13.0 (+ `adaptive` 1.2.0), `navigation-compose`
2.10.0, `navigationevent-compose` 1.1.0, `lifecycle-viewmodel(-compose)` 2.11.0,
`lifecycle-runtime-compose` 2.11.0, Ktor Client 3.6.2 (`core`, `darwin`), kotlinx.serialization
1.13.0, kotlinx-coroutines 1.11.0, kotlinx-datetime 0.8.0 (em `/shared`); interop Kotlin/Native com
`platform.Network`, `platform.UIKit`, `platform.Foundation`

**Storage**: nenhum. Sessão, cache somente leitura e pedidos pendentes só em memória
([data-model.md](./data-model.md)); `NSURLSession` sem cache em disco; sem `NSUserDefaults`, Keychain
ou arquivos

**Testing**: `kotlin-test`, `kotlinx-coroutines-test`, Turbine 1.2.1 e `ktor-client-mock` 3.6.2 em
`commonTest` de `data` e `state`, executados em `wasmJsNodeTest` (local e CI) e
`iosSimulatorArm64Test` (CI e Mac Apple Silicon); `compose ui-test` 1.13.0 em `ios-ui` (`Sc001FlowTest`,
`ExitBlockedWhileSubmittingTest`, `QuoteSummaryTest` e testes de componentes: `FreshnessNotice`,
`TwoPaneLayout`, `PeriodPickerDialog`, `PrivacyCover`) no simulador; teste de contraste WCAG e de valores falados em `core/commonTest`;
procedimentos manuais de acessibilidade (Accessibility Inspector, VoiceOver, Dynamic Type) e de
inspeção do contêiner (SC-006) no [quickstart](./quickstart.md)

**Target Platform**: iOS e iPadOS **17.0+** (research.md R-02), iPhone e iPad, retrato e paisagem;
alvos `iosArm64` (aparelho) e `iosSimulatorArm64` (simulador em Apple Silicon); Xcode 26.3,
assinatura com Personal Team, sem capabilities; API da 001 em `http://localhost:8080/api/v1`
(simulador) ou `http://<IP-do-Mac>:8080/api/v1` (aparelho), exceção de ATS só em Debug

**Project Type**: aplicativo móvel consumidor de API, dentro de monorepo com três builds Gradle
autônomos (iOS no build `frontend`)

**Performance Goals**: tela inicial com saldo e cotação em menos de 3 s após o login em 95% das
vezes (SC-002); fluxo completo de SC-001 em menos de 10 minutos; atualização só sob demanda
(abrir, puxar, voltar do segundo plano), nunca periódica (FR-011a)

**Constraints**: nenhuma regra de negócio no app (FR-002; só rede, campos vazios, formato do valor e
período invertido); tempo máximo de espera por resposta 15 s (R-09); saída bloqueada durante o
envio (FR-026a); contraste 4,5:1 e 3:1 nos dois esquemas (SC-008); Dynamic Type até o maior tamanho
(FR-013); pt-BR e `America/Sao_Paulo` independentemente do aparelho (FR-004); nada gravado em disco
(FR-018 a FR-020, SC-006); sem push, biometria, refresh token ou loja

**Scale/Scope**: 6 user stories, 33 requisitos funcionais (FR-001 a FR-028, com FR-006a, FR-008a,
FR-011a, FR-015a, FR-026a), 9 critérios de sucesso, 11 endpoints consumidos (todos da 001), 9 telas
mais 2 detalhes (investimento e movimentação) e 1 folha de confirmação, 2 módulos Gradle novos, 1
projeto Xcode

Todas as versões e os itens marcados como PESQUISAR estão resolvidos em
[research.md](./research.md). Não há NEEDS CLARIFICATION em aberto. Itens "A VERIFICAR" em
research.md (R-03 formato do projeto Xcode, R-04 `adaptive` 1.2.0, R-06 locale do DatePicker) são
verificações de implementação com alternativa já decidida, não decisões pendentes.

## Constitution Check

*GATE: avaliado antes da Fase 0 e reavaliado após a Fase 1.*

| Princípio | Como o plano atende | Resultado |
|---|---|---|
| **I. Arquitetura em Camadas** | Dependências em um só sentido, verificadas pelo build: `ios-app` → `ios-ui` → `state` → `data` → `shared`; `ios-ui` → `core`. As portas `Connectivity` e `AppLifecycle` são definidas em `state` e implementadas em `ios-app` (borda), que é o único módulo que importa UIKit e Network.framework. A composição acontece só em `ios-app` (`MainViewController.kt`), sem biblioteca de DI. | PASS |
| **II. Lógica de Negócio Isolada** | O app não tem regra de negócio: toda recusa, cálculo e mensagem vem da API (FR-002). As únicas verificações locais são as previstas na spec (rede, campos vazios, formato do valor por `/shared/validation`, período invertido com a mensagem da 001). As telas de `ios-ui` só coletam entrada e apresentam estado dos ViewModels; `SpokenValues` e `AmountEntry` são apresentação, testados. | PASS |
| **III. Erro como Valor** | `ApiResult` continua a única forma de falha entre `data` e `state`; a exceção do motor Darwin é convertida em `NetworkFailure(cause)` dentro de `ApiClient`, na fronteira. `NetworkFailureCause` entra no contrato de `ApiResult`; todos os `when` exaustivos são atualizados. O `NSError` nunca cruza para `state`. | PASS |
| **IV. Desenvolvimento Guiado por Testes** | Todos os testes de `commonTest` do frontend passam a rodar também em `iosSimulatorArm64Test`. Cada comportamento novo (cache e defasagem, expiração local, voltar do segundo plano, rede recuperada, login automático, período invertido, normalização do valor, causa da falha de rede, limpeza da sessão) entra com teste antes do código, em `commonTest`. Testes de UI no simulador cobrem SC-001, FR-026a e os componentes novos de `ios-ui` (`FreshnessNotice`, `TwoPaneLayout`, `PeriodPickerDialog`, `PrivacyCover`). Contraste medido por teste. CI falha com teste falhando. | PASS |
| **V. Simplicidade** | Sem Material 3 Adaptive alpha (painéis são um `Row` de duas colunas), sem Cupertino, sem DI, sem banco, sem persistência, sem SwiftUI além de um `UIViewController` de 10 linhas, sem quarto build. Cada dependência além do mínimo está em Complexity Tracking. | PASS com justificativas |
| **VI. Agnosticismo Tecnológico** | Todas as escolhas estão neste plano, em research.md e no ADR 0008; a Constitution não muda. | PASS |
| **Engineering Standards** | Isolamento entre tenants: o token da sessão é o único identificador, e `SessionScope` apaga todo dado do cliente ao sair ou expirar (US5 cenário 6, SC-006). Semântica HTTP: inalterada (consumo dos verbos da 001). Padronização: ktlint 1.8.0 + compose-rules 0.6.10 + detekt 2.0.0-alpha.7 nos módulos novos com a configuração existente do `frontend`, obrigatórios no CI (job Ubuntu e job macOS). | PASS |

**Reavaliação pós-design (Fase 1)**: o modelo em memória, o quickstart e a pesquisa não
introduziram violação. Acréscimos em relação à entrada do plano: cobertura de privacidade na captura
do seletor de apps (R-14) e configuração do `NSURLSession` sem cache (R-13), ambos exigidos por
SC-006; retirada do Material 3 Adaptive alpha (R-04), que reduz complexidade. Resultado: **PASS**.

## Project Structure

### Documentation (this feature)

```text
specs/002-ios-app/
├── plan.md              # Este arquivo
├── research.md          # Fase 0: R-01 a R-18, versões e decisões derivadas
├── data-model.md        # Fase 1: sessão, cache somente leitura, pedido pendente, conectividade (só memória)
├── quickstart.md        # Fase 1: API, Xcode, simulador, aparelho, testes, acessibilidade, SC-006
├── checklists/requirements.md
└── tasks.md             # Fase 2 (/speckit-tasks; não é criado por /speckit-plan)
```

Não há `contracts/` nesta feature: o contrato é o da 001
([openapi.yaml](../001-bitcoin-investment-platform/contracts/openapi.yaml),
[errors.md](../001-bitcoin-investment-platform/contracts/errors.md)), inalterado (FR-002).

### Source Code (repository root)

```text
/
├── shared/                                   # + alvos iosArm64 e iosSimulatorArm64
│   ├── build.gradle.kts                      # iosArm64(); iosSimulatorArm64()
│   ├── gradle.properties                     # kotlin.native.ignoreDisabledTargets=true
│   └── src/iosMain/kotlin/com/bitcoins/shared/formatting/TimeZoneInit.kt   # actual = Unit (R-17)
│
├── frontend/                                 # build Gradle autônomo (inalterado: includeBuild("../shared"))
│   ├── settings.gradle.kts                   # include("core", "data", "state", "ui", "app", "ios-ui", "ios-app")
│   ├── build.gradle.kts                      # alvos por módulo: wasmJs {core,data,state,ui,app}; ios {core,data,state,ios-ui,ios-app}
│   ├── gradle.properties                     # kotlin.native.ignoreDisabledTargets=true
│   ├── gradle/libs.versions.toml             # + navigation-suite, adaptive, navigationevent-compose,
│   │                                         #   lifecycle-runtime-compose, ktor-client-darwin
│   ├── core/                                 # tema claro E escuro, componentes comuns, gráfico, valores falados
│   │   └── src/
│   │       ├── commonMain/kotlin/.../core/
│   │       │   ├── theme/Theme.kt            # BitcoinsTheme(darkTheme); darkColorScheme; BitcoinsExtraColors (R-08)
│   │       │   ├── components/LabeledValue.kt # movido de ui/PageLayout (R-08); arquivo próprio pelo limite de funções do detekt
│   │       │   ├── components/DotChart.kt    # QuoteDotChart movido de ui/quotation (R-08) com tipo de entrada próprio (DotChartData): core não conhece state
│   │       │   └── accessibility/SpokenValues.kt # números por extenso pt-BR (R-06)
│   │       └── commonTest/kotlin/.../core/
│   │           ├── theme/ContrastTest.kt     # WCAG 4,5:1 e 3:1 nos dois esquemas (SC-008)
│   │           └── accessibility/SpokenValuesTest.kt
│   ├── data/
│   │   └── src/
│   │       ├── commonMain/kotlin/.../data/
│   │       │   ├── ApiClient.kt              # + baseUrl, networkAvailable, HttpTimeout (R-09)
│   │       │   └── ApiResult.kt              # NetworkFailure(cause: NetworkFailureCause)
│   │       ├── iosMain/kotlin/.../data/DarwinApiClient.kt   # Darwin sem cache em disco (R-13)
│   │       └── commonTest/                   # + causa OFFLINE × PLATFORM_UNAVAILABLE, tempo esgotado
│   ├── state/
│   │   └── src/
│   │       ├── commonMain/kotlin/.../state/
│   │       │   ├── session/InMemorySessionStorage.kt, SessionScope.kt, SessionExpiryWatcher.kt
│   │       │   ├── cache/ReadCache.kt, Freshness.kt
│   │       │   ├── platform/Connectivity.kt, AppLifecycle.kt, RefreshTriggers.kt, RefreshReason.kt   # portas e gatilhos
│   │       │   ├── AmountEntry.kt            # normalização do valor digitado (R-11 D-9)
│   │       │   ├── identity/RegisterViewModel.kt   # + login automático (D-7)
│   │       │   ├── account/StatementViewModel.kt   # + período invertido local, appendNextPage (D-8, D-14)
│   │       │   └── (demais ViewModels)       # + ReadCache e freshness (D-2)
│   │       └── commonTest/                   # testes de cada comportamento acima
│   ├── ui/                                   # telas web: só wasmJs; QuoteDotChart passa a vir de core
│   ├── app/                                  # web: só wasmJs; inalterado exceto imports
│   ├── ios-ui/                               # NOVO, só iOS; código em commonMain
│   │   ├── build.gradle.kts                  # core, state, navigation-compose, navigation-suite, adaptive,
│   │   │                                     # navigationevent-compose, lifecycle-*-compose; ui-test em commonTest
│   │   └── src/
│   │       ├── commonMain/kotlin/.../iosui/
│   │       │   ├── BitcoinsApp.kt            # NavHost, 4 abas (NavigationSuiteScaffold), FollowSession
│   │       │   ├── Routes.kt                 # rotas @Serializable: HomeTab, PositionTab, StatementTab, QuotesTab,
│   │       │   │                             # Deposit, Purchase, Sale, InvestmentDetail, EntryDetail, Login, Register
│   │       │   ├── shell/TabsShell.kt        # suíte de navegação, operationInFlight, nome do cliente, Sair
│   │       │   ├── shell/TwoPaneLayout.kt    # lista e detalhe no iPad (R-04)
│   │       │   ├── common/FreshnessNotice.kt, SubmittingIndicator.kt, ConfirmationSheet.kt,
│   │       │   │          CurrencyField.kt, SpokenText.kt, RefreshOnTriggers.kt,
│   │       │   │          OperationScaffold.kt,   # fluxo comum de depósito, compra e venda (data-model.md §5)
│   │       │   │          PrivacyCover.kt          # cobertura na captura do seletor (R-14); aqui para ser testável
│   │       │   ├── identity/LoginScreen.kt, RegisterScreen.kt
│   │       │   ├── home/HomeScreen.kt        # saldo, cotação, volume, Depositar, Comprar, Sair; PullToRefreshBox
│   │       │   ├── account/DepositScreen.kt, StatementScreen.kt, EntryDetail.kt, PeriodPickerDialog.kt
│   │       │   ├── trading/PositionScreen.kt, InvestmentDetail.kt, PurchaseScreen.kt, SaleScreen.kt
│   │       │   └── quotation/QuotesScreen.kt, QuoteSummary.kt   # QuoteDotChart (core) + resumo falado + lista acessível
│   │       └── commonTest/kotlin/.../iosui/
│   │           ├── FakeApis.kt               # APIs falsas em memória para os testes de UI
│   │           ├── Sc001FlowTest.kt          # runComposeUiTest (R-07); criado em US2, estendido em US3 e US4
│   │           ├── ExitBlockedWhileSubmittingTest.kt
│   │           ├── common/FreshnessNoticeTest.kt, PrivacyCoverTest.kt
│   │           ├── account/PeriodPickerDialogTest.kt
│   │           ├── shell/TwoPaneLayoutTest.kt
│   │           └── quotation/QuoteSummaryTest.kt
│   ├── ios-app/                              # NOVO, só iOS; framework estático BitcoinsApp
│   │   ├── build.gradle.kts                  # binaries.framework { baseName = "BitcoinsApp"; isStatic = true }
│   │   └── src/iosMain/kotlin/.../iosapp/
│   │       ├── MainViewController.kt         # ComposeUIViewController { BitcoinsTheme { BitcoinsApp(deps) } }
│   │       ├── IosAppDependencies.kt         # composição manual: SessionStore, ReadCache, PendingRequests, APIs
│   │       ├── AppConfig.kt                  # ApiBaseUrl de NSBundle (R-10)
│   │       ├── NetworkPathConnectivity.kt    # nw_path_monitor (R-09)
│   │       └── UiApplicationLifecycle.kt     # NSNotificationCenter (R-11 D-5); alimenta PrivacyCover (ios-ui)
│   └── iosApp/                               # NOVO: projeto Xcode
│       ├── iosApp.xcodeproj/project.pbxproj  # Run Script embedAndSign, ENABLE_USER_SCRIPT_SANDBOXING=NO (R-03)
│       ├── iosApp/iOSApp.swift, ContentView.swift   # UIViewControllerRepresentable → MainViewController()
│       ├── iosApp/Info.plist                 # ApiBaseUrl=$(API_BASE_URL); #if DEBUG ATS local (R-10); orientações
│       ├── iosApp/Assets.xcassets            # ícone e cor de lançamento
│       └── Configuration/Debug.xcconfig, Release.xcconfig, Local.xcconfig.example   # Local.xcconfig no .gitignore
│
├── .github/workflows/frontend.yml            # + job ios em macos-latest (R-12)
├── .gitignore                                # + Local.xcconfig, xcuserdata/, DerivedData/
├── docs/adr/0008-ios-dentro-do-build-frontend-com-material-3.md   # criado neste plano
└── README.md                                 # + seção "Aplicativo iOS (macOS)" apontando para o quickstart
```

**Structure Decision**: o iOS entra no build `frontend` existente (ADR 0008; research.md R-15), com
alvos declarados por módulo no `build.gradle.kts` raiz: `wasmJs` em `core`, `data`, `state`, `ui` e
`app`; `iosArm64` e `iosSimulatorArm64` em `core`, `data`, `state`, `ios-ui` e `ios-app`. Não há
`iosX64` (R-01). `ios-ui` mantém o código em `commonMain` com alvos só iOS, como os demais módulos,
para não impedir outros alvos; `ios-app` é só `iosMain`, porque é a borda com UIKit. O projeto Xcode
em `frontend/iosApp` segue o layout do template oficial KMP. `/shared` ganha os alvos iOS e um
`iosMain` mínimo.

## Dependências entre módulos

```text
iosApp (Xcode) ──▶ ios-app ──▶ ios-ui ──▶ state ──▶ data ──▶ shared
                      │           └────▶ core
                      └─ (único que conhece todos; composição, UIKit, Network.framework)

app (web) ──▶ ui ──▶ state, core          (inalterado; ui importa QuoteDotChart de core)
```

- `state` define as portas `Connectivity` e `AppLifecycle`; `ios-app` as implementa. `ios-ui` só
  recebe os `StateFlow`/`Flow` das portas via parâmetros.
- `ios-ui` não importa `platform.*`, com uma exceção registrada em Complexity Tracking:
  `NSLocale` em `account/PeriodPickerDialog.kt`, para fixar o calendário em pt-BR (T113); `state`,
  `data` e `core` não têm código em `iosMain` além de `DarwinApiClient.kt` em `data`.
- A composição é manual em `AppDependencies.kt`, espelhando `Main.kt` da web.

## Arquitetura do aplicativo

### Sessão, cache e limpeza (FR-016 a FR-020)

`SessionStore` sobre `InMemorySessionStorage`; `ReadCache` para a cópia local; `SessionScope`
apaga os dois em `Anonymous`/`Expired`; `SessionExpiryWatcher` encerra no instante de `expiresAt` e
ao voltar ao primeiro plano; a recusa `UNAUTHENTICATED` continua chamando `SessionStore.expire()`
pelo `ApiClient`. Detalhes em [data-model.md](./data-model.md), seções 1, 2 e 4.

### Rede e modo somente leitura (FR-021 a FR-024)

`NetworkPathConnectivity` alimenta `Connectivity.online`; `ApiClient` recebe `networkAvailable =
{ connectivity.online.value }` e distingue `OFFLINE` de `PLATFORM_UNAVAILABLE`; os ViewModels de
consulta expõem `freshness`; as telas mostram `FreshnessNotice` ("possivelmente defasado, obtido em
…", com a causa) e, sem cache, "não há dados disponíveis sem rede". `RefreshTriggers` dispara
`refresh()` da tela visível ao voltar ao primeiro plano e ao recuperar a rede. Depositar, Comprar e
Vender conferem `online` no toque em Avançar, antes da folha (FR-008a, FR-021).

### Operações e idempotência (FR-008a, FR-025, FR-026, FR-026a)

Tela de operação → `CurrencyField` (teclado decimal, `AmountEntry.normalize`) → Avançar →
`ConfirmationSheet` (`ModalBottomSheet`: "Depositar R$ 1.000,00", Confirmar/Cancelar) → Confirmar
chama `viewModel.submit()`, que gera ou reaproveita a chave via `PendingRequests` e envia. Durante
`submitting`: `SubmittingIndicator` com `liveRegion`, `NavigationBackHandler(isBackEnabled = true)`
e abas desabilitadas. Resposta: `Confirmed`/`Refused`/`Unconfirmed` (este com "Tentar de novo" com
a mesma chave e "Conferir extrato"). Fluxo completo em data-model.md, seção 5.

### Navegação (FR-006, FR-006a, FR-007)

`NavigationSuiteScaffold` com quatro abas (Início, Posição, Extrato, Cotações) e um `NavHost` com
as transições padrão do iOS; destinos de operação e de detalhe empilhados na aba de origem; estado
de cada aba preservado (`saveState`/`restoreState`). `FollowSession` (como na web) leva ao Início ao
entrar e ao login ao sair ou expirar, limpando o histórico; é o único ponto que navega para o login e
leva `Expired.notice` (data-model.md §1.1) consigo. No iPad (largura expandida),
`TwoPaneLayout` mostra lista e detalhe lado a lado em Posição e Extrato; a barra de navegação vira
lateral. Detalhes em research.md R-04 e R-05.

### Telas (`ios-ui`), uma por funcionalidade (FR-001)

| Tela | ViewModel (reaproveitado) | Padrões iOS usados |
|---|---|---|
| Login | `LoginViewModel` | teclado de email, campo de senha com revelar, aviso de sessão expirada |
| Cadastro | `RegisterViewModel` (+ login automático) | idem; após sucesso vai direto ao Início |
| Início | `HomeViewModel` | `PullToRefreshBox`; cartões de saldo, cotação (data e hora, aviso `stale`), volume; ações Depositar, Comprar, Sair (sem confirmação, como na web) |
| Depósito / Compra / Venda | `DepositViewModel`, `PurchaseViewModel`, `SaleViewModel` | `CurrencyField`, `ConfirmationSheet`, `SubmittingIndicator`, resultado em cartão, "Tentar de novo" |
| Posição (+ detalhe) | `PositionViewModel` | `PullToRefreshBox`, `LazyColumn`, variação com sinal e ícone, aviso de cotação defasada; detalhe com ação Vender; `TwoPaneLayout` no iPad |
| Extrato (+ detalhe) | `StatementViewModel` | `DatePickerDialog` com `DateRangePicker`, botão "Últimos 90 dias", rolagem infinita, total de movimentações, detalhe com investimento de origem |
| Cotações | `QuoteHistoryViewModel` | `QuoteDotChart` (de `core`) com resumo falado e lista acessível ponto a ponto; `PullToRefreshBox` |

### Aparência e acessibilidade (FR-012 a FR-015)

`BitcoinsTheme(darkTheme = isSystemInDarkTheme())` com o esquema escuro em `core`, validado por
`ContrastTest`; `SpokenValues` nos `contentDescription` de todo valor; `liveRegion` em avisos,
erros e no indicador de envio; sinal e ícone além da cor; `Text` sem truncamento nos valores e
`FlowRow` nos botões para o maior Dynamic Type. Procedimento manual no quickstart, seção 9.

### Configuração e segurança do aparelho

Endereço da API por `xcconfig` → `Info.plist` → `NSBundle` (R-10); ATS local só em Debug;
`NSURLSession` sem cache, cookies ou credenciais em disco (R-13); cobertura de privacidade na
captura do seletor (R-14); nenhuma capability, nenhum `NSUserDefaults`, nenhum Keychain.

## Infraestrutura e CI/CD

- **frontend.yml**: job `build` (Ubuntu, inalterado: alinhamento de versões, ktlint + detekt,
  `check` com `wasmJsNodeTest`, `assemble`) e novo job `ios` (`macos-latest`, Xcode 26.3, JDK 25):
  ktlint + detekt, `iosSimulatorArm64Test` de `core`, `data`, `state` e `ios-ui` com `--device "iPhone 17"`,
  `linkDebugFrameworkIosSimulatorArm64` e `xcodebuild build` para simulador sem assinatura (R-12).
  O job `image` (Docker da web) não muda.
- **shared.yml** e **backend.yml**: inalterados; os alvos iOS de `/shared` são ignorados em Linux
  (`kotlin.native.ignoreDisabledTargets=true`) e compilados pelo job `ios` do frontend, que já
  inclui `/shared` por composite build.
- **check-version-alignment.sh**: inalterado; nenhuma chave de versão nova é compartilhada entre
  builds.
- **README.md**: nova seção "Aplicativo iOS (macOS)" com pré-requisitos e link para o quickstart.
- **ADRs**: [0008](../../docs/adr/0008-ios-dentro-do-build-frontend-com-material-3.md) criado neste
  plano (estrutura iOS no build `frontend` e Material 3 sem biblioteca de estilo iOS).

## Estratégia de testes (Constitution IV)

| Camada | Tipo | Onde roda | O que cobre |
|---|---|---|---|
| `/shared` | `commonTest` | `jvmTest`, `wasmJsNodeTest`, `iosSimulatorArm64Test` (CI) | formatação e fuso `America/Sao_Paulo` no Kotlin/Native (FR-004) |
| `data` | `commonTest` com `ktor-client-mock` | `wasmJsNodeTest`, `iosSimulatorArm64Test` | `baseUrl` absoluta; causa `OFFLINE` × `PLATFORM_UNAVAILABLE`; tempo esgotado; `UNAUTHENTICATED` → `expire()`; cabeçalho `Idempotency-Key` |
| `state` | `commonTest` com coroutines-test e Turbine | idem | `InMemorySessionStorage`; `ReadCache` e `freshness` por ViewModel; `SessionScope` apaga tudo; `SessionExpiryWatcher` (tempo virtual e primeiro plano); `RefreshTriggers`; login automático e sua falha; período invertido local; `AmountEntry`; chave mantida em resposta inconclusiva e nova após conclusão |
| `core` | `commonTest` | `iosSimulatorArm64Test` (CI; o teste Wasm de `core` continua desabilitado) | `ContrastTest` dos dois esquemas (SC-008); `SpokenValues` (FR-014) |
| `ios-ui` | `compose ui-test` | `iosSimulatorArm64Test` (CI, Mac Apple Silicon) | `Sc001FlowTest`; `ExitBlockedWhileSubmittingTest` (FR-026a); `QuoteSummaryTest`; `FreshnessNoticeTest`, `TwoPaneLayoutTest`, `PeriodPickerDialogTest`, `PrivacyCoverTest` (componentes novos) |
| `ios-app` | compilação | `linkDebugFramework*` (CI e local) | o framework linca com os adaptadores; sem teste unitário (interop e UIKit) |
| Manual (quickstart) | procedimento reproduzível | aparelho (Intel) ou simulador (Apple Silicon/CI) | seções 7 a 9: SC-001 a SC-009, VoiceOver, Dynamic Type, contraste, inspeção do contêiner |

Ordem: teste em `commonTest` antes de cada comportamento novo em `state` e `data`; os dois testes
de UI antes das telas de operação e da moldura de abas; `ContrastTest` antes do esquema escuro.

## Complexity Tracking

Itens além do mínimo, com a necessidade concreta (Constitution V).

| Item | Necessidade concreta | Alternativa mais simples rejeitada porque |
|---|---|---|
| `material3-adaptive-navigation-suite` 1.13.0 (+ `adaptive` 1.2.0, `window-core`) | FR-006a e FR-007: quatro abas como barra inferior no iPhone e barra lateral no iPad, trocando pela classe de largura. É a implementação de referência do Material 3 para isso, versionada junto com o `material3`, não experimental. | `NavigationBar`/`NavigationRail` com cálculo próprio de largura reimplementaria a troca e o `WindowSizeClass`; `adaptive-layout`/`adaptive-navigation` 1.4.0-alpha01 (proposta inicial) foram rejeitados: alpha, opt-in experimental, voltar preditivo só no Android (research.md R-04). |
| `navigationevent-compose` 1.1.0 | FR-026a: impedir voltar e o gesto durante o envio. `enableBackGesture` não existe mais; `ui-backhandler` está depreciado. | Sem handler, o gesto do `NavHost` sai da tela com o pedido em voo. |
| `lifecycle-runtime-compose` 2.11.0 | Coletar `RefreshTriggers` e `freshness` com o ciclo de vida do destino visível (`collectAsStateWithLifecycle`), evitando `refresh()` em abas fora da tela. | `collectAsState` puro dispararia atualizações em telas não visíveis, contrariando FR-011a. |
| `ReadCache` separado dos ViewModels | FR-020/FR-022: a cópia local precisa de `fetchedAt`, de limpeza única ao sair (FR-019) e de independência do escopo dos ViewModels na navegação por abas. | Guardar só no estado de cada ViewModel perde a data de obtenção, espalha a limpeza por nove classes e depende de como o `NavHost` retém `ViewModelStore`. |
| `SpokenValues` (números por extenso) | FR-014 e US6 cenário 4: valores anunciados com significado, em português, independentemente do idioma do aparelho (FR-004). | Deixar o VoiceOver ler `R$ 1.234,56` depende da voz e da região do aparelho e lê dígitos soltos em outros idiomas. |
| Cobertura de privacidade na captura (R-14) | SC-006 e FR-019: a captura do seletor de apps fica no contêiner do app e mostraria saldo e posição após o "Sair". | Aceitar a captura falha na inspeção do contêiner exigida por SC-006. |
| Job de CI em runner macOS (R-12) | Única forma de rodar `iosSimulatorArm64Test` e os testes de UI do simulador: o Mac de desenvolvimento é Intel e o Compose 1.13.0 não publica `iosX64`. | Verificação só local é impossível neste hardware; sem o job, os testes iOS nunca rodariam. |
| Módulos `ios-ui` e `ios-app` separados | `ios-ui` é testável no simulador sem UIKit nem Network.framework; `ios-app` isola a composição e o interop (Constitution I). | Um módulo só misturaria telas e interop, e os testes de UI arrastariam `platform.*`. |
| detekt em versão alpha | Herdado do `frontend` (ADR 0006); os módulos novos usam a mesma configuração. | Idem ADR 0006. |
| Exceção à fronteira de `ios-ui`: `import platform.Foundation.NSLocale` em `account/PeriodPickerDialog.kt` (T113) | FR-004: o calendário do seletor de período precisa ficar em pt-BR mesmo com o aparelho em outro idioma (CMP-7870). O `DatePickerState` só aceita `CalendarLocale`, que no iOS é `NSLocale`, e o Compose não tem API pública que o produza a partir de uma tag de idioma (`Locale.platformLocale` é `internal`). É a única importação de `platform.*` em `ios-ui`: uma linha, um tipo de valor do Foundation, sem UIKit nem Network.framework (research.md R-06). | Injetar o `CalendarLocale` a partir de `ios-app` (campo em `IosUiDependencies` ou `CompositionLocal`) mudaria as dependências de todas as telas por um único seletor, e o `PeriodPickerDialogTest`, em `ios-ui`, continuaria importando `NSLocale` para fornecer o pt-BR; deixar o locale do aparelho mostraria o mês em inglês (FR-004). |

## Fases

- **Fase 0 (concluída)**: [research.md](./research.md), R-01 a R-18.
- **Fase 1 (concluída)**: [data-model.md](./data-model.md), [quickstart.md](./quickstart.md),
  [ADR 0008](../../docs/adr/0008-ios-dentro-do-build-frontend-com-material-3.md). Sem `contracts/`
  (os da 001 valem inalterados).
- **Fase 2**: `/speckit-tasks` gera `tasks.md`. Ordem sugerida: alvos iOS em `/shared`, `core`,
  `data`, `state` e verificação de compilação no CI → mudanças de `data` e `state` com testes →
  `core` (esquema escuro, valores falados, gráfico movido de `ui`) → `ios-app` e projeto Xcode com tela de login →
  telas por user story (US1, US2, US3, US4, US5, US6) → testes de UI → quickstart executado no
  aparelho e no CI.
