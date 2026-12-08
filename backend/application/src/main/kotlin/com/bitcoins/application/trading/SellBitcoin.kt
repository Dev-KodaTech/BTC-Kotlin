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
import com.bitcoins.domain.trading.AmountBelowMinimumFraction
import com.bitcoins.domain.trading.AmountExceedsPosition
import com.bitcoins.domain.trading.Investment
import com.bitcoins.domain.trading.InvestmentPosition
import com.bitcoins.domain.trading.Liquidation
import com.bitcoins.domain.trading.LiquidationError
import com.bitcoins.domain.trading.Redemption
import com.bitcoins.domain.trading.Reinvestment
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * [operationId] é gerado pelo controller, que também o grava no log da requisição;
 * [idempotencyKey] vem do cliente (FR-055).
 */
data class SaleCommand(
    val customerId: CustomerId,
    val operationId: OperationId,
    val idempotencyKey: IdempotencyKey,
    val amount: BigDecimal,
)

/** Sobra de bitcoin reinvestida com a data e o preço da compra original (FR-034). */
data class SaleReinvestment(
    val investmentId: InvestmentId,
    val sourceInvestmentId: InvestmentId,
    val quantity: BitcoinAmount,
    val investedAmount: Money,
    val purchasePrice: BitcoinPrice,
    val purchasedAt: Instant,
)

/**
 * Venda efetivada: [redeemedAmount] é o valor creditado, que pode ficar alguns centavos abaixo de
 * [requestedAmount] (FR-035); [price] é o preço de compra da fonte usado e [balance] o saldo já
 * creditado. [replayed] indica a resposta de um pedido repetido com a mesma chave, devolvida sem
 * vender.
 */
data class SaleResult(
    val operationId: OperationId,
    val requestedAmount: Money,
    val redeemedAmount: Money,
    val soldQuantity: BitcoinAmount,
    val price: BitcoinPrice,
    val balance: Money,
    val occurredAt: Instant,
    val redemptions: List<Redemption>,
    val reinvestment: SaleReinvestment?,
    val replayed: Boolean = false,
)

sealed interface SaleError {
    /** O valor viola o invariante do domínio; a borda já recusa esses valores pelo formato. */
    data class InvalidAmount(
        val reason: OperationAmountError,
    ) : SaleError

    /** Valor maior que o valor bruto atual da posição (FR-032). */
    data object AmountExceedsPosition : SaleError

    /** O valor não vende a menor fração de bitcoin (FR-032). */
    data object AmountBelowMinimumFraction : SaleError

    /** Cotação ao vivo não obtida, ou recebida há mais de 5 s na efetivação (FR-031). */
    data object QuoteUnavailable : SaleError

    /** Outra operação do cliente segurou a conta além da espera máxima (FR-052). */
    data object OperationInProgress : SaleError

    /** A chave de idempotência já identifica outro pedido do cliente (FR-055). */
    data object IdempotencyKeyReused : SaleError

    data object ServiceUnavailable : SaleError
}

/**
 * Venda de bitcoin (FR-030 a FR-037; plan.md, Fluxos de escrita: Venda).
 *
 * A cotação é obtida ao vivo pelo [QuoteProvider], antes da transação; nunca do cache. Na
 * transação: trava a conta, procura a chave de idempotência, confere que a cotação foi recebida há
 * no máximo 5 s (a espera pela trava pode envelhecê-la; a fonte não é consultada de novo), lê os
 * investimentos abertos em FIFO, liquida pela regra de [InvestmentPosition.executeLiquidation],
 * credita o saldo e grava os investimentos liquidados, o reinvestimento, um lançamento por resgate,
 * o do reinvestimento, o evento e a chave. Qualquer recusa desfaz a transação inteira e nada muda.
 */
