package com.bitcoins.bootstrap.system

import com.bitcoins.bootstrap.account.AuthenticatedCustomer
import com.bitcoins.bootstrap.account.body
import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.PurchaseResponse
import com.bitcoins.shared.contracts.SaleResponse
import com.bitcoins.shared.contracts.StatementResponse
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SC-004: com dois clientes, nenhuma consulta ou operação de um devolve ou altera dados do outro, em
 * todas as rotas de contracts/openapi.yaml. O volume do dia é o único dado agregado (FR-010).
 */
class TenantIsolationTest : SystemTestBase() {
    private lateinit var ana: AuthenticatedCustomer
    private lateinit var bruno: AuthenticatedCustomer

    /** Identificadores e textos de Bruno que nunca podem aparecer numa resposta dada a Ana. */
    private val brunoMarks = mutableSetOf<String>()

    @BeforeTest
    fun twoCustomersWithHistory() {
        ana = api.registerAndLogin("ana@exemplo.com", name = "Ana Souza")
        bruno = api.registerAndLogin("bruno@exemplo.com", name = "Bruno Lima")

        activity(ana, deposit = "1000.00", purchase = "500.00", sale = "100.00")
        val brunoActivity = activity(bruno, deposit = "3000.00", purchase = "2000.00", sale = "700.00")

        brunoMarks += listOf(bruno.id.toString(), bruno.email, "Bruno Lima")
        brunoMarks += brunoActivity
        brunoMarks +=
            jdbc
                .queryForList(
                    "SELECT id FROM investment WHERE customer_id = ?",
                    UUID::class.java,
                    bruno.id,
                ).map { it.toString() }
        brunoMarks +=
            jdbc
                .queryForList(
                    "SELECT id FROM ledger_entry WHERE customer_id = ?",
                    UUID::class.java,
                    bruno.id,
                ).map { it.toString() }
    }

    @Test
    fun `consultas de Ana nunca devolvem dados de Bruno`() {
        val reads =
            mapOf(
                "GET /account/balance" to api.balance(ana.token),
                "GET /investments/position" to api.position(ana.token),
                "GET /statement" to api.statement(ana.token),
                "GET /statement com período" to api.statement(ana.token, "from=2000-01-01&to=2100-12-31&size=100"),
                "GET /statement página 1" to api.statement(ana.token, "page=1&size=1"),
                "GET /quotes/current" to api.currentQuote(ana.token),
                "GET /quotes/history" to authorized(get("/api/v1/quotes/history"), ana),
                "GET /market/daily-volume" to api.dailyVolume(ana.token),
            )

        reads.forEach { (route, result) ->
            assertEquals(200, result.response.status, "$route: ${result.body()}")
            assertNoneOf(brunoMarks, result, route)
        }
        assertEquals(BigDecimal("600.00"), balanceOf(ana))
        assertEquals(ownInvestmentIds(ana), positionIds(ana))
        assertEquals(ownOperationIds(ana), statementOperationIds(ana))
    }

    @Test
    fun `operacoes de Ana nunca alteram nem devolvem dados de Bruno`() {
        val before = snapshot(bruno)

        val writes =
            listOf(
                "POST /account/deposits" to api.deposit(ana, "50.00"),
                "POST /investments/purchases" to purchase(ana, "100.00"),
                // A venda de toda a posição de Ana não pode tocar nos investimentos de Bruno.
                "POST /investments/sales" to sale(ana, positionValue(ana)),
            )

        writes.forEach { (route, result) ->
            assertEquals(201, result.response.status, "$route: ${result.body()}")
            assertNoneOf(brunoMarks, result, route)
        }
        assertEquals(before, snapshot(bruno))
        assertTrue(positionIds(ana).isEmpty())
        assertFalse(positionIds(bruno).isEmpty())
    }

