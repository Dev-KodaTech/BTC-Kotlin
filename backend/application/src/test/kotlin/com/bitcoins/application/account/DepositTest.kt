package com.bitcoins.application.account

import com.bitcoins.application.identity.InMemoryCustomerRepository
import com.bitcoins.application.shared.FakeClock
import com.bitcoins.application.shared.FakeTransactionRunner
import com.bitcoins.application.shared.IdempotencyKey
import com.bitcoins.application.shared.IdempotentOperation
import com.bitcoins.application.shared.IdempotentRequest
import com.bitcoins.application.shared.InMemoryIdempotencyStore
import com.bitcoins.domain.account.Account
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.account.OperationAmountError
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.identity.PasswordHash
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.Recipient
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import java.math.BigDecimal
import java.time.Duration
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DepositTest {
    private val transactions = FakeTransactionRunner()
    private val accounts = InMemoryAccountRepository(transactions)
    private val customers = InMemoryCustomerRepository()
    private val ledger = InMemoryFinancialLedger(transactions)
    private val events = InMemoryEventPublisher(transactions)
    private val clock = FakeClock()
    private val keys = InMemoryIdempotencyStore<DepositResult>(transactions, IdempotentOperation.DEPOSIT)
    private var generatedIds = 0L

    private val deposit =
        Deposit(accounts, customers, ledger, events, keys, transactions, clock) { ids(generatedIds++) }
    private val getBalance = GetBalance(accounts)

    private val ana = customer("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b", "Ana Souza", "ana@exemplo.com")
    private val bia = customer("8c1f5d2f-3a5b-4e66-8d2c-1b4a6f7e8d9c", "Bia Lima", "bia@exemplo.com")
    private val operationId = OperationId(UUID.fromString("3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b"))
    private val key = IdempotencyKey(UUID.fromString("6f9c2b1e-8d4a-4c3b-9e2f-1a7d5c0b3e84"))

    @BeforeTest
    fun registerCustomers() {
        listOf(ana, bia).forEach {
            customers.customers += it
            accounts.open(it.id)
        }
        accounts.opened.clear()
    }

    @Test
    fun `deposito soma o valor ao saldo e devolve o saldo atualizado`() {
        accounts.save(Account(ana.id, money("100.50")))

        val result = deposit(command(ana, "1000"))

        val value = assertIs<Outcome.Success<DepositResult>>(result).value
        assertEquals(DepositResult(operationId, money("1000.00"), money("1100.50"), clock.current), value)
        assertEquals(money("1100.50"), accounts.accounts.getValue(ana.id).balance)
        assertEquals(1, transactions.commits)
    }

    @Test
    fun `deposito gera um lancamento no extrato com a operacao, a data e o valor`() {
        deposit(command(ana, "1000.00"))

        val stamp = OperationStamp(ana.id, operationId, clock.current)
        assertEquals(listOf(LedgerEntry.deposit(ids(0), stamp, amount("1000.00"))), ledger.entries)
    }

    @Test
    fun `deposito grava o evento de notificacao para o cliente`() {
        deposit(command(ana, "1000.00"))

        val stamp = OperationStamp(ana.id, operationId, clock.current)
        val expected =
            NotificationEvent.depositCompleted(ids(1), stamp, Recipient(ana.name, ana.email), money("1000.00"))
        assertEquals(listOf(expected), events.events)
    }

    @Test
    fun `trava da conta, saldo, lancamento e evento acontecem na mesma transacao`() {
        deposit(command(ana, "1000.00"))

        assertEquals(listOf(true), accounts.lockedInTransaction)
        assertEquals(listOf(true), ledger.appendedInTransaction)
        assertEquals(listOf(true), events.publishedInTransaction)
        assertEquals(1, transactions.commits)
    }

    @Test
    fun `deposito de um cliente nao altera a conta de outro`() {
        deposit(command(ana, "1000.00"))

        assertEquals(Money.ZERO, accounts.accounts.getValue(bia.id).balance)
        assertEquals(Outcome.Success(Money.ZERO), getBalance(bia.id))
        assertEquals(setOf(ana.id), ledger.entries.map { it.customerId }.toSet())
    }

    @Test
    fun `valor invalido e recusado sem abrir transacao`() {
        val cases =
            mapOf(
                "0" to OperationAmountError.NotPositive,
                "-1" to OperationAmountError.NotPositive,
                "10.001" to OperationAmountError.TooManyDecimals,
                "10000000.01" to OperationAmountError.AboveLimit,
            )
        cases.forEach { (raw, reason) ->
            assertEquals(Outcome.Failure(DepositError.InvalidAmount(reason)), deposit(command(ana, raw)), raw)
        }
        assertEquals(0, transactions.commits + transactions.rollbacks)
        assertEquals(emptyList(), ledger.entries)
    }

    @Test
    fun `conta travada alem da espera maxima responde OperationInProgress e nada muda`() {
        accounts.lockTimeout = true

        assertEquals(Outcome.Failure(DepositError.OperationInProgress), deposit(command(ana, "1000.00")))
        assertEquals(Money.ZERO, accounts.accounts.getValue(ana.id).balance)
        assertEquals(emptyList(), ledger.entries)
        assertEquals(emptyList(), events.events)
        assertEquals(1, transactions.rollbacks)
    }

    @Test
    fun `falha ao gravar o lancamento ou o evento desfaz a operacao`() {
        ledger.unavailable = true
        assertEquals(Outcome.Failure(DepositError.ServiceUnavailable), deposit(command(ana, "1000.00")))
        ledger.unavailable = false

        events.unavailable = true
        assertEquals(Outcome.Failure(DepositError.ServiceUnavailable), deposit(command(ana, "1000.00")))

        assertEquals(2, transactions.rollbacks)
        assertEquals(0, transactions.commits)
    }

    @Test
    fun `banco, conta ou cliente indisponiveis respondem ServiceUnavailable`() {
        val unavailable = Outcome.Failure(DepositError.ServiceUnavailable)

        transactions.unavailable = true
        assertEquals(unavailable, deposit(command(ana, "1.00")))
        transactions.unavailable = false

        accounts.unavailable = true
        assertEquals(unavailable, deposit(command(ana, "1.00")))
        accounts.unavailable = false

        customers.unavailable = true
        assertEquals(unavailable, deposit(command(ana, "1.00")))
    }

    // Idempotência (FR-055)

    @Test
    fun `a chave e gravada na transacao com o pedido, a operacao e o resultado`() {
        val result = (deposit(command(ana, "1000")) as Outcome.Success).value

        val stored = keys.stored.getValue(ana.id to key)
        assertEquals(IdempotentRequest(IdempotentOperation.DEPOSIT, money("1000.00")), stored.request)
        assertEquals(operationId, stored.operationId)
        assertEquals(result, stored.result)
        assertTrue(stored.inTransaction)
        assertFalse(result.replayed)
    }

    @Test
    fun `repetir com a mesma chave e o mesmo valor devolve o resultado original sem depositar de novo`() {
        val first = (deposit(command(ana, "1000.00")) as Outcome.Success).value
        clock.advance(Duration.ofMinutes(1))

        val again = deposit(command(ana, "1000", otherOperation))

        assertEquals(Outcome.Success(first.copy(replayed = true)), again)
        assertEquals(money("1000.00"), accounts.accounts.getValue(ana.id).balance)
        assertEquals(1, ledger.entries.size)
        assertEquals(1, events.events.size)
    }

    @Test
    fun `a mesma chave com outro valor ou de outra operacao e recusada sem alterar nada`() {
        deposit(command(ana, "1000.00"))

        assertEquals(Outcome.Failure(DepositError.IdempotencyKeyReused), deposit(command(ana, "999.99")))

        val purchaseKey = IdempotencyKey(UUID.randomUUID())
        keys.stored[ana.id to purchaseKey] =
            InMemoryIdempotencyStore.Stored(
                IdempotentRequest(IdempotentOperation.PURCHASE, money("50.00")),
                otherOperation,
                result = "compra",
                inTransaction = true,
            )
        assertEquals(
            Outcome.Failure(DepositError.IdempotencyKeyReused),
            deposit(command(ana, "50.00", key = purchaseKey)),
        )

        assertEquals(money("1000.00"), accounts.accounts.getValue(ana.id).balance)
        assertEquals(1, ledger.entries.size)
        assertEquals(2, transactions.rollbacks)
    }

    @Test
    fun `a chave vale por cliente`() {
        deposit(command(ana, "10.00"))

        val bias = deposit(command(bia, "20.00"))

        assertFalse((bias as Outcome.Success).value.replayed)
        assertEquals(money("20.00"), accounts.accounts.getValue(bia.id).balance)
    }

    @Test
    fun `deposito recusado nao grava a chave e pode ser repetido com ela`() {
        accounts.lockTimeout = true
        assertEquals(Outcome.Failure(DepositError.OperationInProgress), deposit(command(ana, "10.00")))
        assertEquals(emptyMap(), keys.stored)

        accounts.lockTimeout = false
        assertFalse((deposit(command(ana, "10.00")) as Outcome.Success).value.replayed)
        assertEquals(money("10.00"), accounts.accounts.getValue(ana.id).balance)
    }

    @Test
    fun `chaves indisponiveis respondem ServiceUnavailable sem depositar`() {
        keys.unavailable = true

        assertEquals(Outcome.Failure(DepositError.ServiceUnavailable), deposit(command(ana, "10.00")))
        assertEquals(emptyList(), ledger.entries)
    }

    // GetBalance

    @Test
    fun `consulta o saldo do proprio cliente`() {
        accounts.save(Account(ana.id, money("1234.56")))

        assertEquals(Outcome.Success(money("1234.56")), getBalance(ana.id))
        assertEquals(Outcome.Success(Money.ZERO), getBalance(bia.id))
    }

    @Test
    fun `consulta de saldo com banco indisponivel responde ServiceUnavailable`() {
        accounts.unavailable = true

        assertEquals(Outcome.Failure(GetBalanceError.ServiceUnavailable), getBalance(ana.id))
    }

    private fun command(
        customer: Customer,
        amount: String,
        operation: OperationId = operationId,
        key: IdempotencyKey = this.key,
    ): DepositCommand = DepositCommand(customer.id, operation, key, BigDecimal(amount))

    private val otherOperation = OperationId(UUID.fromString("4e7a1b9f-2d3c-4f60-9bac-1d2e3f4a5b6c"))

    /** Identificadores gerados em sequência: 0 para o lançamento, 1 para o evento. */
    private fun ids(index: Long): UUID = UUID(0, index)

    private fun customer(
        id: String,
        name: String,
        email: String,
    ): Customer =
        Customer(
            id = CustomerId(UUID.fromString(id)),
            name = name,
            email = (EmailAddress.of(email) as Outcome.Success).value,
            passwordHash = PasswordHash("hash"),
            registeredAt = FakeClock().current,
        )

    private fun money(raw: String): Money = (Money.of(BigDecimal(raw)) as Outcome.Success).value

    private fun amount(raw: String): OperationAmount = (OperationAmount.of(BigDecimal(raw)) as Outcome.Success).value
}
