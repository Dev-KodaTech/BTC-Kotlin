package com.bitcoins.application.account

import com.bitcoins.application.shared.FakeClock
import com.bitcoins.application.shared.FakeTransactionRunner
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Caso de uso do extrato (spec.md US7; FR-038 a FR-040, FR-048; research.md D-12). */
class GetStatementTest {
    private val ledger = InMemoryFinancialLedger(FakeTransactionRunner())

    // 23h30 de 7/dez em São Paulo, já 8/dez em UTC: o calendário é o de São Paulo (FR-048).
    private val clock = FakeClock(Instant.parse("2026-12-08T02:30:00Z"))
    private val getStatement = GetStatement(ledger, clock)

    private val ana = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val bia = CustomerId(UUID.fromString("8c1f5d2f-3a5b-4e66-8d2c-1b4a6f7e8d9c"))
    private val today = LocalDate.parse("2026-12-07")

    @Test
    fun `cenario 1 - sem filtro cobre os ultimos 90 dias civis de Sao Paulo, hoje incluido`() {
        val firstDay = today.minusDays(89)
        val inside = deposit(ana, startOfDaySp(firstDay))
        deposit(ana, startOfDaySp(firstDay).minusSeconds(1))
        val latest = deposit(ana, clock.now())

        val statement = success(getStatement(StatementQuery(ana)))

        assertEquals(listOf(latest, inside), statement.entries)
        val period = ledger.pageReads.single().period
        assertEquals(firstDay, period.from)
        assertEquals(today, period.to)
        assertEquals(Instant.parse("2026-09-09T03:00:00Z"), period.start)
        assertEquals(Instant.parse("2026-12-08T03:00:00Z"), period.end)
    }

    @Test
    fun `cenario 2 - intervalo customizado cobre exatamente o informado, sem limite de 90 dias`() {
        val from = today.minusDays(120)
        val to = today.minusDays(1)
        deposit(ana, startOfDaySp(from).minusSeconds(1))
        val first = deposit(ana, startOfDaySp(from))
        val last = deposit(ana, startOfDaySp(to.plusDays(1)).minusSeconds(1))
        deposit(ana, startOfDaySp(to.plusDays(1)))

        val statement = success(getStatement(StatementQuery(ana, from = from, to = to)))

        assertEquals(listOf(last, first), statement.entries)
    }

    @Test
    fun `so com a data inicial, o fim e hoje`() {
        val from = today.minusDays(200)
        val old = deposit(ana, startOfDaySp(from))
        val now = deposit(ana, clock.now())

        val statement = success(getStatement(StatementQuery(ana, from = from)))

        assertEquals(listOf(now, old), statement.entries)
        assertEquals(
            today,
            ledger.pageReads
                .single()
                .period.to,
        )
    }

    @Test
    fun `so com a data final, nao ha limite inferior`() {
        val to = today.minusDays(100)
        val ancient = deposit(ana, Instant.parse("2020-01-01T12:00:00Z"))
        deposit(ana, clock.now())

        val statement = success(getStatement(StatementQuery(ana, to = to)))

        assertEquals(listOf(ancient), statement.entries)
        val period = ledger.pageReads.single().period
        assertNull(period.from)
        assertNull(period.start)
    }

    @Test
    fun `mesma data inicial e final cobre o dia inteiro`() {
        val day = today.minusDays(3)
        val entry = deposit(ana, startOfDaySp(day).plusSeconds(3600))

        val statement = success(getStatement(StatementQuery(ana, from = day, to = day)))

        assertEquals(listOf(entry), statement.entries)
    }

    @Test
    fun `data inicial posterior a final e InvalidPeriod, sem ler o extrato`() {
        val result = getStatement(StatementQuery(ana, from = today, to = today.minusDays(1)))

        assertEquals(Outcome.Failure(GetStatementError.InvalidPeriod), result)
        assertEquals(emptyList(), ledger.pageReads)
    }