    @Test
    fun `a mesma Idempotency-Key em clientes diferentes gera operacoes independentes`() {
        val key = UUID.randomUUID().toString()
        val brunoDeposit = api.deposit(bruno, "10.00", key)
        val before = snapshot(bruno)

        val anaDeposit = api.deposit(ana, "20.00", key)
        val anaPurchase = purchase(ana, "30.00", key)

        assertEquals(201, brunoDeposit.response.status, brunoDeposit.body())
        assertEquals(201, anaDeposit.response.status, anaDeposit.body())
        assertEquals(null, anaDeposit.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertNoneOf(brunoMarks + operationIdOf(brunoDeposit), anaDeposit, "depósito de Ana")
        // Dentro do cliente a chave continua única: Ana não pode reaproveitá-la em outra rota.
        assertError(anaPurchase, 422, ErrorCode.IDEMPOTENCY_KEY_REUSED)
        assertEquals(BigDecimal("620.00"), balanceOf(ana))
        assertEquals(before, snapshot(bruno))
    }

    @Test
    fun `identificador de outro cliente na requisicao nao da acesso aos dados dele`() {
        val before = snapshot(bruno)
        val brunoId = bruno.id.toString()

        val attempts =
            mapOf(
                "saldo com customerId na query" to authorized(get("/api/v1/account/balance?customerId=$brunoId"), ana),
                "posição com customerId na query" to
                    authorized(get("/api/v1/investments/position?customerId=$brunoId"), ana),
                "extrato com customerId na query" to authorized(get("/api/v1/statement?customerId=$brunoId"), ana),
                "depósito com customerId no corpo" to
                    authorized(
                        post(
                            "/api/v1/account/deposits",
                        ).header(ApiHeaders.IDEMPOTENCY_KEY, UUID.randomUUID().toString()),
                        ana,
                        """{"amount":"10.00","customerId":"$brunoId"}""",
                    ),
                "venda com customerId no corpo" to
                    authorized(
                        post(
                            "/api/v1/investments/sales",
                        ).header(ApiHeaders.IDEMPOTENCY_KEY, UUID.randomUUID().toString()),
                        ana,
                        """{"amount":"10.00","customerId":"$brunoId"}""",
                    ),
            )

        attempts.forEach { (attempt, result) -> assertNoneOf(brunoMarks, result, attempt) }
        assertEquals(before, snapshot(bruno))
    }

    @Test
    fun `token ausente, invalido ou assinado com outra chave nunca chega aos dados de nenhum cliente`() {
        val forged = ana.token.dropLast(4) + "AAAA"
        val tokens = listOf(null, "invalido", forged)
        val before = snapshot(bruno)

        tokens.forEach { token ->
            val results =
                listOf(
                    api.balance(token),
                    api.position(token),
                    api.statement(token),
                    api.currentQuote(token),
                    api.dailyVolume(token),
                    api.deposit(token, """{"amount":"10.00"}"""),
                    api.purchase(token, """{"amount":"10.00"}"""),
                    api.sale(token, """{"amount":"10.00"}"""),
                )
            results.forEach { result ->
                assertError(result, 401, ErrorCode.UNAUTHENTICATED)
                assertNoneOf(brunoMarks, result, "token $token")
            }
        }
        assertEquals(before, snapshot(bruno))
    }

    @Test
    fun `cadastro e login nao revelam dados de outro cliente`() {
        val duplicate =
            mockMvc
                .perform(
                    post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""{"name":"Outra Pessoa","email":"Bruno@Exemplo.com","password":"senha-segura"}"""),
                ).andReturn()
        val wrongPassword =
            mockMvc
                .perform(
                    post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""{"email":"bruno@exemplo.com","password":"senha-errada"}"""),
                ).andReturn()

        assertError(duplicate, 409, ErrorCode.EMAIL_ALREADY_REGISTERED)
        assertError(wrongPassword, 401, ErrorCode.INVALID_CREDENTIALS)
        listOf(duplicate, wrongPassword).forEach { assertNoneOf(brunoMarks - bruno.email, it, "cadastro e login") }
    }

    @Test
    fun `o volume do dia e o unico dado agregado e e o mesmo para os dois clientes`() {
        val forAna = api.dailyVolume(ana.token).body()
        val forBruno = api.dailyVolume(bruno.token).body()

        assertEquals(forAna, forBruno)
        assertNoneOf(brunoMarks, api.dailyVolume(ana.token), "volume do dia")
    }

