# Data Model: Plataforma de Investimento em Bitcoin

**Feature**: `001-bitcoin-investment-platform` | **Date**: 2026-12-07 | **Plan**: [plan.md](./plan.md)

Este documento descreve o modelo de domínio (módulo `backend/domain`), o esquema relacional
(PostgreSQL, migrations Flyway em `backend/infrastructure`), as chaves do Redis e o evento que
trafega pelo Kafka. Identificadores de código em inglês; texto em português.

Convenções gerais:

- **Schema único**. Toda tabela de cliente tem `customer_id NOT NULL`. Todo método de repositório
  dessas tabelas recebe `customerId` como parâmetro obrigatório e o usa no `WHERE` (FR-009).
  O `customerId` vem sempre do `sub` do JWT.
- **Reais**: `NUMERIC(19,2)` no banco, `Money` no domínio (BigDecimal, escala 2).
- **Bitcoin**: `NUMERIC(18,8)` no banco, `BitcoinAmount` no domínio (BigDecimal, escala 8).
- **Preço do bitcoin em reais**: `NUMERIC(19,2)` no banco, `BitcoinPrice` no domínio (escala 2).
- **Instantes**: `TIMESTAMPTZ` no banco, `java.time.Instant` no domínio. O fuso America/Sao_Paulo
  só entra em cálculos de calendário civil (dia corrente, corte de 90 dias, marcas de 10 minutos).
- **Arredondamento**: sempre para baixo (FR-049). `Money`, `BitcoinAmount` e `BitcoinPrice` são
  sempre positivos ou zero, então `RoundingMode.DOWN`. O percentual de variação pode ser negativo
  e usa `RoundingMode.FLOOR` (ver research.md, R-16).
- **Identificadores**: `UUID` gerado pelo backend. Tabelas com ordenação determinística têm também
  `sequence BIGINT GENERATED ALWAYS AS IDENTITY` como critério de desempate.

## 1. Value objects (domain)

| Value object | Representação | Invariantes |
|---|---|---|
| `Money` | BigDecimal, escala 2 | `>= 0`; criado a partir de valor com no máximo 2 casas; produto e divisão arredondam para baixo |
| `OperationAmount` | `Money` | `> 0` e `<= 10000000.00` (teto por operação, FR-011, FR-020, FR-030) |
| `BitcoinAmount` | BigDecimal, escala 8 | `>= 0`; arredondamento para baixo na 8ª casa |
| `BitcoinPrice` | BigDecimal, escala 2 | `> 0` |
| `Quote` | `buyPrice: BitcoinPrice`, `sellPrice: BitcoinPrice`, `quotedAt: Instant` (data e hora informada pela fonte), `receivedAt: Instant` (instante em que a plataforma recebeu a resposta) | `buyPrice <= sellPrice` (FR-019); para compra e venda, `receivedAt` no máximo 5 s antes do instante de efetivação (FR-021, FR-031) |
| `EmailAddress` | String normalizada (trim + minúsculas) | formato válido (FR-002, FR-003) |
| `PasswordHash` | String opaca | nunca exposta em log, evento ou resposta |
| `CustomerId`, `InvestmentId`, `OperationId` | UUID | — |
| `VariationPercent` | BigDecimal, escala 2 | calculado, pode ser negativo |
| `TenMinuteMark` | Instant | minutos múltiplos de 10, segundos e nanos zero (em America/Sao_Paulo) |

Vocabulário da cotação (spec): `buyPrice` é o preço pelo qual a fonte **compra** (usado em venda e
posição); `sellPrice` é o preço pelo qual a fonte **vende** (usado em compra).

## 2. Entidades e agregados (domain)

### 2.1 Customer (contexto `identity`)

| Campo | Tipo | Regra |
|---|---|---|
| `id` | `CustomerId` | — |
| `name` | String | não vazio após trim, máx. 120 caracteres |
| `email` | `EmailAddress` | único na plataforma, sem distinção de caixa; máx. 254 caracteres |
| `passwordHash` | `PasswordHash` | hash irreversível (research.md, R-05) |
| `registeredAt` | Instant | — |

A senha em texto tem de 8 a 128 caracteres (FR-003); o limite é validado na borda, antes do hash,
e não faz parte de `PasswordHash`.

