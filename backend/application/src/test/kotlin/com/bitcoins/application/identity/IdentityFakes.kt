package com.bitcoins.application.identity

import com.bitcoins.application.account.AccountRepository
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.application.shared.FakeClock
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.identity.PasswordHash
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import java.time.Duration
import java.time.Instant

/** Repositório em memória com a mesma unicidade de email do banco. */
class InMemoryCustomerRepository : CustomerRepository {
    val customers = mutableListOf<Customer>()
    var unavailable = false

    override fun add(customer: Customer): Outcome<Unit, AddCustomerFailure> =
        when {
            unavailable -> Outcome.Failure(AddCustomerFailure.Unavailable)
            customers.any { it.email == customer.email } -> Outcome.Failure(AddCustomerFailure.EmailAlreadyRegistered)
            else -> Outcome.Success(Unit).also { customers += customer }
        }

    override fun findByEmail(email: EmailAddress): Outcome<Customer?, DependencyUnavailable> =
        if (unavailable) {
            Outcome.Failure(DependencyUnavailable)
        } else {
            Outcome.Success(customers.find { it.email == email })
        }
}

class FakeAccountRepository : AccountRepository {
    val opened = mutableListOf<CustomerId>()
    var unavailable = false

    override fun open(customerId: CustomerId): Outcome<Unit, DependencyUnavailable> =
        if (unavailable) Outcome.Failure(DependencyUnavailable) else Outcome.Success(Unit).also { opened += customerId }
}

/** Hash reversível só para teste; registra cada verificação para conferir o hash fictício. */
class FakePasswordHasher : PasswordHasher {
    val verifiedAgainst = mutableListOf<PasswordHash>()
    var unavailable = false

    override val timingDecoy = PasswordHash("decoy")

    override fun hash(password: String): Outcome<PasswordHash, DependencyUnavailable> =
        if (unavailable) Outcome.Failure(DependencyUnavailable) else Outcome.Success(PasswordHash("hashed:$password"))

    override fun matches(
        password: String,
        hash: PasswordHash,
    ): Outcome<Boolean, DependencyUnavailable> {
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        verifiedAgainst += hash
        return Outcome.Success(hash.value == "hashed:$password")
    }
}

class FakeAccessTokenIssuer : AccessTokenIssuer {
    data class Issued(
        val customerId: CustomerId,
        val issuedAt: Instant,
        val expiresAt: Instant,
    )

    val issued = mutableListOf<Issued>()

    override fun issue(
        customerId: CustomerId,
        issuedAt: Instant,
        expiresAt: Instant,
    ): Outcome<String, DependencyUnavailable> {
        issued += Issued(customerId, issuedAt, expiresAt)
        return Outcome.Success("token-${issued.size}")
    }
}

/** Contador e bloqueio em memória, com expiração pelo relógio falso (como os TTLs do Redis). */
class InMemoryLoginAttemptTracker(
    private val clock: FakeClock,
) : LoginAttemptTracker {
    private data class Window(
        val count: Int,
        val expiresAt: Instant,
    )

    private val failures = mutableMapOf<EmailAddress, Window>()
    private val blockedUntil = mutableMapOf<EmailAddress, Instant>()
    var unavailable = false

    fun failuresOf(email: EmailAddress): Int = failures[email]?.takeIf { clock.now() < it.expiresAt }?.count ?: 0

    override fun remainingBlock(email: EmailAddress): Outcome<Duration?, DependencyUnavailable> =
        available {
            blockedUntil[email]?.takeIf { clock.now() < it }?.let { Duration.between(clock.now(), it) }
        }

    override fun recordFailure(
        email: EmailAddress,
        window: Duration,
    ): Outcome<Int, DependencyUnavailable> =
        available {
            val current = failures[email]?.takeIf { clock.now() < it.expiresAt }
            val next = current?.copy(count = current.count + 1) ?: Window(1, clock.now().plus(window))
            failures[email] = next
            next.count
        }

    override fun block(
        email: EmailAddress,
        duration: Duration,
    ): Outcome<Unit, DependencyUnavailable> =
        available {
            blockedUntil[email] = clock.now().plus(duration)
            failures.remove(email)
            Unit
        }

    override fun clearFailures(email: EmailAddress): Outcome<Unit, DependencyUnavailable> =
        available {
            failures.remove(email)
            Unit
        }

    private fun <T> available(block: () -> T): Outcome<T, DependencyUnavailable> =
        if (unavailable) Outcome.Failure(DependencyUnavailable) else Outcome.Success(block())
}
