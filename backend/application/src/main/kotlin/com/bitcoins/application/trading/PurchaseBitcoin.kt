package com.bitcoins.application.trading

import com.bitcoins.application.account.AccountRepository
import com.bitcoins.application.account.FinancialLedger
import com.bitcoins.application.account.LockAccountFailure
import com.bitcoins.application.identity.CustomerRepository
import com.bitcoins.application.notification.EventPublisher
import com.bitcoins.application.quotation.QuoteProvider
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
import com.bitcoins.domain.account.BitcoinMovement
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.account.OperationAmountError
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.Recipient
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.flatMap
import com.bitcoins.domain.shared.map
import com.bitcoins.domain.shared.mapError
import com.bitcoins.domain.trading.Investment
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * [operationId] é gerado pelo controller, que também o grava no log da requisição;
 * [idempotencyKey] vem do cliente (FR-055).
 */
data class PurchaseCommand(
    val customerId: CustomerId,
    val operationId: OperationId,
    val idempotencyKey: IdempotencyKey,
    val amount: BigDecimal,
)

/**
 * Compra efetivada: [price] é o preço de venda da fonte usado e [balance] o saldo já debitado.
 * [replayed] indica a resposta de um pedido repetido com a mesma chave, devolvida sem comprar.
 */
data class PurchaseResult(
    val operationId: OperationId,
    val investmentId: InvestmentId,
    val investedAmount: Money,
    val quantity: BitcoinAmount,
    val price: BitcoinPrice,
    val balance: Money,
    val occurredAt: Instant,
    val replayed: Boolean = false,
)

sealed interface PurchaseError {
    /** O valor viola o invariante do domínio; a borda já recusa esses valores pelo formato. */
    data class InvalidAmount(
        val reason: OperationAmountError,
    ) : PurchaseError

    /** Valor maior que o saldo (FR-022). */
    data object InsufficientBalance : PurchaseError

    /** O valor não compra a menor fração de bitcoin (FR-023). */
    data object AmountBelowMinimumFraction : PurchaseError

    /** Cotação ao vivo não obtida, ou recebida há mais de 5 s na efetivação (FR-021). */
    data object QuoteUnavailable : PurchaseError

    /** Outra operação do cliente segurou a conta além da espera máxima (FR-052). */
    data object OperationInProgress : PurchaseError

    /** A chave de idempotência já identifica outro pedido do cliente (FR-055). */
    data object IdempotencyKeyReused : PurchaseError

    data object ServiceUnavailable : PurchaseError
}

/**
 * Compra de bitcoin (FR-020 a FR-026; plan.md, Fluxos de escrita: Compra).
 *
 * A cotação é obtida ao vivo pelo [QuoteProvider], antes da transação; nunca do cache. Na
 * transação: trava a conta, procura a chave de idempotência, confere que a cotação foi recebida há
 * no máximo 5 s (a espera pela trava pode envelhecê-la; a fonte não é consultada de novo), calcula a
 * quantidade, debita o saldo e grava investimento, lançamento, evento e chave. Qualquer recusa
 * desfaz a transação inteira e nada muda.
 */
