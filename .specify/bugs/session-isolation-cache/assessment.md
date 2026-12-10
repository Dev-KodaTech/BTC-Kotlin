# Bug Assessment: Job `ios` do CI falha em `SessionIsolationTest` (cache de leitura do cliente anterior aparece para o próximo)

- **Slug**: session-isolation-cache
- **Created**: 2026-12-09
- **Source**: pasted text + log do GitHub Actions (`gh run view 48454011531 --log-failed`, PR #7, branch `002-ios-app`)
- **Verdict**: valid
- **Severity**: medium

## Report (verbatim or summarized)

Texto colado:

> ```
> 82 actionable tasks: 72 executed, 4 from cache, 6 up-to-date
> Configuration cache entry stored.
> Error: Process completed with exit code 1.
> ```

O texto colado é só a cauda do log. A execução que falhou é a mais recente do PR #7
(run `48454011531`, job `ios`, passo "Testes no simulador (frontend)", commit `5a5e517`). Trecho do
log:

```
com.bitcoins.frontend.iosui.SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterLogout[iosSimulatorArm64] FAILED
    kotlin.AssertionError: Failed to assert count of nodes.
    Expected not expect any node but found '2' nodes that satisfy: (Text + InputText + EditableText contains 'R$ 777,77' (ignoreCase: false))
    ... Node: Text = '[R$ 777,77]'  (l=132.0, t=234.0 — total da posição)
    ... Node: Button, Text = '[Compra em, 09/12/2026 10:00, Variação, +14,29%, Valor investido, R$ 777,77, ...]'  (card do investimento)
    at ...SessionIsolationTest.checkSecondCustomerSeesNothingOfTheFirst(SessionIsolationTest.kt:100)
com.bitcoins.frontend.iosui.SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterExpiry[iosSimulatorArm64] FAILED
    (mesma asserção, mesma linha 100)
> Task :ios-ui:iosSimulatorArm64Test FAILED
31 tests completed, 2 failed
```

## Symptom

Depois de "Sair" (ou da expiração) do cliente A e da entrada do cliente B, a aba Posição de B mostra
o investimento de A (`R$ 777,77` no total e no card) enquanto a primeira leitura de B está segurada.
O esperado (FR-019, isolamento entre tenants) é que B não veja nenhum valor de A. Os outros 29 testes
passam; o job `ios` falha e bloqueia o PR.

## Reproduction

1. Em um runner arm64 com Xcode 26.3 (como o `macos-15` do CI), em `frontend/`:
   `./gradlew :ios-ui:iosSimulatorArm64Test --tests 'com.bitcoins.frontend.iosui.SessionIsolationTest' --device "iPhone 17"`
2. Os dois testes falham na linha 100 (`onAllNodesWithText("R$ 777,77").assertCountEquals(0)`).

Não reproduzido localmente: a máquina de desenvolvimento é `x86_64` e o Kotlin/Native desativa
`iosSimulatorArm64Test` nela (`Skipping task ':ios-ui:iosSimulatorArm64Test' as task onlyIf 'Task is
enabled' is false`). O log do CI é a reprodução. Falha determinística: as duas variantes falham da
mesma forma.

## Suspected Code Paths

- `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/FakeApis.kt:338-366` (`FakeBackend`) —
  monta `IosUiDependencies` com um `ReadCache` próprio e **não liga um `SessionScope`**. Nada limpa o
  cache quando a sessão vai para `Anonymous` ou `Expired`.
- `frontend/ios-app/src/iosMain/kotlin/com/bitcoins/frontend/iosapp/IosAppDependencies.kt:70-72` — em
  produção, `SessionScope(sessionStore, storage, readCache, appScope)` faz essa limpeza. O fake não
  reproduz essa ligação.
- `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/session/SessionScope.kt:19-27` —
  limpa `storage` e `cache` em todo estado diferente de `Active`.
- `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/trading/PositionViewModel.kt:90-97` —
  o estado inicial de um `PositionViewModel` novo vem de `cache.position.get()`. Mesmo com o
  `ViewModelStore` novo da `Visit`, o VM de B começa com a posição de A, e a leitura de B está segurada
  (`holdReads`).
- `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/account/StatementViewModel.kt:257` —
  mesmo padrão (`cache.statement(null, null, 0)`). As asserções do Extrato (linhas 105/109) também
  falhariam, mas o teste para antes, na linha 100.
- `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/SessionIsolationTest.kt` — teste novo
  do commit `8dafd2d` ("Phase 10 Convergence"). Ele nunca passou no CI: o run anterior que passou
  (`48445393643`) é de antes desse commit.

## Root Cause Hypothesis

O `ReadCache` dura mais que a sessão, e quem o limpa é o `SessionScope`, ligado só em
`IosAppDependencies` (produção). O `FakeBackend` dos testes de `ios-ui` cria o cache sem essa ligação.
No teste, a `Visit` troca e o `ViewModelStore` é descartado como planejado (`BitcoinsApp.kt:70-72`,
`Visit.kt`). Mesmo assim, o `PositionViewModel` novo de B lê `cache.position`, ainda com a resposta
de A, e mostra `R$ 777,77` enquanto `trading.position()` está suspenso em `holdReads`.

O defeito está no harness de teste e não no app: em produção o `SessionScope` limpa o cache. A
segurança do isolamento, porém, depende de uma ligação externa à camada `ios-ui`, e o teste mostrou
que essa ligação é fácil de esquecer. **Confiança: alta** (o caminho de dados está claro no código e
os nós encontrados são exatamente o total e o card da posição de A).

## Proposed Remediation

**Preferred**: ligar o `SessionScope` no `FakeBackend`, igual à produção. No `FakeBackend`, guardar o
`ReadCache` em um `val readCache` e criar
`SessionScope(sessionStore, storage, readCache, CoroutineScope(Dispatchers.Unconfined))` no `init`
(ou um escopo equivalente que rode a coleta de forma síncrona). Com `Unconfined`, a limpeza acontece
na mesma pilha da troca de estado (`logout()`/`expire()`). O cache já está vazio quando o teste chama
`signIn` de B e cria os VMs novos, sem depender de `waitForIdle` para drenar outro despachante. Assim
o teste exercita o mesmo caminho de limpeza que roda em produção e continua protegendo FR-019 contra
a remoção do `SessionScope`.

**Alternatives**:
- **Defesa em profundidade na `ios-ui`**: `VisitScope` (ou `rememberVisit`) chama
  `deps.readCache.clear()` no fim da passagem, além do `SessionScope`. Prós: o isolamento passa a ser
  garantido pela própria camada que monta as telas, e um fake incompleto não quebra a garantia.
  Contras: duplica a responsabilidade (data-model.md §4 diz que o `SessionScope` é o dono da limpeza)
  e esconderia do teste a ausência do `SessionScope` no fake. Se adotada, atualizar o data-model.md.
- **Cache por cliente** (chave com o email da sessão): elimina a classe de bug, mas muda
  `ReadCache` e todos os ViewModels, um custo desproporcional para este caso.

**Files likely to change**:
- `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/FakeApis.kt` (`FakeBackend`)
- (só na alternativa) `frontend/ios-ui/src/commonMain/kotlin/com/bitcoins/frontend/iosui/Visit.kt`,
  `specs/002-ios-app/data-model.md`

**Tests to add or update**:
- `SessionIsolationTest` (as duas variantes) deve passar sem alteração: ele é o teste de regressão.
- Conferir que os demais testes de `ios-ui` que usam `FakeBackend` continuam passando. Um teste que
  dependa do cache entre "Sair" e um novo login passaria a falhar, o que seria correto.
- Opcional: um teste de `SessionScope` com `ReadCache` + transição `Active → Anonymous → Active`
  rápida, para documentar que a limpeza não se perde por conflação do `StateFlow` (ver riscos).

## Risks & Considerations

- **Conflação do `StateFlow` em produção**: o `SessionScope` coleta `store.state` em `appScope`. Se
  `Anonymous`/`Expired` e o `Active` seguinte forem emitidos antes de o coletor rodar, o estado
  intermediário pode ser perdido e o cache não seria limpo. Na prática exige login logo após sair, com
  ida e volta à rede no meio, o que torna a perda improvável. Mesmo assim, é o mesmo tipo de falha
  que este teste quer impedir. Vale confirmar o despachante de `appScope`.
- `Dispatchers.Unconfined` no fake: a limpeza roda dentro do `logout()`/`expire()` chamado pela UI.
  Não há efeito colateral além de limpar mapas em memória.
- Os avisos `runComposeUiTest is deprecated` (API v2 usa `StandardTestDispatcher`) não causam esta
  falha, mas uma migração futura para a v2 muda o momento em que as corrotinas rodam e pode afetar
  testes que dependem de `waitForIdle`.
- O job `ios` já teve falhas intermitentes em `Sc001FlowTest` (ver `.specify/bugs/iso-ci/`). Nesta
  execução ele passou; a falha atual é outra e determinística.

## Open Questions

- [NEEDS CLARIFICATION: adotar também a defesa em profundidade (limpar o cache no fim da `Visit`) ou manter o `SessionScope` como dono único da limpeza, como diz data-model.md §4?]
- [NEEDS CLARIFICATION: qual despachante o `appScope` de `IosAppDependencies` usa? Ele determina o risco real de conflação descrito acima.]
