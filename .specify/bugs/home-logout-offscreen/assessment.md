# Bug Assessment: Job `ios` do CI falha em `SessionIsolationTest` (clique em "Sair" não desloga: botão abaixo da dobra do novo Início)

- **Slug**: home-logout-offscreen
- **Created**: 2026-12-10
- **Source**: pasted text + log do GitHub Actions (`gh run view 48655269039 --log-failed`, PR #9, branch `002-ios-app`, commit `734ec02` "Design IOS")
- **Verdict**: valid
- **Severity**: high

## Report (verbatim or summarized)

Texto colado:

> ```
> BUILD FAILED in 2m 52s
> Configuration cache entry stored.
> Error: Process completed with exit code 1.
> ```

O texto colado é só a cauda do log. A execução que falhou é a mais recente da branch (run
`48655269039`, workflow `frontend`, job `ios`, passo "Testes no simulador (frontend)"). O job `build`
(ubuntu) passou. Trecho do log:

```
com.bitcoins.frontend.iosui.SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterLogout[iosSimulatorArm64] FAILED
    kotlin.AssertionError: Failed to assert count of nodes.
    Reason: Did not expect any node but found '2' nodes that satisfy: (Text + InputText + EditableText contains 'R$ 777,77' (ignoreCase: false))
    Nodes found:
    1) Node #2100 at (l=132.0, t=275.0, r=206.0, b=299.0)px
       Text = '[R$ 777,77]'                                   (total "Valor investido" da aba Posição)
    2) Node #2120 at (l=112.0, t=543.0, r=384.0, b=753.0)px
       Role = 'Button'
       Text = '[Compra em, 09/12/2026 10:00, Valor investido, R$ 777,77, Preço de compra, R$ 264.100,00, +14,29%, R$ 888,88]'
                                                              (card do investimento do cliente A)
        at ...SessionIsolationTest.checkSecondCustomerSeesNothingOfTheFirst(SessionIsolationTest.kt:100)
> Task :ios-ui:iosSimulatorArm64Test FAILED
35 tests completed, 1 failed
BUILD FAILED in 2m 52s
```

Só a variante **após "Sair"** falhou. A variante **após expiração**
(`theNextCustomerSeesNothingOfThePreviousOneAfterExpiry`) passou, assim como os outros 33 testes.

Histórico relevante:
- Run `48596373507` (commit `9a40e2a`, "Phase 13 Convergence", imediatamente anterior): job `ios` verde, as duas variantes passando.
- Run `48655269039` (commit `734ec02`, "Design IOS"): a variante "após Sair" volta a falhar na mesma linha 100.
- O bug `.specify/bugs/session-isolation-cache/` (fechado em 2026-12-09) tinha o mesmo sintoma, mas outra causa (o `FakeBackend` não ligava o `SessionScope`). Aquela correção continua no lugar (`FakeApis.kt:366-371`); este é um bug novo introduzido pelo redesign.

## Symptom

No teste, depois que o cliente A toca em "Sair" no Início e o cliente B entra, a aba Posição de B
mostra o investimento de A (`R$ 777,77` no total e no card). O esperado (FR-019, isolamento entre
tenants) é que B não veja nada de A. O job `ios` falha e bloqueia o PR #9.

Na prática, o que acontece é anterior à troca de cliente: **o toque em "Sair" não desloga**. O
teste segue com a sessão de A ainda ativa, `signIn(B)` troca `Active(A)` por `Active(B)` sem passar
por `Anonymous`, e nada é limpo (nem a `Visit`, nem o `ViewModelStore`, nem o `ReadCache`).

## Reproduction

1. Em um runner arm64 com Xcode 26.3 (como o `macos-15` do CI), em `frontend/`:
   `./gradlew :ios-ui:iosSimulatorArm64Test --tests 'com.bitcoins.frontend.iosui.SessionIsolationTest' --device "iPhone 17"`
2. `theNextCustomerSeesNothingOfThePreviousOneAfterLogout` falha na linha 100; a variante `AfterExpiry` passa.

Não reproduzido localmente: a máquina de desenvolvimento é `x86_64` e o Kotlin/Native desativa
`iosSimulatorArm64Test` nela (ver `.specify/bugs/session-isolation-cache/test.md`). O log do CI é a
reprodução. A falha é determinística: depende só do layout do Início e do tamanho fixo da janela do
teste.

## Suspected Code Paths

- `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/SessionIsolationTest.kt:38` —
  `onNodeWithText("Sair").performClick()` sem `performScrollTo()`. O nó existe na árvore semântica
  (por isso não há erro de "node not found"), mas o toque é injetado nas coordenadas do nó dentro da
  janela, e um nó totalmente rolado para fora do viewport não recebe o toque.
- `frontend/ios-ui/src/commonMain/kotlin/com/bitcoins/frontend/iosui/home/HomeScreen.kt:112-136` —
  o novo Início é uma `Column` com `verticalScroll` e, antes do `TextButton("Sair")` (linha 133), vêm
  `HomeHeader`, `PatrimonyHero`, `BalanceCards` (A tem posição, então aparecem), `HomeActionsRow`
  (Comprar/Vender/Depositar em `FlowRow`), `QuoteCard`, `LastMovementCard` (A tem um depósito) e
  `VolumeCard`. Na largura de iPhone do teste (400 dp) a soma passa com folga dos ~768 px da janela
  padrão do `runComposeUiTest` (o card da Posição no log termina em `b=753`, confirmando a altura).
  O Início anterior (`git show 9a40e2a:.../HomeScreen.kt:87-92`) tinha só `BalanceCard`, ações,
  `QuoteCard` e `VolumeCard` antes de "Sair", e o botão ainda cabia na tela.
- `frontend/ios-ui/src/commonMain/kotlin/com/bitcoins/frontend/iosui/CustomerArea.kt:244` —
  `onLogout = deps.sessionStore::logout`. A ligação está correta; o problema é que o `onClick` nunca
  é disparado no teste.
- `frontend/ios-ui/src/commonMain/kotlin/com/bitcoins/frontend/iosui/Visit.kt:34-40` e
  `BitcoinsApp.kt:71-74` — a `Visit` só é trocada em `Anonymous`/`Expired`. Como o estado vai direto
  de `Active(A)` para `Active(B)` (`SessionStore.start`), a mesma `Visit`, o mesmo `NavController` e o
  mesmo `ViewModelStore` continuam.
- `frontend/ios-ui/src/commonMain/kotlin/com/bitcoins/frontend/iosui/BitcoinsApp.kt:190-196` —
  `openTab` com `restoreState = true`: ao tocar em "Posição", a entrada `PositionTab` salva de A é
  restaurada com o `PositionViewModel` de A (`CustomerArea.kt:149-151`, `viewModel(viewModelStoreOwner = entry)`),
  que já tem `R$ 777,77` carregado. É exatamente o total e o card encontrados no log.
- `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/session/SessionScope.kt:19-27` —
  limpa só em estado diferente de `Active`; sem a transição por `Anonymous`, não roda. (Comportamento
  correto; citado para explicar por que a correção anterior não ajuda aqui.)
- `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/Sc001FlowTest.kt:110-140` —
  precedente no mesmo módulo: depois do bug `iso-ci`, os nós abaixo da dobra passaram a usar
  `performScrollTo()` antes de `assertIsDisplayed()`/`performClick()`. O commit `734ec02` adaptou
  `Sc001FlowTest`, `UnconfirmedExitTest`, `ExitBlockedWhileSubmittingTest`, `KeyboardDismissTest` e
  `StatementRereadTest` ao redesign (tag `ADVANCE_TAG`, "Patrimônio total"), mas não tocou em
  `SessionIsolationTest`.

Por que a variante de expiração passa: ela chama `backend.sessionStore.expire()` direto, sem UI. O
estado vai a `Expired`, o `SessionScope` limpa o cache e a `Visit` é trocada. O cliente A também
termina em outra aba (Extrato), não no Início.

Por que B aparece como logado mesmo sem logout: `onNodeWithText("Bruno Lima").assertIsDisplayed()`
(linha 96) passa porque o `HomeHeader` lê o nome do `SessionState` atual (`CustomerArea.kt:217,236`),
que já é `Active(B)`. A asserção não distingue "B entrou numa `Visit` nova" de "B sobrescreveu a sessão
de A na mesma `Visit`".

## Root Cause Hypothesis

O redesign do Início (commit `734ec02`) acrescentou blocos antes do botão "Sair" (patrimônio,
cartões de saldo, última movimentação), e o botão passou a ficar abaixo da dobra na janela de
400 dp × ~768 px do teste. `SessionIsolationTest` toca em "Sair" com `performClick()` sem rolar até
ele; o toque cai fora do viewport e o `onClick` não dispara. A sessão de A continua ativa, `signIn(B)`
sobrescreve `Active(A)` por `Active(B)` sem passar por `Anonymous`, e a `Visit`, o `ViewModelStore` e
a pilha salva da aba Posição (com o `PositionViewModel` de A) sobrevivem. Ao abrir Posição, B vê a
posição de A restaurada.

**Confiança: alta** para "o logout não aconteceu" (explica todos os sinais: só a variante com UI
falha; os nós encontrados são da aba Posição restaurada; a correção do `SessionScope` continua no
lugar; o commit anterior passava). **Média-alta** para o mecanismo exato (toque fora do viewport):
é o mesmo padrão já diagnosticado e corrigido em `iso-ci`, e a estimativa de altura do novo Início
sustenta, mas a altura real da janela de teste não foi medida.

O defeito está no teste, não no aplicativo: em um iPhone real o usuário rola até "Sair". Dito isso,
o teste expõe duas fragilidades reais: (a) "Sair" ficou no fim de uma tela longa, em baixa
descoberta; (b) `SessionStore.start()` em cima de uma sessão `Active` de outro cliente não dispara
nenhuma limpeza (FR-019 depende da passagem por `Anonymous`/`Expired`). A segunda não é alcançável
pela UI hoje (o login só aparece na área anônima), mas é uma garantia que vive em uma única
transição de estado.

## Proposed Remediation

**Preferred**: corrigir o teste para rolar até "Sair" antes de tocar e confirmar que o logout
ocorreu antes de prosseguir. Em `SessionIsolationTest.kt:38`:

```kotlin
onNodeWithText("Sair").performScrollTo().performClick()
waitForIdle()
// O logout de fato levou ao login (Visit nova); falha aqui, com mensagem clara, se o toque não pegar.
onNodeWithText("Acesse sua conta para continuar.").assertIsDisplayed()
```

`performScrollTo()` exige ancestral com semântica de rolagem: a `Column` do Início usa
`verticalScroll`, então atende (mesmo requisito já verificado em `iso-ci`). A asserção
intermediária transforma uma falha futura do mesmo tipo em "login não apareceu" em vez de "B vê
dados de A", e documenta no teste que o isolamento depende da transição por `Anonymous`. Importar
`androidx.compose.ui.test.performScrollTo`.

**Alternatives**:
- **Tag de teste para o botão** (`LOGOUT_TAG` em `HomeScreen.kt`, como `ADVANCE_TAG` em
  `OperationScaffold`): desacopla o teste do texto "Sair" (que também é o rótulo do botão do
  `ExitGuard`, `UNCONFIRMED_EXIT_LEAVE`). Não resolve sozinho: continua precisando de
  `performScrollTo()`. Vale combinar com a preferida se o time quiser padronizar.
- **Mover "Sair" para o topo do Início** (ícone/ação no `HomeHeader`, ao lado das iniciais): resolve
  o teste sem rolar e melhora a descoberta da ação. É decisão de produto/design (canvas "Opção A, fundo
  claro") e muda `HomeHeader`/`HomeScreen`; fora do escopo de uma correção de CI, mas vale registrar.
- **Defesa em profundidade no `SessionStore.start()`** (ou no `SessionScope`): tratar
  `Active(A) → Active(B)` com e-mail diferente como fim de sessão (limpar `storage`, `cache` e trocar a
  `Visit`). Fecha a fragilidade (b) acima, mas muda `data-model.md §4` e a semântica de `Visit`; só se
  o time quiser essa garantia. Não é necessário para o CI voltar a passar.

**Files likely to change**:
- `frontend/ios-ui/src/commonTest/kotlin/com/bitcoins/frontend/iosui/SessionIsolationTest.kt`
- (só nas alternativas) `frontend/ios-ui/src/commonMain/kotlin/com/bitcoins/frontend/iosui/home/HomeScreen.kt`,
  `frontend/state/src/commonMain/kotlin/com/bitcoins/frontend/state/session/SessionStore.kt`,
  `specs/002-ios-app/data-model.md`

**Tests to add or update**:
- `SessionIsolationTest.theNextCustomerSeesNothingOfThePreviousOneAfterLogout`: `performScrollTo()`
  antes do clique em "Sair" e asserção de que a tela de login apareceu (acima). É o teste de regressão;
  deve passar sem outras mudanças.
- `theNextCustomerSeesNothingOfThePreviousOneAfterExpiry`: sem mudança (já passa). Opcional: também
  afirmar o login com `SESSION_EXPIRED` visível, pela simetria.
- Varredura preventiva nos outros testes de `ios-ui` que clicam em nós do Início sem rolar
  (`UnconfirmedExitTest`, `Sc001FlowTest` clicam em "Depositar"/"Comprar", que ficam acima da dobra;
  nesta execução passaram). Nada a mudar, mas conferir se o Início crescer de novo.

## Risks & Considerations

- **Mesma classe de bug de `iso-ci`**: a janela do `runComposeUiTest` tem altura fixa, e toda tela
  com `verticalScroll` que cresce pode empurrar um nó para fora dela. Clique em nó fora do viewport
  não lança exceção; o teste segue e falha longe da causa. Padrão para o módulo: `performScrollTo()`
  antes de `performClick()`/`assertIsDisplayed()` em qualquer nó que não esteja no topo da tela, ou
  afirmar o efeito do clique logo depois.
- **Correção anterior intacta**: a ligação do `SessionScope` no `FakeBackend`
  (`session-isolation-cache`) continua e segue necessária; não reabrir aquele bug.
- **Produto**: "Sair" no fim de uma Home longa é pouco descobrível. Se o design mover o botão para o
  cabeçalho, o `performScrollTo()` fica inócuo, mas não quebra.
- **Sem risco de API, migração ou segurança**: a correção preferida só muda código de teste.
- **Verificação local impossível** (`x86_64`): a confirmação depende do job `ios` do CI ou de um Mac
  Apple Silicon, como nos dois bugs anteriores.
- Observação lateral, fora do escopo: `BitcoinsApp.kt:15-53` ficou com vários imports não usados
  após a extração de `CustomerArea.kt`; o lint do CI não reclamou, então não bloqueia.

## Open Questions

- [NEEDS CLARIFICATION: o time quer a defesa em profundidade para `Active(A) → Active(B)` sem passar por `Anonymous` (alternativa 3), ou manter o `SessionScope` como dono único da limpeza, como diz data-model.md §4?]
- [NEEDS CLARIFICATION: "Sair" deve continuar no fim do Início, ou o design prevê movê-lo para o cabeçalho? Isso decide se vale a alternativa 2 além da correção do teste.]