    /** Depósito, compra e venda pela API; devolve os `operationId` e `investmentId` gerados. */
    private fun activity(
        customer: AuthenticatedCustomer,
        deposit: String,
        purchase: String,
        sale: String,
    ): List<String> {
        val deposited = api.deposit(customer, deposit)
        assertEquals(201, deposited.response.status, deposited.body())
        val bought = ApiJson.decodeFromString(PurchaseResponse.serializer(), purchase(customer, purchase).body())
        val sold = ApiJson.decodeFromString(SaleResponse.serializer(), sale(customer, sale).body())
        return listOfNotNull(
            operationIdOf(deposited),
            bought.operationId,
            bought.investmentId,
            sold.operationId,
            sold.reinvestment?.investmentId,
        )
    }

    private fun purchase(
        customer: AuthenticatedCustomer,
        amount: String,
        key: String = UUID.randomUUID().toString(),
    ): MvcResult {
        releaseLiveSlot()
        return api.purchase(customer, amount, key)
    }

    private fun sale(
        customer: AuthenticatedCustomer,
        amount: String,
    ): MvcResult {
        releaseLiveSlot()
        return api.sale(customer, amount)
    }

    private fun operationIdOf(result: MvcResult): String =
        ApiJson
            .parseToJsonElement(result.body())
            .jsonObject
            .getValue("operationId")
            .jsonPrimitive
            .content

    private fun positionValue(customer: AuthenticatedCustomer): String =
        position(customer)
            .investments
            .sumOf { BigDecimal(it.currentGrossValue!!) }
            .toPlainString()

    private fun position(customer: AuthenticatedCustomer): PositionResponse =
        ApiJson.decodeFromString(PositionResponse.serializer(), api.position(customer.token).body())

    private fun positionIds(customer: AuthenticatedCustomer): Set<String> =
        position(customer)
            .investments
            .map {
                it.id
            }.toSet()

    private fun statementOperationIds(customer: AuthenticatedCustomer): Set<String> =
        ApiJson
            .decodeFromString(StatementResponse.serializer(), api.statement(customer.token, "size=100").body())
            .items
            .map { it.operationId }
            .toSet()

    private fun ownInvestmentIds(customer: AuthenticatedCustomer): Set<String> =
        jdbc
            .queryForList(
                "SELECT id FROM investment WHERE customer_id = ? AND status = 'OPEN'",
                UUID::class.java,
                customer.id,
            ).map { it.toString() }
            .toSet()

    private fun ownOperationIds(customer: AuthenticatedCustomer): Set<String> =
        jdbc
            .queryForList(
                "SELECT DISTINCT operation_id FROM ledger_entry WHERE customer_id = ?",
                UUID::class.java,
                customer.id,
            ).map { it.toString() }
            .toSet()

    /** Tudo o que a API mostra a [customer] e o que está gravado em nome dele. */
    private fun snapshot(customer: AuthenticatedCustomer): List<Any?> =
        listOf(
            api.balance(customer.token).body(),
            api.statement(customer.token, "size=100").body(),
            jdbc.queryForList(
                "SELECT id, status, quantity, invested_amount, liquidated_at FROM investment " +
                    "WHERE customer_id = ? ORDER BY id",
                customer.id,
            ),
            jdbc.queryForList(
                "SELECT customer_id, idempotency_key FROM idempotency_key " +
                    "WHERE customer_id = ? ORDER BY idempotency_key",
                customer.id,
            ),
            jdbc.queryForObject(
                "SELECT count(*) FROM outbox_event WHERE customer_id = ?",
                Int::class.java,
                customer.id,
            ),
        )

    private fun authorized(
        request: MockHttpServletRequestBuilder,
        customer: AuthenticatedCustomer,
        body: String? = null,
    ): MvcResult {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer ${customer.token}")
        body?.let { request.contentType(MediaType.APPLICATION_JSON).content(it) }
        return mockMvc.perform(request).andReturn()
    }

    private fun assertNoneOf(
        marks: Set<String>,
        result: MvcResult,
        label: String,
    ) {
        val body = result.body()
        val headers = result.response.headerNames.joinToString { "$it=${result.response.getHeaders(it)}" }
        marks.forEach { mark ->
            assertFalse(mark in body, "$label devolveu '$mark' de outro cliente: $body")
            assertFalse(mark in headers, "$label devolveu '$mark' de outro cliente nos cabeçalhos: $headers")
        }
    }
}
