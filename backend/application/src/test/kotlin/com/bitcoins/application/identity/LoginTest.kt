package com.bitcoins.application.identity

import com.bitcoins.application.account.InMemoryAccountRepository
import com.bitcoins.application.shared.FakeClock
import com.bitcoins.application.shared.FakeTransactionRunner
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.shared.Outcome
import java.time.Duration
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LoginTest {
    private val clock = FakeClock()
    private val customers = InMemoryCustomerRepository()
    private val hasher = FakePasswordHasher()
    private val attempts = InMemoryLoginAttemptTracker(clock)
    private val tokens = FakeAccessTokenIssuer()

    private val login = Login(customers, hasher, attempts, tokens, clock)

    private val correct = LoginCommand("ana@exemplo.com", "senha-segura")
    private val wrongPassword = correct.copy(password = "senha-errada")
    private val ana = (EmailAddress.of("ana@exemplo.com") as Outcome.Success).value

    @BeforeTest
    fun registerAna() {
        RegisterCustomer(customers, InMemoryAccountRepository(), hasher, FakeTransactionRunner(), clock)(
            RegisterCustomerCommand("Ana Souza", "ana@exemplo.com", "senha-segura"),
        )
        hasher.verifiedAgainst.clear()
    }

    @Test
    fun `credenciais corretas emitem token de 2 horas com o nome do cliente`() {
        val result = assertIs<Outcome.Success<LoginResult>>(login(correct)).value

        val issued = tokens.issued.single()
        assertEquals(customers.customers.single().id, issued.customerId)
        assertEquals(clock.current, issued.issuedAt)
        assertEquals(clock.current.plus(Duration.ofHours(2)), issued.expiresAt)
        assertEquals(LoginResult(issued.customerId, "Ana Souza", "token-1", issued.expiresAt), result)
    }

    @Test
    fun `o email do login nao distingue caixa`() {
        assertIs<Outcome.Success<LoginResult>>(login(correct.copy(email = "  ANA@Exemplo.com ")))
    }

    @Test
    fun `senha errada e email inexistente tem a mesma resposta`() {
        val invalid = Outcome.Failure(LoginError.InvalidCredentials)

        assertEquals(invalid, login(wrongPassword))
        assertEquals(invalid, login(correct.copy(email = "nao-existe@exemplo.com")))
        assertEquals(emptyList(), tokens.issued)
    }

    @Test
    fun `email inexistente verifica a senha contra o hash ficticio`() {
        login(correct.copy(email = "nao-existe@exemplo.com"))

        assertEquals(listOf(hasher.timingDecoy), hasher.verifiedAgainst)
    }

    @Test
    fun `apos 5 falhas a 6a tentativa e bloqueada mesmo com a senha correta`() {
        repeat(5) {
            assertEquals(Outcome.Failure(LoginError.InvalidCredentials), login(wrongPassword), "tentativa $it")
        }

        assertEquals(Outcome.Failure(LoginError.TemporarilyBlocked(Duration.ofMinutes(15))), login(correct))
        assertEquals(emptyList(), tokens.issued)
    }

    @Test
    fun `falhas com email inexistente tambem contam e bloqueiam`() {
        val unknown = correct.copy(email = "nao-existe@exemplo.com")
        repeat(5) { login(unknown) }

        assertIs<Outcome.Failure<LoginError.TemporarilyBlocked>>(login(unknown))
    }

    @Test
    fun `tentativas durante o bloqueio nao o prorrogam e ele expira sozinho`() {
        repeat(5) { login(wrongPassword) }

        clock.advance(Duration.ofMinutes(10))
        assertEquals(Outcome.Failure(LoginError.TemporarilyBlocked(Duration.ofMinutes(5))), login(wrongPassword))

        clock.advance(Duration.ofMinutes(5))
        assertIs<Outcome.Success<LoginResult>>(login(correct))
    }

    @Test
    fun `login bem-sucedido zera a contagem`() {
        repeat(4) { login(wrongPassword) }
        assertIs<Outcome.Success<LoginResult>>(login(correct))
        assertEquals(0, attempts.failuresOf(ana))

        repeat(4) { login(wrongPassword) }
        assertIs<Outcome.Success<LoginResult>>(login(correct))
    }

    @Test
    fun `falhas com mais de 15 minutos nao somam`() {
        repeat(4) { login(wrongPassword) }
        clock.advance(Duration.ofMinutes(15))

        login(wrongPassword)

        assertEquals(1, attempts.failuresOf(ana))
        assertIs<Outcome.Success<LoginResult>>(login(correct))
    }

    @Test
    fun `a janela de 15 minutos desliza com o tempo, e nao recomeca depois da primeira falha`() {
        login(wrongPassword)
        clock.advance(Duration.ofMinutes(14))
        repeat(3) { login(wrongPassword) }
        clock.advance(Duration.ofMinutes(1).plusSeconds(1))

        assertEquals(Outcome.Failure(LoginError.InvalidCredentials), login(wrongPassword))
        assertEquals(Outcome.Failure(LoginError.InvalidCredentials), login(wrongPassword))

        // 5 falhas nos últimos 15 minutos (3 há 1 minuto e 2 agora): bloqueado.
        assertIs<Outcome.Failure<LoginError.TemporarilyBlocked>>(login(correct))
    }

    @Test
    fun `contador indisponivel recusa o login mesmo com a senha correta`() {
        attempts.unavailable = true

        assertEquals(Outcome.Failure(LoginError.ServiceUnavailable), login(correct))
        assertEquals(emptyList(), tokens.issued)
    }

    @Test
    fun `banco ou hash indisponiveis respondem ServiceUnavailable`() {
        customers.unavailable = true
        assertEquals(Outcome.Failure(LoginError.ServiceUnavailable), login(correct))
        customers.unavailable = false

        hasher.unavailable = true
        assertEquals(Outcome.Failure(LoginError.ServiceUnavailable), login(correct))
    }

    @Test
    fun `email malformado verifica contra o hash ficticio e responde credenciais invalidas`() {
        assertEquals(Outcome.Failure(LoginError.InvalidCredentials), login(correct.copy(email = "sem-arroba")))
        assertEquals(listOf(hasher.timingDecoy), hasher.verifiedAgainst)
    }

    @Test
    fun `email malformado com o hash indisponivel responde ServiceUnavailable`() {
        hasher.unavailable = true

        assertEquals(Outcome.Failure(LoginError.ServiceUnavailable), login(correct.copy(email = "sem-arroba")))
    }

    @Test
    fun `comando e resultado nunca expoem senha ou token no toString`() {
        val result = (login(correct) as Outcome.Success).value

        assertTrue("senha-segura" !in correct.toString())
        assertTrue(result.accessToken !in result.toString())
    }
}
