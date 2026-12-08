package com.bitcoins.bootstrap.config

import com.bitcoins.application.account.AccountRepository
import com.bitcoins.application.account.FinancialLedger
import com.bitcoins.application.identity.CustomerRepository
import com.bitcoins.application.notification.EventPublisher
import com.bitcoins.application.quotation.GetCurrentQuote
import com.bitcoins.application.quotation.QuoteProvider
import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.IdempotencyStore
import com.bitcoins.application.shared.IdempotentOperation
import com.bitcoins.application.shared.TransactionRunner
import com.bitcoins.application.trading.DailyVolumeReader
import com.bitcoins.application.trading.GetDailyVolume
import com.bitcoins.application.trading.GetPosition
import com.bitcoins.application.trading.InvestmentRepository
import com.bitcoins.application.trading.PurchaseBitcoin
import com.bitcoins.application.trading.PurchaseResult
import com.bitcoins.application.trading.SaleResult
import com.bitcoins.application.trading.SellBitcoin
import com.bitcoins.infrastructure.persistence.idempotency.JpaIdempotencyStore
import com.bitcoins.infrastructure.persistence.idempotency.PurchaseResultCodec
import com.bitcoins.infrastructure.persistence.idempotency.SaleResultCodec
import com.bitcoins.infrastructure.persistence.trading.JpaInvestmentRepository
import jakarta.persistence.EntityManagerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.orm.jpa.SharedEntityManagerCreator

/**
 * Composição da negociação: investimentos, chaves de idempotência da compra e da venda, os casos
 * de uso de compra e de venda, que recebem o [QuoteProvider] ao vivo (o portão), nunca o cache, e a
 * posição, que usa o caminho de telas ([GetCurrentQuote], com cache e fallback) (plan.md, Cotação), e
 * o volume do dia, lido do extrato pela única consulta sem `customerId` (FR-010); o [DailyVolumeReader]
 * é o mesmo bean do extrato (`AccountConfig.financialLedger`).
 */
@Configuration(proxyBeanMethods = false)
class TradingConfig {
    @Bean
    fun investmentRepository(entityManagerFactory: EntityManagerFactory): InvestmentRepository =
        JpaInvestmentRepository(SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory))

    @Bean
    fun purchaseIdempotencyStore(
        entityManagerFactory: EntityManagerFactory,
        clock: Clock,
    ): IdempotencyStore<PurchaseResult> =
        JpaIdempotencyStore(
            SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
            IdempotentOperation.PURCHASE,
            PurchaseResultCodec,
            clock,
        )

    @Bean
    @Suppress("LongParameterList")
    fun purchaseBitcoin(
        accounts: AccountRepository,
        customers: CustomerRepository,
        investments: InvestmentRepository,
        ledger: FinancialLedger,
        events: EventPublisher,
        quotes: QuoteProvider,
        keys: IdempotencyStore<PurchaseResult>,
        transactions: TransactionRunner,
        clock: Clock,
    ): PurchaseBitcoin =
        PurchaseBitcoin(accounts, customers, investments, ledger, events, quotes, keys, transactions, clock)

    @Bean
    fun saleIdempotencyStore(
        entityManagerFactory: EntityManagerFactory,
        clock: Clock,
    ): IdempotencyStore<SaleResult> =
        JpaIdempotencyStore(
            SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
            IdempotentOperation.SALE,
            SaleResultCodec,
            clock,
        )

    @Bean
    @Suppress("LongParameterList")
    fun sellBitcoin(
        accounts: AccountRepository,
        customers: CustomerRepository,
        investments: InvestmentRepository,
        ledger: FinancialLedger,
        events: EventPublisher,
        quotes: QuoteProvider,
        keys: IdempotencyStore<SaleResult>,
        transactions: TransactionRunner,
        clock: Clock,
    ): SellBitcoin = SellBitcoin(accounts, customers, investments, ledger, events, quotes, keys, transactions, clock)

    @Bean
    fun getPosition(
        investments: InvestmentRepository,
        getCurrentQuote: GetCurrentQuote,
    ): GetPosition = GetPosition(investments, getCurrentQuote)

    @Bean
    fun getDailyVolume(
        volumes: DailyVolumeReader,
        clock: Clock,
    ): GetDailyVolume = GetDailyVolume(volumes, clock)
}
