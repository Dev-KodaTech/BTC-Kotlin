# Research: Aplicativo iOS da Plataforma Bitcoins

**Feature**: `002-ios-app` | **Date**: 2026-12-08 | **Plan**: [plan.md](./plan.md)

Todas as versões e fatos abaixo foram lidos em 2026-12-08 em fonte primária (Maven Central,
metadados Gradle `.module`, GitHub Releases, código-fonte do Compose Multiplatform na tag `v1.13.0`,
documentação oficial da JetBrains, do Kotlin e da Apple, imagens dos runners do GitHub Actions) ou
verificados na máquina de desenvolvimento. Nenhum veio de memória. O que não pôde ser confirmado
em fonte primária está marcado como **A VERIFICAR** e vira tarefa de verificação no início da
implementação. Não há NEEDS CLARIFICATION em aberto.

## Pontos de atenção (ler primeiro)

1. **O Mac de desenvolvimento é Intel (Core i9-9880H, `uname -m` = x86_64) e o Compose
   Multiplatform 1.13.0 não publica o alvo `iosX64`** (R-01). O alvo foi removido na 1.11.0, e as
   bibliotecas `lifecycle`, `navigation` e `ui-test` seguiram. Consequência direta: **neste Mac o
   aplicativo não roda no simulador iOS**; roda no aparelho físico (`iosArm64`), que FR-028 já
   prevê. Simulador, testes de UI Compose e testes nativos `iosSimulatorArm64Test` ficam no job de
   CI em runner macOS Apple Silicon (R-12) ou em qualquer Mac Apple Silicon. Localmente, os testes
   de `commonTest` continuam rodando em `wasmJsNodeTest`, como hoje.
2. **Material 3 Adaptive 1.4.0-alpha01 não é adotado** (R-04). A barra adaptativa vem de
   `material3-adaptive-navigation-suite` **1.13.0** (mesma linha de versão do Material 3, não
   alpha), que traz `adaptive` 1.2.0 estável. Os painéis lista e detalhe do iPad são um layout
   próprio de duas colunas: `ListDetailPaneScaffold` exigiria dois artefatos alpha, opt-in
   experimental e um `NavigableListDetailPaneScaffold` que só existe no Android.
3. **`enableBackGesture` não existe mais** no `ComposeUIViewController` da 1.13.0, embora a
   documentação ainda o cite (R-05). O bloqueio de saída (FR-026a) usa `NavigationBackHandler` de
   `navigationevent-compose` 1.1.0.
4. **`NSURLSession` grava cache de respostas em disco por padrão** (R-13). Sem configuração, saldo
   e extrato em JSON ficariam em `Library/Caches/*/Cache.db`, violando FR-020 e SC-006. O motor
   Darwin é configurado sem cache, cookies e credenciais em disco.

---

## R-01. Alvos Kotlin/Native, Mac Intel e simulador

**Decision**: alvos `iosArm64` e `iosSimulatorArm64` em `/shared`, `core`, `data`, `state`,
`ios-ui` e `ios-app`. **Nenhum `iosX64`.** No Mac Intel, o desenvolvimento roda no aparelho
físico; simulador e testes nativos rodam no CI (R-12) ou em Mac Apple Silicon. Localmente, os
testes de `commonTest` de `data` e `state` rodam em `wasmJsNodeTest`, como já ocorre.

**Fatos levantados**:

