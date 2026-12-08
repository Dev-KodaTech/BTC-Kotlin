package com.bitcoins.bootstrap.trading

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.bitcoins.bootstrap.account.AuthenticatedCustomer
import com.bitcoins.bootstrap.account.body
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.DailyVolumeResponse
import com.bitcoins.shared.contracts.ErrorResponse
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
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Contrato HTTP de `GET /market/daily-volume` (openapi.yaml; errors.md; spec.md US8, cenários 1 a 5;
 * quickstart.md 5.4): soma de todos os clientes no dia civil de São Paulo, sem os reinvestimentos.
 */
class DailyVolumeApiTest : IntegrationTestBase() {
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

    @Test
    fun `cenario 1 - soma as compras e as vendas de clientes distintos no dia`() {
        val ana = api.registerAndLogin("ana@exemplo.com", "Ana Souza")
        val bia = api.registerAndLogin("bia@exemplo.com", "Bia Lima")
        val start = today.atStartOfDay()
        insertMovement(ana, "PURCHASE", "0.00100000", start.plusMinutes(1))
        insertMovement(bia, "PURCHASE", "0.00200000", start.plusMinutes(2))
        insertMovement(bia, "REDEMPTION", "0.00050000", start.plusMinutes(3))

        // Qualquer cliente autenticado vê o mesmo total da plataforma.
        listOf(ana, bia).forEach {
            assertEquals(DailyVolumeResponse(today.toString(), "0.00300000", "0.00050000"), volume(it))
        }
    }

    @Test
    fun `cenario 2 - o reinvestimento de uma venda parcial nao conta como compra`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        api.deposit(ana, "1000.00")
        // R$ 500,00 a R$ 500.000,00: 0,00100000 BTC.
        assertEquals(201, api.purchase(ana, "500.00").response.status)
        redis.keys("quote:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
        // Venda parcial: resgata 0,00050000 BTC e reinveste os outros 0,00050000 BTC.
        assertEquals(201, api.sale(ana, "250.00").response.status)

        assertEquals(DailyVolumeResponse(today.toString(), "0.00100000", "0.00050000"), volume(ana))
    }

    @Test
    fun `cenario 3 - operacoes de ontem as 23h59 nao contam, as de hoje a partir de 00h00 contam`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val midnight = today.atStartOfDay()
        insertMovement(ana, "PURCHASE", "0.00100000", midnight.minusSeconds(1))
        insertMovement(ana, "REDEMPTION", "0.00040000", midnight.minusMinutes(1))
        insertMovement(ana, "PURCHASE", "0.00020000", midnight)

        assertEquals(DailyVolumeResponse(today.toString(), "0.00020000", "0.00000000"), volume(ana))
    }

    @Test
    fun `cenario 4 - sem operacoes no dia, ambos os totais sao zero com 8 casas`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        // Depósito hoje: movimentação que não é bitcoin não entra no volume.
        api.deposit(ana, "100.00")

        assertEquals(DailyVolumeResponse(today.toString(), "0.00000000", "0.00000000"), volume(ana))
    }

    @Test
    fun `cenario 5 - sem token valido responde 401 UNAUTHENTICATED`() {
        listOf(null, "invalido").forEach { token ->
            val result = api.dailyVolume(token)

            assertEquals(401, result.response.status)
            assertEquals(
                ErrorCode.UNAUTHENTICATED,
                ApiJson.decodeFromString(ErrorResponse.serializer(), result.body()).code,
            )
        }
    }

    private fun volume(customer: AuthenticatedCustomer): DailyVolumeResponse {
        val result = api.dailyVolume(customer.token)
        assertEquals(200, result.response.status, result.body())
        return ApiJson.decodeFromString(DailyVolumeResponse.serializer(), result.body())
    }

    /**
     * Grava um lançamento de compra ou de resgate de [quantity] BTC no instante civil [at] de São
     * Paulo, com o investimento que a chave estrangeira exige.
     */
    private fun insertMovement(
        customer: AuthenticatedCustomer,
        type: String,
        quantity: String,
        at: LocalDateTime,
    ) {
        val occurredAt = Timestamp.from(at.atZone(SAO_PAULO).toInstant())
        val investmentId = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO investment (id, customer_id, purchased_at, invested_amount, purchase_price, quantity,
                status, origin, source_investment_id, created_at, liquidated_at)
            VALUES (?, ?, ?, 500.00, 500000.00, ?, 'OPEN', 'PURCHASE', NULL, now(), NULL)
            """.trimIndent(),
            investmentId,
            customer.id,
            occurredAt,
            BigDecimal(quantity),
        )
        jdbc.update(
            """
            INSERT INTO ledger_entry (id, customer_id, operation_id, type, occurred_at, brl_amount, btc_quantity,
                price, investment_id)
            VALUES (?, ?, ?, ?, ?, 500.00, ?, 500000.00, ?)
            """.trimIndent(),
            UUID.randomUUID(),
            customer.id,
            UUID.randomUUID(),
            type,
            occurredAt,
            BigDecimal(quantity),
            investmentId,
        )
    }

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
