package com.bitcoins.infrastructure.scheduling

import com.bitcoins.application.quotation.CollectQuote
import com.bitcoins.application.quotation.PurgeQuoteHistory
import com.bitcoins.domain.shared.fold
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled

/**
 * Agendadores do histórico de cotações (plan.md, Cotação; FR-044, FR-047). Rodam em todas as
 * réplicas, sem eleição de líder: a chave `mark_at` deixa um só ponto por marca e o `DELETE` do
 * expurgo é idempotente (research.md R-16 D-9). Os crons vêm da configuração; `-` os desliga.
 */
class QuoteSchedulers(
    private val collectQuote: CollectQuote,
    private val purgeQuoteHistory: PurgeQuoteHistory,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** Coleta nas marcas hh:00, hh:10, hh:20... de America/Sao_Paulo. Falha não grava ponto (FR-045). */
    @Scheduled(cron = "\${bitcoins.quotation.history.collect-cron}", zone = ZONE)
    fun collect() {
        collectQuote().fold(
            onSuccess = { collected ->
                logger.info(
                    "Cotação coletada na marca {} (gravada: {})",
                    collected.point.markAt.instant,
                    collected.recorded,
                )
            },
            onFailure = { error -> logger.warn("Coleta de cotação sem ponto nesta marca: {}", error) },
        )
    }

    /** Expurgo diário dos pontos com mais de 90 dias; em falha, tenta de novo na próxima execução. */
    @Scheduled(cron = "\${bitcoins.quotation.history.purge-cron}", zone = ZONE)
    fun purgeExpired() {
        purgeQuoteHistory().fold(
            onSuccess = { removed -> logger.info("Expurgo do histórico de cotações: {} pontos removidos", removed) },
            onFailure = { error -> logger.warn("Expurgo do histórico de cotações falhou: {}", error) },
        )
    }

    private companion object {
        const val ZONE = "America/Sao_Paulo"
    }
}
