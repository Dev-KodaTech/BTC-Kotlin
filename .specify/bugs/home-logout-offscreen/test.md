# Bug Verification: `SessionIsolationTest` tocava em "Sair" fora da janela e não deslogava (botão abaixo da dobra do novo Início)

- **Slug**: home-logout-offscreen
- **Tested**: 2026-12-10
- **Assessment**: ./assessment.md
- **Fix**: ./fix.md
- **Result**: verified

## Summary

**Atualização (CI, commit `d9a469c` "Design CI", run `48682289850`, PR #9)**: o job `ios` passou
(4m11s). A tarefa `:ios-ui:iosSimulatorArm64Test` foi executada (não `SKIPPED`) no runner arm64 e
terminou com `BUILD SUCCESSFUL in 2m 59s`, sem nenhuma linha `FAILED`: as duas variantes de
`SessionIsolationTest` passam, inclusive a nova asserção do subtítulo do login após "Sair". O job
`build` também passou (5m34s). Resultado promovido de `partial` para `verified`. O texto abaixo é a
verificação local original.

A correção compila, linka para o simulador arm64 e passa no lint de todos os módulos (o passo de
lint do CI). Mas a reprodução (`SessionIsolationTest` no simulador iOS arm64) **não foi executada**:
a máquina local é `x86_64` e o Kotlin/Native desativa `:ios-ui:iosSimulatorArm64Test` neste host,
como nos bugs `iso-ci` e `session-isolation-cache`. A correção também ainda não foi commitada nem
enviada ao PR #9, então não há execução do CI com ela. Sem o simulador não dá para afirmar que o
sintoma sumiu; o resultado fica em `partial` até o job `ios` do CI passar.

## Checks Performed

| Check | Command / Action | Result | Notes |
|-------|------------------|--------|-------|
| Reproduction (post-fix) | `./gradlew :ios-ui:iosSimulatorArm64Test --device "iPhone 17"` (em `frontend/`) | not-run | `Skipping task ':ios-ui:iosSimulatorArm64Test' as task onlyIf 'Task is enabled' is false`: host `x86_64`, sem alvo `iosX64` no projeto |
| New / updated tests | `SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterLogout` — mesmo comando acima | not-run | Mesmo motivo. O código de teste compila e linka: `:ios-ui:compileTestKotlinIosSimulatorArm64` e `:ios-ui:linkDebugTestIosSimulatorArm64` → OK (UP-TO-DATE após o build de 3m10s do `/speckit-bug-fix`) |
| Regression suite (ios-ui, 35 testes) | `:ios-ui:iosSimulatorArm64Test` | not-run | Mesmo motivo. Análise estática: a mudança é só em `SessionIsolationTest.kt` (`git diff --stat`: 1 arquivo, +6/−1); nenhum outro teste é afetado |
| Lint / type-check | `./gradlew ktlintCheck detekt` (todos os módulos, como o passo do CI) | pass | Todos UP-TO-DATE após a reexecução do `/speckit-bug-fix`; `BUILD SUCCESSFUL in 5s` |
| Premissa: ancestral rolável para `performScrollTo()` | leitura de `HomeScreen.kt` | pass | `Modifier.verticalScroll(rememberScrollState())` na `Column` do Início (linha 116) |
| Premissa: subtítulo do login único | `grep 'Acesse sua conta' ios-ui/src/commonMain` | pass | 1 ocorrência (`LoginScreen.kt:36`); a asserção `onNodeWithText(LOGIN_SUBTITLE)` não casa com mais de um nó |
| Premissa: `--device` em outros alvos | — | n/a | Observação: `--device` é opção só da tarefa de teste e precisa vir logo depois dela na linha de comando; posta depois de `detekt` o Gradle falha em 2s ("BUILD FAILED") sem relação com a correção |
| CI (job `ios`, PR #9) | push de `d9a469c` em `002-ios-app` → run `48682289850` | pass | Job `ios` ✓ (4m11s): `:ios-ui:iosSimulatorArm64Test` executado no simulador arm64, `BUILD SUCCESSFUL in 2m 59s`, sem `FAILED`; job `build` ✓ (5m34s) |

## Output Excerpts

CI (run `48682289850`, job `ios`, passo "Testes no simulador (frontend)"):

```
> Task :ios-ui:iosSimulatorArm64Test
BUILD SUCCESSFUL in 2m 59s
```
(Sem linha `tests completed, N failed`: o Gradle só a imprime quando há falha.)

```
> Task :ios-ui:compileTestKotlinIosSimulatorArm64 UP-TO-DATE
> Task :ios-ui:linkDebugTestIosSimulatorArm64 UP-TO-DATE
> Task :ios-ui:iosSimulatorArm64Test SKIPPED
> Task :ios-ui:ktlintCheck UP-TO-DATE
> Task :ios-ui:detekt UP-TO-DATE
BUILD SUCCESSFUL in 5s
Skipping task ':ios-ui:iosSimulatorArm64Test' as task onlyIf 'Task is enabled' is false.
```

Falha original (antes da correção, run `48655269039`, commit `734ec02`):

```
SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterLogout[iosSimulatorArm64] FAILED
  Did not expect any node but found '2' nodes that satisfy: (Text ... contains 'R$ 777,77')
  at SessionIsolationTest.kt:100
35 tests completed, 1 failed
```

## Residual Risks

- **Sintoma não reexecutado localmente** (reexecutado no CI, ver Summary). A causa raiz tem confiança alta para "o logout não aconteceu" e
  média-alta para o mecanismo (toque fora do viewport). Se o mecanismo for outro (por exemplo, o
  toque chegar ao botão e o logout ainda assim não trocar a `Visit`), a nova asserção do subtítulo do
  login falhará no CI logo após o "Sair", e isso já aponta para a hipótese alternativa.
- **`performScrollTo()` e a altura da janela.** Se "Sair" por acaso já estiver visível em outra
  configuração de janela, `performScrollTo()` é inócuo; não há risco de regressão por ele.
- **Fragilidades de produto apontadas na avaliação** (posição de "Sair" no Início; `Active(A) →
  Active(B)` sem limpeza) continuam abertas e não são cobertas por esta correção.
- **Terceira ocorrência da mesma classe de falha** (nó abaixo da dobra em `verticalScroll`); sem um
  padrão no módulo, tende a voltar quando telas crescerem.

## Recommendation

**Fechar o bug: verificado no CI.** (Recomendação original abaixo.)

Manter aberto até o CI confirmar. Commitar a correção (`SessionIsolationTest.kt` e os relatórios em
`.specify/bugs/home-logout-offscreen/`) e fazer push em `002-ios-app` (PR #9). Se o job `ios`
terminar com `35 tests completed, 0 failed` (ou sem linha de falha) no passo "Testes no simulador
(frontend)", promover este resultado para `verified` e fechar o bug. Se `SessionIsolationTest`
falhar na asserção do subtítulo do login, o toque chegou ao botão e o problema está na transição de
sessão: reabrir com `/speckit-bug-assess` usando o novo log. Se falhar de novo na linha 100 (agora
mais abaixo), rerodar a avaliação com o log.
