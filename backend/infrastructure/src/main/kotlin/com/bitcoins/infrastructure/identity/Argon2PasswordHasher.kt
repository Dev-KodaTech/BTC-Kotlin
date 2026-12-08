package com.bitcoins.infrastructure.identity

import com.bitcoins.application.identity.PasswordHasher
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.identity.PasswordHash
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.flatMap
import org.slf4j.LoggerFactory
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import java.time.Duration
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * Argon2id com os parâmetros mínimos da OWASP (research.md R-05). Cada cálculo ocupa cerca de
 * 19 MiB; o semáforo limita os cálculos simultâneos e, se a espera passar de [acquireTimeout], a
 * operação responde indisponível em vez de esgotar a memória.
 */
class Argon2PasswordHasher(
    private val permits: Semaphore = Semaphore(Runtime.getRuntime().availableProcessors(), true),
    private val acquireTimeout: Duration = DEFAULT_ACQUIRE_TIMEOUT,
    private val encoder: PasswordEncoder =
        Argon2PasswordEncoder(SALT_LENGTH, HASH_LENGTH, PARALLELISM, MEMORY_KIB, ITERATIONS),
) : PasswordHasher {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** Calculado na inicialização (uma falha aqui impede a subida), com os parâmetros dos hashes reais. */
    override val timingDecoy: PasswordHash = PasswordHash(checkNotNull(encoder.encode(DECOY_SECRET)))

    override fun hash(password: String): Outcome<PasswordHash, DependencyUnavailable> =
        withPermit { encoder.encode(password) }.flatMap { encoded ->
            if (encoded == null) {
                logger.error("O cálculo do hash da senha não produziu resultado")
                Outcome.Failure(DependencyUnavailable)
            } else {
                Outcome.Success(PasswordHash(encoded))
            }
        }

    override fun matches(
        password: String,
        hash: PasswordHash,
    ): Outcome<Boolean, DependencyUnavailable> = withPermit { encoder.matches(password, hash.value) }

    private fun <T> withPermit(block: () -> T): Outcome<T, DependencyUnavailable> {
        val acquired =
            try {
                permits.tryAcquire(acquireTimeout.toMillis(), TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
        if (!acquired) {
            logger.warn("Limite de cálculos de hash simultâneos atingido; requisição recusada")
            return Outcome.Failure(DependencyUnavailable)
        }
        return try {
            Outcome.Success(block())
        } finally {
            permits.release()
        }
    }

    companion object {
        const val SALT_LENGTH = 16
        const val HASH_LENGTH = 32
        const val PARALLELISM = 1
        const val MEMORY_KIB = 19456
        const val ITERATIONS = 2
        val DEFAULT_ACQUIRE_TIMEOUT: Duration = Duration.ofSeconds(5)

        // Não é segredo: só dá ao hash fictício o mesmo custo de um hash real.
        private const val DECOY_SECRET = "timing-decoy-password"
    }
}