Ao cadastrar um `Customer`, a mesma transação cria a `Account` com saldo zero.

### 2.2 Account (contexto `account`): raiz de consistência do cliente

| Campo | Tipo | Regra |
|---|---|---|
| `customerId` | `CustomerId` | um para um com `Customer` |
| `balance` | `Money` | nunca negativo; sem teto |

Operações: `deposit(amount: OperationAmount)`, `debit(amount: Money)` (falha com
`InsufficientBalance`), `credit(amount: Money)`.

A linha `account` é o **ponto de serialização** de todas as operações de escrita do cliente
(depósito, compra, venda): o caso de uso a carrega com lock pessimista
(`SELECT ... FOR UPDATE`) antes de ler investimentos ou saldo (FR-052).

### 2.3 Investment (contexto `trading`)

| Campo | Tipo | Regra |
|---|---|---|
| `id` | `InvestmentId` | — |
| `customerId` | `CustomerId` | — |
| `purchasedAt` | Instant | data de compra **original**; preservada no reinvestimento |
| `investedAmount` | `Money` | compra: valor pedido; reinvestimento: `floor2(quantity × purchasePrice)` |
| `purchasePrice` | `BitcoinPrice` | preço de venda da fonte na compra original |
| `quantity` | `BitcoinAmount` | `> 0` |
| `status` | `OPEN` \| `LIQUIDATED` | — |
| `origin` | `PURCHASE` \| `REINVESTMENT` | — |
| `sourceInvestmentId` | `InvestmentId?` | obrigatório quando `origin = REINVESTMENT` |
| `createdAt` | Instant | instante em que o registro foi criado |
| `liquidatedAt` | Instant? | preenchido na liquidação |

Transição de estado (única, sem volta):

```text
OPEN ──(venda alcança o investimento)──▶ LIQUIDATED
```

Ordem FIFO da posição e da liquidação: `purchasedAt ASC, sequence ASC`.

### 2.4 InvestmentPosition (contexto `trading`): regra de avaliação e de venda

Agregado em memória formado pelos investimentos `OPEN` do cliente, já ordenados em FIFO.

**Avaliação** (`evaluate(quote)`, FR-027 a FR-029), para cada investimento:

- `currentGrossValue = floor2(quantity × quote.buyPrice)`
- `variationPercent = floor2(((quote.buyPrice − purchasePrice) / purchasePrice) × 100)`

**Idade da cotação em compra e venda** (`Quote.isFreshForTrading(now)`, FR-021, FR-031): depois
de travar a conta e antes de qualquer cálculo, o caso de uso confere que `now − quote.receivedAt`
é de no máximo 5 s; caso contrário, erro `QuoteUnavailable` e nada é alterado.

**Compra** (`Investment.purchase(amount, quote, now)`, FR-023, FR-024):

- `quantity = floor8(amount / quote.sellPrice)`
- `quantity = 0` → erro `AmountBelowMinimumFraction`; nada é debitado.

**Venda** (`executeLiquidation(requested: OperationAmount, quote, now)`, FR-032 a FR-035):

1. `positionValue = Σ floor2(quantity_i × buyPrice)`. Se `requested > positionValue` →
   erro `AmountExceedsPosition`.
2. `remaining = requested`. Percorre os investimentos em FIFO enquanto `remaining > 0`:
   - `value_i = floor2(quantity_i × buyPrice)`.
   - **Liquidação total** (`value_i <= remaining`): vende `quantity_i`, resgata `value_i`,
     `remaining -= value_i`, investimento passa a `LIQUIDATED`.
   - **Liquidação parcial** (`value_i > remaining`): `sold = floor8(remaining / buyPrice)`.
     - `sold = 0`: o investimento não é tocado e o laço termina.
     - `sold > 0`: resgata `floor2(sold × buyPrice)`; o investimento passa a `LIQUIDATED`;
       `leftover = quantity_i − sold`; se `leftover > 0`, cria um `Investment` com
       `origin = REINVESTMENT`, `purchasedAt` e `purchasePrice` originais, `quantity = leftover`,
       `investedAmount = floor2(leftover × purchasePrice)` e `sourceInvestmentId = id_i`.
       O laço termina.
