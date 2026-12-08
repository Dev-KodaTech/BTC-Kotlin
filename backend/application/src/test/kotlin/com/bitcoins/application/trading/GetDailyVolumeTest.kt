package com.bitcoins.application.trading

import com.bitcoins.application.shared.FakeClock
import com.bitcoins.domain.account.BitcoinMovement
import com.bitcoins.domain.account.LedgerEntry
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
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Caso de uso do volume do dia (spec.md US8; FR-041 a FR-043, FR-048; data-model.md seção 2.7). */
class GetDailyVolumeTest {
    private val volumes = InMemoryDailyVolumeReader()

    // 23h30 de 7/dez em São Paulo, já 8/dez em UTC: o dia é o civil de São Paulo (FR-048).
    private val clock = FakeClock(Instant.parse("2026-12-08T02:30:00Z"))
    private val getDailyVolume = GetDailyVolume(volumes, clock)

    private val ana = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val bia = CustomerId(UUID.fromString("8c1f5d2f-3a5b-4e66-8d2c-1b4a6f7e8d9c"))
    private val today = LocalDate.parse("2026-12-07")
    private val startOfToday = Instant.parse("2026-12-07T03:00:00Z")

    @Test
    fun `consulta o dia civil corrente de Sao Paulo, com fim exclusivo no inicio do dia seguinte`() {
        success(getDailyVolume())

        val day = volumes.reads.single()
        assertEquals(TradingDay(today), day)
        assertEquals(startOfToday, day.start)
        assertEquals(Instant.parse("2026-12-08T03:00:00Z"), day.end)
    }

    @Test
    fun `cenario 1 - soma as compras e as vendas de todos os clientes`() {
        volumes.entries += purchase(ana, "0.00100000", startOfToday.plusSeconds(60))
        volumes.entries += purchase(bia, "0.00200000", startOfToday.plusSeconds(120))
        volumes.entries += redemption(bia, "0.00050000", startOfToday.plusSeconds(180))

        assertEquals(DailyVolume(TradingDay(today), btc("0.00300000"), btc("0.00050000")), success(getDailyVolume()))
    }

    @Test
    fun `cenario 2 - o reinvestimento de uma venda parcial nao conta como compra`() {
        val sale = startOfToday.plusSeconds(600)
        volumes.entries += redemption(ana, "0.00050000", sale)
        volumes.entries += reinvestment(ana, "0.00050000", sale)

        val volume = success(getDailyVolume())

        assertEquals(BitcoinAmount.ZERO, volume.bought)
        assertEquals(btc("0.00050000"), volume.sold)
    }

    @Test
    fun `cenario 3 - as 00h01 de hoje, as operacoes de ontem as 23h59 nao contam`() {
        // 00h01 de 8/dez em São Paulo.
        clock.current = Instant.parse("2026-12-08T03:01:00Z")
        volumes.entries += purchase(ana, "0.00100000", Instant.parse("2026-12-08T02:59:00Z"))
        volumes.entries += redemption(bia, "0.00050000", Instant.parse("2026-12-08T02:59:59Z"))
        volumes.entries += purchase(bia, "0.00200000", Instant.parse("2026-12-08T03:00:00Z"))

        val volume = success(getDailyVolume())

        assertEquals(
            DailyVolume(TradingDay(LocalDate.parse("2026-12-08")), btc("0.00200000"), BitcoinAmount.ZERO),
            volume,
        )
    }

    @Test
    fun `cenario 4 - sem operacoes no dia, ambos os totais sao zero com 8 casas`() {
        val volume = success(getDailyVolume())

        assertEquals(DailyVolume(TradingDay(today), BitcoinAmount.ZERO, BitcoinAmount.ZERO), volume)
        assertEquals("0.00000000", volume.bought.toPlainString())
        assertEquals("0.00000000", volume.sold.toPlainString())
    }

    @Test
    fun `banco indisponivel resulta em ServiceUnavailable`() {
        volumes.unavailable = true

        val result = getDailyVolume()

        assertIs<Outcome.Failure<GetDailyVolumeError>>(result)
        assertEquals(GetDailyVolumeError.ServiceUnavailable, result.error)
    }

    private fun success(result: Outcome<DailyVolume, GetDailyVolumeError>): DailyVolume {
        assertIs<Outcome.Success<DailyVolume>>(result, "esperado sucesso: $result")
        return result.value
    }

    private fun purchase(
        customerId: CustomerId,
        quantity: String,
        at: Instant,
    ): LedgerEntry = LedgerEntry.purchase(UUID.randomUUID(), stamp(customerId, at), money("500.00"), movement(quantity))

    private fun redemption(
        customerId: CustomerId,
        quantity: String,
        at: Instant,
    ): LedgerEntry =
        LedgerEntry.redemption(UUID.randomUUID(), stamp(customerId, at), money("250.00"), movement(quantity))

    private fun reinvestment(
        customerId: CustomerId,
        quantity: String,
        at: Instant,
    ): LedgerEntry =
        LedgerEntry.reinvestment(
            UUID.randomUUID(),
            stamp(customerId, at),
            money("250.00"),
            movement(quantity),
            InvestmentId(UUID.randomUUID()),
        )

    private fun stamp(
        customerId: CustomerId,
        at: Instant,
    ) = OperationStamp(customerId, OperationId.random(), at)

    private fun movement(quantity: String) =
        BitcoinMovement(btc(quantity), price("500000.00"), InvestmentId(UUID.randomUUID()))

    private fun btc(value: String): BitcoinAmount = (BitcoinAmount.of(BigDecimal(value)) as Outcome.Success).value

    private fun money(value: String): Money = (Money.of(BigDecimal(value)) as Outcome.Success).value

    private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value
}
