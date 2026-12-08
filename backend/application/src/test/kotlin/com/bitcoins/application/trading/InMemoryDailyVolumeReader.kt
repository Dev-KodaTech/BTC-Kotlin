package com.bitcoins.application.trading

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.LedgerEntryType
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.DailyVolume
import com.bitcoins.domain.trading.TradingDay

/**
 * Volume do dia em memória, com a mesma regra do adaptador real: soma as quantidades dos `PURCHASE`
 * e dos `REDEMPTION` de todos os clientes no dia pedido; `REINVESTMENT` e `DEPOSIT` não contam.
 * Registra o dia de cada leitura.
 */
class InMemoryDailyVolumeReader : DailyVolumeReader {
    val entries = mutableListOf<LedgerEntry>()
    val reads = mutableListOf<TradingDay>()
    var unavailable = false

    override fun volumeOf(day: TradingDay): Outcome<DailyVolume, DependencyUnavailable> {
        reads += day
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        return Outcome.Success(
            DailyVolume(day, sum(day, LedgerEntryType.PURCHASE), sum(day, LedgerEntryType.REDEMPTION)),
        )
    }

    private fun sum(
        day: TradingDay,
        type: LedgerEntryType,
    ): BitcoinAmount =
        entries
            .filter { it.type == type && it.occurredAt >= day.start && it.occurredAt < day.end }
            .mapNotNull { it.btcQuantity }
            .fold(BitcoinAmount.ZERO, BitcoinAmount::plus)
}
