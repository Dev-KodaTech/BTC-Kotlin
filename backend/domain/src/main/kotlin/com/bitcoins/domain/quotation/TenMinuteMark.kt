package com.bitcoins.domain.quotation

import com.bitcoins.domain.shared.Outcome
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Marca de 10 minutos do relógio de America/Sao_Paulo (data-model.md seção 1; FR-044, FR-048):
 * minutos múltiplos de 10, segundos e nanos zero. Uma coleta pertence à marca que contém o instante
 * em que começou, mesmo se executada com atraso (08h10min30s pertence a 08h10).
 */
class TenMinuteMark private constructor(
    val instant: Instant,
) : Comparable<TenMinuteMark> {
    /** A marca seguinte, [INTERVAL] depois. */
    fun next(): TenMinuteMark = TenMinuteMark(instant.plus(INTERVAL))

    override fun compareTo(other: TenMinuteMark): Int = instant.compareTo(other.instant)

    override fun equals(other: Any?): Boolean = other is TenMinuteMark && instant == other.instant

    override fun hashCode(): Int = instant.hashCode()

    override fun toString(): String = "TenMinuteMark($instant)"

    companion object {
        val INTERVAL: Duration = Duration.ofMinutes(10)
        val ZONE: ZoneId = ZoneId.of("America/Sao_Paulo")
        private const val MINUTES_PER_MARK = 10

        /** A marca que contém o [instant]: truncado para o múltiplo de 10 minutos anterior, em São Paulo. */
        fun containing(instant: Instant): TenMinuteMark {
            val local = instant.atZone(ZONE).truncatedTo(ChronoUnit.MINUTES)
            val aligned = local.withMinute(local.minute / MINUTES_PER_MARK * MINUTES_PER_MARK)
            return TenMinuteMark(aligned.toInstant())
        }

        /** Reconstrói uma marca já gravada; recusa instante fora da marca. */
        fun of(instant: Instant): Outcome<TenMinuteMark, TenMinuteMarkError> {
            val mark = containing(instant)
            return if (mark.instant ==
                instant
            ) {
                Outcome.Success(mark)
            } else {
                Outcome.Failure(TenMinuteMarkError.NotAligned)
            }
        }
    }
}

/** Instante que não é uma marca de 10 minutos. */
sealed interface TenMinuteMarkError {
    data object NotAligned : TenMinuteMarkError
}
