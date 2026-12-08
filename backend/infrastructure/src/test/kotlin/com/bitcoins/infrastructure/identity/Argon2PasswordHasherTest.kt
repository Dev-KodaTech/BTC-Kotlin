package com.bitcoins.infrastructure.identity

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.identity.PasswordHash
import com.bitcoins.domain.shared.Outcome
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import java.time.Duration
import java.util.concurrent.Semaphore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class Argon2PasswordHasherTest {
    private val hasher = Argon2PasswordHasher()
    private val owaspPrefix = "\$argon2id\$v=19\$m=19456,t=2,p=1\$"

    @Test
    fun `gera Argon2id com os parametros da OWASP e sem a senha em texto`() {
        val hash = hash("senha-segura")

        assertTrue(hash.value.startsWith(owaspPrefix), hash.value)
        assertTrue("senha-segura" !in hash.value)
    }

    @Test
    fun `cada hash tem sal proprio`() {
        assertNotEquals(hash("senha-segura"), hash("senha-segura"))
    }

    @Test
    fun `confere a senha correta e recusa a errada`() {
        val hash = hash("senha-segura")

        assertEquals(Outcome.Success(true), hasher.matches("senha-segura", hash))
        assertEquals(Outcome.Success(false), hasher.matches("senha-errada", hash))
    }

    @Test
    fun `senha acima de 72 bytes e aceita, ao contrario do bcrypt`() {
        val long = "ç".repeat(128)

        assertEquals(Outcome.Success(true), hasher.matches(long, hash(long)))
    }

    @Test
    fun `o hash ficticio tem o mesmo formato e custo dos reais e nao confere com nenhuma senha comum`() {
        assertTrue(hasher.timingDecoy.value.startsWith(owaspPrefix))
        assertEquals(Outcome.Success(false), hasher.matches("senha-segura", hasher.timingDecoy))
    }

    @Test
    fun `sem vaga para calcular dentro do tempo limite responde indisponivel`() {
        val permits = Semaphore(1)
        val saturated = Argon2PasswordHasher(permits, Duration.ofMillis(50))
        permits.acquire()

        assertEquals(Outcome.Failure(DependencyUnavailable), saturated.hash("senha-segura"))
        assertEquals(Outcome.Failure(DependencyUnavailable), saturated.matches("senha-segura", saturated.timingDecoy))

        permits.release()
        assertTrue(saturated.hash("senha-segura") is Outcome.Success)
        assertEquals(1, permits.availablePermits())
    }

    @Test
    fun `hash sem resultado vira indisponibilidade registrada, e nao excecao`() {
        val argon2 = Argon2PasswordEncoder(16, 32, 1, 19456, 2)
        val silent =
            object : PasswordEncoder {
                override fun encode(rawPassword: CharSequence?): String? =
                    if (rawPassword == "senha-segura") null else argon2.encode(rawPassword)

                override fun matches(
                    rawPassword: CharSequence?,
                    encodedPassword: String?,
                ): Boolean = argon2.matches(rawPassword, encodedPassword)
            }
        val permits = Semaphore(1)

        val result = Argon2PasswordHasher(permits, Duration.ofSeconds(1), silent).hash("senha-segura")

        assertEquals(Outcome.Failure(DependencyUnavailable), result)
        assertEquals(1, permits.availablePermits())
    }

    private fun hash(password: String): PasswordHash = (hasher.hash(password) as Outcome.Success).value
}
