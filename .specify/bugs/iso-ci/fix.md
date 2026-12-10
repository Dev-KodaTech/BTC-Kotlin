# Bug Fix: Job `ios` do CI falha em `Sc001FlowTest` ("Reinvestimento da sobra" fora da tela)

- **Slug**: iso-ci
- **Fixed**: 2026-12-09
- **Assessment**: ./assessment.md
- **Status**: applied

## Summary

O `Sc001FlowTest` passou a rolar até os nós do resultado da venda antes de conferi-los ou clicá-los.
Na largura de iPhone (400 dp) imposta pelo commit `d5c0e1e`, o card da venda é mais alto que a janela
do teste, e "Reinvestimento da sobra" e "Ver posição" ficavam abaixo da dobra do `verticalScroll`.

## Changes

| File | Change | Notes |
|------|--------|-------|
| `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/Sc001FlowTest.kt` | modified | `performScrollTo()` antes de `assertIsDisplayed()` em "Reinvestimento da sobra" e antes de `performClick()` em "Ver posição"; import de `performScrollTo` |

## Diff Highlights

```kotlin
// O card da venda é longo na largura de iPhone: o reinvestimento fica abaixo da dobra.
onNodeWithText("Reinvestimento da sobra").performScrollTo().assertIsDisplayed()
...
onNodeWithText("Ver posição").performScrollTo().performClick()
```

## Tests Added or Updated

- `Sc001FlowTest.registerDepositPurchaseAndSellOnTheDevice` — confere que o reinvestimento da sobra fica visível ao rolar a tela de venda e que "Ver posição" é alcançável na largura de iPhone.

## Local Verification

- Commands run: `./gradlew :ios-ui:ktlintCheck :ios-ui:detekt :ios-ui:iosSimulatorArm64Test --device "iPhone 17"` → `BUILD SUCCESSFUL`. Lint, `compileTestKotlinIosSimulatorArm64` e `linkDebugTestIosSimulatorArm64` passaram.
- **Limitação**: a tarefa `:ios-ui:iosSimulatorArm64Test` foi **SKIPPED** (`onlyIf 'Task is enabled' is false`). A máquina local é um Mac Intel (x86_64, i9-9880H), e o Kotlin desabilita testes `iosSimulatorArm64` fora de Apple Silicon. A execução real do teste **não foi verificada localmente**, só no CI (macos-15, arm64).
- Manual checks: `performScrollTo()` exige ancestral rolável; `OperationLayout` (`OperationScaffold.kt`) usa `verticalScroll`, como a avaliação apontou.

## Deviations from Assessment

- A avaliação sugeria aplicar `performScrollTo()` também a "0,00037893 BTC". Não apliquei: esse nó fica acima do bloco do reinvestimento, e a asserção da linha 106 já passava no CI. A mudança ficou restrita aos dois nós abaixo da dobra.

## Follow-ups

- Validar no CI: push da branch `002-ios-app` e conferir o job `ios` do workflow `frontend` no PR #7, incluindo os passos que hoje não rodam (testes do `shared`, framework e `xcodebuild`).
- Se o CI falhar em outro `assertIsDisplayed()` deste teste após a venda (ex.: na aba Extrato), aplicar o mesmo padrão.

---

## Rodada 2 (2026-12-09) — CI 48442114847, após o commit `f18993a iso-ci`

A correção da rodada 1 funcionou: o teste passou da venda e de "Ver posição". A nova falha veio depois, no Extrato:

```
Sc001FlowTest.kt:134 — Failed to perform isDisplayed check. Expected exactly '1' node but could not find any
node that satisfies: (Text contains 'Depósito') && (Text contains 'R$ 1.000,00') && (OnClick is defined)
```

**Causa**: `FakeLedger.record` (`FakeApis.kt`) gravava `brlAmount` como veio na requisição (`"1000"`), e
`BrFormat.reais("1000")` mostra `R$ 1.000`, sem `,00`. O contrato (`specs/001-bitcoin-investment-platform/contracts/openapi.yaml`,
`BrlAmount: ^\d+\.\d{2}$`) exige exatamente 2 casas, e é o que o backend real devolve. O defeito estava no falso, não no app.

| File | Change | Notes |
|------|--------|-------|
| `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/FakeApis.kt` | modified | `FakeLedger.record` normaliza `brlAmount` com `reais(cents(...))` (2 casas, como o contrato) |
| `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/Sc001FlowTest.kt` | modified | `performScrollTo()` também em "Investimento de origem" e no id do investimento, no detalhe do resgate (`EntryDetail` usa `verticalScroll`). Preventivo, para não depender da altura da janela |

**Local Verification**: `./gradlew :ios-ui:ktlintCheck :ios-ui:detekt :ios-ui:linkDebugTestIosSimulatorArm64` → `BUILD SUCCESSFUL`.
Execução do teste: só no CI (Mac local é Intel; `iosSimulatorArm64Test` fica desabilitado).

**Deviations from Assessment**: a falha da rodada 2 não estava na avaliação. É uma segunda causa, independente da primeira, que só apareceu depois de corrigir a primeira. A mudança saiu do arquivo previsto (`Sc001FlowTest.kt`) e passou para `FakeApis.kt`, ainda só em código de teste.

**Follow-ups**:
- As respostas do falso (`DepositResponse.amount`, `requestedAmount`, `investedAmount`...) também repassam o valor sem as 2 casas. Hoje nenhum teste depende disso. Para o falso seguir o contrato em tudo, vale normalizar também.
