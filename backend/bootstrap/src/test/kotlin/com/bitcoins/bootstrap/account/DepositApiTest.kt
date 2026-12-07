package com.bitcoins.bootstrap.account

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.FieldError
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Contrato HTTP de `POST /account/deposits` e `GET /account/balance` (openapi.yaml; errors.md). */
class DepositApiTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    private val api by lazy { AccountApiClient(mockMvc) }

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
    }

    // GET /account/balance

    @Test
    fun `conta nova tem saldo zero com 2 casas`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        val result = api.balance(ana.token)

        assertEquals(200, result.response.status)
        assertEquals(BalanceResponse("0.00"), ApiJson.decodeFromString(BalanceResponse.serializer(), result.body()))
    }

    @Test
    fun `saldo e deposito sem token valido respondem 401 UNAUTHENTICATED`() {
        assertError(api.balance(token = null), 401, ErrorCode.UNAUTHENTICATED)
        assertError(api.balance(token = "invalido"), 401, ErrorCode.UNAUTHENTICATED)
        assertError(api.deposit(token = null, body = """{"amount":"10.00"}"""), 401, ErrorCode.UNAUTHENTICATED)
    }

    // POST /account/deposits

    @Test
    fun `deposito responde 201 com a operacao, o valor e o saldo ja atualizado`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val before = Instant.now().minusSeconds(1)

        val result = api.deposit(ana, "1000.00")

        assertEquals(201, result.response.status, result.body())
        val body = ApiJson.decodeFromString(DepositResponse.serializer(), result.body())
        UUID.fromString(body.operationId)
        assertEquals("1000.00", body.amount)
        assertEquals("1000.00", body.balance)
        val occurredAt = OffsetDateTime.parse(body.occurredAt)
        assertEquals("-03:00", occurredAt.offset.id)
        assertTrue(!occurredAt.toInstant().isBefore(before))
        assertEquals("1000.00", balanceOf(ana))
    }

    @Test
    fun `valor sem casas decimais e aceito e devolvido com 2 casas, e depositos se acumulam`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        val first = ApiJson.decodeFromString(DepositResponse.serializer(), api.deposit(ana, "500").body())
        val second = ApiJson.decodeFromString(DepositResponse.serializer(), api.deposit(ana, "0.5").body())

        assertEquals("500.00", first.amount)
        assertEquals("0.50", second.amount)
        assertEquals("500.50", second.balance)
        assertEquals("500.50", balanceOf(ana))
    }

    @Test
    fun `deposito vira um lancamento DEPOSIT no extrato com a mesma operacao`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        val body = ApiJson.decodeFromString(DepositResponse.serializer(), api.deposit(ana, "1000.00").body())

        val row =
            jdbc.queryForMap(
                "SELECT customer_id, operation_id, type, brl_amount FROM ledger_entry WHERE customer_id = ?",
                ana.id,
            )
        assertEquals(UUID.fromString(body.operationId), row["operation_id"])
        assertEquals("DEPOSIT", row["type"])
        assertEquals(BigDecimal("1000.00"), row["brl_amount"])
    }

    @Test
    fun `cada violacao do valor responde 400 VALIDATION_FAILED com o codigo do campo e nada muda`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val cases =
            mapOf(
                """{}""" to FieldErrorCode.REQUIRED,
                """{"amount":""}""" to FieldErrorCode.REQUIRED,
                """{"amount":"abc"}""" to FieldErrorCode.INVALID_AMOUNT_FORMAT,
                """{"amount":"10,50"}""" to FieldErrorCode.INVALID_AMOUNT_FORMAT,
                """{"amount":"0"}""" to FieldErrorCode.AMOUNT_NOT_POSITIVE,
                """{"amount":"-1"}""" to FieldErrorCode.AMOUNT_NOT_POSITIVE,
                """{"amount":"10.001"}""" to FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS,
                """{"amount":"10000000.01"}""" to FieldErrorCode.AMOUNT_ABOVE_LIMIT,
            )

        cases.forEach { (body, code) ->
            val result = api.deposit(ana.token, body)
            assertError(result, 400, ErrorCode.VALIDATION_FAILED)
            assertEquals(listOf(FieldError("amount", code, code.message)), error(result).fields, body)
        }
        assertEquals("0.00", balanceOf(ana))
        assertEquals(0, count("ledger_entry"))
        assertEquals(0, count("outbox_event"))
    }

    @Test
    fun `o teto por operacao e aceito`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        assertEquals(201, api.deposit(ana, "10000000.00").response.status)
        assertEquals("10000000.00", balanceOf(ana))
    }

    @Test
    fun `corpo ilegivel responde 400 MALFORMED_REQUEST`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        assertError(api.deposit(ana.token, """{"amount":"""), 400, ErrorCode.MALFORMED_REQUEST)
        assertError(api.deposit(ana.token, """{"amount":10.5}"""), 400, ErrorCode.MALFORMED_REQUEST)
    }

    @Test
    fun `deposito de um cliente nao altera nem aparece para outro`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val bia = api.registerAndLogin("bia@exemplo.com", name = "Bia Lima")

        api.deposit(ana, "1000.00")

        assertEquals("1000.00", balanceOf(ana))
        assertEquals("0.00", balanceOf(bia))
        assertEquals(
            0,
            jdbc.queryForObject("SELECT count(*) FROM ledger_entry WHERE customer_id = ?", Int::class.java, bia.id),
        )
    }

    @Test
    fun `conta travada por outra operacao por mais de 5 s responde 409 OPERATION_IN_PROGRESS sem alterar nada`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val locked = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.submit {
                TransactionTemplate(transactionManager).executeWithoutResult {
                    jdbc.queryForList("SELECT balance FROM account WHERE customer_id = ? FOR UPDATE", ana.id)
                    locked.countDown()
                    release.await(30, TimeUnit.SECONDS)
                }
            }
            assertTrue(locked.await(30, TimeUnit.SECONDS))

            val startedAt = System.nanoTime()
            val result = api.deposit(ana, "10.00")
            val waited = Duration.ofNanos(System.nanoTime() - startedAt)

            assertError(result, 409, ErrorCode.OPERATION_IN_PROGRESS)
            assertTrue(waited >= Duration.ofMillis(4_900), "esperou $waited")
        } finally {
            release.countDown()
            executor.shutdown()
            executor.awaitTermination(30, TimeUnit.SECONDS)
        }
        assertEquals("0.00", balanceOf(ana))
        assertEquals(0, count("ledger_entry"))
        assertEquals(0, count("outbox_event"))
    }

    private fun balanceOf(customer: AuthenticatedCustomer): String =
        ApiJson.decodeFromString(BalanceResponse.serializer(), api.balance(customer.token).body()).balance

    private fun assertError(
        result: MvcResult,
        status: Int,
        code: ErrorCode,
    ) {
        assertEquals(status, result.response.status, result.body())
        val error = error(result)
        assertEquals(code, error.code)
        assertEquals(code.message, error.message)
        assertEquals(result.response.getHeader("X-Request-Id"), error.requestId)
    }

    private fun error(result: MvcResult): ErrorResponse =
        ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())

    private fun count(table: String): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!
}
