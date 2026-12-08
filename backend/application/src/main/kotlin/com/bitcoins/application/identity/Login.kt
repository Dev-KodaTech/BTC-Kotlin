package com.bitcoins.application.identity

import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.identity.AuthenticationPolicy
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.flatMap
import com.bitcoins.domain.shared.map
import com.bitcoins.domain.shared.mapError
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

data class LoginCommand(
    val email: String,
    val password: String,
) {
    override fun toString(): String = "LoginCommand(email=$email, password=***)"
}

data class LoginResult(
    val customerId: CustomerId,
    val customerName: String,
    val accessToken: String,
    val expiresAt: Instant,
) {
    override fun toString(): String = "LoginResult(customerId=$customerId, accessToken=***, expiresAt=$expiresAt)"
}

sealed interface LoginError {
    /** Mesma resposta para senha errada e email inexistente (FR-005). */
    data object InvalidCredentials : LoginError

    data class TemporarilyBlocked(
        val retryAfter: Duration,
    ) : LoginError

    data object ServiceUnavailable : LoginError
}

/**
 * Login (FR-004, FR-005): emite o token de 2 horas, conta as falhas por email e bloqueia por 15
 * minutos a partir da 5ª falha na janela. Sem o contador (Redis fora), recusa o login, porque a
 * proteção não pode ser garantida (research.md R-16 D-6).
 */
class Login(
    private val customers: CustomerRepository,
    private val passwordHasher: PasswordHasher,
    private val attempts: LoginAttemptTracker,
    private val tokens: AccessTokenIssuer,
    private val clock: Clock,
) {
    operator fun invoke(command: LoginCommand): Outcome<LoginResult, LoginError> =
        when (val email = EmailAddress.of(command.email)) {
            is Outcome.Success -> {
                unlessBlocked(email.value, command.password)
            }

            // Email malformado não chega aqui pela API; ainda assim, o tempo de resposta é o mesmo, e
            // a indisponibilidade do hash é repassada como em qualquer outra verificação.
            is Outcome.Failure -> {
                passwordHasher
                    .matches(command.password, passwordHasher.timingDecoy)
                    .orServiceUnavailable()
                    .flatMap { Outcome.Failure(LoginError.InvalidCredentials) }
            }
        }

    private fun unlessBlocked(
        email: EmailAddress,
        password: String,
    ): Outcome<LoginResult, LoginError> =
        attempts.remainingBlock(email).orServiceUnavailable().flatMap { remaining ->
            if (remaining != null) {
                Outcome.Failure(LoginError.TemporarilyBlocked(remaining))
            } else {
                verify(email, password)
            }
        }

    private fun verify(
        email: EmailAddress,
        password: String,
    ): Outcome<LoginResult, LoginError> =
        customers.findByEmail(email).orServiceUnavailable().flatMap { customer ->
            // Email inexistente: verifica contra o hash fictício, para igualar o tempo de resposta.
            val hash = customer?.passwordHash ?: passwordHasher.timingDecoy
            passwordHasher.matches(password, hash).orServiceUnavailable().flatMap { matches ->
                if (customer != null && matches) succeed(customer, email) else fail(email)
            }
        }

    private fun succeed(
        customer: Customer,
        email: EmailAddress,
    ): Outcome<LoginResult, LoginError> =
        attempts.clearFailures(email).orServiceUnavailable().flatMap {
            // O JWT guarda instantes em segundos; o expiresAt informado é exatamente o do token.
            val issuedAt = clock.now().truncatedTo(ChronoUnit.SECONDS)
            val expiresAt = issuedAt.plus(AuthenticationPolicy.ACCESS_TOKEN_VALIDITY)
            tokens
                .issue(customer.id, issuedAt, expiresAt)
                .orServiceUnavailable()
                .map { token -> LoginResult(customer.id, customer.name, token, expiresAt) }
        }

    private fun fail(email: EmailAddress): Outcome<LoginResult, LoginError> =
        attempts
            .recordFailure(email, AuthenticationPolicy.FAILED_ATTEMPTS_WINDOW)
            .orServiceUnavailable()
            .flatMap { failures ->
                if (AuthenticationPolicy.shouldBlock(failures)) {
                    attempts.block(email, AuthenticationPolicy.BLOCK_DURATION).orServiceUnavailable()
                } else {
                    Outcome.Success(Unit)
                }
            }.flatMap { Outcome.Failure(LoginError.InvalidCredentials) }

    private fun <T> Outcome<T, DependencyUnavailable>.orServiceUnavailable(): Outcome<T, LoginError> =
        mapError { LoginError.ServiceUnavailable }
}
