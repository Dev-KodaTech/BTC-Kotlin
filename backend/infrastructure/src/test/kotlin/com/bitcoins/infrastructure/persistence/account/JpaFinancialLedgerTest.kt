package com.bitcoins.infrastructure.persistence.account

import com.bitcoins.application.account.LedgerPage
import com.bitcoins.application.account.StatementPageRequest
import com.bitcoins.domain.account.BitcoinMovement
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.account.StatementPeriod
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.DailyVolume
import com.bitcoins.domain.trading.TradingDay
import com.bitcoins.infrastructure.InfrastructureTestBase
import jakarta.persistence.EntityManagerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Leitura paginada do extrato (data-model.md seção 2.5; T128) e volume do dia (seção 2.7; T133). */
class JpaFinancialLedgerTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val entityManager by lazy { SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory) }
    private val ledger by lazy { JpaFinancialLedger(entityManager) }

    private val ana = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val bia = CustomerId(UUID.fromString("8c1f5d2f-3a5b-4e66-8d2c-1b4a6f7e8d9c"))
    private val today = LocalDate.parse("2026-12-07")
    private val all = period(from = LocalDate.parse("2000-01-01"), to = today)
    private val firstPage = StatementPageRequest(page = 0, size = 20)

    @BeforeTest
    fun createCustomers() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        listOf(ana to "ana@exemplo.com", bia to "bia@exemplo.com").forEach { (id, email) ->
            jdbc.update(
                "INSERT INTO customer (id, name, email, password_hash, registered_at) " +
                    "VALUES (?, 'Cliente', ?, 'h', now())",
                id.value,
                email,
            )
        }
    }

    @Test
    fun `le cada tipo de lancamento sem perda de dados`() {
        val bought = insertInvestment(ana)
        val reinvested = insertInvestment(ana, source = bought)
        val sale = stamp(ana, "2026-12-07T15:00:00.123456Z")
        val deposit = LedgerEntry.deposit(UUID.randomUUID(), stamp(ana, "2026-12-07T13:00:00Z"), amount("1000.00"))
        val purchase =
            LedgerEntry.purchase(
                UUID.randomUUID(),
                stamp(ana, "2026-12-07T14:00:00Z"),
                money("500.00"),
                BitcoinMovement(btc("0.00100000"), price("500000.00"), bought),
            )
        val redemption =
            LedgerEntry.redemption(
                UUID.randomUUID(),
                sale,
                money("275.00"),
                BitcoinMovement(btc("0.00050000"), price("550000.00"), bought),
            )
        val reinvestment =
            LedgerEntry.reinvestment(
                UUID.randomUUID(),
                sale,
                money("250.00"),
                BitcoinMovement(btc("0.00050000"), price("500000.00"), reinvested),
                bought,
            )
        listOf(deposit, purchase, redemption, reinvestment).forEach(::append)

        val page = success(ledger.findPage(ana, all, firstPage))

        // Mesma operação e mesmo instante: o desempate é a ordem de inserção, a mais recente primeiro.
        assertEquals(LedgerPage(listOf(reinvestment, redemption, purchase, deposit), 4), page)
    }

    @Test
    fun `filtra pelo periodo em dias civis de Sao Paulo, com fim exclusivo no dia seguinte`() {
        val day = LocalDate.parse("2026-12-01")
        val before = depositAt(ana, "2026-12-01T02:59:59Z")
        val first = depositAt(ana, "2026-12-01T03:00:00Z")
        val last = depositAt(ana, "2026-12-02T02:59:59.999999Z")
        val after = depositAt(ana, "2026-12-02T03:00:00Z")

        assertEquals(listOf(last, first), success(ledger.findPage(ana, period(day, day), firstPage)).entries)
        assertEquals(
            listOf(before),
            success(ledger.findPage(ana, period(from = null, to = LocalDate.parse("2026-11-30")), firstPage)).entries,
        )
        assertEquals(
            listOf(after, last, first, before),
            success(ledger.findPage(ana, period(from = null, to = today), firstPage)).entries,
        )
    }

    @Test
    fun `pagina com deslocamento e informa o total, so do cliente informado`() {
        val entries =
            (0 until 25).map { depositAt(ana, Instant.parse("2026-12-07T12:00:00Z").minusSeconds(it * 60L).toString()) }
        depositAt(bia, "2026-12-07T12:30:00Z")

        val second = success(ledger.findPage(ana, all, StatementPageRequest(page = 1, size = 20)))
        val beyond = success(ledger.findPage(ana, all, StatementPageRequest(page = Int.MAX_VALUE, size = 100)))

        assertEquals(LedgerPage(entries.drop(20), 25), second)
        assertEquals(LedgerPage(emptyList(), 25), beyond)
        assertEquals(1, success(ledger.findPage(bia, all, firstPage)).totalItems)
    }

    @Test
    fun `volume do dia soma compras e resgates de todos os clientes no dia civil de Sao Paulo`() {
        val investment = insertInvestment(ana)
        val ofBia = insertInvestment(bia)
        val day = TradingDay(LocalDate.parse("2026-12-01"))
        // Fora do dia: um segundo antes do início e exatamente no fim exclusivo.
        append(bitcoinEntry(ana, "PURCHASE", "0.00900000", "2026-12-01T02:59:59Z", investment))
        append(bitcoinEntry(ana, "REDEMPTION", "0.00900000", "2026-12-02T03:00:00Z", investment))
        // No dia: compras e resgate de dois clientes; reinvestimento e depósito não contam.
        append(bitcoinEntry(ana, "PURCHASE", "0.00100000", "2026-12-01T03:00:00Z", investment))
        append(bitcoinEntry(bia, "PURCHASE", "0.00200000", "2026-12-01T15:00:00Z", ofBia))
        append(bitcoinEntry(bia, "REDEMPTION", "0.00050000", "2026-12-02T02:59:59.999999Z", ofBia))
        append(bitcoinEntry(bia, "REINVESTMENT", "0.00070000", "2026-12-01T16:00:00Z", ofBia))
        depositAt(ana, "2026-12-01T12:00:00Z")

        val volume = (ledger.volumeOf(day) as Outcome.Success).value

        assertEquals(DailyVolume(day, btc("0.00300000"), btc("0.00050000")), volume)
        assertEquals("0.00300000", volume.bought.toPlainString())
    }

    @Test
    fun `volume do dia sem operacoes e zero`() {
        val day = TradingDay(LocalDate.parse("2026-12-01"))
        depositAt(ana, "2026-12-01T12:00:00Z")

        assertEquals(Outcome.Success(DailyVolume(day, BitcoinAmount.ZERO, BitcoinAmount.ZERO)), ledger.volumeOf(day))
    }

    private fun bitcoinEntry(
        customerId: CustomerId,
        type: String,
        quantity: String,
        at: String,
        investment: InvestmentId,
    ): LedgerEntry {
        val movement = BitcoinMovement(btc(quantity), price("500000.00"), investment)
        val stamp = stamp(customerId, at)
        return when (type) {
            "PURCHASE" -> LedgerEntry.purchase(UUID.randomUUID(), stamp, money("500.00"), movement)
            "REDEMPTION" -> LedgerEntry.redemption(UUID.randomUUID(), stamp, money("250.00"), movement)
            else -> LedgerEntry.reinvestment(UUID.randomUUID(), stamp, money("350.00"), movement, investment)
        }
    }

    private fun append(entry: LedgerEntry) {
        TransactionTemplate(transactionManager).executeWithoutResult { ledger.append(entry) }
    }

    private fun depositAt(
        customerId: CustomerId,
        at: String,
    ): LedgerEntry = LedgerEntry.deposit(UUID.randomUUID(), stamp(customerId, at), amount("100.00")).also(::append)

    private fun insertInvestment(
        customerId: CustomerId,
        source: InvestmentId? = null,
    ): InvestmentId {
        val id = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO investment (id, customer_id, purchased_at, invested_amount, purchase_price, quantity,
                status, origin, source_investment_id, created_at, liquidated_at)
            VALUES (?, ?, ?, 500.00, 500000.00, 0.00100000, 'OPEN', ?, ?, now(), NULL)
            """.trimIndent(),
            id,
            customerId.value,
            Timestamp.from(Instant.parse("2026-12-07T14:00:00Z")),
            if (source == null) "PURCHASE" else "REINVESTMENT",
            source?.value,
        )
        return InvestmentId(id)
    }

    private fun period(
        from: LocalDate?,
        to: LocalDate,
    ): StatementPeriod = (StatementPeriod.of(from, to, today) as Outcome.Success).value

    private fun stamp(
        customerId: CustomerId,
        at: String,
    ): OperationStamp = OperationStamp(customerId, OperationId.random(), Instant.parse(at))

    private fun success(result: Outcome<LedgerPage, *>): LedgerPage {
        assertIs<Outcome.Success<LedgerPage>>(result, "esperado sucesso: $result")
        return result.value
    }

    private fun amount(value: String): OperationAmount =
        (OperationAmount.of(BigDecimal(value)) as Outcome.Success).value

    private fun money(value: String): Money = (Money.of(BigDecimal(value)) as Outcome.Success).value

    private fun btc(value: String): BitcoinAmount = (BitcoinAmount.of(BigDecimal(value)) as Outcome.Success).value

    private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value
}
