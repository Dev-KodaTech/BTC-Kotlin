package com.bitcoins.bootstrap.account

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.FieldError
import com.bitcoins.shared.contracts.LedgerEntryResponse
import com.bitcoins.shared.contracts.MovementType
import com.bitcoins.shared.contracts.PurchaseResponse
import com.bitcoins.shared.contracts.SaleResponse
import com.bitcoins.shared.contracts.StatementResponse
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Contrato HTTP de `GET /statement` (openapi.yaml; errors.md; spec.md US7; quickstart.md 5.4):
 * ordem, campos por tipo (data-model.md seção 2.5), período, paginação, erros e isolamento.
 */
class StatementApiTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var redis: StringRedisTemplate

    private val api by lazy { AccountApiClient(mockMvc) }

    /** "Hoje" no calendário de São Paulo, como o servidor o calcula (FR-048). */
    private val today: LocalDate get() = LocalDate.now(SAO_PAULO)

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        redis.keys("quote:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
    }

    /** Depósito, compra e venda parcial pela API; a venda gera um resgate e um reinvestimento. */
    private data class Cycle(
        val deposit: DepositResponse,
        val purchase: PurchaseResponse,
        val sale: SaleResponse,
        val result: MvcResult,
        val statement: StatementResponse,
    )

    private fun fullCycle(): Cycle {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val deposit = ApiJson.decodeFromString(DepositResponse.serializer(), api.deposit(ana, "1000.00").body())
        val purchase = ApiJson.decodeFromString(PurchaseResponse.serializer(), api.purchase(ana, "500.00").body())
        redis.keys("quote:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
        val sale = ApiJson.decodeFromString(SaleResponse.serializer(), api.sale(ana, "250.00").body())
        val result = api.statement(ana.token)
        assertEquals(200, result.response.status, result.body())
        val statement = ApiJson.decodeFromString(StatementResponse.serializer(), result.body())
        return Cycle(deposit, purchase, sale, result, statement)
    }

    @Test
    fun `cenario 3 - venda aparece como resgate e reinvestimento, mais recentes primeiro`() {
        val (_, _, sale, _, statement) = fullCycle()
        val redemption = sale.redemptions.single()
        val reinvestment = sale.reinvestment!!

        assertEquals(4, statement.items.size)
        val (reinvested, redeemed) = statement.items
        assertEquals(
            LedgerEntryResponse(
                id = reinvested.id,
                type = MovementType.REINVESTMENT,
                occurredAt = sale.occurredAt,
                operationId = sale.operationId,
                brlAmount = reinvestment.investedAmount,
                btcQuantity = reinvestment.btcQuantity,
                price = reinvestment.purchasePrice,
                investmentId = reinvestment.investmentId,
                sourceInvestmentId = reinvestment.sourceInvestmentId,
            ),
            reinvested,
        )
        assertEquals(
            LedgerEntryResponse(
                id = redeemed.id,
                type = MovementType.REDEMPTION,
                occurredAt = sale.occurredAt,
                operationId = sale.operationId,
                brlAmount = redemption.amount,
                btcQuantity = redemption.btcQuantity,
                price = sale.price,
                investmentId = redemption.investmentId,
                sourceInvestmentId = null,
            ),
            redeemed,
        )
    }

    @Test
    fun `cenario 3 - compra e deposito com os seus campos, nulos explicitos no deposito`() {
        val (deposit, purchase, _, result, statement) = fullCycle()
        val (bought, deposited) = statement.items.drop(2)

        assertEquals(
            LedgerEntryResponse(
                id = bought.id,
                type = MovementType.PURCHASE,
                occurredAt = purchase.occurredAt,
                operationId = purchase.operationId,
                brlAmount = purchase.investedAmount,
                btcQuantity = purchase.btcQuantity,
                price = purchase.price,
                investmentId = purchase.investmentId,
                sourceInvestmentId = null,
            ),
            bought,
        )
        assertEquals(
            LedgerEntryResponse(
                id = deposited.id,
                type = MovementType.DEPOSIT,
                occurredAt = deposit.occurredAt,
                operationId = deposit.operationId,
                brlAmount = "1000.00",
                btcQuantity = null,
                price = null,
                investmentId = null,
                sourceInvestmentId = null,
            ),
            deposited,
        )
        // explicitNulls: os campos ausentes no depósito vêm como null, não omitidos.
        val depositJson =
            ApiJson
                .parseToJsonElement(result.body())
                .jsonObject["items"]!!
                .jsonArray
                .last()
                .jsonObject
        listOf("btcQuantity", "price", "investmentId", "sourceInvestmentId").forEach {
            assertEquals(JsonNull, depositJson[it], it)
        }
        assertEquals(StatementShape(page = 0, size = 20, totalItems = 4, totalPages = 1), statement.shape())
    }

    @Test
    fun `cenario 1 - sem filtro mostra apenas os ultimos 90 dias civis de Sao Paulo`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val recent = insertDeposit(ana, today.minusDays(10).atTime(12, 0))
        val firstDay = insertDeposit(ana, today.minusDays(89).atStartOfDay())
        insertDeposit(ana, today.minusDays(90).atTime(23, 59, 59))
        insertDeposit(ana, today.minusDays(100).atTime(12, 0))

        assertEquals(listOf(recent, firstDay), ids(statement(ana)))
    }

    @Test
    fun `cenario 2 - intervalo customizado de 120 dias mostra tudo no intervalo, sem limite de 90 dias`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val recent = insertDeposit(ana, today.minusDays(10).atTime(12, 0))
        val old = insertDeposit(ana, today.minusDays(100).atTime(12, 0))
        val oldest = insertDeposit(ana, today.minusDays(120).atStartOfDay())
        insertDeposit(ana, today.minusDays(121).atTime(23, 59, 59))

        assertEquals(listOf(recent, old, oldest), ids(statement(ana, "from=${today.minusDays(120)}&to=$today")))
    }

    @Test
    fun `so com from vai ate hoje e so com to nao tem limite inferior`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val recent = insertDeposit(ana, today.minusDays(1).atTime(12, 0))
        val middle = insertDeposit(ana, today.minusDays(100).atTime(12, 0))
        val ancient = insertDeposit(ana, LocalDate.parse("2020-01-01").atTime(12, 0))

        assertEquals(listOf(recent, middle), ids(statement(ana, "from=${today.minusDays(150)}")))
        assertEquals(listOf(middle, ancient), ids(statement(ana, "to=${today.minusDays(50)}")))
        // Parâmetro vazio conta como ausente.
        assertEquals(listOf(recent), ids(statement(ana, "from=&to=")))
    }

    @Test
    fun `cenario 4 - pagina padrao de 20, demais paginas pelo indice e tamanho maximo de 100`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val all = (1..25).map { insertDeposit(ana, today.atStartOfDay().plusMinutes(it.toLong())) }.reversed()

        val first = statement(ana)
        val second = statement(ana, "page=1")
        val big = statement(ana, "size=100")
        val beyond = statement(ana, "page=9&size=10")

        assertEquals(all.take(20), ids(first))
        assertEquals(StatementShape(page = 0, size = 20, totalItems = 25, totalPages = 2), first.shape())
        assertEquals(all.drop(20), ids(second))
        assertEquals(StatementShape(page = 1, size = 20, totalItems = 25, totalPages = 2), second.shape())
        assertEquals(all, ids(big))
        assertEquals(StatementShape(page = 0, size = 100, totalItems = 25, totalPages = 1), big.shape())
        assertEquals(emptyList(), beyond.items)
        assertEquals(StatementShape(page = 9, size = 10, totalItems = 25, totalPages = 3), beyond.shape())
    }

    @Test
    fun `cenario 5 - data inicial posterior a final responde 400 INVALID_PERIOD`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        val result = api.statement(ana.token, "from=2026-12-31&to=2026-12-01")

        assertEquals(400, result.response.status)
        val error = error(result)
        assertEquals(ErrorCode.INVALID_PERIOD, error.code)
        assertEquals("A data inicial não pode ser posterior à data final.", error.message)
        assertEquals(emptyList(), error.fields)
    }

    @Test
    fun `parametros malformados respondem 400 VALIDATION_FAILED com o codigo de cada campo`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        val result = api.statement(ana.token, "size=101&page=-1&to=abc&from=2026-02-30")

        assertEquals(400, result.response.status, result.body())
        val error = error(result)
        assertEquals(ErrorCode.VALIDATION_FAILED, error.code)
        assertEquals(
            listOf(
                field("from", FieldErrorCode.INVALID_DATE),
                field("to", FieldErrorCode.INVALID_DATE),
                field("page", FieldErrorCode.INVALID_PAGE),
                field("size", FieldErrorCode.INVALID_PAGE_SIZE),
            ),
            error.fields,
        )
    }

    @Test
    fun `cada parametro malformado isolado devolve o seu codigo`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val cases =
            listOf(
                "from=07/12/2026" to field("from", FieldErrorCode.INVALID_DATE),
                "to=2026-13-01" to field("to", FieldErrorCode.INVALID_DATE),
                "page=abc" to field("page", FieldErrorCode.INVALID_PAGE),
                "page=" to field("page", FieldErrorCode.INVALID_PAGE),
                "size=0" to field("size", FieldErrorCode.INVALID_PAGE_SIZE),
                "size=1.5" to field("size", FieldErrorCode.INVALID_PAGE_SIZE),
            )

        cases.forEach { (query, expected) ->
            val result = api.statement(ana.token, query)
            assertEquals(400, result.response.status, query)
            assertEquals(listOf(expected), error(result).fields, query)
        }
    }

    @Test
    fun `cenario 6 - o cliente A nao ve nenhuma movimentacao do cliente B`() {
        val ana = api.registerAndLogin("ana@exemplo.com", "Ana Souza")
        val bia = api.registerAndLogin("bia@exemplo.com", "Bia Lima")
        val ofAna = insertDeposit(ana, today.atStartOfDay().plusHours(1))
        val ofBia = insertDeposit(bia, today.atStartOfDay().plusHours(2))

        assertEquals(listOf(ofAna), ids(statement(ana)))
        assertEquals(listOf(ofBia), ids(statement(bia)))
    }

    @Test
    fun `cliente sem movimentacoes recebe 200 com lista vazia`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        val statement = statement(ana)

        assertEquals(emptyList(), statement.items)
        assertEquals(StatementShape(page = 0, size = 20, totalItems = 0, totalPages = 0), statement.shape())
    }

    @Test
    fun `sem token valido responde 401 UNAUTHENTICATED`() {
        listOf(null, "invalido").forEach { token ->
            val result = api.statement(token)

            assertEquals(401, result.response.status)
            assertEquals(ErrorCode.UNAUTHENTICATED, error(result).code)
        }
    }

    private data class StatementShape(
        val page: Int,
        val size: Int,
        val totalItems: Long,
        val totalPages: Int,
    )

    private fun StatementResponse.shape() = StatementShape(page, size, totalItems, totalPages)

    private fun statement(
        customer: AuthenticatedCustomer,
        query: String = "",
    ): StatementResponse {
        val result = api.statement(customer.token, query)
        assertEquals(200, result.response.status, result.body())
        return ApiJson.decodeFromString(StatementResponse.serializer(), result.body())
    }

    private fun ids(statement: StatementResponse): List<UUID> = statement.items.map { UUID.fromString(it.id) }

    /** Grava um depósito de R$ 100,00 no instante civil [at] de São Paulo. */
    private fun insertDeposit(
        customer: AuthenticatedCustomer,
        at: java.time.LocalDateTime,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO ledger_entry (id, customer_id, operation_id, type, occurred_at, brl_amount)
            VALUES (?, ?, ?, 'DEPOSIT', ?, 100.00)
            """.trimIndent(),
            id,
            customer.id,
            UUID.randomUUID(),
            Timestamp.from(at.atZone(SAO_PAULO).toInstant()),
        )
        return id
    }

    private fun field(
        name: String,
        code: FieldErrorCode,
    ) = FieldError(name, code, code.message)

    private fun error(result: MvcResult): ErrorResponse =
        ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())

    /** Fonte simulada com preço de compra e de venda iguais a R$ 500.000,00. */
    private class TickerSource : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse =
            MockResponse
                .Builder()
                .addHeader("Content-Type", "application/json")
                .body(
                    """[{"pair":"BTC-BRL","high":"500000.00","low":"500000.00","vol":"1","last":"500000.00",""" +
                        """"buy":"500000.00","sell":"500000.00","open":"500000.00",""" +
                        """"date":${Instant.now().epochSecond}}]""",
                ).build()
    }

    companion object {
        private val SAO_PAULO: ZoneId = ZoneId.of("America/Sao_Paulo")

        private val server =
            MockWebServer().apply {
                dispatcher = TickerSource()
                start()
            }

        @JvmStatic
        @DynamicPropertySource
        fun quoteSource(registry: DynamicPropertyRegistry) {
            registry.add("bitcoins.quotation.source.base-url") { server.url("/").toString().trimEnd('/') }
        }
    }
}
