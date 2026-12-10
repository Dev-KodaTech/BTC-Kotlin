# Bug Fix: `FakeBackend` sem `SessionScope` deixava o cache do cliente anterior visível ao próximo

- **Slug**: session-isolation-cache
- **Fixed**: 2026-12-09
- **Assessment**: ./assessment.md
- **Status**: applied

## Summary

O `FakeBackend` dos testes de `ios-ui` agora liga um `SessionScope` ao `SessionStore`, ao
`InMemorySessionStorage` e ao `ReadCache` dele, como `IosAppDependencies` faz em produção. Sair ou
expirar passa a apagar a cópia para leitura. O `PositionViewModel` (e o `StatementViewModel`) do
cliente seguinte começa vazio, e não com os dados do anterior.

## Changes

| File | Change | Notes |
|------|--------|-------|
| `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/FakeApis.kt` | modified | `ReadCache` extraído para `private val readCache`; `init` cria `SessionScope(sessionStore, storage, readCache, CoroutineScope(Dispatchers.Unconfined))`; 3 imports novos |

## Diff Highlights (optional)

```kotlin
val sessionStore = SessionStore(storage) { Clock.System.now() }
private val readCache = ReadCache { Clock.System.now() }

init {
    // Como em IosAppDependencies: sair ou expirar apaga a sessão e a cópia para leitura (FR-019).
    // Unconfined: a limpeza roda dentro de logout()/expire(), antes do login seguinte.
    SessionScope(sessionStore, storage, readCache, CoroutineScope(Dispatchers.Unconfined))
}

val dependencies =
    IosUiDependencies(
        ...
        readCache = readCache,
```

Com `Dispatchers.Unconfined`, o coletor do `StateFlow` é retomado na mesma pilha da atribuição
`mutableState.value = ...` (`SessionStore.logout()`/`expire()`). O cache já está vazio quando o teste
chama `signIn` do segundo cliente, sem depender de `waitForIdle` para drenar outro despachante.

## Tests Added or Updated

- Nenhum teste novo, como previa a avaliação. O teste de regressão é o existente:
  - `SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterLogout` — depois de "Sair",
    o cliente B não vê `R$ 777,77`/`R$ 888,88` na Posição nem `R$ 1.234,56` no Extrato.
  - `SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterExpiry` — o mesmo, depois
    da expiração.
- Impacto nos demais testes de `ios-ui` que usam `FakeBackend` (`Sc001FlowTest`,
  `UnconfirmedExitTest`, `ExitBlockedWhileSubmittingTest`, `KeyboardDismissTest`): nenhum deles
  chama `logout()`/`expire()` nem "Sair". O `SessionScope` só limpa, na construção, o `storage` ainda
  vazio (estado inicial `Anonymous`), como em produção.

## Local Verification

- Commands run:
  - `./gradlew :ios-ui:compileTestKotlinIosSimulatorArm64 :ios-ui:linkDebugTestIosSimulatorArm64 ktlintCheck detekt`
    (em `frontend/`) → **BUILD SUCCESSFUL**. O código de teste compila e linka, e ktlint e detekt
    passam em todos os módulos (o passo de lint do CI).
- **Não executado**: `:ios-ui:iosSimulatorArm64Test`. A máquina local é `x86_64` e o Kotlin/Native
  desativa a tarefa (`onlyIf 'Task is enabled' is false`). A confirmação de que os 31 testes passam
  depende do job `ios` do CI (runner arm64), ou de rodar em um Mac Apple Silicon:
  `./gradlew :ios-ui:iosSimulatorArm64Test --device "iPhone 17"`.

## Deviations from Assessment

Nenhuma. Foi aplicada a remediação preferida. A defesa em profundidade (limpar o cache no fim da
`Visit`) não foi adotada: ela continua como pergunta aberta na avaliação e mudaria o
`data-model.md` §4.

## Follow-ups

- Confirmar no CI (job `ios`, PR #7) que `SessionIsolationTest` passa e que o job fica verde.
- Pergunta aberta da avaliação, agora respondida: `appScope` usa `Dispatchers.Main + SupervisorJob()`
  (`IosAppDependencies.kt:42`). O risco teórico de conflação existe só se `Anonymous`/`Expired` e o
  `Active` seguinte forem emitidos antes de o Main despachar o coletor. Com um login de rede no meio,
  isso é improvável. Para eliminá-lo, avaliar a defesa em profundidade na `Visit` ou fazer o
  `SessionStore.start()` limpar o cache. As duas opções pedem atualizar o data-model.md.
- Opcional: teste em `state` (`SessionScopeTest`) para a sequência rápida
  `Active → Anonymous → Active` com o `ReadCache`, para documentar o comportamento sob conflação.
