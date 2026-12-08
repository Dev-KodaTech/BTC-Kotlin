package com.bitcoins.bootstrap.system

import com.bitcoins.bootstrap.account.AuthenticatedCustomer
import com.bitcoins.bootstrap.account.body
import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.PurchaseResponse
import com.bitcoins.shared.contracts.SaleResponse
import kotlinx.serialization.KSerializer
import org.springframework.test.web.servlet.MvcResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * SC-002 (identidade de caixa) e SC-003 (conservação de bitcoin) após sequências geradas de
 * depósitos, compras e vendas, sequenciais e simultâneas, inclusive com pedidos repetidos com a
 * mesma `Idempotency-Key`. As sequências usam sementes fixas para serem reproduzíveis.
 */
class LedgerInvariantsTest : SystemTestBase() {
    @Test
    fun `sequencias geradas em serie mantem SC-002 e SC-003 para cada cliente`() {
        SEEDS.forEach { seed ->
            val random = Random(seed)
            val customer = api.registerAndLogin("serie.$seed@exemplo.com")
            val tally = Tally()

            repeat(OPERATIONS_PER_SEQUENCE) {
                source.randomPrices(random)
                releaseLiveSlot()
                val operation = randomOperation(random, tally)
                tally.record(operation, execute(customer, operation))
                // Repetição do mesmo pedido com a mesma chave: responde o resultado gravado e nada muda.
                if (random.nextInt(REPLAY_ONE_IN) == 0) {
                    releaseLiveSlot()
                    tally.recordReplay(operation, execute(customer, operation))
                }
            }

            val ledger = assertLedgerInvariants(customer)
            tally.assertMatches(ledger, seed)
            assertEquals(0, ledger.open.compareTo(openQuantityFromPosition(customer)), "posição da API, semente $seed")
            assertTrue(tally.accepted > 0, "a sequência da semente $seed não teve operação aceita")
        }
    }

    @Test
    fun `operacoes simultaneas de varios clientes mantem SC-002 e SC-003 para cada um`() {
        val customers = List(CONCURRENT_CUSTOMERS) { api.registerAndLogin("simultaneo.$it@exemplo.com") }
        customers.forEach { assertEquals(201, api.deposit(it, "5000.00").response.status) }
        val tallies = customers.associateWith { Tally(deposited = BigDecimal("5000.00")) }
        val random = Random(CONCURRENT_SEED)

        repeat(CONCURRENT_ROUNDS) {
            source.randomPrices(random)
            val round =
                customers.flatMap { customer ->
                    List(OPERATIONS_PER_ROUND) { customer to randomOperation(random, tallies.getValue(customer)) }
                }
            val results = simultaneously(round.map { (customer, operation) -> { execute(customer, operation) } })
            round.zip(results).forEach { (pair, result) -> tallies.getValue(pair.first).record(pair.second, result) }
        }

        customers.forEach { customer ->
            val ledger = assertLedgerInvariants(customer)
            tallies.getValue(customer).assertMatches(ledger, customer.email)
            assertEquals(0, ledger.open.compareTo(openQuantityFromPosition(customer)), "posição de ${customer.email}")
        }
        assertTrue(tallies.values.sumOf { it.accepted } > 0, "nenhuma operação simultânea foi aceita")
    }

    private fun randomOperation(
        random: Random,
        tally: Tally,
    ): Operation {
        val kind = OperationKind.entries[random.nextInt(OperationKind.entries.size)]
        val amount =
            when (kind) {
                OperationKind.DEPOSIT -> cents(random, 1, MAX_DEPOSIT_CENTS)

                // Até 20% acima do saldo estimado, para gerar também recusas por saldo insuficiente.
                OperationKind.PURCHASE -> cents(random, 1, upTo(tally.estimatedBalance()))

                // Até 20% acima do valor investido em aberto, para gerar também recusas por posição.
                OperationKind.SALE -> cents(random, 1, upTo(tally.invested - tally.redeemed))
            }
        return Operation(kind, amount, UUID.randomUUID().toString())
    }

    private fun upTo(reference: BigDecimal): Long =
        reference
            .multiply(BigDecimal("1.2"))
            .movePointRight(2)
            .toLong()
            .coerceAtLeast(MIN_RANGE_CENTS)

    private fun cents(
        random: Random,
        from: Long,
        until: Long,
    ): String = BigDecimal.valueOf(random.nextLong(from, until + 1), 2).toPlainString()

    private fun execute(
        customer: AuthenticatedCustomer,
        operation: Operation,
    ): MvcResult =
        when (operation.kind) {
            OperationKind.DEPOSIT -> api.deposit(customer, operation.amount, operation.key)
            OperationKind.PURCHASE -> api.purchase(customer, operation.amount, operation.key)
            OperationKind.SALE -> api.sale(customer, operation.amount, operation.key)
        }

    private fun openQuantityFromPosition(customer: AuthenticatedCustomer): BigDecimal {
        val result = api.position(customer.token)
        assertEquals(200, result.response.status, result.body())
        return ApiJson
            .decodeFromString(PositionResponse.serializer(), result.body())
            .investments
            .sumOf { BigDecimal(it.btcQuantity) }
    }

    private fun TickerSource.randomPrices(random: Random) {
        val buy = BigDecimal.valueOf(random.nextLong(MIN_PRICE_CENTS, MAX_PRICE_CENTS), 2)
        buyPrice = buy.toPlainString()
        sellPrice = (buy + BigDecimal.valueOf(random.nextLong(0, MAX_SPREAD_CENTS), 2)).toPlainString()
    }

