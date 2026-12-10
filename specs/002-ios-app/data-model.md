# Data Model: Aplicativo iOS da Plataforma Bitcoins

**Feature**: `002-ios-app` | **Date**: 2026-12-08 | **Plan**: [plan.md](./plan.md)

O aplicativo não tem banco de dados nem entidades de negócio próprias: todas as entidades são as
da 001 ([data-model.md](../001-bitcoin-investment-platform/data-model.md)) e chegam prontas pelos
contratos de [openapi.yaml](../001-bitcoin-investment-platform/contracts/openapi.yaml). Este
documento descreve apenas o **estado transitório em memória** (Key Entities da spec): a sessão
local, a cópia local para leitura, o pedido pendente e o estado de conectividade. Nada aqui é
gravado no armazenamento do aparelho (FR-018, FR-020); tudo é descartado ao sair, ao expirar a
sessão e ao encerrar o aplicativo (FR-019).

Onde cada peça vive: `frontend/state` (`commonMain`), compartilhado com a web. O que já existe é
reaproveitado; o que é novo está marcado como **novo**.

## 1. Sessão local

### 1.1 `SessionState` (existente, `state/session`)

| Estado | Campos | Significado |
|---|---|---|
| `Anonymous` | — | sem sessão; é o estado inicial de toda abertura do aplicativo (FR-018) |
| `Active` | `token`, `expiresAt: Instant`, `customerName`, `customerEmail` | sessão em curso; `expiresAt` vem de `LoginResponse.expiresAt` (2 horas) |
| `Expired` | `notice: String?` | a sessão terminou por expiração; a tela de login mostra "sessão expirou" e, se houver, o motivo adicional em `notice` (por exemplo, operação em voo, seção 5) |

Transições (todas em `SessionStore`):

```text
Anonymous ──start(login ok)──▶ Active ──logout()──▶ Anonymous
                                  │
                                  ├──expire(): API respondeu UNAUTHENTICATED (FR-017a)──▶ Expired
                                  └──expire(): relógio ≥ expiresAt (FR-017b)───────────▶ Expired
Expired ──start(login ok)──▶ Active
```

- FR-017b é verificada em três momentos: a cada uso do token (`currentToken()`, já existente), ao
  voltar ao primeiro plano e no instante exato de `expiresAt` enquanto o aplicativo está em primeiro
  plano (`SessionExpiryWatcher`, novo, seção 1.3).
- Não há renovação, refresh token nem aviso prévio (FR-016, FR-017).
- `SessionStore.expire(notice: String? = null)` preenche `Expired.notice`; a recusa `UNAUTHENTICATED` vinda do `ApiClient` e `checkExpiry()` chamam `expire()` sem motivo. Uma chamada com motivo sobrescreve um `Expired(null)` anterior. `SessionScope` (seção 4) não apaga o motivo: ele vive no `SessionState`, não no storage nem no cache. `rememberVisit` (`ios-ui`, `Visit.kt`) é o único ponto que leva ao login por fim de sessão e leva `notice` consigo: troca a navegação e o `ViewModelStore` da passagem, descartando o estado guardado das abas (T117).

### 1.2 `SessionStorage` e `InMemorySessionStorage` (porta existente; implementação **nova**)

`SessionStorage` é a porta chave-valor usada por `SessionStore` e `PendingRequests`. Na web a
implementação é o `sessionStorage` do navegador; no iOS é um `MutableMap<String, String>` em
memória (`InMemorySessionStorage`, em `commonMain`, também usado pelos testes). Consequências:

- Toda abertura do aplicativo começa em `Anonymous`: `SessionStore.restore()` não encontra nada.
- `clear()` apaga todas as chaves de uma vez; é chamado por `SessionScope` (seção 4) ao sair e ao
  expirar, o que também apaga as chaves de pedidos pendentes (FR-019). Essa é uma diferença
  deliberada em relação à web, que mantém chaves pendentes após o "Sair" do mesmo cliente.

### 1.3 `SessionExpiryWatcher` (**novo**, `state/session`)

