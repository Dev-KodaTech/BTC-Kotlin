package com.bitcoins.bootstrap.config

import com.bitcoins.application.account.AccountRepository
import com.bitcoins.application.account.Deposit
import com.bitcoins.application.account.DepositResult
import com.bitcoins.application.account.FinancialLedger
import com.bitcoins.application.account.GetBalance
import com.bitcoins.application.account.GetStatement
import com.bitcoins.application.identity.CustomerRepository
import com.bitcoins.application.notification.EventPublisher
import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.IdempotencyStore
import com.bitcoins.application.shared.IdempotentOperation
import com.bitcoins.application.shared.TransactionRunner
import com.bitcoins.domain.shared.PlatformTimeZone
import com.bitcoins.infrastructure.persistence.account.JpaAccountRepository
import com.bitcoins.infrastructure.persistence.account.JpaFinancialLedger
import com.bitcoins.infrastructure.persistence.idempotency.DepositResultCodec
import com.bitcoins.infrastructure.persistence.idempotency.IdempotencyKeyPurge
import com.bitcoins.infrastructure.persistence.idempotency.JpaIdempotencyStore
import jakarta.persistence.EntityManagerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.scheduling.annotation.Scheduled

/** Expurgo de hora em hora das chaves de idempotência com mais de 24 horas (FR-055). */
class IdempotencyKeyPurgeJob(
    private val purge: IdempotencyKeyPurge,
) {
    @Scheduled(cron = "0 15 * * * *", zone = PlatformTimeZone.ID)
    fun purgeExpired() {
        purge.purgeExpired()
    }
}

/** Composição do contexto de conta: adaptadores de conta e extrato, casos de uso de saldo, depósito e extrato. */
@Configuration(proxyBeanMethods = false)
class AccountConfig {
    @Bean
    fun accountRepository(entityManagerFactory: EntityManagerFactory): AccountRepository =
        JpaAccountRepository(SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory))

    /**
     * Um só adaptador para as duas portas do extrato: [FinancialLedger] e a leitura agregada do volume
     * do dia (`DailyVolumeReader`). O tipo concreto no retorno deixa o Spring injetá-lo por qualquer
     * uma delas; dois beans do mesmo tipo concreto tornariam a injeção ambígua.
     */
    @Bean
    fun financialLedger(entityManagerFactory: EntityManagerFactory): JpaFinancialLedger =
        JpaFinancialLedger(SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory))

    @Bean
    fun depositIdempotencyStore(
        entityManagerFactory: EntityManagerFactory,
        clock: Clock,
    ): IdempotencyStore<DepositResult> =
        JpaIdempotencyStore(
            SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
            IdempotentOperation.DEPOSIT,
            DepositResultCodec,
            clock,
        )

    @Bean
    fun idempotencyKeyPurge(
        jdbc: JdbcTemplate,
        clock: Clock,
    ): IdempotencyKeyPurge = IdempotencyKeyPurge(jdbc, clock)

    @Bean
    fun idempotencyKeyPurgeJob(purge: IdempotencyKeyPurge): IdempotencyKeyPurgeJob = IdempotencyKeyPurgeJob(purge)

    @Bean
    fun deposit(
        accounts: AccountRepository,
        customers: CustomerRepository,
        ledger: FinancialLedger,
        events: EventPublisher,
        keys: IdempotencyStore<DepositResult>,
        transactions: TransactionRunner,
        clock: Clock,
    ): Deposit = Deposit(accounts, customers, ledger, events, keys, transactions, clock)

    @Bean
    fun getBalance(accounts: AccountRepository): GetBalance = GetBalance(accounts)

    @Bean
    fun getStatement(
        ledger: FinancialLedger,
        clock: Clock,
    ): GetStatement = GetStatement(ledger, clock)
}