    @Test
    fun `so a data inicial no futuro tambem e InvalidPeriod, pois o fim assume hoje`() {
        val result = getStatement(StatementQuery(ana, from = today.plusDays(1)))

        assertEquals(Outcome.Failure(GetStatementError.InvalidPeriod), result)
    }

    @Test
    fun `paginacao padrao e pagina 0 com 20 itens e informa o total`() {
        val entries = (1..25).map { deposit(ana, clock.now().minusSeconds(it * 60L)) }

        val statement = success(getStatement(StatementQuery(ana)))

        assertEquals(StatementPageRequest(page = 0, size = 20), ledger.pageReads.single().request)
        assertEquals(entries.take(20), statement.entries)
        assertEquals(0, statement.page)
        assertEquals(20, statement.size)
        assertEquals(25, statement.totalItems)
        assertEquals(2, statement.totalPages)
    }

    @Test
    fun `pagina seguinte traz o restante e pagina alem da ultima vem vazia com o total`() {
        val entries = (1..25).map { deposit(ana, clock.now().minusSeconds(it * 60L)) }

        assertEquals(entries.drop(20), success(getStatement(StatementQuery(ana, page = 1))).entries)
        val beyond = success(getStatement(StatementQuery(ana, page = 5)))
        assertEquals(emptyList(), beyond.entries)
        assertEquals(25, beyond.totalItems)
        assertEquals(2, beyond.totalPages)
    }

    @Test
    fun `tamanho maximo de pagina e 100`() {
        repeat(120) { deposit(ana, clock.now().minusSeconds(it * 60L)) }

        val statement = success(getStatement(StatementQuery(ana, size = 100)))

        assertEquals(100, statement.entries.size)
        assertEquals(2, statement.totalPages)
        assertEquals(Outcome.Failure(GetStatementError.InvalidPageSize), getStatement(StatementQuery(ana, size = 101)))
        assertEquals(Outcome.Failure(GetStatementError.InvalidPageSize), getStatement(StatementQuery(ana, size = 0)))
        assertEquals(Outcome.Failure(GetStatementError.InvalidPage), getStatement(StatementQuery(ana, page = -1)))
    }

    @Test
    fun `extrato vazio tem zero paginas`() {
        val statement = success(getStatement(StatementQuery(ana)))

        assertEquals(emptyList(), statement.entries)
        assertEquals(0, statement.totalItems)
        assertEquals(0, statement.totalPages)
    }

    @Test
    fun `cenario 6 - le apenas as movimentacoes do cliente autenticado (FR-009)`() {
        val ofAna = deposit(ana, clock.now())
        deposit(bia, clock.now())

        val statement = success(getStatement(StatementQuery(ana)))

        assertEquals(listOf(ofAna), statement.entries)
        assertEquals(ana, ledger.pageReads.single().customerId)
    }

    @Test
    fun `banco indisponivel e ServiceUnavailable`() {
        ledger.unavailable = true

        assertEquals(Outcome.Failure(GetStatementError.ServiceUnavailable), getStatement(StatementQuery(ana)))
    }

    private fun deposit(
        customerId: CustomerId,
        at: Instant,
    ): LedgerEntry {
        val amount = (OperationAmount.of(BigDecimal("100.00")) as Outcome.Success).value
        val entry = LedgerEntry.deposit(UUID.randomUUID(), OperationStamp(customerId, OperationId.random(), at), amount)
        ledger.append(entry)
        return entry
    }

    private fun startOfDaySp(day: LocalDate): Instant = day.atStartOfDay(SAO_PAULO).toInstant()

    private companion object {
        val SAO_PAULO: ZoneId = ZoneId.of("America/Sao_Paulo")
    }

    private fun success(result: Outcome<Statement, GetStatementError>): Statement {
        assertIs<Outcome.Success<Statement>>(result, "esperado sucesso: $result")
        return result.value
    }
}