Observa `SessionStore.state`; com `Active`, agenda `checkExpiry()` para `expiresAt - now()` e
também o executa a cada evento de primeiro plano de `AppLifecycle` (seção 3.2). `checkExpiry()`
é o `currentToken()` já existente, exposto com nome próprio. Testável em `commonTest` com relógio
injetado e `kotlinx-coroutines-test` (tempo virtual).

## 2. Cópia local para leitura (`ReadCache`, **novo**, `state/cache`)

Último valor obtido de cada consulta, com o instante em que foi obtido, exclusivamente para o modo
somente leitura (FR-020, FR-022). Pertence a um único cliente: é esvaziado junto com a sessão.

### 2.1 `CachedValue<T>`

| Campo | Tipo | Descrição |
|---|---|---|
| `value` | `T` | a resposta da API como foi recebida (DTO de `/shared/contracts`), sem reinterpretação |
| `fetchedAt` | `Instant` | instante da resposta; exibido como "obtido em dd/MM/yyyy HH:mm" (America/Sao_Paulo) quando o valor é mostrado em modo somente leitura |

### 2.2 Chaves do cache

| Chave | Valor | Quem grava | Quem lê |
|---|---|---|---|
| `balance` | `BalanceResponse` | `HomeViewModel`, `DepositViewModel`, `PurchaseViewModel`, `SaleViewModel` (após sucesso de consulta ou de operação) | `HomeViewModel`, telas de operação |
| `quote` | `QuoteResponse` | `HomeViewModel`, `PurchaseViewModel`, `SaleViewModel` | os mesmos |
| `dailyVolume` | `DailyVolumeResponse` | `HomeViewModel` | `HomeViewModel` |
| `position` | `PositionResponse` | `PositionViewModel` | `PositionViewModel` |
| `statement(filter, page)` | `StatementResponse` | `StatementViewModel`, uma entrada por `(from, to, page)` | `StatementViewModel` |
| `quoteHistory` | `QuoteHistoryResponse` | `QuoteHistoryViewModel` | `QuoteHistoryViewModel` |

Regras:

- **Gravação**: só em `ApiResult.Success`. Recusa da API, falha de transporte e resposta inesperada
  nunca gravam.
- **Leitura**: o ViewModel inicia o estado da tela com o valor em cache, se houver, e pede
  `refresh()`; em `NetworkFailure` ou em `ApiFailure` com `SERVICE_UNAVAILABLE`/`INTERNAL_ERROR`, a
  tela mantém o valor em cache marcado como **possivelmente defasado** com `fetchedAt` e a causa
  (seção 3.1). Sem valor em cache, a tela mostra "não há dados disponíveis sem rede" (US5, cenário 3),
  sem mensagem genérica (SC-009).
- **Operações nunca leem o cache**: depósito, compra e venda exigem rede (FR-021) e usam só a
  resposta da API.
- **Limpeza**: `clear()` por `SessionScope` (seção 4). Ao encerrar o aplicativo, o processo morre e a
  memória vai junto; não há gravação em disco em nenhum momento.
- **Páginas do extrato**: ao perder a rede durante a rolagem, as páginas já em cache continuam
  visíveis e a página seguinte fica "indisponível até a rede voltar" (Edge Cases).

### 2.3 Estado de defasagem exposto às telas (`Freshness`, **novo**)

Cada `UiState` de consulta ganha um campo `freshness`:

| Valor | Quando | O que a tela mostra |
|---|---|---|
| `Fresh` | último `refresh()` bem-sucedido | nada além dos dados |
| `Stale(fetchedAt: String, cause: StaleCause)` | `refresh()` falhou por transporte ou servidor e há valor em cache | aviso "possivelmente defasado, obtido em …" com a causa; anunciado pelo leitor de tela (`liveRegion`) |
| `Unavailable(cause: StaleCause)` | `refresh()` falhou e não há valor em cache | "não há dados disponíveis sem rede" ou "plataforma indisponível" |

`StaleCause`: `OFFLINE` ("sem rede no aparelho") ou `PLATFORM_UNAVAILABLE` ("plataforma indisponível": rede presente, mas tempo esgotado, conexão recusada, resposta fora do contrato ou `SERVICE_UNAVAILABLE`/`INTERNAL_ERROR`). A distinção vem de `ApiResult.NetworkFailure.cause` (seção 3.1). `StaleCause` é um enum separado de `NetworkFailureCause` porque também cobre recusas de servidor e resposta fora do contrato, que não são falhas de transporte; os dois usam os mesmos nomes de valor para a mesma causa apresentada. Isto implementa FR-024 e US5 cenário 5.

