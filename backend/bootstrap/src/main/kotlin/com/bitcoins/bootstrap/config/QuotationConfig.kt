package com.bitcoins.bootstrap.config

import com.bitcoins.application.quotation.CollectQuote
import com.bitcoins.application.quotation.GetCurrentQuote
import com.bitcoins.application.quotation.GetQuoteHistory
import com.bitcoins.application.quotation.PurgeQuoteHistory
import com.bitcoins.application.quotation.QuoteCache
import com.bitcoins.application.quotation.QuoteHistoryRepository
import com.bitcoins.application.quotation.QuoteProvider
import com.bitcoins.application.shared.Clock
import com.bitcoins.infrastructure.persistence.quotation.JpaQuoteHistoryRepository
import com.bitcoins.infrastructure.quotation.LiveQuoteGate
import com.bitcoins.infrastructure.quotation.MercadoBitcoinQuoteProvider
import com.bitcoins.infrastructure.quotation.RedisLiveQuoteSlot
import com.bitcoins.infrastructure.quotation.RedisQuoteCache
import com.bitcoins.infrastructure.scheduling.QuoteSchedulers
import jakarta.persistence.EntityManagerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration

/**
 * Composição da cotação (plan.md, Cotação; research.md R-12): toda consulta ao vivo passa pelo
 * [LiveQuoteGate], que chama o Mercado Bitcoin com a vaga do Redis e grava a última cotação
 * conhecida; as telas leem o cache de 30 s antes de ir ao portão. O histórico é coletado de 10 em 10
 * minutos pelo mesmo portão e expurgado diariamente, em agendadores ([QuoteSchedulers]).
 */
@Configuration(proxyBeanMethods = false)
class QuotationConfig {
    @Bean
    fun quoteCache(
        redis: StringRedisTemplate,
        @Value("\${bitcoins.quotation.current-ttl}") currentTtl: Duration,
    ): QuoteCache = RedisQuoteCache(redis, currentTtl)

    /** Única implementação de [QuoteProvider] exposta aos casos de uso: sempre pelo portão. */
    @Bean
    @Suppress("LongParameterList")
    fun quoteProvider(
        @Value("\${bitcoins.quotation.source.base-url}") baseUrl: String,
        @Value("\${bitcoins.quotation.source.user-agent:}") userAgent: String,
        @Value("\${bitcoins.quotation.source.connect-timeout}") connectTimeout: Duration,
        @Value("\${bitcoins.quotation.source.read-timeout}") readTimeout: Duration,
        clock: Clock,
        redis: StringRedisTemplate,
        cache: QuoteCache,
        @Value("\${bitcoins.quotation.live.max-wait}") maxWait: Duration,
        @Value("\${bitcoins.quotation.live.block-suspension}") blockSuspension: Duration,
    ): QuoteProvider =
        LiveQuoteGate(
            source =
                MercadoBitcoinQuoteProvider(
                    MercadoBitcoinQuoteProvider.Settings(baseUrl, userAgent, connectTimeout, readTimeout),
                    clock,
                ),
            slot = RedisLiveQuoteSlot(redis),
            cache = cache,
            settings = LiveQuoteGate.Settings(maxWait = maxWait, blockSuspension = blockSuspension),
        )

    @Bean
    fun getCurrentQuote(
        provider: QuoteProvider,
        cache: QuoteCache,
    ): GetCurrentQuote = GetCurrentQuote(provider, cache)

    @Bean
    fun quoteHistoryRepository(
        entityManagerFactory: EntityManagerFactory,
        transactionManager: PlatformTransactionManager,
    ): QuoteHistoryRepository =
        JpaQuoteHistoryRepository(
            SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
            TransactionTemplate(transactionManager),
        )

    @Bean
    fun collectQuote(
        provider: QuoteProvider,
        history: QuoteHistoryRepository,
        clock: Clock,
    ): CollectQuote = CollectQuote(provider, history, clock)

    @Bean
    fun getQuoteHistory(
        history: QuoteHistoryRepository,
        clock: Clock,
    ): GetQuoteHistory = GetQuoteHistory(history, clock)

    @Bean
    fun purgeQuoteHistory(
        history: QuoteHistoryRepository,
        clock: Clock,
    ): PurgeQuoteHistory = PurgeQuoteHistory(history, clock)

    @Bean
    fun quoteSchedulers(
        collectQuote: CollectQuote,
        purgeQuoteHistory: PurgeQuoteHistory,
    ): QuoteSchedulers = QuoteSchedulers(collectQuote, purgeQuoteHistory)
}
