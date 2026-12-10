# Bug Verification: `FakeBackend` sem `SessionScope` deixava o cache do cliente anterior visível ao próximo

- **Slug**: session-isolation-cache
- **Tested**: 2026-12-09
- **Assessment**: ./assessment.md
- **Fix**: ./fix.md
- **Result**: verified

## Summary

**Atualização (CI, commit `1a36c55`, run `48459113092`)**: o job `ios` passou. A tarefa
`:ios-ui:iosSimulatorArm64Test` foi executada (não `SKIPPED`) no runner arm64 e terminou sem falhas,
incluindo os dois casos de `SessionIsolationTest`, que antes falhavam. Resultado promovido de
`partial` para `verified`. O texto abaixo é a verificação local original.

A correção compila, linka e passa no lint. O módulo `state`, onde fica o `SessionScope`, continua
verde. Mas a reprodução (`SessionIsolationTest` no simulador iOS arm64) **não foi executada**: a
máquina local é `x86_64`, o projeto não tem alvo `iosX64` e o Kotlin/Native desativa
`iosSimulatorArm64Test` neste host. Sem esse teste não dá para afirmar que o sintoma sumiu. O
resultado fica em `partial` até o job `ios` do CI passar.

## Checks Performed

| Check | Command / Action | Result | Notes |
|-------|------------------|--------|-------|
| Reproduction (post-fix) | `./gradlew :ios-ui:iosSimulatorArm64Test --device "iPhone 17"` (em `frontend/`) | not-run | Tarefa `SKIPPED` (`onlyIf 'Task is enabled' is false`): o host é `x86_64` e não há `iosX64` (Compose 1.13.0 não publica o alvo; `frontend/build.gradle.kts:58-59`) |
| New / updated tests | `SessionIsolationTest` (2 casos) — mesmo comando acima | not-run | Mesmo motivo. O código de teste compila e linka: `:ios-ui:compileTestKotlinIosSimulatorArm64` e `:ios-ui:linkDebugTestIosSimulatorArm64` → OK |
| Regression suite (ios-ui, 31 testes) | `:ios-ui:iosSimulatorArm64Test` | not-run | Mesmo motivo. Análise estática: nenhum outro teste que usa `FakeBackend` chama `logout()`/`expire()`/"Sair" |
| Regression suite (state) | `./gradlew :state:wasmJsNodeTest` | pass | 296 testes, 0 falhas; `SessionScopeTest`: 3/3. O módulo `state` não mudou (resultado do cache do Gradle, entradas idênticas) |
| Lint / type-check | `./gradlew ktlintCheck detekt` (todos os módulos, como o passo do CI) | pass | Rodado no `/speckit-bug-fix`; `:ios-ui:ktlintCheck :ios-ui:detekt` reconfirmados UP-TO-DATE após a mudança |
| CI (job `ios`, PR #7) | push de `1a36c55` em `002-ios-app` → run `48459113092` | pass | Job `ios` ✓ (3m50s): `:ios-ui:iosSimulatorArm64Test` executado no simulador arm64, sem falhas; job `build` ✓ |

## Output Excerpts

```
> Task :ios-ui:detekt UP-TO-DATE
> Task :ios-ui:ktlintCheck UP-TO-DATE
> Task :ios-ui:compileTestKotlinIosSimulatorArm64 UP-TO-DATE
> Task :ios-ui:linkDebugTestIosSimulatorArm64 UP-TO-DATE
> Task :ios-ui:iosSimulatorArm64Test SKIPPED
> Task :state:wasmJsNodeTest UP-TO-DATE
BUILD SUCCESSFUL in 9s

SessionScopeTest: tests="3" skipped="0" failures="0" errors="0"
state total tests=296 failures=0
```

Falha original (antes da correção, run `48454011531`):

```
SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterLogout[iosSimulatorArm64] FAILED
  ... found '2' nodes that satisfy: (Text ... contains 'R$ 777,77')
31 tests completed, 2 failed
```

## Residual Risks

- **Sintoma não reexecutado.** A causa raiz tem confiança alta: o caminho `ReadCache` →
  `PositionViewModel` foi lido no código, e os nós encontrados na falha são exatamente o total e o card
  da posição do cliente A. Mesmo assim, só o simulador arm64 confirma a correção.
- **`Dispatchers.Unconfined` e o momento da limpeza.** A correção supõe que o coletor do `StateFlow`
  é retomado de forma síncrona dentro de `logout()`/`expire()`. Se não for, os VMs do cliente B ainda
  poderiam ler o cache antes da limpeza. Nesse caso o teste continuaria falhando, e o caminho seria a
  defesa em profundidade na `Visit` (alternativa da avaliação).
- **Asserções do Extrato** (linhas 105/109) nunca chegaram a rodar no CI, porque a falha parava na
  linha 100. Elas dependem da mesma limpeza, mas podem revelar algo novo.
- **Produção**: risco teórico de conflação do `StateFlow` em `appScope` (`Dispatchers.Main`), ver
  fix.md, Follow-ups. A correção não muda isso.

## Recommendation

**Fechar o bug: verificado no CI.** (Recomendação original abaixo.)


Manter aberto até o CI confirmar. Commitar a correção (`FakeApis.kt` e os relatórios em
`.specify/bugs/session-isolation-cache/`) e fazer push em `002-ios-app`. Se o job `ios` do PR #7
terminar com `31 tests completed, 0 failed` no passo "Testes no simulador (frontend)", fechar o bug
como verificado. Se `SessionIsolationTest` continuar falhando, reabrir com `/speckit-bug-assess`
usando o novo log: provavelmente o momento da limpeza, e o caminho seria limpar o cache no fim da
`Visit`.