## 3. Conectividade e transporte

### 3.1 `ApiResult.NetworkFailure(cause)` (existente, **alterado**, `data`)

`NetworkFailure` deixa de ser `data object` e passa a `data class NetworkFailure(val cause:
NetworkFailureCause)`, com `NetworkFailureCause { OFFLINE, PLATFORM_UNAVAILABLE }`. O `ApiClient`
decide a causa na fronteira com a rede: ao capturar a exceção do motor, consulta a porta
`networkAvailable: () -> Boolean` (web: sempre `true`; iOS: `Connectivity.online.value`). Tempo
esgotado (plugin `HttpTimeout`) é `PLATFORM_UNAVAILABLE` com rede presente e `OFFLINE` sem rede. Os
demais casos de `ApiResult` não mudam.

### 3.2 Portas de plataforma (**novas**, `state/platform`)

| Porta | Forma | Implementação iOS (`ios-app`) | Implementação web |
|---|---|---|---|
| `Connectivity` | `val online: StateFlow<Boolean>` | `NWPathMonitor` (`platform.Network`): `online = status == satisfied` | não usada; `ApiClient` recebe `{ true }` |
| `AppLifecycle` | `val foreground: Flow<Unit>` (emite ao voltar ao primeiro plano) | `NSNotificationCenter` + `UIApplicationDidBecomeActiveNotification` | não usada |

### 3.3 `ConnectivityState` (derivado)

Não é uma classe: é a combinação que as telas observam.

| `Connectivity.online` | último `refresh()` | Modo | Operações |
|---|---|---|---|
| `true` | sucesso | normal | permitidas |
| `true` | `PLATFORM_UNAVAILABLE` ou servidor | somente leitura, causa "plataforma indisponível" | o toque em Depositar/Comprar/Vender abre a folha (FR-008a exige só rede); a API decide |
| `false` | qualquer | somente leitura, causa "sem rede" | recusadas **antes** da folha de confirmação, sem gerar chave (FR-021, FR-008a) |

### 3.4 `RefreshTriggers` (**novo**, `state/platform`)

`Flow<RefreshReason>` que emite `FOREGROUND` a cada evento de `AppLifecycle.foreground` e
`NETWORK_RESTORED` na transição `false → true` de `Connectivity.online`. A tela em uso coleta e
chama `refresh()` do seu ViewModel (FR-011a, FR-023). Não emite em intervalo fixo nem em segundo
plano (FR-011a). Testável em `commonTest` com fluxos falsos.

## 4. Escopo da sessão (`SessionScope`, **novo**, `state/session`)

Coordena a limpeza exigida por FR-019 e FR-020: observa `SessionStore.state` e, em toda transição
para `Anonymous` ou `Expired`, chama `InMemorySessionStorage.clear()` e `ReadCache.clear()`.
Depois disso nenhum objeto em memória guarda token, nome, email, saldo, cotação, volume, posição,
extrato, histórico, pedido pendente ou chave de idempotência. É verificado em `commonTest` e, no
aparelho, por SC-006 (quickstart, seção de inspeção do contêiner).

## 5. Pedido pendente (`PendingRequests` e `PendingKey`, existentes)

| Campo | Onde | Descrição |
|---|---|---|
| `operation` | `PendingOperation { DEPOSIT, PURCHASE, SALE }` | tipo da intenção |
| `amount` | texto neutro da API (`"1000.00"`) | valor enviado; faz parte da chave do slot |
| `value` (chave) | UUID gerado em Kotlin (`Uuid.random()`) | vai no cabeçalho `Idempotency-Key` |
| `slot` | `pending.<email>.<operation>.<amount>` em `SessionStorage` | onde a chave fica enquanto o pedido não tem resposta conclusiva |
| instante do envio | estado da tela (`submittedAt`, para o indicador) | não participa da chave |

Ciclo de vida (FR-025, FR-026, FR-026a):

