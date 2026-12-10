# Bug Verification: Job `ios` do CI falha em `Sc001FlowTest`

- **Slug**: iso-ci
- **Tested**: 2026-12-09
- **Assessment**: ./assessment.md
- **Fix**: ./fix.md
- **Result**: verified

## Summary

A reprodução da avaliação era o próprio job `ios` do workflow `frontend`. Ele rodou no commit `da72faf`
(execução 48445393643, PR #7) e passou de ponta a ponta. Os 4 passos que nunca tinham rodado nesta
branch também passaram: testes do `frontend`, testes do `shared`, framework e `xcodebuild`. O job
`build` (web) continuou verde. Nenhuma regressão encontrada.

## Checks Performed

| Check | Command / Action | Result | Notes |
|-------|------------------|--------|-------|
| Reproduction (post-fix) | CI `frontend` / job `ios`, passo "Testes no simulador (frontend)" (`./gradlew :core:… :ios-ui:iosSimulatorArm64Test --device "iPhone 17"`), run 48445393643, sha `da72faf` | pass | `:ios-ui:iosSimulatorArm64Test` executada (não veio do cache) e compilada com o `Sc001FlowTest.kt` novo |
| New / updated tests | `Sc001FlowTest.registerDepositPurchaseAndSellOnTheDevice` (mesmo passo) | pass | Antes: falhava na linha 107 (run 48438156151) e depois na 134 (run 48442114847) |
| Regression suite (iOS) | `:core`, `:data`, `:state`, `:ios-ui` `iosSimulatorArm64Test` + `shared iosSimulatorArm64Test` | pass | `shared`: `> Task :iosSimulatorArm64Test` executada |
| Build iOS | `:ios-app:linkDebugFrameworkIosSimulatorArm64` + `xcodebuild … build` | pass | `** BUILD SUCCEEDED **` |
| Regression suite (web) | CI job `build` (`ktlintCheck detekt`, `check`, `assemble`) | pass | — |
| Lint / type-check | `ktlintCheck detekt` (CI, os dois jobs) e local `:ios-ui:ktlintCheck :ios-ui:detekt :ios-ui:linkDebugTestIosSimulatorArm64` | pass | — |
| Execução local do teste | `:ios-ui:iosSimulatorArm64Test` | not-run | Mac local é Intel (x86_64); o KGP desabilita testes `iosSimulatorArm64` (`onlyIf 'Task is enabled' is false`) |

## Output Excerpts

```
ios  Testes no simulador (frontend)   > Task :ios-ui:iosSimulatorArm64Test
ios  Testes no simulador (frontend)   BUILD SUCCESSFUL in 2m 52s
ios  Testes no simulador (shared)     > Task :iosSimulatorArm64Test
ios  Framework do aplicativo          BUILD SUCCESSFUL in 16s
ios  Aplicativo iOS (xcodebuild)      ** BUILD SUCCEEDED **
jobs: ios success · build success · image skipped (só em push na main)
```

## Residual Risks

- A verificação só existe no CI (macos-15 arm64); na máquina local (Intel) não dá para rodar os testes do simulador.
- O `testLogging` só mostra eventos `failed`, então o log não traz a contagem de testes que passaram. O sucesso vem do status da tarefa executada.
- O falso ainda devolve valores fora do contrato `BrlAmount` nas respostas (`DepositResponse.amount` etc.). Follow-up registrado em `fix.md`.
- O job `image` não rodou (só em push na `main`). Vai ser exercitado no merge.

## Recommendation

Fechar o bug: verificado de ponta a ponta no mesmo ambiente em que falhava (job `ios` do CI, run 48445393643).
