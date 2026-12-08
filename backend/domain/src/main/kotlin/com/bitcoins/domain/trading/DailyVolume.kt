package com.bitcoins.domain.trading

import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.PlatformTimeZone
import java.time.Instant
import java.time.LocalDate

/**
 * Dia civil de America/Sao_Paulo (FR-042, FR-048). Em instantes, cobre `[start, end)`: [start] é o
 * início do dia [date] e [end] o início do dia seguinte, ambos em São Paulo.
 */
data class TradingDay(
    val date: LocalDate,
) {
    val start: Instant get() = date.atStartOfDay(PlatformTimeZone.ZONE).toInstant()

    val end: Instant get() = date.plusDays(1).atStartOfDay(PlatformTimeZone.ZONE).toInstant()

    companion object {
        /** O dia civil de São Paulo que contém o [instant]. */
        fun of(instant: Instant): TradingDay = TradingDay(LocalDate.ofInstant(instant, PlatformTimeZone.ZONE))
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
)
