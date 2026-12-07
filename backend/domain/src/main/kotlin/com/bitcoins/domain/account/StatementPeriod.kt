package com.bitcoins.domain.account

import com.bitcoins.domain.shared.Outcome
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A data inicial do extrato é posterior à final (FR-039). */
data object InvalidPeriod

/**
 * Intervalo do extrato em dias civis de America/Sao_Paulo (FR-039, FR-048), ambos inclusive.
 * [from] `null` significa sem limite inferior. Em instantes, cobre `[start, end)`: [start] é o início
 * do dia [from] e [end] o início do dia seguinte a [to], ambos em São Paulo.
 */
@ConsistentCopyVisibility
data class StatementPeriod private constructor(
    val from: LocalDate?,
    val to: LocalDate,
) {
    val start: Instant? get() = from?.atStartOfDay(ZONE)?.toInstant()

    val end: Instant get() = to.plusDays(1).atStartOfDay(ZONE).toInstant()

    fun contains(instant: Instant): Boolean = (start?.let { instant >= it } ?: true) && instant < end

    companion object {
        val ZONE: ZoneId = ZoneId.of("America/Sao_Paulo")

        /** Dias civis do extrato sem filtro, hoje incluído. */
        const val DEFAULT_DAYS = 90L

        /**
         * Sem as duas datas: os últimos [DEFAULT_DAYS] dias, hoje incluído. Só com [from]: até
         * [today]. Só com [to]: sem limite inferior. Início posterior ao fim é [InvalidPeriod].
         */
        fun of(
            from: LocalDate?,
            to: LocalDate?,
            today: LocalDate,
        ): Outcome<StatementPeriod, InvalidPeriod> {
            val end = to ?: today
            val start = if (from == null && to == null) today.minusDays(DEFAULT_DAYS - 1) else from
            return if (start != null && start > end) {
                Outcome.Failure(InvalidPeriod)
            } else {
                Outcome.Success(StatementPeriod(start, end))
            }
        }
    }
}
