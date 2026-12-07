package com.bitcoins.bootstrap.config

import com.bitcoins.application.account.AccountRepository
import com.bitcoins.application.identity.AccessTokenIssuer
import com.bitcoins.application.identity.CustomerRepository
import com.bitcoins.application.identity.Login
import com.bitcoins.application.identity.LoginAttemptTracker
import com.bitcoins.application.identity.PasswordHasher
import com.bitcoins.application.identity.RegisterCustomer
import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.TransactionRunner
import com.bitcoins.infrastructure.identity.Argon2PasswordHasher
import com.bitcoins.infrastructure.identity.JwtAccessTokenIssuer
import com.bitcoins.infrastructure.identity.RedisLoginAttemptTracker
import com.bitcoins.infrastructure.persistence.account.JpaAccountRepository
import com.bitcoins.infrastructure.persistence.identity.JpaCustomerRepository
import jakarta.persistence.EntityManagerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.security.oauth2.jwt.JwtEncoder
import java.time.Duration
import java.util.concurrent.Semaphore

/** Composição do contexto de identidade: adaptadores e casos de uso de cadastro e login. */
@Configuration(proxyBeanMethods = false)
class IdentityConfig {
    @Bean
    fun customerRepository(entityManagerFactory: EntityManagerFactory): CustomerRepository =
        JpaCustomerRepository(SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory))

    @Bean
    fun accountRepository(entityManagerFactory: EntityManagerFactory): AccountRepository =
        JpaAccountRepository(SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory))

    /** Hashes simultâneos limitados ao número de CPUs; espera máxima configurável (research.md R-05). */
    @Bean
    fun passwordHasher(
        @Value("\${bitcoins.security.password-hash.acquire-timeout:5s}") acquireTimeout: Duration,
    ): PasswordHasher =
        Argon2PasswordHasher(Semaphore(Runtime.getRuntime().availableProcessors(), true), acquireTimeout)

    @Bean
    fun accessTokenIssuer(jwtEncoder: JwtEncoder): AccessTokenIssuer = JwtAccessTokenIssuer(jwtEncoder)

    @Bean
    fun loginAttemptTracker(redis: StringRedisTemplate): LoginAttemptTracker = RedisLoginAttemptTracker(redis)

    @Bean
    fun registerCustomer(
        customers: CustomerRepository,
        accounts: AccountRepository,
        passwordHasher: PasswordHasher,
        transactions: TransactionRunner,
        clock: Clock,
    ): RegisterCustomer = RegisterCustomer(customers, accounts, passwordHasher, transactions, clock)

    @Bean
    fun login(
        customers: CustomerRepository,
        passwordHasher: PasswordHasher,
        attempts: LoginAttemptTracker,
        tokens: AccessTokenIssuer,
        clock: Clock,
    ): Login = Login(customers, passwordHasher, attempts, tokens, clock)
}
