package com.bitcoins.application.identity

import com.bitcoins.application.account.InMemoryAccountRepository
import com.bitcoins.application.shared.FakeClock
import com.bitcoins.application.shared.FakeTransactionRunner
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.PasswordHash
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RegisterCustomerTest {
    private val customers = InMemoryCustomerRepository()
    private val accounts = InMemoryAccountRepository()
    private val hasher = FakePasswordHasher()
    private val transactions = FakeTransactionRunner()
    private val clock = FakeClock()
    private val customerId = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))

    private val registerCustomer =
        RegisterCustomer(customers, accounts, hasher, transactions, clock) { customerId }

    private val ana = RegisterCustomerCommand(name = "Ana Souza", email = "Ana@Exemplo.com", password = "senha-segura")

    @Test
    fun `cadastra o cliente e abre a conta com saldo zero na mesma transacao`() {
        val result = registerCustomer(ana)

        val customer = assertIs<Outcome.Success<Customer>>(result).value
        assertEquals(customerId, customer.id)
        assertEquals("Ana Souza", customer.name)
        assertEquals("ana@exemplo.com", customer.email.value)
        assertEquals(clock.current, customer.registeredAt)
        assertEquals(listOf(customer), customers.customers)
        assertEquals(listOf(customerId), accounts.opened)
        assertEquals(1, transactions.commits)
    }

    @Test
    fun `a senha e guardada apenas como hash`() {
        registerCustomer(ana)

        val stored = customers.customers.single().passwordHash
        assertEquals(PasswordHash("hashed:senha-segura"), stored)
        assertTrue(stored.value != ana.password)
    }

    @Test
    fun `email ja usado, mesmo com outra caixa, e recusado sem abrir outra conta`() {
        registerCustomer(ana)

        val result = registerCustomer(ana.copy(email = "ANA@exemplo.COM", name = "Outra Ana"))

        assertEquals(Outcome.Failure(RegisterCustomerError.EmailAlreadyRegistered), result)
        assertEquals(1, customers.customers.size)
        assertEquals(1, accounts.opened.size)
        assertEquals(1, transactions.rollbacks)
    }

    @Test
    fun `nome invalido e recusado`() {
        assertEquals(Outcome.Failure(RegisterCustomerError.NameRequired), registerCustomer(ana.copy(name = "  ")))
        assertEquals(
            Outcome.Failure(RegisterCustomerError.NameTooLong),
            registerCustomer(ana.copy(name = "a".repeat(Customer.NAME_MAX_LENGTH + 1))),
        )
        assertEquals(emptyList(), customers.customers)
    }

    @Test
    fun `nome invalido e recusado com a causa mesmo com o hash indisponivel`() {
        hasher.unavailable = true

        assertEquals(Outcome.Failure(RegisterCustomerError.NameRequired), registerCustomer(ana.copy(name = "")))
        assertEquals(
            Outcome.Failure(RegisterCustomerError.NameTooLong),
            registerCustomer(ana.copy(name = "a".repeat(Customer.NAME_MAX_LENGTH + 1))),
        )
    }

    @Test
    fun `email invalido e recusado sem calcular hash`() {
        hasher.unavailable = true

        assertEquals(Outcome.Failure(RegisterCustomerError.InvalidEmail), registerCustomer(ana.copy(email = "ana")))
    }

    @Test
    fun `falha ao abrir a conta desfaz o cadastro`() {
        accounts.unavailable = true

        assertEquals(Outcome.Failure(RegisterCustomerError.ServiceUnavailable), registerCustomer(ana))
        assertEquals(1, transactions.rollbacks)
        assertEquals(0, transactions.commits)
    }

    @Test
    fun `banco, repositorio ou hash indisponiveis respondem ServiceUnavailable`() {
        val unavailable = Outcome.Failure(RegisterCustomerError.ServiceUnavailable)

        transactions.unavailable = true
        assertEquals(unavailable, registerCustomer(ana))
        transactions.unavailable = false

        customers.unavailable = true
        assertEquals(unavailable, registerCustomer(ana))
        customers.unavailable = false

        hasher.unavailable = true
        assertEquals(unavailable, registerCustomer(ana))
        assertEquals(emptyList(), accounts.opened)
    }

    @Test
    fun `o comando nunca expoe a senha no toString`() {
        assertTrue("senha-segura" !in ana.toString())
    }
}