| Fato | Evidência |
|---|---|
| A máquina é Intel: `machdep.cpu.brand_string` = Intel Core i9-9880H; `uname -m` = x86_64; macOS 15.8.1; Xcode 26.3 (17C529); runtime iOS 26.3 instalado | verificado localmente |
| O simulador iOS em Mac Intel é x86_64 e exige o alvo `iosX64`; `iosSimulatorArm64` é "Apple iOS simulator 15.0 and later on Apple Silicon platforms" | https://kotlinlang.org/docs/native-target-support.html |
| `iosX64` é Tier 3 no Kotlin 2.4.21 (não depreciado), e o host "macOS on Intel chips (x86_64)" compila qualquer alvo suportado, inclusive `iosArm64`; a distribuição `kotlin-native-prebuilt-2.4.21-macos-x86_64.tar.gz` existe | mesma página, seção Hosts; https://github.com/JetBrains/kotlin/releases/tag/v2.4.21 |
| Testes nativos só rodam no host nativo do alvo: "you can run `macosArm64` and `iosArm64` tests only on the macOS ARM64 host" | mesma página |
| Compose Multiplatform removeu `iosX64` e `macosX64` na 1.11.0 ("no longer supports Apple x86_64 targets, since Kotlin deprecated them", issue #5514). Metadados em Maven Central: `org.jetbrains.compose.ui:ui` 1.10.0 publica `ios_x64`; 1.11.0, 1.12.0 e 1.13.0 publicam só `ios_arm64`, `ios_simulator_arm64`, `macos_arm64` | https://kotlinlang.org/docs/multiplatform/whats-new-compose-111.html ; `.module` de `ui`, `foundation`, `material3`, `components-resources`, `ui-test` 1.13.0 |
| Também sem `ios_x64`: `lifecycle-viewmodel` e `lifecycle-runtime-compose` 2.11.0, `navigation-compose` 2.10.0, `navigationevent-compose` 1.1.0, `ui-backhandler` 1.13.0, `material3-adaptive-navigation-suite` 1.13.0, `adaptive*` 1.3.0 e 1.4.0-alpha01 | `.module` em https://repo1.maven.org/maven2/org/jetbrains/ |
| Com `ios_x64`: `kotlinx-coroutines-core` 1.11.0, `kotlinx-serialization-json` 1.13.0, `kotlinx-datetime` 0.8.0, `ktor-client-core/darwin/mock` 3.6.2, `turbine` 1.2.1, `window-core` 1.5.1 | idem |
| Xcode 26.3 instala em "macOS Sequoia 15.6 – macOS Tahoe 26.x"; 26.4.1+ exige Tahoe; o Xcode 27 "will only install and run on Apple silicon Macs" | https://developer.apple.com/support/xcode/ ; https://developer.apple.com/documentation/xcode-release-notes/xcode-27-release-notes |

**Rationale**: declarar `iosX64` falharia na resolução de dependências em todo módulo Compose e em
`state` (lifecycle). Rodar no aparelho é previsto por FR-028 e é o único caminho de execução local
neste hardware com a stack fixada. A alternativa de ficar na última versão com `iosX64`
(Compose 1.10.0) divergiria da web, perderia as correções de Dynamic Type e de navegação iOS da
1.13.0 e seria um beco sem saída (o alvo não volta).

**Alternatives considered**: Compose Multiplatform 1.10.0 só no iOS (divergência proibida pela
entrada do plano); Mac Apple Silicon ou runner remoto como máquina de desenvolvimento (fora do
alcance do plano; o CI cobre a parte do simulador); abandonar Compose no iOS por SwiftUI (duas
interfaces para manter).

## R-02. Versão mínima do iOS

**Decision**: `IPHONEOS_DEPLOYMENT_TARGET = 17.0`.

**Rationale**:

- O Kotlin/Native 2.4.x tem mínimo padrão iOS 15.0 ("the default minimum supported versions of
  Apple targets are: For iOS and tvOS, 15.0"); o Compose Multiplatform declara iOS 14; o template
  oficial KMP usa 15.3. Nada na stack exige mais que 15.
- FR-028 exige rodar no aparelho do desenvolvedor, o que requer **Modo Desenvolvedor**, existente a
  partir do iOS 16; abaixo disso não há como testar.
- A partir do iOS 17 a ATS passou a bloquear endereços IP por padrão e documenta
  `NSAllowsLocalNetworking` como a exceção para "unqualified domains, .local domains, and IP
  addresses" (R-10). Fixar 17 torna a configuração de rede local uma só.
- iOS 17 cobre todos os iPhones desde o XS/XR (2018) e os iPads desde 2018/2019; iOS 26 cobre do
  iPhone 11 em diante. Em 7 de junho de 2026, 79% dos iPhones e 68% dos iPads já estavam no iOS 26.
  Nenhum recurso de acessibilidade exigido (VoiceOver, Dynamic Type, aparência escura) depende de
  versão acima de 17.
- Nenhum recurso exclusivo do iOS 18 ou 26 é usado; subir o mínimo só reduziria aparelhos sem
  ganho.

**Alternatives considered**: 15.0/15.3 (mínimo do Kotlin e do template; perde a garantia de Modo
Desenvolvedor e a regra única de ATS); 18.0 ou 26.0 (exclui aparelhos sem necessidade).

Fontes: https://kotlinlang.org/docs/native-target-support.html ·
https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html ·
https://developer.apple.com/documentation/xcode/enabling-developer-mode-on-a-device ·
https://developer.apple.com/documentation/security/preventing-insecure-network-connections ·
https://support.apple.com/guide/iphone/iphone-models-compatible-with-ios-26-iphe3fa5df43/26/ios/26 ·
https://developer.apple.com/support/app-store/

## R-03. Integração direta com o Xcode (`embedAndSignAppleFrameworkForXcode`)

**Decision**: módulo `ios-app` declara, para `iosArm64` e `iosSimulatorArm64`,
`binaries.framework { baseName = "BitcoinsApp"; isStatic = true }`. O projeto
`frontend/iosApp/iosApp.xcodeproj` tem uma fase Run Script **antes de Compile Sources**, com
"Based on dependency analysis" desmarcado:

```sh
if [ "YES" = "$OVERRIDE_KOTLIN_BUILD_IDE_SUPPORTED" ]; then
  echo "Skipping Gradle build task invocation due to OVERRIDE_KOTLIN_BUILD_IDE_SUPPORTED environment variable set to \"YES\""
  exit 0
fi
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home)}"
cd "$SRCROOT/.."
./gradlew :ios-app:embedAndSignAppleFrameworkForXcode
```

Build settings: `ENABLE_USER_SCRIPT_SANDBOXING = NO` (obrigatório para o script chamar o Gradle),
`FRAMEWORK_SEARCH_PATHS = $(inherited) $(SRCROOT)/../ios-app/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)`,
`IPHONEOS_DEPLOYMENT_TARGET = 17.0`, `TARGETED_DEVICE_FAMILY = 1,2`. O tipo de build do framework
segue `CONFIGURATION` (Debug/Release). O `project.pbxproj` é escrito a partir do template oficial
KMP-App-Template, com nomes adaptados. **A VERIFICAR** na primeira tarefa do `ios-app`: abrir no
Xcode 26.3 e aceitar a atualização de formato do projeto, se oferecida.

**Resultado da verificação (T049, 2026-12-09)**: o `project.pbxproj` foi escrito no layout do
template (grupos clássicos, `objectVersion = 56`). O `xcodebuild` do Xcode 26.3 lista target,
configurações e scheme e compila, sem conversão de formato, para aparelho
(`generic/platform=iOS`) e para simulador (`generic/platform=iOS Simulator`), ambos com
`CODE_SIGNING_ALLOWED=NO` no Mac Intel. Se a interface do Xcode oferecer "Update to recommended
settings" ao abrir o projeto, a atualização pode ser aceita. Dois ajustes em relação ao script e às
settings acima: (1) o Xcode não carrega o perfil do shell e, no Mac de desenvolvimento, o JDK é o
`openjdk@21` do Homebrew, que `/usr/libexec/java_home` não encontra; o script procura então
`openjdk@25`, `openjdk@21` e `openjdk` em `/opt/homebrew/opt` e `/usr/local/opt` e falha com
mensagem explícita se nada existir; (2) `EXCLUDED_ARCHS[sdk=iphonesimulator*] = x86_64`, porque o
build genérico de simulador inclui `x86_64` e não há `iosX64` (R-01). `OTHER_LDFLAGS` recebe
`-framework BitcoinsApp`, como no template.

**Rationale**: é o fluxo documentado pela JetBrains para projetos sem CocoaPods ou SPM; framework
estático é o padrão do template e evita assinatura de framework dinâmico embutido. `JAVA_HOME` é
exportado porque o `PATH` dos scripts do Xcode não inclui o Homebrew; o Gradle precisa de um JDK
para iniciar e provisiona o JDK 25 do toolchain pelo foojay.

**Alternatives considered**: CocoaPods (dependência extra e em desuso), Swift Package Manager
(exige publicar o XCFramework), gerar o projeto com XcodeGen/Tuist (ferramenta a mais para um só
target).

Fontes: https://kotlinlang.org/docs/multiplatform/multiplatform-direct-integration.html ·
https://kotlinlang.org/docs/multiplatform/multiplatform-dsl-reference.html ·
https://github.com/Kotlin/KMP-App-Template (`shared/build.gradle.kts`, `iosApp.xcodeproj`) ·
https://developer.apple.com/documentation/xcode/build-settings-reference

## R-04. Material 3 Adaptive: disponibilidade e módulos usados

**Fatos levantados** (metadados Gradle lidos em Maven Central):

| Artefato | Versão | Alvos iOS | Observação |
|---|---|---|---|
| `org.jetbrains.compose.material3:material3` | 1.13.0 | arm64, simulatorArm64 | base Material3 1.5.0 |
| `org.jetbrains.compose.material3:material3-adaptive-navigation-suite` | **1.13.0** | arm64, simulatorArm64 | contém `NavigationSuiteScaffold` e `NavigationSuiteScaffoldDefaults.navigationSuiteType`; **não** está no grupo `adaptive`; depende de `material3:1.13.0`, `adaptive:1.2.0`, `window-core:1.4.0`; `NavigationSuiteScaffold` não é experimental |
| `org.jetbrains.compose.material3.adaptive:adaptive` | 1.2.0 (estável) / 1.4.0-alpha01 | arm64, simulatorArm64 | `currentWindowAdaptiveInfo()`, `WindowAdaptiveInfo`; `WindowSizeClass` vem de `androidx.window.core.layout` (`window-core`) |
| `org.jetbrains.compose.material3.adaptive:adaptive-layout` | 1.4.0-alpha01 | arm64, simulatorArm64 | `ListDetailPaneScaffold`, `AnimatedPane`, `ListDetailPaneScaffoldRole`; `ListDetailPaneScaffold` é `@ExperimentalMaterial3AdaptiveApi` |
| `org.jetbrains.compose.material3.adaptive:adaptive-navigation` | 1.4.0-alpha01 | arm64, simulatorArm64 | `rememberListDetailPaneScaffoldNavigator` (experimental); `NavigableListDetailPaneScaffold` e `ThreePaneScaffoldPredictiveBackHandler` existem **só em `androidMain`** |

A tabela de compatibilidade do Compose 1.13.0 lista `adaptive*:1.4.0-alpha01` ("Based on Material3
Adaptive 1.4.0-alpha03") e não publica declaração para 1.2.0 ou 1.3.0; porém o próprio
`material3-adaptive-navigation-suite:1.13.0` declara `adaptive:1.2.0` como dependência, isto é, foi
construído sobre ela.

**Decision**:

- Abas (FR-006a, FR-007): `NavigationSuiteScaffold` de
  `material3-adaptive-navigation-suite:1.13.0`, com `adaptive:1.2.0` declarado explicitamente no
  catálogo (para `currentWindowAdaptiveInfo()`); barra inferior em janela compacta (iPhone), rail
  em média e barra lateral em expandida (iPad). **A VERIFICAR** no bootstrap: se a resolução com
  `adaptive:1.2.0` falhar em tempo de compilação contra o Compose 1.13.0, subir apenas esse
  artefato para `1.4.0-alpha01` e registrar em Complexity Tracking.
  **Desfecho (T115, 2026-12-09)**: `adaptive:1.2.0` resolve e compila contra o Compose 1.13.0
  (local e no job `ios` do CI) e a troca de barra inferior/lateral funcionou no aparelho; a
  alternativa `1.4.0-alpha01` não foi necessária.
- Lista e detalhe no iPad (FR-007): composable próprio `TwoPaneLayout` em `ios-ui`: com largura
  ≥ 840 dp (classe expandida), lista à esquerda e detalhe à direita; abaixo disso, o detalhe é um
  destino empilhado na mesma aba. Usado em Posição (lista de investimentos → detalhe do investimento
  com ação Vender) e Extrato (lista → detalhe da movimentação). **Não** usa `adaptive-layout` nem
  `adaptive-navigation`.
  **Implementação (T104, 2026-12-09)**: a classe é decidida pela largura **disponível ao layout**
  (`BoxWithConstraints`, ≥ 840 dp), não pela janela (`currentWindowAdaptiveInfo()`): no iPad a barra
  lateral já descontou a sua largura, e o `TwoPaneLayoutTest` controla a largura pelo tamanho do
  layout. A lista é a mesma composição nos dois arranjos (`movableContentOf`), de modo que rolagem e
  puxar-para-atualizar sobrevivem ao giro; a seleção fica em `rememberSaveable` na tela e é limpa
  quando o item sai da lista (vendido, outro período).

**Rationale**: a suíte de navegação é estável, não experimental e versionada junto com o Material
3. Já `ListDetailPaneScaffold` exigiria dois artefatos alpha, opt-in experimental em todas as
telas que o usam e a reimplementação manual do voltar (o navegador com voltar preditivo só existe no
Android); um `Row` de duas colunas com a classe de largura resolve as duas telas em poucas linhas
(Constitution V). Sem artefato alpha, o Complexity Tracking perde uma exceção.

**Alternatives considered**: `adaptive-layout`/`adaptive-navigation` 1.4.0-alpha01 (alpha,
experimental, voltar manual); só `NavigationBar`/`NavigationRail` do Material 3 com cálculo próprio
de largura (viável, mas reimplementa o que a suíte já faz); `material3-window-size-class` (artefato
a mais só para a classe de largura, que `adaptive` já expõe).

Fontes: https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.13.0 ·
https://repo1.maven.org/maven2/org/jetbrains/compose/material3/material3-adaptive-navigation-suite/1.13.0/ ·
https://repo1.maven.org/maven2/org/jetbrains/compose/material3/adaptive/ ·
https://developer.android.com/reference/kotlin/androidx/compose/material3/adaptive/package-summary ·
https://kotlinlang.org/docs/multiplatform/compose-adaptive-layouts.html

## R-05. Navigation Compose 2.10.0 no iOS: transições, gesto de voltar e bloqueio de saída

**Fatos levantados** (documentação e código-fonte na tag `v1.13.0`):

- "By default, on iOS the back gesture triggers native-like animation of the swipe transition to
  another screen. If you customize the NavHost animation with `enterTransition` or
  `exitTransition` arguments, the default animation is not going to trigger." As transições padrão
  do iOS (`DefaultNavTransitions.ios.kt`) são deslize de 500 ms a partir da borda final, saída com
  paralaxe de um quarto da largura e véu escurecido; o pop é o inverso. A 1.12.0 as refinou e a
  1.13.0 corrigiu o pop com animações personalizadas e o progresso do gesto fora da janela.
- O gesto de voltar é um `UIScreenEdgePanGestureRecognizer` na borda inicial, habilitado apenas
  enquanto houver handlers de navegação habilitados (`IosBackNavigationEventInput.ios.kt`); o
  `NavHost` registra um handler quando pode voltar. Diálogos abertos ignoram o gesto desde a
  1.10.0-alpha03.
- `enableBackGesture` existiu em `ComposeUIViewControllerConfiguration` da 1.8.0 à 1.9.x e **não
  existe** nas tags v1.10.0 a v1.13.0; a documentação continua citando-o. A configuração atual tem
  `onFocusBehavior`, `opaque`, `enforceStrictPlistSanityCheck`, `parallelRendering`,
  `endEdgePanGestureBehavior` (Disabled/Back/Forward) e `preferredSizeReportingStrategy`.
- Handlers: `org.jetbrains.androidx.navigationevent:navigationevent-compose:1.1.0` (tabela da
  1.13.0) expõe `NavigationBackHandler(state, isBackEnabled, onBackCompleted)`; "the one that is
  composed last among all enabled handlers will be invoked". O artefato
  `org.jetbrains.compose.ui:ui-backhandler:1.13.0` (`BackHandler`, `PredictiveBackHandler`) está
  `@Deprecated("Use NavigationEventHandler instead")` e `@ExperimentalComposeUiApi`.

**Decision**:

- Um único `NavHost` (sem `enterTransition`/`exitTransition`, para manter as transições padrão do
  iOS) com quatro destinos de topo (`HomeTab`, `PositionTab`, `StatementTab`, `QuotesTab`) e os
  destinos de operação e detalhe aninhados na aba de origem (`Deposit`, `Purchase` sob Início;
  `Sale`, `InvestmentDetail` sob Posição; `EntryDetail` sob Extrato). Troca de aba com
  `popUpTo(graph.findStartDestination().id) { saveState = true }`, `launchSingleTop = true` e
  `restoreState = true`, preservando a pilha de cada aba.
- Bloqueio de saída (FR-026a): na tela de operação, `NavigationBackHandler(isBackEnabled =
  submitting) { }` consome o botão de voltar e o gesto; a moldura de abas recebe
  `operationInFlight` e ignora o toque nas abas (itens com `enabled = false`). Nenhuma configuração
  do `ComposeUIViewController` é necessária.
- `ComposeUIViewController { App() }` com a configuração padrão (`opaque = true`,
  `parallelRendering = true`).

**Rationale**: as transições e o gesto já são os do iOS por padrão na 1.13.0; a única decisão é como
inibi-los durante o envio, e o handler de navegação não depreciado é a forma suportada.

**Alternatives considered**: `ui-backhandler` (depreciado); `enableBackGesture = false` (removido);
um `NavHost` por aba (quatro controladores, estado de volta duplicado).

Fontes: https://kotlinlang.org/docs/multiplatform/compose-navigation.html ·
https://github.com/JetBrains/compose-multiplatform-core/tree/v1.13.0 (`navigation/navigation-compose/src/iosMain/.../DefaultNavTransitions.ios.kt`, `compose/ui/ui/src/iosMain/.../IosBackNavigationEventInput.ios.kt`, `ComposeContainerConfiguration.ios.kt`) ·
https://developer.android.com/reference/kotlin/androidx/navigationevent/compose/package-summary ·
https://repo1.maven.org/maven2/org/jetbrains/compose/ui/ui-backhandler/1.13.0/

## R-06. Acessibilidade iOS no Compose Multiplatform 1.13.0

**Fatos levantados**:

- **Dynamic Type**: suportado desde a 1.5.0 (`Density.fontScale`); a 1.13.0 passou a propagar a
  mudança ao vivo ("Support iOS Dynamic Type font scaling based on accessibility settings",
  CMP-10365). Sempre ligado, sem flag. A escala é **linear** (a escala não linear da HIG segue em
  aberto, CMP-738). "Bold Text" e "Reduce Motion" do sistema também são honrados na 1.13.0.
- **VoiceOver** (`Accessibility.ios.kt`): `contentDescription` → `accessibilityLabel`; `testTag` →
  `accessibilityIdentifier`; `heading()` → trait Header; `Role.Button`/`onClick` → Button;
  `Role.Tab` → Button com trait de aba; `disabled()` → NotEnabled; `stateDescription` →
  `accessibilityValue`; `error` → hint; `liveRegion` → `UIAccessibilityAnnouncementNotification` a
  cada mudança de rótulo ou valor (desde a 1.12.0, sem distinguir Polite de Assertive);
  `isTraversalGroup`/`traversalIndex` → agrupamento. Sem suporte: `collectionInfo` (CMP-8887),
  papéis Checkbox e RadioButton (CMP-9055, CMP-10804).
- **Problemas abertos relevantes**: DatePicker com entrada de texto omite informação no VoiceOver
  (CMP-8938); foco do VoiceOver após fechar diálogo (CMP-9333, CMP-11226); `BasicTextField` não é
  lido ao ser tocado (CMP-10207); formato de data do DatePicker segue o idioma do aparelho
  (CMP-7870).
- `isSystemInDarkTheme()` funciona e recompõe na mudança de aparência (correções até a 1.11);
  `LocalDensity.current.fontScale` reflete o Dynamic Type.

**Decision**:

- **Valores falados**: cada valor monetário, quantidade de bitcoin, percentual e data e hora recebe
  `contentDescription` explícito em português, gerado por `SpokenValues` (`frontend/core`, Kotlin
  puro, testado): `R$ 1.234,56` → "mil duzentos e trinta e quatro reais e cinquenta e seis
  centavos"; `-5,18%` → "menos cinco vírgula dezoito por cento"; `0,00100000 BTC` → "zero vírgula
  zero zero um bitcoin" (zeros finais omitidos na fala); `07/12/2026 14:30` → "7 de dezembro de 2026
  às 14 horas e 30 minutos". O número por extenso cobre até dez milhões (teto de FR-003 da 001).
  Isso atende FR-014 independentemente do idioma do aparelho (FR-004).
- **Avisos e erros**: os componentes `ErrorNotice` e `StaleQuoteNotice` de `core` já têm
  `liveRegion`; o aviso de defasagem e o indicador de envio ganham o mesmo tratamento. Papéis: só
  Button, Tab, Switch não é usado; nenhum Checkbox ou RadioButton na interface.
- **Variação e estados** (FR-015): sinal `+`/`−` no texto e ícone com `contentDescription`
  ("ganho"/"perda"), nunca só cor.
- **DatePicker**: usado em `DatePickerDialog` com `DateRangePicker` no modo calendário, sem o modo
  de entrada de texto (CMP-8938); as datas escolhidas são repetidas em texto na tela, lidas pelo
  VoiceOver; o botão "Últimos 90 dias" é o caminho sem seletor. **A VERIFICAR**: fixar `pt-BR` no
  seletor (`rememberDateRangePickerState(locale = …)`); se o Compose iOS seguir o idioma do aparelho
  nos rótulos internos (CMP-7870), a decisão é **não aceitar** (FR-004 não admite outro idioma):
  substituir por dois `DatePicker` em modo calendário com cabeçalhos e botões próprios em pt-BR, ou
  ocultar os rótulos internos com título próprio; o desfecho é registrado aqui (tasks T084, T115).
  **Desfecho (T084, 2026-12-09)**: adotada a alternativa de **dois `DatePicker`** em modo
  calendário ("Data inicial" e "Data final", um calendário por vez), com título, botões ("Aplicar",
  "Cancelar", "Últimos 90 dias") e as datas escolhidas em texto falado, todos próprios em pt-BR;
  `title = null`, `headline = null` e `showModeToggle = false` tiram os rótulos internos. Motivo
  decisivo, além do CMP-7870: o `DateRangePicker` não deixa escolher o fim antes do início, e a
  US4 cenário 2 pede que esse período seja recusado com a mensagem da 001 antes do envio (D-8). O
  idioma do calendário era fixado com `DatePickerState(locale = NSLocale("pt_BR"))` (no iOS o
  `CalendarLocale` é `NSLocale`); `PeriodPickerDialogTest` confere no simulador que o mês aparece em
  pt-BR e que nenhum texto em inglês ("Select", "Cancel", "OK") é exibido. Os rótulos de
  acessibilidade das setas de mês vinham do Material 3: substituídos pelo calendário próprio em
  T119 (desfecho abaixo).
- **Auditoria de FR-004 e acessibilidade (T107, 2026-12-09, revisão de código)**: textos próprios em
  pt-BR em todo componente com texto interno que o código alcança: `TopAppBar` (só o título e o
  "Voltar" próprios), `NavigationSuiteScaffold` (rótulos das abas), revelar senha ("Mostrar"/
  "Ocultar", `TextButton` próprio em `core`), `PullToRefreshBox` (o indicador não tem texto). A
  `ModalBottomSheet` da confirmação passou a `dragHandle = null`, com uma alça só visual: a alça do
  Material 3 trazia rótulo e ações ("Drag handle", "Collapse", "Dismiss") no idioma do aparelho.
  Cartões (`BitcoinsCard`) e os dois painéis do iPad são `isTraversalGroup`; o item aberto no painel
  de detalhe é anunciado como selecionado. **A VERIFICAR no aparelho em `en-US`** (T109, T115): o
  véu da folha ("Close sheet") e o título do painel ("Bottom Sheet"), sem parâmetro público para
  trocar, e as setas de mês e o seletor de ano do `DatePicker`; se forem anunciados em inglês, a
  saída é registrar a exceção em Complexity Tracking ou trocar a folha por um `AlertDialog`.
  **Desfecho (T119, 2026-12-09, leitura do código do Compose Multiplatform 1.13.0)**: no iOS, os
  textos internos do Material 3 vêm de `getString(Strings.…)`, traduzidos pelo `Locale.current`,
  que no iOS é `NSLocale.preferredLanguages` (o idioma do aparelho, `PlatformLocale.darwin.kt`); não
  há parâmetro nem `CompositionLocal` público para fixar o pt-BR. Com o aparelho em `en-US`, portanto,
  saem em inglês. O VoiceOver lê `contentDescription`, rótulos de ação e `stateDescription`, mas
  `paneTitle` não é mapeado em `Accessibility.ios.kt`: o título "Bottom Sheet" e o "Dialog" do
  `AlertDialog` não são anunciados, e o `AlertDialog` (aviso de operação não confirmada) fica. São
  anunciados em inglês o véu da `ModalBottomSheet` ("Close sheet", `contentDescription` com ação de
  toque) e, no `DatePicker`, as setas ("Change to next month", "Change to previous month"), o seletor
  de ano ("Activate to change the year", "Navigate to year …") e o dia de hoje ("Today"). Decisão,
  sem exceção (FR-004 não admite outro idioma): (a) a folha de confirmação passou a ser própria,
  sobre o `Dialog` do Compose (sem texto interno), presa à base, com véu sem semântica (tocar fora
  cancela; Cancelar é o caminho pelo VoiceOver) e sem arrastar; (b) o `DatePicker` e o
  `DatePickerDialog` deram lugar a um calendário próprio (`MonthCalendar`) num `Dialog` do Compose:
  mês por extenso no cabeçalho (anunciado a cada troca), "Mês anterior", "Próximo mês", "Ano
  anterior", "Próximo ano", dias falados por extenso ("9 de dezembro de 2026, hoje") com estado de
  selecionado e semana de domingo a sábado. Com isso sai o `NSLocale` de `ios-ui` (exceção de T113
  retirada do Complexity Tracking). `ConfirmationSheetTest` e `PeriodPickerDialogTest`
  (`assertNoMaterialEnglish`) conferem no simulador do CI, em inglês, que nenhum texto em inglês do
  Material 3 aparece nem é anunciado. A conferência com VoiceOver no aparelho em `en-US` continua no
  quickstart.
- **Medição de contraste** (SC-008): (a) teste automatizado em `core/commonTest` (executado em
  `iosSimulatorArm64Test` no CI) calcula a razão WCAG 2.x (luminância relativa) de cada par
  texto/fundo e ícone/fundo dos dois esquemas, exigindo 4,5:1 e 3:1; (b) auditoria do Accessibility
  Inspector (Audit → contraste) e seu Color Contrast Calculator em cada tela, nos dois modos,
  conforme o quickstart. A paleta escura é derivada da clara com `darkColorScheme` e ajustada até o
  teste passar.
- **Dynamic Type**: layouts com `Text` sem `maxLines = 1` nos valores, quebra antes da unidade e
  `FlowRow` para botões, de modo que `R$ 10.000.000,00` caiba no maior tamanho (SC-007); verificado
  no quickstart.

**Alternatives considered**: deixar o VoiceOver ler `R$ 1.234,56` sozinho (depende do idioma e da
voz do aparelho; viola FR-004/FR-014); biblioteca de números por extenso (nenhuma multiplataforma
estável em pt-BR; a função é pequena).

Fontes: https://kotlinlang.org/docs/multiplatform/compose-ios-accessibility.html ·
https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.13.0 ·
https://github.com/JetBrains/compose-multiplatform-core (`compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/platform/Accessibility.ios.kt`) ·
https://youtrack.jetbrains.com/issues/CMP (CMP-10365, CMP-738, CMP-8938, CMP-7870, CMP-9055) ·
https://www.w3.org/WAI/GL/wiki/Contrast_ratio

## R-07. Testes de UI Compose no simulador: mínimo viável

**Decision**: `org.jetbrains.compose.ui:ui-test:1.13.0` em `ios-ui/commonTest`, com
`runComposeUiTest` (API experimental, opt-in `ExperimentalTestApi`). Exatamente **dois testes**,
com APIs falsas em memória:

1. **SC-001 em nível de tela**: cadastro → login automático → Início → Depositar → valor →
   Avançar → folha → Confirmar → resultado → Comprar → Confirmar → aba Posição → Vender →
   Confirmar → aba Extrato com as movimentações. Verifica os textos pt-BR e que a chave de
   idempotência enviada é a mesma na repetição.
2. **FR-026a**: com a API falsa segurando a resposta, confirma um depósito e verifica que a aba
   Posição está desabilitada e que o `NavigationBackHandler` está habilitado (via `testTag` e
   semântica); libera a resposta e verifica a saída permitida.

Execução: `./gradlew :ios-ui:iosSimulatorArm64Test --device "iPhone 17"` (a opção `--device` da
tarefa `KotlinNativeSimulatorTest`; o build fixa o padrão em `tasks.withType<KotlinNativeSimulatorTest>
{ device.set(providers.gradleProperty("iosSimulatorDevice").orElse("iPhone 17")) }`). Roda **no CI**
(R-12) e em Mac Apple Silicon; não roda no Mac Intel (R-01).

**Rationale**: dois testes cobrem o fluxo de valor (SC-001) e a única regra de navegação que não é
testável em ViewModel (FR-026a). Todo o resto (estados, erros, cache, expiração, rede) é testado em
`commonTest` dos ViewModels, mais barato e sem simulador (Constitution IV e V).

**Limitações conhecidas**: UIKit interop não testável (CMP-6605); `performClick` roda na thread de
teste (CMP-8286); `isOnUiThread()` falso na main thread (CMP-11205); sem screenshot testing
(CMP-9210). Nenhuma afeta os dois testes.

Fontes: https://kotlinlang.org/docs/multiplatform/compose-test.html ·
https://kotlinlang.org/docs/multiplatform/multiplatform-run-tests.html ·
https://github.com/JetBrains/kotlin/blob/master/libraries/tools/kotlin-gradle-plugin/src/common/kotlin/org/jetbrains/kotlin/gradle/targets/native/tasks/KotlinNativeTest.kt (`@Option("device")`)

## R-08. Reaproveitamento de `frontend/core`, `state`, `data` e `ui`

**Decision**, peça a peça:

| Peça | Origem | Destino no iOS |
|---|---|---|
| Tema (`BitcoinsTheme`, cores, formas, tipografia Roboto, `tabular()`) | `core` | reaproveitado; `BitcoinsTheme(darkTheme: Boolean = isSystemInDarkTheme())` ganha `darkColorScheme` **em `core`** (um só lugar para web e iOS; a web continua chamando com `darkTheme = false` até decidir o contrário) |
| `AmountField`, `TextInputField`, `PasswordField`, `PrimaryButton`, `BitcoinsCard`, `ErrorNotice`, `StaleQuoteNotice`, `LoadingState`, `BitcoinsIcons` | `core` | reaproveitados como estão; `AmountField` recebe o texto normalizado por `AmountEntry` (R-11) |
| `QuoteDotChart`, `QuoteChartTimeRange` | `ui/quotation` (`internal`) | **movidos para `core/components`** e tornados públicos: são `Canvas` + legenda, sem layout web; `ui` passa a importá-los de `core`. O iOS acrescenta `contentDescription` com resumo (primeiro e último ponto, máxima e mínima) e a lista equivalente |
| `StatCard`, `PillBadge`, `LabeledValue`, `ValueRow` | `ui/PageLayout.kt` | movidos para `core` **somente se** uma tela iOS os usar sem alteração; nunca copiados |
| `PageLayout`, `OperationLayout`, `FormColumn`, `AppShell`, `Sidebar`, `CompactHeader`, `Dashboard*`, `LoginBrandPanel`, tabelas (`TableCell`, `MovementList`, `InvestmentsTable`), todas as `*Screen` | `ui` | **não reaproveitados**: são o layout web (FR-006 proíbe) |
| Todos os ViewModels, `BrInput`, `FieldErrors`, `UiMessages`, `PendingRequests`, `SessionStore` | `state` | reaproveitados, com as extensões de R-11 em `commonMain` |
| `ApiClient`, `*Api`, `ApiResult` | `data` | reaproveitados; `ApiClient` ganha `baseUrl`, `networkAvailable` e `HttpTimeout` (R-09); `iosMain` ganha `darwinApiClient` |
| `/shared` | — | alvos iOS; `iosMain/TimeZoneInit.kt` com `actual fun ensureTimeZoneDatabase() = Unit` (R-17) |

**Rationale**: o que é componente neutro já vive em `core`; o único componente neutro preso em `ui`
é o gráfico. Mover em vez de copiar mantém uma só implementação (Clean Code, Constitution V).

## R-09. Rede: detecção de "sem rede", motor Darwin, tempo de espera e mapeamento de erros

**Decision**:

- **Porta `Connectivity`** (`state/platform`, `val online: StateFlow<Boolean>`), implementada em
  `ios-app` com a API C do Network.framework via interop padrão
  (`platform.Network`, opt-in `ExperimentalForeignApi`): `nw_path_monitor_create()`,
  `nw_path_monitor_set_queue(monitor, dispatch_get_global_queue(...))`,
  `nw_path_monitor_set_update_handler(monitor) { path -> online.value = nw_path_get_status(path) == nw_path_status_satisfied }`,
  `nw_path_monitor_start`, `nw_path_monitor_cancel`. A classe Objective-C `NWPathMonitor` não é
  exposta ao Kotlin; a API C é. O handler é um lambda Kotlin convertido em bloco; roda na fila
  indicada (o `StateFlow` é thread-safe).
- **Motor** `ktor-client-darwin` 3.6.2 em `data/iosMain`, com `HttpTimeout { requestTimeoutMillis
  = 15_000; socketTimeoutMillis = 15_000 }` (o Darwin não suporta `connectTimeoutMillis`) e sessão
  sem persistência (R-13).
- **Tempo máximo de espera por resposta: 15 s.** O pior caso do backend é ≈ 8 s (lock da conta até
  5 s, D-4 da 001, mais 1 s + 2 s da fonte, D-11); 15 s dá margem sem prender o cliente na tela
  bloqueada (FR-026a) por tempo indefinido.
- **Mapeamento** em `ApiClient.execute` (commonMain): toda exceção do motor (inclusive
  `HttpRequestTimeoutException`/`SocketTimeoutException` e `DarwinHttpRequestException`, que
  embrulha `NSError` como -1009 NotConnectedToInternet, -1004 CannotConnectToHost, -1001 TimedOut)
  vira `ApiResult.NetworkFailure(cause)` com `cause = OFFLINE` se `networkAvailable()` for `false`
  no momento da falha e `PLATFORM_UNAVAILABLE` caso contrário. A causa é decidida pelo sistema do
  aparelho, não pelo código do `NSError`, como a spec assume. Testes em `commonTest` com
  `ktor-client-mock` 3.6.2 lançando exceção com `networkAvailable` `false`/`true`.
- "Plataforma indisponível" na tela (FR-024) = `NetworkFailure(PLATFORM_UNAVAILABLE)`,
  `UnexpectedResponse` ou `ApiFailure` com `SERVICE_UNAVAILABLE`/`INTERNAL_ERROR`; "sem rede" =
  `NetworkFailure(OFFLINE)`.

**Alternatives considered**: decidir a causa pelo código do `NSError` (frágil e não testável em
`commonTest`); `ktor-client-engine-defaults` (esconde a escolha do motor); biblioteca `reachable`
(dependência para 20 linhas de interop).

Fontes: https://kotlinlang.org/docs/native-platform-libs.html ·
https://gist.github.com/andremion/4d58c5219d00a993eeec82ad47eb4773 (exemplo da API C) ·
https://ktor.io/docs/client-timeout.html · https://ktor.io/docs/client-engines.html ·
https://github.com/ktorio/ktor/blob/main/ktor-client/ktor-client-darwin/darwin/src/io/ktor/client/engine/darwin/internal/TimeoutUtils.kt ·
https://repo1.maven.org/maven2/io/ktor/ktor-client-darwin/3.6.2/

## R-10. Endereço da API, Info.plist e exceção de ATS só em Debug

**Decision**:

- `frontend/iosApp/Configuration/Debug.xcconfig` (versionado): `API_BASE_URL = http:/$()/localhost:8080/api/v1`,
  `BUNDLE_ID = com.bitcoins.ios`, `APP_NAME = Bitcoins`, `ATS_LOCAL = YES`; `Release.xcconfig`
  idem sem `ATS_LOCAL` e com URL vazia (não há release nesta versão). `#include? "Local.xcconfig"`
  no fim do Debug permite sobrescrever `API_BASE_URL` (IP do Mac para o aparelho) e `BUNDLE_ID`/
  `DEVELOPMENT_TEAM` sem versionar (`Local.xcconfig` no `.gitignore`, com `Local.xcconfig.example`).
  O `$()` vazio impede que `//` seja lido como comentário no xcconfig.
- `Info.plist`: `<key>ApiBaseUrl</key><string>$(API_BASE_URL)</string>`; em Kotlin (`ios-app`):
  `NSBundle.mainBundle.objectForInfoDictionaryKey("ApiBaseUrl") as? String`, com falha explícita
  (tela de erro de configuração, não é fluxo do cliente) se ausente.
- **ATS só em Debug**: `INFOPLIST_PREPROCESS = YES`, `INFOPLIST_PREPROCESSOR_DEFINITIONS = DEBUG=1`
  apenas na configuração Debug e `INFOPLIST_OTHER_PREPROCESSOR_FLAGS = -traditional` (evita que
  `//` dentro de strings vire comentário); no `Info.plist`, dentro de `#if DEBUG … #endif`:
  `NSAppTransportSecurity { NSAllowsLocalNetworking = true }`. `NSAllowsLocalNetworking` cobre
  "unqualified domains, .local domains, and IP addresses", isto é, `localhost` e o IP do Mac na
  rede local; a partir do iOS 17 a ATS bloqueia IPs sem essa exceção. `NSAllowsArbitraryLoads`
  não é usado.
- `NSLocalNetworkUsageDescription` no `Info.plist`: no aparelho, a primeira conexão TCP a um
  endereço da rede local dispara o aviso de privacidade de rede local (TN3179); sem a chave, a
  conexão falha. O simulador não mostra o aviso.

**Rationale**: `INFOPLIST_KEY_*` não expressa dicionários; dois `Info.plist` duplicariam tudo por
uma chave. O pré-processamento mantém um único arquivo e a exceção some em Release.

**Alternatives considered**: `INFOPLIST_FILE` por configuração (duplicação); exceção de ATS em
todas as configurações (contraria a entrada do plano); `NSExceptionDomains` por IP (muda a cada rede).

Fontes: https://developer.apple.com/documentation/bundleresources/information-property-list/nsapptransportsecurity/nsallowslocalnetworking ·
https://developer.apple.com/documentation/security/preventing-insecure-network-connections ·
https://developer.apple.com/documentation/technotes/tn3179-understanding-local-network-privacy ·
https://developer.apple.com/documentation/xcode/build-settings-reference ·
https://developer.apple.com/documentation/foundation/bundle/object(forinfodictionarykey:) ·
https://github.com/Kotlin/KMP-App-Template (`iosApp/Configuration/Config.xcconfig`)

## R-11. Decisões de projeto derivadas da spec (sessão, cache, ciclo de vida, entrada)

| # | Decisão | Motivo |
|---|---|---|
| D-1 | `InMemorySessionStorage` (`state/commonMain`, `MutableMap` + `clear()`) implementa `SessionStorage` no iOS; `SessionStore` e `PendingRequests` não mudam | FR-018, FR-020: nada sobrevive ao encerramento; a classe serve também aos testes |
| D-2 | `ReadCache` (`state/cache`) guarda `CachedValue(value, fetchedAt)` por consulta; ViewModels gravam no sucesso e leem na falha de transporte ou do servidor; cada `UiState` de consulta ganha `freshness: Fresh \| Stale(fetchedAt, cause) \| Unavailable(cause)` | FR-020, FR-022, FR-024, SC-009; independe do escopo dos ViewModels na navegação |
| D-3 | `SessionScope` observa `SessionStore.state` e, em `Anonymous`/`Expired`, chama `InMemorySessionStorage.clear()` e `ReadCache.clear()` | FR-019, US5 cenário 6; chaves pendentes também são descartadas (diferente da web, por exigência da spec) |
| D-4 | `SessionExpiryWatcher` agenda `SessionStore.checkExpiry()` para `expiresAt` e o executa a cada evento de primeiro plano | FR-017b, US1 cenário 5a |
| D-5 | Portas `AppLifecycle` (`foreground: Flow<Unit>`) e `Connectivity` em `state/platform`; adaptadores em `ios-app` com `NSNotificationCenter` (`UIApplicationDidBecomeActiveNotification`, `UIApplicationWillResignActiveNotification`) e `nw_path_monitor` | FR-009, FR-011a, FR-021 a FR-023; `state` não importa UIKit |
| D-6 | `RefreshTriggers(lifecycle, connectivity): Flow<RefreshReason>` emite `FOREGROUND` e `NETWORK_RESTORED` (borda `false → true`); a tela visível chama `refresh()`; nenhum temporizador | FR-011a, FR-023 |
| D-7 | `RegisterViewModel` recebe `sessionStore: SessionStore?` opcional; com ele, após o cadastro chama `api.login` com as mesmas credenciais e `sessionStore.start`; em falha expõe `autoLoginFailure` e o email para a tela de login; a senha existe só na memória do pedido | FR-015a; a web passa `null` e mantém o comportamento |
| D-8 | `StatementViewModel.applyFilter` recusa `from > to` (comparação lexicográfica de `AAAA-MM-DD`) com `ErrorCode.INVALID_PERIOD.message`, sem chamar a API | US4 cenário 2; FR-002 permite essa verificação local; a mensagem é a mesma da 001 |
| D-9 | `AmountEntry.normalize(typed)` (`state`): aceita `,` ou `.` como separador decimal digitado (o teclado decimal do iOS mostra o separador da região do aparelho; CMP-3562), limita a 2 casas e agrupa milhares com `.` durante a digitação; a saída é o texto pt-BR que `BrInput.amount` já aceita | FR-008, FR-004 independente da região |
| D-10 | Chave de idempotência: `Uuid.random().toString()` na composição, como na web; `Uuid` é estável no Kotlin 2.4, mas os geradores V4 continuam experimentais, então o `@OptIn(ExperimentalUuidApi::class)` permanece | FR-025 |
| D-11 | Folha de confirmação: `ModalBottomSheet` com título "Depositar R$ 1.000,00" (ou Comprar/Vender), botões Confirmar e Cancelar; só Confirmar chama `submit()`; a verificação `Connectivity.online` acontece no toque em Avançar, antes de abrir a folha | FR-008a, FR-021 |
| D-12 | Indicador de envio: `LinearProgressIndicator` + texto "Enviando…" com `liveRegion`; `NavigationBackHandler(isBackEnabled = submitting)`; abas com `enabled = !operationInFlight` | FR-026a |
| D-13 | Login: estado inicial sempre `Anonymous`; a tela de login mostra "sessão expirou" quando o estado anterior foi `Expired` | US1 cenários 1, 5 e 7 |
| D-14 | Paginação do extrato por rolagem: `LazyColumn` observa o último item visível e chama `nextPage()`; páginas acrescentadas à lista (o `StatementViewModel` ganha `appendNextPage()` que concatena em vez de substituir); total em `totalItemsDescription` | FR-010 |
| D-15 | iPad: `TwoPaneLayout` (R-04) em Posição e Extrato; orientações livres (`UISupportedInterfaceOrientations` com as quatro no iPad e retrato + paisagem no iPhone) | FR-007 |

## R-12. CI: job macOS para os alvos iOS

**Decision**: `frontend.yml` ganha o job `ios` (paralelo ao job `build` em Ubuntu), com
`runs-on: macos-latest` (hoje macOS 26 em Apple Silicon), `sudo xcode-select -s /Applications/Xcode_26.3.app`
(a imagem traz 26.0.1 a 26.6; 26.3 é a versão do Mac de desenvolvimento), JDK 25 via
`actions/setup-java`, `gradle/actions/setup-gradle`, e os passos:

```bash
./gradlew ktlintCheck detekt
./gradlew :core:iosSimulatorArm64Test :data:iosSimulatorArm64Test :state:iosSimulatorArm64Test :ios-ui:iosSimulatorArm64Test --device "iPhone 17"
./gradlew :ios-app:linkDebugFrameworkIosSimulatorArm64
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
```

O job `build` em Ubuntu continua como está; `kotlin.native.ignoreDisabledTargets=true` em
`frontend/gradle.properties` e `shared/gradle.properties` suprime o aviso dos alvos Apple ignorados
em Linux. `shared.yml` e `backend.yml` não mudam. Nenhuma chave nova de versão compartilhada entre
builds surge (as versões iOS vivem só no catálogo do `frontend`), portanto
`check-version-alignment.sh` não muda.

**Rationale**: é a única forma de rodar os testes iOS automaticamente, e neste projeto é também a
única forma de rodá-los fora de um Mac Apple Silicon (R-01). Custo: runners macOS são gratuitos em
repositórios públicos; em privados custam cerca de 10× o minuto Linux (US$ 0,062 contra US$ 0,006).
Como o job só dispara em mudanças de `frontend/**` e `shared/**`, o custo é limitado.

**Alternatives considered**: verificação iOS só local (impossível no Mac Intel para simulador e
testes nativos); `macos-15` (também Apple Silicon, mas sem Xcode 26.3 garantido); runner Intel
`macos-26-intel` (reproduz a limitação local).

Fontes: https://github.com/actions/runner-images ·
https://github.com/actions/runner-images/blob/main/images/macos/macos-26-arm64-Readme.md ·
https://docs.github.com/en/billing/reference/actions-runner-pricing

## R-13. Nenhum rastro em disco: `NSURLSession` sem cache (SC-006)

**Decision**: em `darwinApiClient` (`data/iosMain`):

```kotlin
Darwin.create {
    configureSession {
        URLCache = null
        HTTPCookieStorage = null
        URLCredentialStorage = null
        requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
    }
}
```

`configureSession` recebe o `NSURLSessionConfiguration` criado pelo Ktor; `usePreconfiguredSession`
não é usado (relatos de defeito). O aplicativo não usa `NSUserDefaults`, Keychain, arquivos nem
Core Data. O quickstart verifica o contêiner após sair (simulador: `simctl get_app_container`;
aparelho: Xcode → Devices → Download Container).

**Rationale**: por padrão o `NSURLSession` grava respostas `GET` em `Library/Caches/<bundle>/Cache.db`,
mesmo sem `Cache-Control`; saldo, posição e extrato em JSON ficariam em disco após o "Sair".

Fontes: https://api.ktor.io/ktor-client-darwin/io.ktor.client.engine.darwin/-darwin-client-engine-config/index.html ·
https://developer.apple.com/documentation/foundation/urlsessionconfiguration

## R-14. Captura do seletor de aplicativos (cobertura de privacidade)

**Decision**: em `ios-app`, ao receber `UIApplicationWillResignActiveNotification`, uma cobertura
com a marca é mostrada sobre o conteúdo; em `UIApplicationDidBecomeActiveNotification` ela sai. A
captura que o sistema tira ao ir para o segundo plano fica assim sem dados do cliente.

**Rationale**: a captura é gravada em `Library/SplashBoard/Snapshots` dentro do contêiner do app e
mostraria saldo e posição após o "Sair", o que SC-006 e FR-019 não admitem. É o padrão de aplicativos
financeiros e custa um composable condicional. Não é funcionalidade nova visível ao cliente.

**Alternatives considered**: `ignoreSnapshotOnNextApplicationLaunch()` (não impede a gravação);
aceitar a captura (viola SC-006 na inspeção do contêiner).

## R-15. Três builds (ADR 0002) ou quarto build

**Decision**: o iOS vive dentro do build `frontend`; não há quarto build. Registrado em
[ADR 0008](../../docs/adr/0008-ios-dentro-do-build-frontend-com-material-3.md). Alvos por módulo
no `build.gradle.kts` raiz do `frontend`: `wasmJs` em `core`, `data`, `state`, `ui`, `app`; `iosArm64`
e `iosSimulatorArm64` em `core`, `data`, `state`, `ios-ui`, `ios-app`. `ui` e `app` seguem só web;
`ios-ui` e `ios-app` são só iOS.

**Rationale**: `core`, `data` e `state` são compartilhados por definição; um quarto build teria de
consumi-los por composite build de outro build, duplicaria catálogo e lint e incluiria `/shared`
duas vezes, sem ganhar independência real. Dentro do mesmo build, uma mudança em `state` quebra web
e iOS no mesmo commit, que é o desejado (Constitution II: regra num só lugar).

## R-16. Assinatura com time pessoal e execução no aparelho (FR-028)

**Fatos**: sem Apple Developer Program, o Xcode assina com Personal Team: até 10 App IDs e 3
aparelhos, perfis que expiram em 7 dias ("You'll need to rebuild and reinstall your app"), até 3 apps
por aparelho; sem push, iCloud, Sign in with Apple, TestFlight ou distribuição. O aparelho precisa
de Modo Desenvolvedor (iOS 16+).

**Decision**: `CODE_SIGN_STYLE = Automatic`, `DEVELOPMENT_TEAM` e `BUNDLE_ID` em
`Local.xcconfig`; nenhuma capability declarada (FR-027). O CI compila para simulador com
`CODE_SIGNING_ALLOWED=NO`.

Fontes: https://developer.apple.com/support/compare-memberships/ ·
https://developer.apple.com/help/account/reference/supported-capabilities-ios ·
https://developer.apple.com/documentation/xcode/enabling-developer-mode-on-a-device

## R-17. kotlinx-datetime 0.8.0 e `America/Sao_Paulo` no Kotlin/Native (FR-004)

**Decision**: nenhuma dependência extra. "By default, kotlinx-datetime uses the timezone
information provided by the system"; em Darwin, "the timezone database in /var/db/timezone/zoneinfo
is used by default" (simulador: `/usr/share/zoneinfo.default`). `shared/src/iosMain/.../TimeZoneInit.kt`
declara `internal actual fun ensureTimeZoneDatabase() = Unit`, como o `jvmMain`. O teste
`FormattingTest` de `/shared` roda em `iosSimulatorArm64Test` no CI e comprova o fuso.

Fontes: https://github.com/Kotlin/kotlinx-datetime ·
https://kotlinlang.org/api/kotlinx-datetime/kotlinx-datetime/kotlinx.datetime/-time-zone/-companion/of.html

## R-18. Ciclo de vida no Compose iOS e `Dispatchers.Main`

**Fatos**: `lifecycle-runtime-compose` 2.11.0 mapeia `didBecomeActive` → `ON_RESUME`,
`willResignActive` → `ON_PAUSE`, `didEnterBackground` → `ON_STOP`, `willEnterForeground` →
`ON_START`; `Dispatchers.Main` existe no Darwin sem artefato extra ("a dispatcher backed by Darwin's
main queue"); `viewModel {}` dentro de destinos do `NavHost` usa o `ViewModelStoreOwner` da entrada.

**Decision**: os ViewModels continuam `androidx.lifecycle.ViewModel` com `viewModelScope`
(`Dispatchers.Main.immediate`), criados por `viewModel { }` nos destinos. A porta `AppLifecycle`
(D-5) é alimentada por `NSNotificationCenter`, e não pelo `Lifecycle` do Compose, porque o
`SessionExpiryWatcher` precisa dos eventos fora da composição (inclusive com o `NavHost` no login).

Fontes: https://kotlinlang.org/docs/multiplatform/compose-lifecycle.html ·
https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/-dispatchers/-main.html

## Versões fixadas para o iOS (acréscimos ao catálogo do `frontend`)

| Coordenada | Versão | Alvos iOS confirmados |
|---|---|---|
| `org.jetbrains.compose.material3:material3-adaptive-navigation-suite` | 1.13.0 | arm64, simulatorArm64 |
| `org.jetbrains.compose.material3.adaptive:adaptive` | 1.2.0 (verificado em T115; alternativa 1.4.0-alpha01 não usada) | arm64, simulatorArm64 |
| `org.jetbrains.androidx.navigationevent:navigationevent-compose` | 1.1.0 | arm64, simulatorArm64 |
| `org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose` | 2.11.0 | arm64, simulatorArm64 |
| `io.ktor:ktor-client-darwin` | 3.6.2 | arm64, simulatorArm64, x64 |
| `org.jetbrains.compose.ui:ui-test` | 1.13.0 (já no catálogo) | arm64, simulatorArm64 |

Já no catálogo e confirmados para `iosArm64`/`iosSimulatorArm64`: Compose 1.13.0 (`runtime`,
`foundation`, `ui`, `components-resources`, `material3`), `lifecycle-viewmodel(-compose)` 2.11.0,
`navigation-compose` 2.10.0, `kotlinx-coroutines` 1.11.0, `kotlinx-serialization-json` 1.13.0,
`ktor-client-core/mock` 3.6.2, `turbine` 1.2.1; em `/shared`, `kotlinx-datetime` 0.8.0.