3. Se a quantidade total vendida for zero → erro `AmountBelowMinimumFraction`.
4. Resultado: lista de `Redemption(investmentId, soldQuantity, redeemedAmount)`, `Reinvestment?`
   e `totalRedeemed = Σ redeemedAmount` (sempre `<= requested`), creditado na `Account`.

Propriedades verificadas por teste (SC-002, SC-003):

- `Σ depósitos + Σ resgates = saldo + Σ valores investidos em compras`.
- `Σ quantity dos OPEN = Σ quantidade comprada − Σ quantidade vendida`.

### 2.5 LedgerEntry / FinancialLedger (contexto `account`)

Registro **imutável** (somente inserção) do extrato. `FinancialLedger` é a porta de inserção
e de leitura paginada dessas entradas.

| Campo | DEPOSIT | PURCHASE | REDEMPTION | REINVESTMENT |
|---|---|---|---|---|
| `id`, `customerId`, `type`, `occurredAt`, `operationId` | obrigatório | obrigatório | obrigatório | obrigatório |
| `brlAmount: Money` | valor depositado | valor investido | valor resgatado | `floor2(quantity × preço original)` |
| `btcQuantity: BitcoinAmount` | — | quantidade comprada | quantidade vendida | quantidade reinvestida |
| `price: BitcoinPrice` | — | `sellPrice` usado | `buyPrice` usado | preço original |
| `investmentId` | — | investimento criado | investimento liquidado | investimento criado |
| `sourceInvestmentId` | — | — | — | investimento de origem |

- Todos os lançamentos de uma mesma operação compartilham `operationId` e `occurredAt`; os
  resgates de uma mesma venda compartilham também `price` (FR-036).
- Ordem do extrato: `occurredAt DESC, sequence DESC`.

### 2.6 QuoteHistoryPoint (contexto `quotation`)

| Campo | Tipo | Regra |
|---|---|---|
| `markAt` | `TenMinuteMark` | **única**; marca a que a coleta pertence, mesmo se executada com atraso |
| `buyPrice`, `sellPrice` | `BitcoinPrice` | — |
| `quotedAt` | Instant | data e hora informada pela fonte |

Compartilhado por todos os clientes (não tem `customer_id`). Coleta que falha não grava ponto
(FR-045). Expurgo automático de pontos com `markAt` anterior a 90 dias (FR-047).

### 2.7 DailyVolume (contexto `trading`)

Visão calculada, não armazenada: `boughtBtc = Σ btcQuantity` dos `PURCHASE` e
`soldBtc = Σ btcQuantity` dos `REDEMPTION` com `occurredAt` no dia civil corrente de
America/Sao_Paulo. É a **única** consulta sem `customerId` sobre dados de cliente (FR-010).

### 2.8 NotificationFailure (contexto `notification`)

| Campo | Tipo | Regra |
|---|---|---|
| `eventId` | UUID | único: um registro por evento que não pôde ser entregue |
| `operationId` | `OperationId` | operação de origem (FR-050) |
| `customerId` | `CustomerId` | — |
| `eventType` | `DEPOSIT_COMPLETED` \| `PURCHASE_COMPLETED` \| `SALE_COMPLETED` | — |
| `reason` | String | causa técnica resumida, sem segredos nem corpo do email; máx. 500 caracteres (texto maior é truncado na criação) |
| `failedAt` | Instant | — |

### 2.9 IdempotencyKey (contexto `shared` da aplicação)

Chave de idempotência de depósito, compra e venda (FR-055). Não é entidade de domínio: é um
recibo da operação efetivada, gravado pelo caso de uso na mesma transação da operação.

| Campo | Tipo | Regra |
|---|---|---|
| `customerId` | `CustomerId` | a chave vale por cliente |
| `key` | UUID | gerada pelo cliente; única por cliente |
| `operation` | `DEPOSIT` \| `PURCHASE` \| `SALE` | tipo da operação de origem |
| `amount` | `Money` | valor pedido; comparado numericamente (`100` = `100.00`) |
| `operationId` | `OperationId` | operação efetivada |
| `result` | resultado do caso de uso | devolvido sem mudança quando o pedido se repete |
| `createdAt` | Instant | lembrada por 24 horas; depois disso, esquecida |

