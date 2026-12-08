package com.bitcoins.application.trading

import com.bitcoins.application.account.InMemoryAccountRepository
import com.bitcoins.application.account.InMemoryEventPublisher
import com.bitcoins.application.account.InMemoryFinancialLedger
import com.bitcoins.application.identity.InMemoryCustomerRepository
import com.bitcoins.application.quotation.FakeQuoteProvider
import com.bitcoins.application.quotation.QuoteProvider
import com.bitcoins.application.quotation.QuoteUnavailable
import com.bitcoins.application.quotation.quote
import com.bitcoins.application.shared.FakeClock
import com.bitcoins.application.shared.FakeTransactionRunner
import com.bitcoins.application.shared.IdempotencyKey
import com.bitcoins.application.shared.IdempotentOperation
import com.bitcoins.application.shared.IdempotentRequest
import com.bitcoins.application.shared.InMemoryIdempotencyStore
import com.bitcoins.domain.account.Account
import com.bitcoins.domain.account.BitcoinMovement
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.OperationAmountError
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.identity.PasswordHash
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.Recipient
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.Investment
import com.bitcoins.domain.trading.InvestmentOrigin
import com.bitcoins.domain.trading.InvestmentStatus
import com.bitcoins.domain.trading.Redemption
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Caso de uso de venda (plan.md, Fluxos de escrita: Venda; FR-030 a FR-037, FR-052, FR-055). */
class SellBitcoinTest {
    private val transactions = FakeTransactionRunner()
    private val accounts = InMemoryAccountRepository(transactions)
    private val customers = InMemoryCustomerRepository()
    private val investments = InMemoryInvestmentRepository(transactions)
    private val ledger = InMemoryFinancialLedger(transactions)
    private val events = InMemoryEventPublisher(transactions)
    private val clock = FakeClock()
    private val keys = InMemoryIdempotencyStore<SaleResult>(transactions, IdempotentOperation.SALE)
    private val source = FakeQuoteProvider()
    private val fetchedInTransaction = mutableListOf<Boolean>()
    private var generatedIds = 0L

    /** A fonte registra se foi consultada dentro da transação; a venda nunca deveria. */
    private val provider =
        QuoteProvider {
            fetchedInTransaction += transactions.active
            source.fetchLive()
        }

    private val sell =
        SellBitcoin(
            accounts = accounts,
            customers = customers,
            investments = investments,
            ledger = ledger,
            events = events,
            quotes = provider,
            keys = keys,
            transactions = transactions,
            clock = clock,
        ) { ids(generatedIds++) }

    private val ana = customer("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b", "Ana Souza", "ana@exemplo.com")
    private val bia = customer("8c1f5d2f-3a5b-4e66-8d2c-1b4a6f7e8d9c", "Bia Lima", "bia@exemplo.com")
    private val operationId = OperationId(UUID.fromString("3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b"))
    private val otherOperation = OperationId(UUID.fromString("4e7a1b9f-2d3c-4f60-9bac-1d2e3f4a5b6c"))
    private val key = IdempotencyKey(UUID.fromString("6f9c2b1e-8d4a-4c3b-9e2f-1a7d5c0b3e84"))

    /** I1: 0,001 BTC comprado em 1/jan a R$ 400.000,00; I2: 0,001 BTC em 2/jan a R$ 450.000,00. */
    private val i1 = open(ana, 101, "2026-01-01T12:00:00Z", "400000.00")
    private val i2 = open(ana, 102, "2026-01-02T12:00:00Z", "450000.00")

    /** Preço de compra da fonte R$ 500.000,00, recebido 1 s antes do instante do relógio. */
    private val liveQuote: Quote = quote("500000.00", "510000.00", receivedAt = "2026-12-07T17:29:59Z")

    @BeforeTest
    fun registerCustomers() {
        listOf(ana, bia).forEach {
            customers.customers += it
            accounts.open(it.id)
        }
        accounts.save(Account(ana.id, money("100.00")))
        investments.investments += listOf(i1, i2)
    }