    private enum class OperationKind { DEPOSIT, PURCHASE, SALE }

    private data class Operation(
        val kind: OperationKind,
        val amount: String,
        val key: String,
    )

    /** Soma, a partir das respostas da API, o que cada operação aceita movimentou. */
    private class Tally(
        var deposited: BigDecimal = BigDecimal.ZERO.setScale(2),
    ) {
        var invested: BigDecimal = BigDecimal.ZERO.setScale(2)
        var redeemed: BigDecimal = BigDecimal.ZERO.setScale(2)
        var bought: BigDecimal = BigDecimal.ZERO.setScale(8)
        var sold: BigDecimal = BigDecimal.ZERO.setScale(8)
        var accepted = 0
        private val responses = mutableMapOf<String, String>()

        fun estimatedBalance(): BigDecimal = deposited + redeemed - invested

        fun record(
            operation: Operation,
            result: MvcResult,
        ) {
            val status = result.response.status
            if (status != CREATED) {
                assertRefusal(operation, result)
                return
            }
            accepted++
            responses[operation.key] = result.body()
            when (operation.kind) {
                OperationKind.DEPOSIT -> {
                    deposited += BigDecimal(decode(DepositResponse.serializer(), result).amount)
                }

                OperationKind.PURCHASE -> {
                    val purchase = decode(PurchaseResponse.serializer(), result)
                    invested += BigDecimal(purchase.investedAmount)
                    bought += BigDecimal(purchase.btcQuantity)
                }

                OperationKind.SALE -> {
                    val sale = decode(SaleResponse.serializer(), result)
                    redeemed += BigDecimal(sale.redeemedAmount)
                    sold += BigDecimal(sale.btcQuantitySold)
                    assertEquals(
                        0,
                        BigDecimal(
                            sale.btcQuantitySold,
                        ).compareTo(sale.redemptions.sumOf { BigDecimal(it.btcQuantity) }),
                    )
                    assertEquals(
                        0,
                        BigDecimal(sale.redeemedAmount).compareTo(sale.redemptions.sumOf { BigDecimal(it.amount) }),
                    )
                }
            }
        }

        /** Repetição com a mesma chave de um pedido aceito: o corpo gravado, marcado como repetido. */
        fun recordReplay(
            operation: Operation,
            result: MvcResult,
        ) {
            val original = responses[operation.key]
            // Recusa não grava a chave: a repetição é um pedido novo.
            if (original == null) return record(operation, result)
            assertEquals(CREATED, result.response.status, result.body())
            assertEquals("true", result.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
            assertEquals(original, result.body())
        }

        fun assertMatches(
            ledger: LedgerSnapshot,
            label: Any,
        ) {
            assertEquals(0, deposited.compareTo(ledger.deposited), "depósitos de $label")
            assertEquals(0, invested.compareTo(ledger.invested), "valor investido de $label")
            assertEquals(0, redeemed.compareTo(ledger.redeemed), "valor resgatado de $label")
            assertEquals(0, bought.compareTo(ledger.bought), "bitcoin comprado de $label")
            assertEquals(0, sold.compareTo(ledger.sold), "bitcoin vendido de $label")
            assertEquals(0, estimatedBalance().compareTo(ledger.balance), "saldo pelas respostas de $label")
        }

        private fun assertRefusal(
            operation: Operation,
            result: MvcResult,
        ) {
            val code = decode(ErrorResponse.serializer(), result).code
            val allowed = REFUSALS.getValue(operation.kind)
            if (code !in allowed) fail("${operation.kind} ${operation.amount} recusada com $code: ${result.body()}")
        }

        private fun <T> decode(
            serializer: KSerializer<T>,
            result: MvcResult,
        ): T = ApiJson.decodeFromString(serializer, result.body())
    }

    private companion object {
        const val CREATED = 201
        val SEEDS = listOf(7L, 42L, 2026L)
        const val OPERATIONS_PER_SEQUENCE = 30
        const val REPLAY_ONE_IN = 5

        const val CONCURRENT_SEED = 99L
        const val CONCURRENT_CUSTOMERS = 3
        const val CONCURRENT_ROUNDS = 6
        const val OPERATIONS_PER_ROUND = 3

        const val MAX_DEPOSIT_CENTS = 500_000L
        const val MIN_RANGE_CENTS = 100L
        const val MIN_PRICE_CENTS = 10_000_000L
        const val MAX_PRICE_CENTS = 90_000_000L
        const val MAX_SPREAD_CENTS = 500_000L

        /** Recusas previsíveis por tipo de operação; qualquer outra resposta é defeito. */
        val REFUSALS: Map<OperationKind, Set<ErrorCode>> =
            mapOf(
                OperationKind.DEPOSIT to setOf(ErrorCode.OPERATION_IN_PROGRESS),
                OperationKind.PURCHASE to
                    setOf(
                        ErrorCode.INSUFFICIENT_BALANCE,
                        ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION,
                        ErrorCode.OPERATION_IN_PROGRESS,
                        ErrorCode.QUOTE_UNAVAILABLE,
                    ),
                OperationKind.SALE to
                    setOf(
                        ErrorCode.AMOUNT_EXCEEDS_POSITION,
                        ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION,
                        ErrorCode.OPERATION_IN_PROGRESS,
                        ErrorCode.QUOTE_UNAVAILABLE,
                    ),
            )
    }
}