Regras:

- O caso de uso lê a chave **depois de travar a conta**. Um pedido repetido enquanto o original
  está em andamento espera o lock e então encontra a chave gravada; se a espera passar de 5 s, é
  `OPERATION_IN_PROGRESS`, como qualquer outra operação concorrente (FR-052).
- Chave encontrada com a mesma operação e o mesmo valor: devolve `result` marcado como repetido,
  sem gravar nada. Com outra operação ou outro valor: `IdempotencyKeyReused`, sem gravar nada.
- Só operações efetivadas gravam a chave: uma recusa (validação, saldo, cotação, lock) desfaz a
  transação e a chave continua livre.

## 3. Esquema relacional (PostgreSQL)

```text
customer 1 ── 1 account
customer 1 ── * investment ── 0..1 investment (source_investment_id)
customer 1 ── * ledger_entry ── 0..1 investment
customer 1 ── * outbox_event
customer 1 ── * notification_failure
customer 1 ── * idempotency_key
quote_history_point   (global, sem customer_id)
```

### customer

| Coluna | Tipo | Restrições |
|---|---|---|
| `id` | UUID | PK |
| `name` | VARCHAR(120) | NOT NULL |
| `email` | VARCHAR(254) | NOT NULL, **UNIQUE** (gravado já normalizado em minúsculas) |
| `password_hash` | VARCHAR(255) | NOT NULL |
| `registered_at` | TIMESTAMPTZ | NOT NULL |

A unicidade do email é garantida pela restrição do banco; a violação é convertida no adaptador
em `EmailAlreadyRegistered` (inclusive em cadastros simultâneos).

### account

| Coluna | Tipo | Restrições |
|---|---|---|
| `customer_id` | UUID | PK, FK → customer |
| `balance` | NUMERIC(19,2) | NOT NULL, `CHECK (balance >= 0)` |

### investment

| Coluna | Tipo | Restrições |
|---|---|---|
| `id` | UUID | PK |
| `sequence` | BIGINT | GENERATED ALWAYS AS IDENTITY, UNIQUE |
| `customer_id` | UUID | NOT NULL, FK → customer |
| `purchased_at` | TIMESTAMPTZ | NOT NULL |
| `invested_amount` | NUMERIC(19,2) | NOT NULL, `CHECK (invested_amount >= 0)` |
| `purchase_price` | NUMERIC(19,2) | NOT NULL, `CHECK (purchase_price > 0)` |
| `quantity` | NUMERIC(18,8) | NOT NULL, `CHECK (quantity > 0)` |
| `status` | VARCHAR(12) | NOT NULL, `CHECK (status IN ('OPEN','LIQUIDATED'))` |
| `origin` | VARCHAR(12) | NOT NULL, `CHECK (origin IN ('PURCHASE','REINVESTMENT'))` |
| `source_investment_id` | UUID | FK → investment; `CHECK ((origin = 'REINVESTMENT') = (source_investment_id IS NOT NULL))` |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `liquidated_at` | TIMESTAMPTZ | `CHECK ((status = 'LIQUIDATED') = (liquidated_at IS NOT NULL))` |

Índice: `(customer_id, purchased_at, sequence) WHERE status = 'OPEN'` (posição e liquidação FIFO).

### ledger_entry

| Coluna | Tipo | Restrições |
|---|---|---|
| `id` | UUID | PK |
| `sequence` | BIGINT | GENERATED ALWAYS AS IDENTITY, UNIQUE |
| `customer_id` | UUID | NOT NULL, FK → customer |
| `operation_id` | UUID | NOT NULL |
| `type` | VARCHAR(12) | NOT NULL, `CHECK (type IN ('DEPOSIT','PURCHASE','REDEMPTION','REINVESTMENT'))` |
| `occurred_at` | TIMESTAMPTZ | NOT NULL |
| `brl_amount` | NUMERIC(19,2) | NOT NULL, `CHECK (brl_amount >= 0)` |
| `btc_quantity` | NUMERIC(18,8) | NULL somente em DEPOSIT |
| `price` | NUMERIC(19,2) | NULL somente em DEPOSIT |
| `investment_id` | UUID | FK → investment; NULL somente em DEPOSIT |
| `source_investment_id` | UUID | FK → investment; NOT NULL somente em REINVESTMENT |