    @Test
    fun `cenario 1 - resgate do valor total de um investimento o liquida e credita o saldo`() {
        investments.investments.remove(i2)
        source.enqueue(Outcome.Success(liveQuote))

        val result = assertIs<Outcome.Success<SaleResult>>(sell(command(ana, "500.00"))).value

        assertEquals(
            SaleResult(
                operationId = operationId,
                requestedAmount = money("500.00"),
                redeemedAmount = money("500.00"),
                soldQuantity = btc("0.00100000"),
                price = price("500000.00"),
                balance = money("600.00"),
                occurredAt = clock.current,
                redemptions = listOf(Redemption(i1.id, btc("0.00100000"), money("500.00"))),
                reinvestment = null,
            ),
            result,
        )
        assertEquals(money("600.00"), accounts.accounts.getValue(ana.id).balance)
        val liquidated = investments.investments.single()
        assertEquals(InvestmentStatus.LIQUIDATED, liquidated.status)
        assertEquals(clock.current, liquidated.liquidatedAt)
        assertEquals(emptyList(), (investments.findOpen(ana.id) as Outcome.Success).value)
        assertEquals(1, transactions.commits)
    }

    @Test
    fun `cenario 2 - liquida I1 e I2, reinveste a sobra de I2 e devolve o resumo`() {
        source.enqueue(Outcome.Success(liveQuote))

        val result = (sell(command(ana, "750.00")) as Outcome.Success).value

        assertEquals(money("750.00"), result.redeemedAmount)
        assertEquals(btc("0.00150000"), result.soldQuantity)
        assertEquals(money("850.00"), result.balance)
        assertEquals(
            listOf(
                Redemption(i1.id, btc("0.00100000"), money("500.00")),
                Redemption(i2.id, btc("0.00050000"), money("250.00")),
            ),
            result.redemptions,
        )
        val reinvestmentId = InvestmentId(ids(0))
        assertEquals(
            SaleReinvestment(
                investmentId = reinvestmentId,
                sourceInvestmentId = i2.id,
                quantity = btc("0.00050000"),
                investedAmount = money("225.00"),
                purchasePrice = price("450000.00"),
                purchasedAt = i2.purchasedAt,
            ),
            result.reinvestment,
        )

        val open = (investments.findOpen(ana.id) as Outcome.Success).value.single()
        assertEquals(reinvestmentId, open.id)
        assertEquals(InvestmentOrigin.REINVESTMENT, open.origin)
        assertEquals(i2.purchasedAt, open.purchasedAt)
        assertEquals(
            setOf(i1.id, i2.id),
            investments.investments
                .filter { it.status == InvestmentStatus.LIQUIDATED }
                .map { it.id }
                .toSet(),
        )
    }

    @Test
    fun `um lancamento por resgate com a mesma data, hora e cotacao, o de reinvestimento e o evento`() {
        source.enqueue(Outcome.Success(liveQuote))

        sell(command(ana, "750.00"))

        val stamp = OperationStamp(ana.id, operationId, clock.current)
        val reinvestmentId = InvestmentId(ids(0))
        val buy = price("500000.00")
        assertEquals(
            listOf(
                LedgerEntry.redemption(ids(1), stamp, money("500.00"), BitcoinMovement(btc("0.00100000"), buy, i1.id)),
                LedgerEntry.redemption(ids(2), stamp, money("250.00"), BitcoinMovement(btc("0.00050000"), buy, i2.id)),
                LedgerEntry.reinvestment(
                    ids(3),
                    stamp,
                    money("225.00"),
                    BitcoinMovement(btc("0.00050000"), price("450000.00"), reinvestmentId),
                    source = i2.id,
                ),
            ),
            ledger.entries,
        )
        val expectedEvent =
            NotificationEvent.saleCompleted(
                ids(4),
                stamp,
                Recipient(ana.name, ana.email),
                money("750.00"),
                btc("0.00150000"),
            )
        assertEquals(listOf(expectedEvent), events.events)
        assertEquals(listOf(true), accounts.lockedInTransaction)
        assertEquals(listOf(true, true), investments.liquidatedInTransaction)
        assertEquals(listOf(true), investments.addedInTransaction)
        assertEquals(listOf(true, true, true), ledger.appendedInTransaction)
        assertEquals(listOf(true), events.publishedInTransaction)
    }