@Suppress("LongParameterList")
class SellBitcoin(
    private val accounts: AccountRepository,
    private val customers: CustomerRepository,
    private val investments: InvestmentRepository,
    private val ledger: FinancialLedger,
    private val events: EventPublisher,
    private val quotes: QuoteProvider,
    private val keys: IdempotencyStore<SaleResult>,
    private val transactions: TransactionRunner,
    private val clock: Clock,
    private val newId: () -> UUID = UUID::randomUUID,
) {
    operator fun invoke(command: SaleCommand): Outcome<SaleResult, SaleError> =
        OperationAmount
            .of(command.amount)
            .mapError<_, _, SaleError> { SaleError.InvalidAmount(it) }
            .flatMap { amount ->
                when (val live = quotes.fetchLive()) {
                    is Outcome.Success -> {
                        transactions.inTransaction(SaleError.ServiceUnavailable) { sell(command, amount, live.value) }
                    }

                    is Outcome.Failure -> {
                        replayWithoutQuote(command, amount)
                    }
                }
            }

    /**
     * Sem cotação a venda não pode ser executada; mas um pedido repetido cuja primeira execução já
     * foi efetivada devolve o resultado gravado (FR-055), sem depender da fonte. Sem a leitura da
     * chave, não se sabe se houve primeira execução: a resposta é inconclusiva (`ServiceUnavailable`)
     * e a tela reenvia a mesma chave.
     */
    private fun replayWithoutQuote(
        command: SaleCommand,
        amount: OperationAmount,
    ): Outcome<SaleResult, SaleError> {
        val request = IdempotentRequest(IdempotentOperation.SALE, amount.money)
        return keys.find(command.customerId, command.idempotencyKey).orServiceUnavailable().flatMap { prior ->
            when (val decision = prior.against(request)) {
                is PriorRequest.Same -> Outcome.Success(decision.result.copy(replayed = true))
                PriorRequest.Different -> Outcome.Failure(SaleError.IdempotencyKeyReused)
                PriorRequest.None -> Outcome.Failure(SaleError.QuoteUnavailable)
            }
        }
    }

    private fun sell(
        command: SaleCommand,
        amount: OperationAmount,
        quote: Quote,
    ): Outcome<SaleResult, SaleError> =
        accounts
            .findForUpdate(command.customerId)
            .mapError { it.toSaleError() }
            .flatMap { account ->
                val request = IdempotentRequest(IdempotentOperation.SALE, amount.money)
                keys.find(command.customerId, command.idempotencyKey).orServiceUnavailable().flatMap { prior ->
                    when (val decision = prior.against(request)) {
                        is PriorRequest.Same -> Outcome.Success(decision.result.copy(replayed = true))
                        PriorRequest.Different -> Outcome.Failure(SaleError.IdempotencyKeyReused)
                        PriorRequest.None -> execute(command, account, amount, quote, request)
                    }
                }
            }

    private fun execute(
        command: SaleCommand,
        account: Account,
        amount: OperationAmount,
        quote: Quote,
        request: IdempotentRequest,
    ): Outcome<SaleResult, SaleError> {
        // O instante é lido com a conta já travada: vale para a idade da cotação e para o extrato.
        val stamp = OperationStamp(command.customerId, command.operationId, clock.now())
        if (!quote.isFreshForTrading(stamp.occurredAt)) return Outcome.Failure(SaleError.QuoteUnavailable)
        return investments
            .findOpen(command.customerId)
            .orServiceUnavailable()
            .flatMap { open ->
                // Investimento não aberto entre os abertos é dado inconsistente, não erro do cliente.
                InvestmentPosition.of(open).mapError { SaleError.ServiceUnavailable }
            }.flatMap { position ->
                position
                    .executeLiquidation(amount, quote, stamp.occurredAt) { InvestmentId(newId()) }
                    .mapError { it.toSaleError() }
            }.flatMap { liquidation ->
                val credited = account.credit(liquidation.totalRedeemed)
                record(command, stamp, amount, liquidation, credited, request)
            }
    }

    @Suppress("LongParameterList")
    private fun record(
        command: SaleCommand,
        stamp: OperationStamp,
        amount: OperationAmount,
        liquidation: Liquidation,
        credited: Account,
        request: IdempotentRequest,
    ): Outcome<SaleResult, SaleError> =
        recipientOf(command.customerId).flatMap { recipient ->
            val result = resultOf(stamp, amount, liquidation, credited)
            val entries = entriesOf(stamp, liquidation)
            val event =
                NotificationEvent.saleCompleted(
                    newId(),
                    stamp,
                    recipient,
                    liquidation.totalRedeemed,
                    liquidation.soldQuantity,
                )
            accounts
                .save(credited)
                .flatMap { liquidation.liquidated.forEachUntilFailure(investments::liquidate) }
                // Antes dos lançamentos, que referenciam o reinvestimento por chave estrangeira.
                .flatMap { liquidation.reinvestment?.let { investments.add(it.investment) } ?: Outcome.Success(Unit) }
                .flatMap { entries.forEachUntilFailure(ledger::append) }
                .flatMap { events.publish(event) }
                .flatMap { keys.record(command.customerId, command.idempotencyKey, request, stamp.operationId, result) }
                .orServiceUnavailable()
                .map { result }
        }

    /** Um lançamento por resgate, todos com a mesma data, hora e cotação, e um pelo reinvestimento (FR-036). */
    private fun entriesOf(
        stamp: OperationStamp,
        liquidation: Liquidation,
    ): List<LedgerEntry> {
        val redemptions =
            liquidation.redemptions.map {
                val movement = BitcoinMovement(it.soldQuantity, liquidation.price, it.investmentId)
                LedgerEntry.redemption(newId(), stamp, it.redeemedAmount, movement)
            }
        val reinvestment =
            liquidation.reinvestment?.let { (reinvested, source) ->
                val movement = BitcoinMovement(reinvested.quantity, reinvested.purchasePrice, reinvested.id)
                LedgerEntry.reinvestment(newId(), stamp, reinvested.investedAmount, movement, source)
            }
        return redemptions + listOfNotNull(reinvestment)
    }

    private fun resultOf(
        stamp: OperationStamp,
        amount: OperationAmount,
        liquidation: Liquidation,
        credited: Account,
    ): SaleResult =
        SaleResult(
            operationId = stamp.operationId,
            requestedAmount = amount.money,
            redeemedAmount = liquidation.totalRedeemed,
            soldQuantity = liquidation.soldQuantity,
            price = liquidation.price,
            balance = credited.balance,
            occurredAt = stamp.occurredAt,
            redemptions = liquidation.redemptions,
            reinvestment = liquidation.reinvestment?.toSaleReinvestment(),
        )

    private fun Reinvestment.toSaleReinvestment(): SaleReinvestment =
        SaleReinvestment(
            investmentId = investment.id,
            sourceInvestmentId = source,
            quantity = investment.quantity,
            investedAmount = investment.investedAmount,
            purchasePrice = investment.purchasePrice,
            purchasedAt = investment.purchasedAt,
        )

    private fun recipientOf(customerId: CustomerId): Outcome<Recipient, SaleError> =
        customers.findById(customerId).orServiceUnavailable().flatMap { customer: Customer? ->
            // Toda conta pertence a um cliente; a ausência é dado inconsistente, não erro do cliente.
            customer?.let { Outcome.Success(Recipient(it.name, it.email)) }
                ?: Outcome.Failure(SaleError.ServiceUnavailable)
        }

    private fun LockAccountFailure.toSaleError(): SaleError =
        when (this) {
            LockAccountFailure.LockTimeout -> SaleError.OperationInProgress
            LockAccountFailure.Unavailable -> SaleError.ServiceUnavailable
        }

    private fun <T> Outcome<T, DependencyUnavailable>.orServiceUnavailable(): Outcome<T, SaleError> =
        mapError { SaleError.ServiceUnavailable }
}

private fun LiquidationError.toSaleError(): SaleError =
    when (this) {
        AmountExceedsPosition -> SaleError.AmountExceedsPosition
        AmountBelowMinimumFraction -> SaleError.AmountBelowMinimumFraction
    }

/** Aplica [write] a cada item, parando na primeira falha. */
private fun <T> List<T>.forEachUntilFailure(
    write: (T) -> Outcome<Unit, DependencyUnavailable>,
): Outcome<Unit, DependencyUnavailable> =
    fold<T, Outcome<Unit, DependencyUnavailable>>(Outcome.Success(Unit)) { previous, item ->
        previous.flatMap { write(item) }
    }