- `CHECK` por tipo garante a tabela da seção 2.5.
- Índices: `(customer_id, occurred_at DESC, sequence DESC)` (extrato paginado) e
  `(occurred_at) INCLUDE (type, btc_quantity) WHERE type IN ('PURCHASE','REDEMPTION')`
  (volume do dia).
- Sem `UPDATE` nem `DELETE`: o repositório só expõe inserção e leitura.

### quote_history_point

| Coluna | Tipo | Restrições |
|---|---|---|
| `mark_at` | TIMESTAMPTZ | **PK** (unicidade da marca de 10 minutos) |
| `buy_price` | NUMERIC(19,2) | NOT NULL, `CHECK (buy_price > 0)` |
| `sell_price` | NUMERIC(19,2) | NOT NULL, `CHECK (sell_price >= buy_price)` |
| `quoted_at` | TIMESTAMPTZ | NOT NULL |

Gravação com `INSERT ... ON CONFLICT (mark_at) DO NOTHING`: com várias réplicas coletando a mesma
marca, apenas a primeira grava (FR-044). `CHECK` adicional garante que `mark_at` está em marca de
10 minutos.

### outbox_event

| Coluna | Tipo | Restrições |
|---|---|---|
| `id` | UUID | PK (é o `eventId`) |
| `sequence` | BIGINT | GENERATED ALWAYS AS IDENTITY, UNIQUE |
| `customer_id` | UUID | NOT NULL, FK → customer |
| `operation_id` | UUID | NOT NULL |
| `event_type` | VARCHAR(24) | NOT NULL |
| `payload` | TEXT | NOT NULL (JSON do evento, seção 5) |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `published_at` | TIMESTAMPTZ | NULL enquanto não confirmado pelo Kafka |

- Inserido **na mesma transação** da operação de depósito, compra ou venda.
- Índice parcial `(sequence) WHERE published_at IS NULL` para o publicador.
- O publicador lê lotes com `FOR UPDATE SKIP LOCKED`, de modo que duas réplicas não publicam a
  mesma linha ao mesmo tempo. Linhas publicadas há mais de 7 dias são removidas por um job
  diário do próprio publicador.

### notification_failure

| Coluna | Tipo | Restrições |
|---|---|---|
| `event_id` | UUID | PK |
| `operation_id` | UUID | NOT NULL |
| `customer_id` | UUID | NOT NULL, FK → customer |
| `event_type` | VARCHAR(24) | NOT NULL |
| `reason` | VARCHAR(500) | NOT NULL |
| `failed_at` | TIMESTAMPTZ | NOT NULL |

Gravação com `ON CONFLICT (event_id) DO NOTHING` (reentrega do Kafka não duplica o registro).

### idempotency_key

| Coluna | Tipo | Restrições |
|---|---|---|
| `customer_id` | UUID | NOT NULL, FK → customer; PK com `idempotency_key` |
| `idempotency_key` | UUID | NOT NULL; PK com `customer_id` |
| `operation_type` | VARCHAR(8) | NOT NULL, `CHECK (operation_type IN ('DEPOSIT','PURCHASE','SALE'))` |
| `amount` | NUMERIC(19,2) | NOT NULL, `CHECK (amount > 0)` |
| `operation_id` | UUID | NOT NULL |
| `response` | TEXT | NOT NULL (JSON do resultado da operação) |
| `created_at` | TIMESTAMPTZ | NOT NULL |

- Inserida **na mesma transação** da operação, depois do lançamento e do evento.
- Índice `(created_at)` para o expurgo: um job de hora em hora remove as linhas com mais de 24
  horas. O `DELETE` é idempotente e roda em todas as réplicas.
- A leitura ignora as linhas com mais de 24 horas e a gravação substitui uma delas
  (`ON CONFLICT ... DO UPDATE ... WHERE created_at` antigo), para que a chave seja esquecida
  exatamente após 24 horas, sem depender do horário do expurgo.
- Migration própria, `V2_1__idempotency_key.sql`, entre a V2 e a V3 de investimentos.

## 4. Chaves do Redis

