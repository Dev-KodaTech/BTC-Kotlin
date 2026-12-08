package com.bitcoins.domain.quotation

import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import java.time.Duration
import java.time.Instant

/**
 * Ponto do histórico de cotações (data-model.md seção 2.6): a cotação coletada em uma marca de 10
 * minutos. [markAt] é única: com várias réplicas coletando a mesma marca, só um ponto existe
 * (FR-044). Compartilhado por todos os clientes. Coleta que falha não gera ponto (FR-045).
 *
 * Invariante: `buyPrice <= sellPrice` (FR-019), herdado da [Quote] coletada.
 */
class QuoteHistoryPoint private constructor(
    val markAt: TenMinuteMark,
    val buyPrice: BitcoinPrice,
    val sellPrice: BitcoinPrice,
    val quotedAt: Instant,
) {
    override fun equals(other: Any?): Boolean =
        other is QuoteHistoryPoint &&
            markAt == other.markAt &&
            buyPrice == other.buyPrice &&
            sellPrice == other.sellPrice &&
            quotedAt == other.quotedAt

    override fun hashCode(): Int = listOf(markAt, buyPrice, sellPrice, quotedAt).hashCode()

    override fun toString(): String =
        "QuoteHistoryPoint(markAt=${markAt.instant}, buy=$buyPrice, sell=$sellPrice, quotedAt=$quotedAt)"

    companion object {
        /** Pontos com `markAt` anterior a este número de dias são expurgados (FR-047). */
        const val RETENTION_DAYS = 90L

        /** Ponto da [quote] obtida pela coleta que começou em [collectedAt]. */
        fun collected(
            quote: Quote,
            collectedAt: Instant,
        ): QuoteHistoryPoint =
            QuoteHistoryPoint(TenMinuteMark.containing(collectedAt), quote.buyPrice, quote.sellPrice, quote.quotedAt)

        /** Reconstrói um ponto já gravado. */
        fun of(
            markAt: TenMinuteMark,
            buyPrice: BitcoinPrice,
            sellPrice: BitcoinPrice,
            quotedAt: Instant,
        ): Outcome<QuoteHistoryPoint, QuoteError> =
            if (buyPrice > sellPrice) {
                Outcome.Failure(QuoteError.BuyAboveSell)
            } else {
                Outcome.Success(QuoteHistoryPoint(markAt, buyPrice, sellPrice, quotedAt))
            }

        /**
         * Corte do expurgo em [now]: o mesmo horário [RETENTION_DAYS] dias antes, no calendário de
         * São Paulo (FR-048). Pontos com marca anterior ao corte têm mais de 90 dias.
         */
        fun retentionCutoff(now: Instant): Instant =
            now.atZone(TenMinuteMark.ZONE).minusDays(RETENTION_DAYS).toInstant()
    }
}

/**
 * Janela de consulta do histórico (FR-046): marcas em `(after, until]`. Com o início exclusivo, as
 * últimas 24 horas têm no máximo [MAX_POINTS] marcas (SC-005).
 */
data class QuoteHistoryWindow(
    val after: Instant,
    val until: Instant,
) {
    fun contains(mark: TenMinuteMark): Boolean = mark.instant > after && mark.instant <= until

    companion object {
        val LENGTH: Duration = Duration.ofHours(24)

        /** 24 horas divididas em marcas de 10 minutos. */
        const val MAX_POINTS = 144

        fun last24Hours(now: Instant): QuoteHistoryWindow = QuoteHistoryWindow(now.minus(LENGTH), now)
    }
}
