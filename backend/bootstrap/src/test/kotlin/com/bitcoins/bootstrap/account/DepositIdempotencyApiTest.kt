package com.bitcoins.bootstrap.account

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.FieldError
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.transaction.PlatformTransactionManager
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** `Idempotency-Key` em `POST /account/deposits` (FR-055; openapi.yaml; errors.md). */
class DepositIdempotencyApiTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    private val api by lazy { AccountApiClient(mockMvc) }
    private val key = UUID.randomUUID().toString()

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
    }

    @Test
    fun `cabecalho ausente ou fora do formato responde 400 VALIDATION_FAILED e nada muda`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val cases =
            mapOf(
                null to FieldErrorCode.REQUIRED,
                "" to FieldErrorCode.REQUIRED,
                "nao-e-uuid" to FieldErrorCode.INVALID_IDEMPOTENCY_KEY,
                "6f9c2b1e8d4a4c3b9e2f1a7d5c0b3e84" to FieldErrorCode.INVALID_IDEMPOTENCY_KEY,
            )

        cases.forEach { (header, code) ->
            val result = api.deposit(ana, "10.00", idempotencyKey = header)
            assertEquals(400, result.response.status, "$header: ${result.body()}")
            val error = error(result)
            assertEquals(ErrorCode.VALIDATION_FAILED, error.code)
            assertEquals(listOf(FieldError(ApiHeaders.IDEMPOTENCY_KEY, code, code.message)), error.fields, header)
        }
        assertEquals("0.00", balanceOf(ana))
        assertEquals(0, count("ledger_entry"))
    }

    @Test
    fun `repeticao com a mesma chave devolve 201 com o mesmo corpo e deposita uma unica vez`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        val first = api.deposit(ana, "100.00", key)
        val again = api.deposit(ana, "100", key)

        assertEquals(201, first.response.status, first.body())
        assertNull(first.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertEquals(201, again.response.status, again.body())
        assertEquals("true", again.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertEquals(first.body(), again.body())
        assertEquals("100.00", balanceOf(ana))
        assertEquals(1, count("ledger_entry"))
        assertEquals(1, count("outbox_event"))
    }

    @Test
    fun `a mesma chave com outro valor responde 422 IDEMPOTENCY_KEY_REUSED e nada muda`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        api.deposit(ana, "100.00", key)

        val result = api.deposit(ana, "200.00", key)

        assertEquals(422, result.response.status, result.body())
        assertEquals(ErrorCode.IDEMPOTENCY_KEY_REUSED, error(result).code)
        assertEquals(ErrorCode.IDEMPOTENCY_KEY_REUSED.message, error(result).message)
        assertEquals("100.00", balanceOf(ana))
        assertEquals(1, count("ledger_entry"))
    }

    @Test
    fun `a mesma chave em outro cliente e um pedido novo`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val bia = api.registerAndLogin("bia@exemplo.com", name = "Bia Lima")
        api.deposit(ana, "100.00", key)

        val result = api.deposit(bia, "100.00", key)

        assertEquals(201, result.response.status, result.body())
        assertNull(result.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertEquals("100.00", balanceOf(bia))
    }

    @Test
    fun `repeticao durante a primeira execucao responde 409 e a posterior devolve o resultado original`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        InFlightOperation(jdbc, transactionManager, ana.id, key, "DEPOSIT", "100.00") {
            api.deposit(ana, "100.00", key)
        }.use { inFlight ->
            val during = api.deposit(ana, "100.00", key)

            assertEquals(409, during.response.status, during.body())
            assertEquals(ErrorCode.OPERATION_IN_PROGRESS, error(during).code)
            assertEquals("0.00", balanceOf(ana))
            assertEquals(0, count("ledger_entry"))
            assertEquals(0, count("idempotency_key"))

            val first = inFlight.finish()
            val after = api.deposit(ana, "100.00", key)

            assertEquals(201, first.response.status, first.body())
            assertEquals(201, after.response.status, after.body())
            assertEquals("true", after.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
            assertEquals(first.body(), after.body())
        }
        assertEquals("100.00", balanceOf(ana))
        assertEquals(1, count("ledger_entry"))
        assertEquals(1, count("outbox_event"))
    }

    private fun balanceOf(customer: AuthenticatedCustomer): String =
        ApiJson.decodeFromString(BalanceResponse.serializer(), api.balance(customer.token).body()).balance

    private fun error(result: MvcResult): ErrorResponse =
        ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())

    private fun count(table: String): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!
}