```text
Digitação ──avança (rede presente)──▶ Confirmação (folha) ──Cancelar──▶ Digitação (nenhuma chave)
                                           │
                                       Confirmar: keyFor() gera ou reaproveita a chave; envia
                                           ▼
                                   Em envio (saída bloqueada; indicador anunciado)
                                      │           │                 │
                                   sucesso     recusa da API    sem resposta conclusiva
                                      │           │             (rede, tempo esgotado, resposta
                                      ▼           ▼              inesperada, OPERATION_IN_PROGRESS,
                                 Concluída     Recusada          SERVICE_UNAVAILABLE, INTERNAL_ERROR)
                                 (conclude:    (conclude:            │
                                  chave fora)   chave fora)          ▼
                                                               Não confirmada (chave mantida)
                                                                 ├─ Tentar de novo ─▶ Em envio (mesma chave, mesmo valor)
                                                                 └─ Sair ─▶ pedido abandonado; aviso para conferir o extrato
```

- "Em envio" é o único estado em que `BackHandler`, o gesto de voltar e a troca de aba estão
  desabilitados (FR-026a).
- Uma nova intenção (outro valor, ou o mesmo valor após conclusão ou abandono) recebe chave nova (FR-025).
- Abandono: "Sair" no aviso de operação não confirmada chama `abandon()` do ViewModel da operação antes
  de fechar a tela, e ele descarta as chaves de todos os pedidos daquela tela ainda sem resposta
  conclusiva (`ScreenRequests`, `PendingRequests.conclude`; T118, T122). Editar o valor não encerra o
  pedido: `pendingRequest` continua verdadeiro e o voltar continua pedindo o aviso. No iOS, o
  ViewModel da operação também abandona os pedidos ao ser limpo (a tela saiu da pilha ou a passagem
  acabou); trocar de aba guarda a tela e não abandona. Na web, a chave sobrevive à saída da tela
  (plan.md da 001).
- Sessão expirada com pedido pendente: a tela de operação, ao receber `ApiFailure(UNAUTHENTICATED)`
  durante `submitting`, chama `sessionStore.expire(notice = UiMessages.expiredWithPendingOperation)`;
  `SessionScope` descarta a chave e `rememberVisit` leva a `Login(expired = true, notice)`. A tela de
  operação **não navega**. "Sair" com pedido pendente: idem via `logout()`, após o `AlertDialog` de
  aviso (Edge Cases).

## 6. Estado de interface que não é modelo

Existe apenas na composição (`ios-ui`), não é persistido nem compartilhado:

- **`operationInFlight: Boolean`**: espelho de `submitting` da tela de operação visível, hoisted na
  moldura de abas para desabilitar a troca de aba (FR-026a).
- **Valores digitados** (`amount`, `fromInput`, `toInput`): já vivem nos `UiState` dos ViewModels e
  por isso sobrevivem a giro, mudança de aparência e ida ao segundo plano (FR-009).
- **Privacidade da captura do seletor de aplicativos**: ao `willResignActive`, uma cobertura com a
  marca é exibida para que a captura do sistema não contenha dados do cliente (research.md, R-14).

## 7. Regras de validação locais (FR-002, Assumptions)

Somente estas, todas já existentes em `/shared/validation` e `state/BrInput`, mais uma nova:

| Verificação | Onde | Observação |
|---|---|---|
| rede disponível antes da folha de confirmação | `Connectivity.online` (tela) | FR-021, FR-008a |
| campo vazio (nome, email, senha, valor) | `IdentityValidation`, `AmountValidation` via `BrInput` | existente |
| formato do valor (`1.234,56`) | `BrInput.amount` | existente; a normalização do separador digitado (`.` → `,`) é **nova** em `AmountEntry` (state) |
| formato das datas (`dd/MM/aaaa`) | `BrInput.date` | existente; no iOS as datas vêm do `DatePicker`, já no formato |
| período invertido (`from > to`) | `StatementViewModel.applyFilter` (**novo**) | comparação lexicográfica de `AAAA-MM-DD`; mensagem = `ErrorCode.INVALID_PERIOD.message`, sem chamar a API (US4 cenário 2) |

Toda outra regra, cálculo e recusa vem da API, inalterada.
