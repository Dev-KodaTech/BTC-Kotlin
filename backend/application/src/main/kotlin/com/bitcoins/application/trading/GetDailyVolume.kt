package com.bitcoins.application.trading

import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.mapError
import com.bitcoins.domain.trading.DailyVolume
import com.bitcoins.domain.trading.TradingDay

/**
 * Leitura agregada do volume do dia sobre os lançamentos de todos os clientes. É a **única** porta
 * de leitura de dados de cliente sem `customerId` (FR-010; data-model.md seção 2.7; plan.md,
 * Segurança e isolamento): devolve só totais, nunca lançamentos nem clientes.
 */
interface DailyVolumeReader {
    /** Totais de `PURCHASE` e `REDEMPTION` com `occurredAt` em `[day.start, day.end)`; zeros sem operações. */
    fun volumeOf(day: TradingDay): Outcome<DailyVolume, DependencyUnavailable>
}

sealed interface GetDailyVolumeError {
    data object ServiceUnavailable : GetDailyVolumeError
}

/**
 * Volume do dia (FR-041 a FR-043): total comprado e total vendido na plataforma no dia civil
 * corrente de São Paulo, cujo "hoje" vem do [clock] (FR-048). Leitura sem trava e sem transação de
 * escrita; o mesmo resultado para qualquer cliente autenticado.
 */
class GetDailyVolume(
    private val volumes: DailyVolumeReader,
    private val clock: Clock,
) {
    operator fun invoke(): Outcome<DailyVolume, GetDailyVolumeError> =
        volumes
            .volumeOf(TradingDay.of(clock.now()))
            .mapError { GetDailyVolumeError.ServiceUnavailable }
}
