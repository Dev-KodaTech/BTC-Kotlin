package com.bitcoins.domain.identity

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class CustomerTest {
    private val id = CustomerId.random()
    private val hash = PasswordHash("\$argon2id\$v=19\$m=19456,t=2,p=1\$c2FsdA\$aGFzaA")
    private val now = Instant.parse("2026-12-07T17:30:00Z")

    @Test
    fun `EmailAddress normaliza com trim e minusculas`() {
        assertEquals("ana@exemplo.com", email("  Ana@Exemplo.COM ").value)
    }

    @Test
    fun `EmailAddress recusa formato invalido`() {
        listOf("", "   ", "ana", "ana@", "@exemplo.com", "ana@exemplo", "ana souza@exemplo.com", "ana@@x.com").forEach {
            assertEquals(Outcome.Failure(IdentityError.InvalidEmail), EmailAddress.of(it), "email: '$it'")
        }
    }

    @Test
    fun `EmailAddress aceita ate 254 caracteres`() {
        val domain = "@exemplo.com"
        val exactly254 = "a".repeat(EmailAddress.MAX_LENGTH - domain.length) + domain

        assertIs<Outcome.Success<EmailAddress>>(EmailAddress.of(exactly254))
        assertEquals(Outcome.Failure(IdentityError.InvalidEmail), EmailAddress.of("a$exactly254"))
    }

    @Test
    fun `emails que diferem so na caixa sao iguais`() {
        assertEquals(email("ana@exemplo.com"), email("ANA@exemplo.com"))
    }

    @Test
    fun `cadastro cria o cliente com nome sem espacos nas pontas`() {
        val customer = register("  Ana Souza  ")

        assertEquals(
            Outcome.Success(Customer(id, "Ana Souza", email("ana@exemplo.com"), hash, now)),
            customer,
        )
    }

    @Test
    fun `nome vazio e recusado como obrigatorio`() {
        listOf("", "   ").forEach {
            assertEquals(Outcome.Failure(IdentityError.NameRequired), register(it), "nome: '$it'")
        }
    }

    @Test
    fun `nome acima de 120 caracteres e recusado como longo demais`() {
        assertEquals(
            Outcome.Failure(IdentityError.NameTooLong),
            register("a".repeat(Customer.NAME_MAX_LENGTH + 1)),
        )
    }

    @Test
    fun `nome com exatamente 120 caracteres e aceito, contando caracteres e nao unidades UTF-16`() {
        assertIs<Outcome.Success<Customer>>(register("a".repeat(Customer.NAME_MAX_LENGTH)))
        assertIs<Outcome.Success<Customer>>(register("😀".repeat(Customer.NAME_MAX_LENGTH)))
    }

    @Test
    fun `hash da senha nunca aparece no toString`() {
        val customer = (register("Ana") as Outcome.Success).value

        assertFalse(hash.value in hash.toString())
        assertFalse(hash.value in customer.toString())
    }

    private fun register(name: String): Outcome<Customer, IdentityError> =
        Customer.register(id, name, email("ana@exemplo.com"), hash, now)

    private fun email(raw: String): EmailAddress = (EmailAddress.of(raw) as Outcome.Success).value
}