    @Test
    fun `cenario 3 - o reinvestimento e vendido na ordem da data de compra original`() {
        source.enqueue(Outcome.Success(liveQuote))
        sell(command(ana, "750.00"))
        val i3 = open(ana, 103, "2026-01-03T12:00:00Z", "500000.00")
        investments.investments += i3
        clock.advance(Duration.ofMinutes(1))
        source.enqueue(Outcome.Success(quote("500000.00", "510000.00", receivedAt = "2026-12-07T17:31:00Z")))

        val newKey = IdempotencyKey(UUID.randomUUID())
        val second = sell(command(ana, "250.00", otherOperation, newKey)) as Outcome.Success

        assertEquals(listOf(InvestmentId(ids(0))), second.value.redemptions.map { it.investmentId })
        assertNull(second.value.reinvestment)
        assertEquals(listOf(i3), (investments.findOpen(ana.id) as Outcome.Success).value)
    }

    @Test
    fun `cenario 4 - valor acima da posicao recusa com AmountExceedsPosition e nada muda`() {
        source.enqueue(Outcome.Success(liveQuote))

        assertEquals(Outcome.Failure(SaleError.AmountExceedsPosition), sell(command(ana, "1000.01")))
        assertNothingChanged()
        assertEquals(1, transactions.rollbacks)
    }

    @Test
    fun `valor que nao vende a menor fracao recusa com AmountBelowMinimumFraction e nada muda`() {
        source.enqueue(Outcome.Success(quote("2000000.00", "2000000.00", receivedAt = "2026-12-07T17:29:59Z")))

        assertEquals(Outcome.Failure(SaleError.AmountBelowMinimumFraction), sell(command(ana, "0.01")))
        assertNothingChanged()
    }

    @Test
    fun `cenario 5 - fonte indisponivel recusa com QuoteUnavailable e desfaz a transacao de leitura da chave`() {
        source.enqueue(Outcome.Failure(QuoteUnavailable))

        assertEquals(Outcome.Failure(SaleError.QuoteUnavailable), sell(command(ana, "500.00")))
        assertNothingChanged()
        // A transação só travou a conta para ler a chave (FR-055) e foi desfeita.
        assertEquals(0, transactions.commits)
        assertEquals(1, transactions.rollbacks)
    }

    @Test
    fun `a cotacao e buscada ao vivo antes da transacao, uma unica vez`() {
        source.enqueue(Outcome.Success(liveQuote))

        sell(command(ana, "500.00"))

        assertEquals(listOf(false), fetchedInTransaction)
        assertEquals(1, source.calls)
    }

    @Test
    fun `cotacao recebida ha mais de 5 s na efetivacao recusa com QuoteUnavailable sem alterar nada`() {
        source.enqueue(Outcome.Success(quote("500000.00", "510000.00", receivedAt = "2026-12-07T17:29:54.999Z")))

        assertEquals(Outcome.Failure(SaleError.QuoteUnavailable), sell(command(ana, "500.00")))
        assertNothingChanged()
        assertEquals(1, transactions.rollbacks)
    }

    @Test
    fun `cotacao com exatamente 5 s ainda e aceita`() {
        source.enqueue(Outcome.Success(quote("500000.00", "510000.00", receivedAt = "2026-12-07T17:29:55Z")))

        assertIs<Outcome.Success<SaleResult>>(sell(command(ana, "500.00")))
    }

    @Test
    fun `espera pela conta que deixa a cotacao com mais de 5 s recusa sem nova consulta a fonte`() {
        source.enqueue(Outcome.Success(quote("500000.00", "510000.00", receivedAt = "2026-12-07T17:30:00Z")))
        accounts.onLock = { clock.advance(Duration.ofMillis(5001)) }

        assertEquals(Outcome.Failure(SaleError.QuoteUnavailable), sell(command(ana, "500.00")))
        assertEquals(1, source.calls)
        assertNothingChanged()
    }