| Chave | Valor | TTL | Uso |
|---|---|---|---|
| `quote:current` | JSON da `Quote` | 30 s | cache compartilhado da cotação para telas (FR-017). **Nunca lido por compra ou venda.** |
| `quote:last-known` | JSON da `Quote` | sem TTL | última cotação obtida com sucesso; fallback sinalizado como defasado (FR-018, FR-029) |
| `login:failures:{sha256(email)}` | conjunto ordenado (um membro por falha, pontuação = instante no relógio do Redis) | 15 min a partir da falha mais recente | tentativas malsucedidas nos últimos 15 minutos, em janela deslizante: cada falha deixa de contar 15 min depois de ocorrer (FR-005) |
| `login:blocked:{sha256(email)}` | marcador | 15 min | bloqueio temporário; expira sozinho |
| `quote:live:slot` | id da réplica | 1 s (`SET NX PX 1000`) | vaga para chamar a fonte: limita o conjunto das réplicas a cerca de 1 chamada por segundo (research.md, R-12). **Não guarda preço.** |

- Toda cotação obtida com sucesso da fonte (tela, compra, venda ou coleta de 10 minutos) atualiza
  `quote:last-known`. Somente a leitura para telas usa `quote:current`.
- O email entra nas chaves como hash para não expor o endereço no keyspace nem em logs.
- Login bem-sucedido remove `login:failures:*` do email. Tentativas para email inexistente contam
  do mesmo modo (não revelam se o email existe).

## 5. Evento de notificação (Kafka)

Tópico único: `notification.email.v1`. Chave da mensagem: `customerId` (mesma partição para os
eventos do cliente; a ordem é preservada entre os eventos publicados por uma mesma réplica, mas não
entre réplicas, que publicam lotes disjuntos em paralelo; ver `docs/adr/0003`). Valor: JSON
(kotlinx.serialization) com números como string decimal neutra.

| Campo | Tipo | Presença |
|---|---|---|
| `eventId` | UUID | sempre (igual a `outbox_event.id`) |
| `eventType` | `DEPOSIT_COMPLETED` \| `PURCHASE_COMPLETED` \| `SALE_COMPLETED` | sempre |
| `operationId` | UUID | sempre |
| `customerId` | UUID | sempre |
| `recipientName`, `recipientEmail` | String | sempre |
| `occurredAt` | ISO-8601 com offset | sempre |
| `brlAmount` | string decimal (2 casas) | depósito: valor depositado; compra: valor investido; venda: valor resgatado |
| `btcQuantity` | string decimal (8 casas) | compra: quantidade comprada; venda: quantidade vendida |

O evento é interno ao backend (publicador e consumidor vivem no mesmo deployable), por isso não é
um contrato público; fica documentado aqui e não em `contracts/`.

## 6. Regras de validação por camada

| Regra | `/shared/validation` + Jakarta na `api` (formato) | `domain` (negócio) |
|---|---|---|
| Nome não vazio e com até 120 caracteres, email bem formado e com até 254, senha de 8 a 128 | sim | `EmailAddress` normaliza e revalida; `Customer.name` garante o máximo de 120 |
| Valor decimal com até 2 casas, positivo, até 10.000.000,00 | sim | `OperationAmount` garante o invariante |
| Datas do extrato bem formadas | sim | `from <= to` (`InvalidPeriod`) |
| `page >= 0`, `1 <= size <= 100` | sim | — |
| Cabeçalho `Idempotency-Key` presente e em formato UUID | só na `api` (o frontend gera a chave) | — |
| Mesma chave só para o mesmo pedido | — | caso de uso (`IdempotencyKeyReused`) |
| Email único | — | restrição do banco convertida em `EmailAlreadyRegistered` |
| Saldo suficiente, posição suficiente, fração mínima | — | `Account`, `InvestmentPosition`, `Investment` |
| Cotação válida (`0 < buy <= sell`) | — | `Quote` |

O teto por operação aparece em dois lugares por necessidade: como validação de formato na borda
(`/shared`, para dar retorno imediato na tela e na API) e como invariante de `OperationAmount`
no domínio (que não depende de `/shared`). Um teste no módulo `api` garante que as duas
constantes são iguais.
