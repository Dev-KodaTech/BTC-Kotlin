package com.bitcoins.bootstrap.system

import com.bitcoins.bootstrap.account.AuthenticatedCustomer
import com.bitcoins.bootstrap.account.body
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.springframework.test.web.servlet.MvcResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * FR-052: operações simultâneas do mesmo cliente. Cada uma é aceita ou recusada com
 * `OPERATION_IN_PROGRESS` ou `QUOTE_UNAVAILABLE` (ou com a recusa de negócio que a execução
 * sequencial também daria), e o estado final é igual ao de um cliente gêmeo que executa em série
 * as operações aceitas, na ordem em que foram confirmadas.
 */
class ConcurrentOperationsTest : SystemTestBase() {
    @Test
    fun `deposito com compra`() {
        scenario(
            "depósito com compra",
            setup = { deposit(it, "1000.00") },
            operations = listOf(Operation(Kind.DEPOSIT, "500.00"), Operation(Kind.PURCHASE, "800.00")),
        )
    }

    @Test
    fun `compra com venda`() {
        scenario(
            "compra com venda",
            setup = {
                deposit(it, "1000.00")
                twoInvestments(it)
            },
            operations = listOf(Operation(Kind.PURCHASE, "400.00"), Operation(Kind.SALE, "300.00")),
        )
    }

    @Test
    fun `duas vendas simultaneas`() {
        scenario(
            "duas vendas",
            setup = ::twoInvestments,
            operations = listOf(Operation(Kind.SALE, "300.00"), Operation(Kind.SALE, "300.00")),
        )
    }

    @Test
    fun `duas compras que somadas excedem o saldo - no maximo uma e aceita`() {
        val accepted =
            scenario(
                "duas compras acima do saldo",
                setup = { deposit(it, "1000.00") },
                operations = listOf(Operation(Kind.PURCHASE, "600.00"), Operation(Kind.PURCHASE, "600.00")),
                businessRefusals = setOf(ErrorCode.INSUFFICIENT_BALANCE),
            )
        assertTrue(accepted.all { it <= 1 }, "mais de uma compra aceita: $accepted")
    }

    /**
     * Executa [operations] ao mesmo tempo em [ROUNDS] clientes novos e compara cada um com o gêmeo.
     * Devolve quantas operações foram aceitas em cada rodada.
     */
    private fun scenario(
        label: String,
        setup: (AuthenticatedCustomer) -> Unit,
        operations: List<Operation>,
        businessRefusals: Set<ErrorCode> = emptySet(),
    ): List<Int> {
        val acceptedPerRound =
            List(ROUNDS) { round ->
                val customer = api.registerAndLogin("simultaneo.$round.${UUID.randomUUID()}@exemplo.com")
                setup(customer)

                val results = simultaneously(operations.map { operation -> { execute(customer, operation) } })

                val accepted =
                    operations.zip(results).mapNotNull { (operation, result) ->
                        when (result.response.status) {
                            CREATED -> {
                                operation to operationIdOf(result)
                            }

                            else -> {
                                val code = errorOf(result).code
                                if (code !in CONCURRENCY_REFUSALS + businessRefusals) {
                                    fail(
                                        "$label, rodada $round: ${operation.kind} recusada com $code: ${result.body()}",
                                    )
                                }
                                null
                            }
                        }
                    }
                val inCommitOrder =
                    accepted
                        .sortedBy { (_, operationId) ->
                            firstSequenceOf(operationId)
                        }.map { it.first }

                val twin = api.registerAndLogin("gemeo.$round.${UUID.randomUUID()}@exemplo.com")
                setup(twin)
                inCommitOrder.forEach { operation ->
                    val result = execute(twin, operation)
                    assertEquals(CREATED, result.response.status, "gêmeo de $label, rodada $round: ${result.body()}")
                }

                assertEquals(stateOf(twin), stateOf(customer), "$label, rodada $round: estado diferente do sequencial")
                assertLedgerInvariants(customer)
                accepted.size
            }
        // Sem recusa de negócio possível, ao menos uma rodada aceita todas: o teste não passa só com recusas.
        if (businessRefusals.isEmpty()) {
            assertTrue(acceptedPerRound.any { it == operations.size }, "$label: aceitas por rodada $acceptedPerRound")
        }
        return acceptedPerRound
    }

    private fun execute(
        customer: AuthenticatedCustomer,
        operation: Operation,
    ): MvcResult {
        releaseLiveSlot()
        return when (operation.kind) {
            Kind.DEPOSIT -> api.deposit(customer, operation.amount)
            Kind.PURCHASE -> api.purchase(customer, operation.amount)
            Kind.SALE -> api.sale(customer, operation.amount)
        }
    }

    private fun deposit(
        customer: AuthenticatedCustomer,
        amount: String,
    ) {
        val result = api.deposit(customer, amount)
        assertEquals(CREATED, result.response.status, result.body())
    }

    /** Duas compras de 0,001 BTC pela API, a 400.000,00 e a 450.000,00, com o livro completo. */
    private fun twoInvestments(customer: AuthenticatedCustomer) {
        deposit(customer, "850.00")
        listOf("400.00" to "400000.00", "450.00" to "450000.00").forEach { (amount, price) ->
            source.buyPrice = price
            source.sellPrice = price
            releaseLiveSlot()
            val result = api.purchase(customer, amount)
            assertEquals(CREATED, result.response.status, result.body())
        }
        source.reset()
    }

    private fun operationIdOf(result: MvcResult): UUID =
        UUID.fromString(
            ApiJson
                .parseToJsonElement(result.body())
                .jsonObject
                .getValue("operationId")
                .jsonPrimitive.content,
        )

    private fun firstSequenceOf(operationId: UUID): Long =
        jdbc.queryForObject(
            "SELECT min(sequence) FROM ledger_entry WHERE operation_id = ?",
            Long::class.java,
            operationId,
        )!!

    /**
     * Estado do cliente sem identificadores nem instantes gerados (a data de compra é a da operação):
     * o que precisa ser igual ao sequencial.
     */
    private fun stateOf(customer: AuthenticatedCustomer): List<Any?> =
        listOf(
            jdbc.queryForObject(
                "SELECT balance FROM account WHERE customer_id = ?",
                BigDecimal::class.java,
                customer.id,
            ),
            jdbc.queryForList(
                """
                SELECT purchase_price, quantity, invested_amount, status, origin
                FROM investment WHERE customer_id = ?
                ORDER BY status, purchase_price, origin, quantity
                """.trimIndent(),
                customer.id,
            ),
            jdbc.queryForList(
                "SELECT type, brl_amount, btc_quantity, price FROM ledger_entry " +
                    "WHERE customer_id = ? ORDER BY sequence",
                customer.id,
            ),
            jdbc.queryForList(
                "SELECT event_type, count(*) FROM outbox_event " +
                    "WHERE customer_id = ? GROUP BY event_type ORDER BY event_type",
                customer.id,
            ),
        )

    private enum class Kind { DEPOSIT, PURCHASE, SALE }

    private data class Operation(
        val kind: Kind,
        val amount: String,
    )

    private companion object {
        const val CREATED = 201
        const val ROUNDS = 3
        val CONCURRENCY_REFUSALS = setOf(ErrorCode.OPERATION_IN_PROGRESS, ErrorCode.QUOTE_UNAVAILABLE)
    }
}