    @Test
    fun `os investimentos sao lidos depois de travar a conta`() {
        source.enqueue(Outcome.Success(liveQuote))
        accounts.onLock = { assertEquals(emptyList(), investments.openReads) }

        sell(command(ana, "500.00"))

        assertEquals(listOf(ana.id), investments.openReads)
    }

    @Test
    fun `cenario 6 - valor invalido e recusado sem consultar a fonte nem abrir transacao`() {
        val cases =
            mapOf(
                "0" to OperationAmountError.NotPositive,
                "-1" to OperationAmountError.NotPositive,
                "10.001" to OperationAmountError.TooManyDecimals,
                "10000000.01" to OperationAmountError.AboveLimit,
            )
        cases.forEach { (raw, reason) ->
            assertEquals(Outcome.Failure(SaleError.InvalidAmount(reason)), sell(command(ana, raw)), raw)
        }
        assertEquals(0, source.calls)
        assertEquals(0, transactions.commits + transactions.rollbacks)
    }

    @Test
    fun `conta travada alem da espera maxima responde OperationInProgress e nada muda`() {
        source.enqueue(Outcome.Success(liveQuote))
        accounts.lockTimeout = true

        assertEquals(Outcome.Failure(SaleError.OperationInProgress), sell(command(ana, "500.00")))
        assertNothingChanged()
    }

    @Test
    fun `banco, conta, cliente ou gravacao indisponiveis respondem ServiceUnavailable`() {
        val unavailable = Outcome.Failure(SaleError.ServiceUnavailable)
        val failures: List<Pair<() -> Unit, () -> Unit>> =
            listOf(
                { transactions.unavailable = true } to { transactions.unavailable = false },
                { accounts.unavailable = true } to { accounts.unavailable = false },
                { customers.unavailable = true } to { customers.unavailable = false },
                { investments.unavailable = true } to { investments.unavailable = false },
                { ledger.unavailable = true } to { ledger.unavailable = false },
                { events.unavailable = true } to { events.unavailable = false },
                { keys.unavailable = true } to { keys.unavailable = false },
            )
        failures.forEachIndexed { index, (fail, restore) ->
            // A transação falsa não desfaz as gravações anteriores à falha: o estado é reposto.
            accounts.accounts[ana.id] = Account(ana.id, money("100.00"))
            investments.investments.clear()
            investments.investments += listOf(i1, i2)
            source.enqueue(Outcome.Success(liveQuote))
            fail()
            assertEquals(unavailable, sell(command(ana, "750.00")), "falha $index")
            restore()
        }
        assertEquals(0, transactions.commits)
    }

    @Test
    fun `venda de um cliente nao altera a conta nem os investimentos de outro`() {
        val ofBia = open(bia, 201, "2025-12-31T12:00:00Z", "300000.00")
        investments.investments += ofBia
        source.enqueue(Outcome.Success(liveQuote))

        val result = (sell(command(ana, "1000.00")) as Outcome.Success).value

        assertEquals(listOf(i1.id, i2.id), result.redemptions.map { it.investmentId })
        assertEquals(Money.ZERO, accounts.accounts.getValue(bia.id).balance)
        assertEquals(listOf(ofBia), (investments.findOpen(bia.id) as Outcome.Success).value)
    }

    // Idempotência (FR-055; T174)

    @Test
    fun `a chave e gravada na transacao com o pedido, a operacao e o resultado`() {
        source.enqueue(Outcome.Success(liveQuote))

        val result = (sell(command(ana, "750")) as Outcome.Success).value

        val stored = keys.stored.getValue(ana.id to key)
        assertEquals(IdempotentRequest(IdempotentOperation.SALE, money("750.00")), stored.request)
        assertEquals(operationId, stored.operationId)
        assertEquals(result, stored.result)
        assertTrue(stored.inTransaction)
        assertFalse(result.replayed)
    }