@Suppress("LongParameterList")
class PurchaseBitcoin(
    private val accounts: AccountRepository,
    private val customers: CustomerRepository,
    private val investments: InvestmentRepository,
    private val ledger: FinancialLedger,
    private val events: EventPublisher,
    private val quotes: QuoteProvider,
    private val keys: IdempotencyStore<PurchaseResult>,
    private val transactions: TransactionRunner,
    private val clock: Clock,
    private val newId: () -> UUID = UUID::randomUUID,
) {
    operator fun invoke(command: PurchaseCommand): Outcome<PurchaseResult, PurchaseError> =
        OperationAmount
            .of(command.amount)
            .mapError<_, _, PurchaseError> { PurchaseError.InvalidAmount(it) }
            .flatMap { amount ->
                when (val live = quotes.fetchLive()) {
                    is Outcome.Success -> {
                        transactions.inTransaction(PurchaseError.ServiceUnavailable) {
                            purchase(command, amount, live.value)
                        }
                    }

                    is Outcome.Failure -> {
                        replayWithoutQuote(command, amount)
                    }
                }
            }

    /**
     * Sem cotação a compra não pode ser executada; mas um pedido repetido cuja primeira execução já
     * foi efetivada devolve o resultado gravado (FR-055), sem depender da fonte. Sem a leitura da
     * chave, não se sabe se houve primeira execução: a resposta é inconclusiva (`ServiceUnavailable`)
     * e a tela reenvia a mesma chave.
     */
    private fun replayWithoutQuote(
        command: PurchaseCommand,
        amount: OperationAmount,
    ): Outcome<PurchaseResult, PurchaseError> {
        val request = IdempotentRequest(IdempotentOperation.PURCHASE, amount.money)
        return keys.find(command.customerId, command.idempotencyKey).orServiceUnavailable().flatMap { prior ->
            when (val decision = prior.against(request)) {
                is PriorRequest.Same -> Outcome.Success(decision.result.copy(replayed = true))
                PriorRequest.Different -> Outcome.Failure(PurchaseError.IdempotencyKeyReused)
                PriorRequest.None -> Outcome.Failure(PurchaseError.QuoteUnavailable)
            }
        }
    }

    private fun purchase(
        command: PurchaseCommand,
        amount: OperationAmount,
        quote: Quote,
    ): Outcome<PurchaseResult, PurchaseError> =
        accounts
            .findForUpdate(command.customerId)
            .mapError { it.toPurchaseError() }
            .flatMap { account ->
                val request = IdempotentRequest(IdempotentOperation.PURCHASE, amount.money)
                keys.find(command.customerId, command.idempotencyKey).orServiceUnavailable().flatMap { prior ->
                    when (val decision = prior.against(request)) {
                        is PriorRequest.Same -> Outcome.Success(decision.result.copy(replayed = true))
                        PriorRequest.Different -> Outcome.Failure(PurchaseError.IdempotencyKeyReused)
                        PriorRequest.None -> execute(command, account, amount, quote, request)
                    }
                }
            }

    private fun execute(
        command: PurchaseCommand,
        account: Account,
        amount: OperationAmount,
        quote: Quote,
        request: IdempotentRequest,
    ): Outcome<PurchaseResult, PurchaseError> {
        // O instante é lido com a conta já travada: vale para a idade da cotação e para o extrato.
        val stamp = OperationStamp(command.customerId, command.operationId, clock.now())
        if (!quote.isFreshForTrading(stamp.occurredAt)) return Outcome.Failure(PurchaseError.QuoteUnavailable)
        return Investment
            .purchase(InvestmentId(newId()), command.customerId, amount, quote, stamp.occurredAt)
            .mapError<_, _, PurchaseError> { PurchaseError.AmountBelowMinimumFraction }
            .flatMap { investment ->
                account
                    .debit(amount.money)
                    .mapError<_, _, PurchaseError> { PurchaseError.InsufficientBalance }
                    .flatMap { debited -> record(command, stamp, investment, debited, request) }
            }
    }

    private fun record(
        command: PurchaseCommand,
        stamp: OperationStamp,
        investment: Investment,
        debited: Account,
        request: IdempotentRequest,
    ): Outcome<PurchaseResult, PurchaseError> =
        recipientOf(command.customerId).flatMap { recipient ->
            val result =
                PurchaseResult(
                    operationId = stamp.operationId,
                    investmentId = investment.id,
                    investedAmount = investment.investedAmount,
                    quantity = investment.quantity,
                    price = investment.purchasePrice,
                    balance = debited.balance,
                    occurredAt = stamp.occurredAt,
                )
            val movement = BitcoinMovement(investment.quantity, investment.purchasePrice, investment.id)
            val entry = LedgerEntry.purchase(newId(), stamp, investment.investedAmount, movement)
            val event =
                NotificationEvent.purchaseCompleted(
                    newId(),
                    stamp,
                    recipient,
                    investment.investedAmount,
                    investment.quantity,
                )
            accounts
                .save(debited)
                .flatMap { investments.add(investment) }
                .flatMap { ledger.append(entry) }
                .flatMap { events.publish(event) }
                .flatMap { keys.record(command.customerId, command.idempotencyKey, request, stamp.operationId, result) }
                .orServiceUnavailable()
                .map { result }
        }

    private fun recipientOf(customerId: CustomerId): Outcome<Recipient, PurchaseError> =
        customers.findById(customerId).orServiceUnavailable().flatMap { customer: Customer? ->
            // Toda conta pertence a um cliente; a ausência é dado inconsistente, não erro do cliente.
            customer?.let { Outcome.Success(Recipient(it.name, it.email)) }
                ?: Outcome.Failure(PurchaseError.ServiceUnavailable)
        }

    private fun LockAccountFailure.toPurchaseError(): PurchaseError =
        when (this) {
            LockAccountFailure.LockTimeout -> PurchaseError.OperationInProgress
            LockAccountFailure.Unavailable -> PurchaseError.ServiceUnavailable
        }

    private fun <T> Outcome<T, DependencyUnavailable>.orServiceUnavailable(): Outcome<T, PurchaseError> =
        mapError { PurchaseError.ServiceUnavailable }
}
