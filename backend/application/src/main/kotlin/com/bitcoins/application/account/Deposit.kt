package com.bitcoins.application.account

import com.bitcoins.application.identity.CustomerRepository
import com.bitcoins.application.notification.EventPublisher
import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.application.shared.IdempotencyKey
import com.bitcoins.application.shared.IdempotencyStore
import com.bitcoins.application.shared.IdempotentOperation
import com.bitcoins.application.shared.IdempotentRequest
import com.bitcoins.application.shared.PriorRequest
import com.bitcoins.application.shared.TransactionRunner
import com.bitcoins.application.shared.against
import com.bitcoins.domain.account.Account
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.account.OperationAmountError
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.Recipient
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.flatMap
import com.bitcoins.domain.shared.map
import com.bitcoins.domain.shared.mapError
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * [operationId] é gerado pelo controller, que também o grava no log da requisição;
 * [idempotencyKey] vem do cliente (FR-055).
 */
data class DepositCommand(
    val customerId: CustomerId,
    val operationId: OperationId,
    val idempotencyKey: IdempotencyKey,
    val amount: BigDecimal,
)

/** [replayed] indica a resposta de um pedido repetido com a mesma chave, devolvida sem depositar. */
data class DepositResult(
    val operationId: OperationId,
    val amount: Money,
    val balance: Money,
    val occurredAt: Instant,
    val replayed: Boolean = false,
)

sealed interface DepositError {
    /** O valor viola o invariante do domínio; a borda já recusa esses valores pelo formato. */
    data class InvalidAmount(
        val reason: OperationAmountError,
    ) : DepositError

    /** Outra operação do cliente segurou a conta além da espera máxima (FR-052). */
    data object OperationInProgress : DepositError

    /** A chave de idempotência já identifica outro pedido do cliente (FR-055). */
    data object IdempotencyKeyReused : DepositError

    data object ServiceUnavailable : DepositError
}

/**
 * Depósito (FR-011 a FR-014): em uma única transação, trava a conta, credita o valor, insere o
 * lançamento do extrato e grava o evento de notificação. O email é enviado depois, a partir do
 * evento, e a falha do envio nunca desfaz o depósito (FR-050).
 *
 * Com a conta travada, procura a chave de idempotência: o mesmo pedido já efetivado devolve o
 * resultado gravado; outro pedido com a mesma chave é recusado. A chave é gravada na transação.
 */
class Deposit(
    private val accounts: AccountRepository,
    private val customers: CustomerRepository,
    private val ledger: FinancialLedger,
    private val events: EventPublisher,
    private val keys: IdempotencyStore<DepositResult>,
    private val transactions: TransactionRunner,
    private val clock: Clock,
    private val newId: () -> UUID = UUID::randomUUID,
) {
    operator fun invoke(command: DepositCommand): Outcome<DepositResult, DepositError> =
        OperationAmount
            .of(command.amount)
            .mapError<_, _, DepositError> { DepositError.InvalidAmount(it) }
            .flatMap { amount ->
                transactions.inTransaction(DepositError.ServiceUnavailable) { deposit(command, amount) }
            }

    private fun deposit(
        command: DepositCommand,
        amount: OperationAmount,
    ): Outcome<DepositResult, DepositError> =
        accounts
            .findForUpdate(command.customerId)
            .mapError { it.toDepositError() }
            .flatMap { account ->
                val request = IdempotentRequest(IdempotentOperation.DEPOSIT, amount.money)
                keys.find(command.customerId, command.idempotencyKey).orServiceUnavailable().flatMap { prior ->
                    when (val decision = prior.against(request)) {
                        is PriorRequest.Same -> Outcome.Success(decision.result.copy(replayed = true))
                        PriorRequest.Different -> Outcome.Failure(DepositError.IdempotencyKeyReused)
                        PriorRequest.None -> credit(command, account, amount, request)
                    }
                }
            }

    private fun credit(
        command: DepositCommand,
        account: Account,
        amount: OperationAmount,
        request: IdempotentRequest,
    ): Outcome<DepositResult, DepositError> =
        recipientOf(command.customerId).flatMap { recipient ->
            // O instante é lido com a conta já travada: a ordem do extrato é a de execução.
            val stamp = OperationStamp(command.customerId, command.operationId, clock.now())
            val updated = account.deposit(amount)
            val result = DepositResult(stamp.operationId, amount.money, updated.balance, stamp.occurredAt)
            accounts
                .save(updated)
                .flatMap { ledger.append(LedgerEntry.deposit(newId(), stamp, amount)) }
                .flatMap { events.publish(NotificationEvent.depositCompleted(newId(), stamp, recipient, amount.money)) }
                .flatMap { keys.record(command.customerId, command.idempotencyKey, request, stamp.operationId, result) }
                .orServiceUnavailable()
                .map { result }
        }

    private fun recipientOf(customerId: CustomerId): Outcome<Recipient, DepositError> =
        customers.findById(customerId).orServiceUnavailable().flatMap { customer: Customer? ->
            // Toda conta pertence a um cliente; a ausência é dado inconsistente, não erro do cliente.
            customer?.let { Outcome.Success(Recipient(it.name, it.email)) }
                ?: Outcome.Failure(DepositError.ServiceUnavailable)
        }

    private fun LockAccountFailure.toDepositError(): DepositError =
        when (this) {
            LockAccountFailure.LockTimeout -> DepositError.OperationInProgress
            LockAccountFailure.Unavailable -> DepositError.ServiceUnavailable
        }

    private fun <T> Outcome<T, DependencyUnavailable>.orServiceUnavailable(): Outcome<T, DepositError> =
        mapError { DepositError.ServiceUnavailable }
}