    @Test
    fun `repetir com a mesma chave e o mesmo valor devolve o resultado original sem vender de novo`() {
        source.enqueue(Outcome.Success(liveQuote))
        val first = (sell(command(ana, "750.00")) as Outcome.Success).value
        clock.advance(Duration.ofMinutes(1))
        // A cotação de outro momento não muda a resposta: ela é a gravada.
        source.enqueue(Outcome.Success(quote("1.00", "2.00", receivedAt = "2026-12-07T17:31:00Z")))

        val again = sell(command(ana, "750", otherOperation))

        assertEquals(Outcome.Success(first.copy(replayed = true)), again)
        assertEquals(money("850.00"), accounts.accounts.getValue(ana.id).balance)
        assertEquals(3, investments.investments.size)
        assertEquals(3, ledger.entries.size)
        assertEquals(1, events.events.size)
    }

    @Test
    fun `repetir com a fonte fora do ar devolve o resultado gravado sem vender de novo`() {
        source.enqueue(Outcome.Success(liveQuote))
        val first = (sell(command(ana, "750.00")) as Outcome.Success).value
        source.enqueue(Outcome.Failure(QuoteUnavailable))

        val again = sell(command(ana, "750.00", otherOperation))

        assertEquals(Outcome.Success(first.copy(replayed = true)), again)
        assertEquals(money("850.00"), accounts.accounts.getValue(ana.id).balance)
        assertEquals(3, ledger.entries.size)
        assertEquals(1, events.events.size)
    }

    @Test
    fun `com a fonte fora do ar, chave de outro pedido e recusada e chave livre vira QuoteUnavailable`() {
        source.enqueue(Outcome.Success(liveQuote))
        sell(command(ana, "500.00"))

        source.enqueue(Outcome.Failure(QuoteUnavailable))
        assertEquals(Outcome.Failure(SaleError.IdempotencyKeyReused), sell(command(ana, "499.99")))
        source.enqueue(Outcome.Failure(QuoteUnavailable))
        assertEquals(
            Outcome.Failure(SaleError.QuoteUnavailable),
            sell(command(ana, "500.00", key = IdempotencyKey(UUID.randomUUID()))),
        )
        assertEquals(money("600.00"), accounts.accounts.getValue(ana.id).balance)
    }

    @Test
    fun `com a fonte fora do ar, a trava da conta esgotada responde OperationInProgress`() {
        source.enqueue(Outcome.Failure(QuoteUnavailable))
        accounts.lockTimeout = true

        assertEquals(Outcome.Failure(SaleError.OperationInProgress), sell(command(ana, "750.00")))
        assertEquals(listOf(true), accounts.lockedInTransaction)
    }

    @Test
    fun `com a fonte fora do ar, a repeticao espera a primeira execucao em andamento e devolve o resultado dela`() {
        source.enqueue(Outcome.Success(liveQuote))
        val first = (sell(command(ana, "750.00")) as Outcome.Success).value
        // A primeira execução só confirma a chave enquanto a repetição espera pela trava da conta.
        val confirmed = keys.stored.toMap()
        keys.stored.clear()
        accounts.onLock = { keys.stored.putAll(confirmed) }
        source.enqueue(Outcome.Failure(QuoteUnavailable))

        val again = sell(command(ana, "750.00", otherOperation))

        assertEquals(Outcome.Success(first.copy(replayed = true)), again)
        assertEquals(1, events.events.size)
    }

    @Test
    fun `com a fonte fora do ar e a chave ilegivel, a resposta e inconclusiva`() {
        source.enqueue(Outcome.Failure(QuoteUnavailable))
        keys.unavailable = true

        assertEquals(Outcome.Failure(SaleError.ServiceUnavailable), sell(command(ana, "500.00")))
    }

