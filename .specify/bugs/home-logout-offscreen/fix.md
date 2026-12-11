# Bug Fix: `SessionIsolationTest` tocava em "Sair" fora da janela e não deslogava (botão abaixo da dobra do novo Início)

- **Slug**: home-logout-offscreen
- **Fixed**: 2026-12-10
- **Assessment**: ./assessment.md
- **Status**: applied

## Summary

A variante "após Sair" de `SessionIsolationTest` agora rola até o botão "Sair" antes de tocar
(`performScrollTo()`) e confirma que a tela de login apareceu antes de entrar com o segundo cliente.
Com o Início redesenhado, o botão ficava abaixo da dobra na janela do teste, o toque caía fora do
viewport e o logout nunca acontecia: o cliente B entrava por cima da sessão de A e via a aba Posição
de A restaurada. Nenhum código de produção mudou.

## Changes

| File | Change | Notes |
|------|--------|-------|
| `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/SessionIsolationTest.kt` | modified | `performScrollTo()` antes de `performClick()` em "Sair"; asserção `onNodeWithText(LOGIN_SUBTITLE).assertIsDisplayed()` após o `waitForIdle()`; constante `LOGIN_SUBTITLE`; import de `performScrollTo` |

## Diff Highlights (optional)

```kotlin
// "Sair" fica no fim do Início rolável: sem rolar, o toque cai fora da janela e não desloga.
onNodeWithText("Sair").performScrollTo().performClick()
waitForIdle()
// O logout levou ao login (passagem nova): o isolamento abaixo depende dessa transição.
onNodeWithText(LOGIN_SUBTITLE).assertIsDisplayed()

checkSecondCustomerSeesNothingOfTheFirst(backend)
```

`LOGIN_SUBTITLE = "Acesse sua conta para continuar."` é o subtítulo do `FormScreen` da tela de login
(`LoginScreen.kt:36`), único no módulo. "Entrar" não serviu: aparece duas vezes (título e botão).

## Tests Added or Updated

- `SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterLogout` — é o teste de
  regressão. Agora falha cedo e com mensagem clara ("login não apareceu") se o toque em "Sair" voltar a
  não pegar, em vez de falhar na linha 100 com "B vê dados de A".
- `theNextCustomerSeesNothingOfThePreviousOneAfterExpiry` — sem mudança (já passava no CI).

## Local Verification

- Commands run (em `frontend/`):
  - `./gradlew :ios-ui:compileTestKotlinIosSimulatorArm64 :ios-ui:linkDebugTestIosSimulatorArm64 :ios-ui:ktlintCheck :ios-ui:detekt`
    → **BUILD SUCCESSFUL in 3m 10s**. O código de teste compila e linka para o simulador arm64;
    ktlint (`ktlintCommonTestSourceSetCheck` reexecutado) e detekt passam.
- **Não executado**: `:ios-ui:iosSimulatorArm64Test`. A máquina local é `x86_64` e o Kotlin/Native
  desativa a tarefa (mesma limitação dos bugs `iso-ci` e `session-isolation-cache`). A confirmação de
  que os 35 testes passam depende do job `ios` do CI (runner arm64) ou de um Mac Apple Silicon:
  `./gradlew :ios-ui:iosSimulatorArm64Test --device "iPhone 17"`.
- Manual checks: a `Column` do Início usa `verticalScroll` (`HomeScreen.kt:116`), ancestral rolável
  exigido por `performScrollTo()`. O subtítulo do login existe só em `LoginScreen.kt`.

## Deviations from Assessment

Nenhuma. Foi aplicada a remediação preferida. As alternativas (tag de teste no botão, mover "Sair"
para o cabeçalho, defesa em profundidade para `Active(A) → Active(B)`) ficam como perguntas abertas
na avaliação e não foram adotadas.

## Follow-ups

- Confirmar no CI (job `ios`, PR #9) que `SessionIsolationTest` passa e o job fica verde.
- Decidir as perguntas abertas da avaliação: posição de "Sair" no Início (design) e se
  `SessionStore.start()` sobre uma sessão ativa de outro cliente deve limpar estado (data-model.md §4).
- Padrão para o módulo `ios-ui`: `performScrollTo()` antes de clicar ou afirmar nós que não estão no
  topo de uma tela com `verticalScroll`, ou afirmar o efeito do clique logo depois. Terceira ocorrência
  da mesma classe de falha (`iso-ci`, agora esta).
- Fora do escopo: imports não usados em `BitcoinsApp.kt:15-53` após a extração de `CustomerArea.kt`.
