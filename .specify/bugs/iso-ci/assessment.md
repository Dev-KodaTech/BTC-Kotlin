# Bug Assessment: Job `ios` do CI falha em `Sc001FlowTest` ("Reinvestimento da sobra" fora da tela)

- **Slug**: iso-ci
- **Created**: 2026-12-09
- **Source**: pasted text + log do GitHub Actions (`gh run view 48438156151 --log-failed`, PR #7, branch `002-ios-app`)
- **Verdict**: valid
- **Severity**: high

## Report (verbatim or summarized)

> "BUILD FAILED in 2m 33s Error: Process completed with exit code 1."

Log da execução 48438156151 (workflow `frontend`, job `ios`, passo "Testes no simulador (frontend)"):

```
com.bitcoins.frontend.iosui.Sc001FlowTest.registerDepositPurchaseAndSellOnTheDevice[iosSimulatorArm64] FAILED
    kotlin.AssertionError: Assert failed: The component with Text + InputText + EditableText contains
    'Reinvestimento da sobra' (ignoreCase: false) is not displayed!
    at ...Sc001FlowTest.kt:107
19 tests completed, 1 failed
> Task :ios-ui:iosSimulatorArm64Test FAILED
BUILD FAILED in 2m 33s
```

Execução anterior (48423829747, antes do commit `d5c0e1e ios-ci`) falhava em 2 testes:
`Sc001FlowTest` ("Failed to perform isDisplayed check" — nós duplicados pelo `TwoPaneLayout`) e
`PeriodPickerDialogTest.everyVisibleTextIsInPortuguese` ("Cancel" casando com "Cancelar"). O commit
`d5c0e1e` corrigiu o segundo e avançou o primeiro, que agora quebra num ponto posterior.

## Symptom

No simulador do CI (macos-15, iPhone 17), o teste de fluxo SC-001 conclui a venda e encontra o nó
"Reinvestimento da sobra" (único), mas `assertIsDisplayed()` falha porque o nó está abaixo da área
visível da tela rolável. Esperado: o teste rolar até o nó (ou conferir apenas a existência) e seguir.
Os passos seguintes (shared, framework, xcodebuild) nem chegam a rodar, e o PR #7 fica vermelho.

## Reproduction

1. `cd frontend && ./gradlew :ios-ui:iosSimulatorArm64Test --device "iPhone 17"` (macOS Apple Silicon, Xcode 26.3).
2. O teste `Sc001FlowTest.registerDepositPurchaseAndSellOnTheDevice` falha na linha 107.
3. [NEEDS CLARIFICATION: confirmar se falha também localmente — o tamanho da janela de teste pode diferir entre máquinas; no CI é determinístico nas duas últimas execuções.]

## Suspected Code Paths

- `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/Sc001FlowTest.kt:107` — `onNodeWithText("Reinvestimento da sobra").assertIsDisplayed()` sem rolar antes.
- `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/Sc001FlowTest.kt:58-61,180` — o commit `d5c0e1e` força largura de 400 dp (`requiredWidth(PHONE_WIDTH)`); textos quebram em mais linhas e a tela de venda fica mais alta.
- `frontend/ios-ui/src/commonMain/kotlin/com/bitcoins/frontend/iosui/trading/SaleScreen.kt:122-146` — `SaleConfirmationCard`: o título "Reinvestimento da sobra" vem depois de 6 `ValueLine`s, abaixo dos cards "Valor atual da posição" e "Cotação de referência".
- `frontend/ios-ui/src/commonMain/kotlin/com/bitcoins/frontend/iosui/common/OperationScaffold.kt:129-131` — `OperationLayout` (com `verticalScroll`) põe `reference()` antes de `confirmation()`, empurrando o card de confirmação para baixo.

## Root Cause Hypothesis

Defeito no teste, não no app. Depois do commit `d5c0e1e`, o conteúdo fica numa coluna estreita (400 dp)
dentro de um `verticalScroll`. O card da venda é longo, e o bloco do reinvestimento fica abaixo da
dobra da janela do teste. `assertIsDisplayed()` exige que o nó esteja visível no viewport, e o teste não
rola até ele. As linhas 105-106 ("Venda realizada", "0,00037893 BTC") passam porque estão mais acima.
O mesmo risco existe para os demais `assertIsDisplayed()` em telas longas desse teste. Confiança: **alta**.

## Proposed Remediation

**Preferred**: no `Sc001FlowTest`, rolar até o nó antes de conferir:
`onNodeWithText("Reinvestimento da sobra").performScrollTo().assertIsDisplayed()` (importar
`androidx.compose.ui.test.performScrollTo`). Aplicar o mesmo padrão aos nós do resultado da venda que
podem ficar fora da tela em telas baixas ("0,00037893 BTC", e o botão "Ver posição" antes do
`performClick()`, que fica abaixo do card). Opcionalmente, um helper `scrollAndAssert(text)` no teste.

**Alternatives**:
- Fixar também a altura (ex.: `requiredSize(400.dp, 2000.dp)`) para caber tudo: simples, mas esconde problemas reais de rolagem e não reflete um iPhone.
- Trocar por `assertExists()`: elimina a falha, mas enfraquece a verificação de que o usuário vê o reinvestimento.

**Files likely to change**:
- `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/Sc001FlowTest.kt`

**Tests to add or update**:
- `Sc001FlowTest.registerDepositPurchaseAndSellOnTheDevice`: `performScrollTo()` antes dos asserts/cliques no resultado da venda.
- Validação: `./gradlew :ios-ui:iosSimulatorArm64Test --device "iPhone 17"` local e o job `ios` verde no PR #7 (incluindo os passos seguintes, que hoje não rodam: testes do `shared`, framework e `xcodebuild`).

## Risks & Considerations

- Como os passos posteriores do job `ios` nunca rodaram nesta branch desde a regressão, podem surgir novas falhas neles após corrigir este teste.
- `performScrollTo()` exige ancestral com semântica de rolagem; `OperationLayout` usa `verticalScroll`, então atende.
- Nenhum impacto no app em produção; mudança só em código de teste.

## Open Questions

- [NEEDS CLARIFICATION: o teste passa localmente? Se sim, a diferença é o tamanho da janela do simulador entre máquinas, o que reforça rolar explicitamente em vez de depender da altura.]