    @Test
    fun `a mesma chave com outro valor ou de outra operacao e recusada sem alterar nada`() {
        source.enqueue(Outcome.Success(liveQuote))
        sell(command(ana, "500.00"))

        source.enqueue(Outcome.Success(liveQuote))
        assertEquals(Outcome.Failure(SaleError.IdempotencyKeyReused), sell(command(ana, "499.99")))

        val purchaseKey = IdempotencyKey(UUID.randomUUID())
        keys.stored[ana.id to purchaseKey] =
            InMemoryIdempotencyStore.Stored(
                IdempotentRequest(IdempotentOperation.PURCHASE, money("50.00")),
                otherOperation,
                result = "compra",
                inTransaction = true,
            )
        source.enqueue(Outcome.Success(liveQuote))
        assertEquals(Outcome.Failure(SaleError.IdempotencyKeyReused), sell(command(ana, "50.00", key = purchaseKey)))

        assertEquals(money("600.00"), accounts.accounts.getValue(ana.id).balance)
        assertEquals(listOf(i2.id), (investments.findOpen(ana.id) as Outcome.Success).value.map { it.id })
        assertEquals(2, transactions.rollbacks)
    }

    @Test
    fun `venda recusada nao grava a chave e pode ser repetida com ela`() {
        source.enqueue(Outcome.Failure(QuoteUnavailable))
        assertEquals(Outcome.Failure(SaleError.QuoteUnavailable), sell(command(ana, "500.00")))
        source.enqueue(Outcome.Success(liveQuote))
        accounts.lockTimeout = true
        assertEquals(Outcome.Failure(SaleError.OperationInProgress), sell(command(ana, "500.00")))
        assertEquals(emptyMap(), keys.stored)

        accounts.lockTimeout = false
        source.enqueue(Outcome.Success(liveQuote))
        assertFalse((sell(command(ana, "500.00")) as Outcome.Success).value.replayed)
        assertEquals(money("600.00"), accounts.accounts.getValue(ana.id).balance)
    }

    private fun assertNothingChanged() {
        assertEquals(money("100.00"), accounts.accounts.getValue(ana.id).balance)
        assertEquals(listOf(i1, i2), investments.investments)
        assertEquals(emptyList(), ledger.entries)
        assertEquals(emptyList(), events.events)
        assertEquals(emptyMap(), keys.stored)
    }

    private fun command(
        customer: Customer,
        amount: String,
        operation: OperationId = operationId,
        key: IdempotencyKey = this.key,
    ): SaleCommand = SaleCommand(customer.id, operation, key, BigDecimal(amount))

    /**
     * Identificadores gerados em sequência: o reinvestimento (se houver) primeiro, depois os
     * lançamentos na ordem do extrato e por último o evento.
     */
    private fun ids(index: Long): UUID = UUID(0, index)

    /** Investimento aberto de 0,001 BTC, gravado pela compra. */
    private fun open(
        customer: Customer,
        index: Long,
        purchasedAt: String,
        price: String,
    ): Investment {
        val quantity = btc("0.00100000")
        return (
            Investment.restore(
                id = InvestmentId(UUID(1, index)),
                customerId = customer.id,
                purchasedAt = Instant.parse(purchasedAt),
                investedAmount = quantity * price(price),
                purchasePrice = price(price),
                quantity = quantity,
                status = InvestmentStatus.OPEN,
                origin = InvestmentOrigin.PURCHASE,
                sourceInvestmentId = null,
                createdAt = Instant.parse(purchasedAt),
                liquidatedAt = null,
            ) as Outcome.Success
        ).value
    }

    private fun customer(
        id: String,
        name: String,
        email: String,
    ): Customer =
        Customer(
            id = CustomerId(UUID.fromString(id)),
            name = name,
            email = (EmailAddress.of(email) as Outcome.Success).value,
            passwordHash = PasswordHash("hash"),
            registeredAt = FakeClock().current,
        )

    private fun money(raw: String): Money = (Money.of(BigDecimal(raw)) as Outcome.Success).value

    private fun price(raw: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(raw)) as Outcome.Success).value

    private fun btc(raw: String): BitcoinAmount = (BitcoinAmount.of(BigDecimal(raw)) as Outcome.Success).value
}
