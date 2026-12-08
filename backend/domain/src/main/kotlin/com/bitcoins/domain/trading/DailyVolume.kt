package com.bitcoins.domain.trading

import com.bitcoins.domain.shared.BitcoinAmount
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Dia civil de America/Sao_Paulo (FR-042, FR-048). Em instantes, cobre `[start, end)`: [start] é o
 * início do dia [date] e [end] o início do dia seguinte, ambos em São Paulo.
 */
data class TradingDay(
    val date: LocalDate,
) {
    val start: Instant get() = date.atStartOfDay(ZONE).toInstant()

    val end: Instant get() = date.plusDays(1).atStartOfDay(ZONE).toInstant()

    fun contains(instant: Instant): Boolean = instant >= start && instant < end

    companion object {
        val ZONE: ZoneId = ZoneId.of("America/Sao_Paulo")

        /** O dia civil de São Paulo que contém o [instant]. */
        fun of(instant: Instant): TradingDay = TradingDay(LocalDate.ofInstant(instant, ZONE))
    }
}

/**
 * Volume do dia na plataforma inteira (data-model.md seção 2.7; FR-041 a FR-043): visão calculada,
 * não armazenada. [bought] soma as quantidades dos lançamentos `PURCHASE` e [sold] as dos
 * `REDEMPTION` com `occurredAt` no [day]; o `REINVESTMENT` não é compra e não conta.
 */
data class DailyVolume(
    val day: TradingDay,
    val bought: BitcoinAmount,
    val sold: BitcoinAmount,
) {
    companion object {
        /** Dia sem operações: ambos os totais zero (spec.md US8, cenário 4). */
        fun empty(day: TradingDay): DailyVolume = DailyVolume(day, BitcoinAmount.ZERO, BitcoinAmount.ZERO)
    }
}
