package com.bitcoins.bootstrap.quotation

import com.bitcoins.application.quotation.CollectQuote
import com.bitcoins.application.quotation.CollectQuoteError
import com.bitcoins.application.quotation.CollectedQuote
import com.bitcoins.application.quotation.QuoteHistoryRepository
import com.bitcoins.application.quotation.QuoteProvider
import com.bitcoins.application.shared.Clock
import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.bitcoins.bootstrap.account.body
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.quotation.TenMinuteMark
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.scheduling.QuoteSchedulers
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.QuoteHistoryPointResponse
import com.bitcoins.shared.contracts.QuoteHistoryResponse
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Histórico de cotações de ponta a ponta (spec.md US9; FR-044 a FR-047; openapi.yaml
 * `GET /quotes/history`): coleta pelo portão com a fonte simulada, gravação no PostgreSQL com um
 * ponto por marca, expurgo de 90 dias e consulta das últimas 24 horas.
 */
class QuoteHistoryTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var redis: StringRedisTemplate

    @Autowired
    private lateinit var provider: QuoteProvider

    @Autowired
    private lateinit var history: QuoteHistoryRepository

    @Autowired
    private lateinit var schedulers: QuoteSchedulers

    @Autowired
    private lateinit var clock: Clock

    private val api by lazy { AccountApiClient(mockMvc) }
    private lateinit var token: String

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        jdbc.execute("TRUNCATE quote_history_point")
        clearQuoteKeys()
        token = api.registerAndLogin("ana@exemplo.com").token
    }

    @Test
    fun `duas coletas da mesma marca gravam um unico ponto, o da primeira (FR-044)`() {
        // 08h10min05s e 08h19min50s em São Paulo: mesma marca, a segunda coleta atrasada.
        enqueueTicker(buy = "263899.00", sell = "264100.00")
        enqueueTicker(buy = "270000.00", sell = "271000.00")

        val first = collectAt("2026-12-07T11:10:05Z")
        clearQuoteKeys()
        val second = collectAt("2026-12-07T11:19:50Z")

        assertTrue(assertIs<Outcome.Success<CollectedQuote>>(first).value.recorded)
        assertEquals(false, assertIs<Outcome.Success<CollectedQuote>>(second).value.recorded)
        val rows = jdbc.queryForList("SELECT mark_at, buy_price, sell_price FROM quote_history_point")
        assertEquals(1, rows.size)
        assertEquals(
            Instant.parse("2026-12-07T11:10:00Z"),
            (rows[0]["mark_at"] as Timestamp).toInstant(),
        )
        assertEquals(BigDecimal("263899.00"), rows[0]["buy_price"])
        assertEquals(BigDecimal("264100.00"), rows[0]["sell_price"])
    }

    @Test
    fun `falha da fonte nao grava ponto (FR-045)`() {
        source.enqueue(
            MockResponse
                .Builder()
                .code(500)
                .body("erro")
                .build(),
        )

        val result = collectAt("2026-12-07T11:20:00Z")

        assertEquals(Outcome.Failure(CollectQuoteError.QuoteUnavailable), result)
        assertEquals(0, countPoints())
    }

    @Test
    fun `o banco recusa ponto fora da marca de 10 minutos`() {
        assertFailsWith<DataIntegrityViolationException> {
            jdbc.update(
                "INSERT INTO quote_history_point (mark_at, buy_price, sell_price, quoted_at) VALUES (?, 1, 2, ?)",
                Timestamp.from(Instant.parse("2026-12-07T11:15:00Z")),
                Timestamp.from(Instant.parse("2026-12-07T11:15:00Z")),
            )
        }
    }

    @Test
    fun `o expurgo agendado remove so os pontos com mais de 90 dias (FR-047)`() {
        val now = clock.now()
        val old = store(now.minus(Duration.ofDays(91)))
        val recent = store(now.minus(Duration.ofDays(89)))
        val latest = store(now)

        schedulers.purgeExpired()

        assertEquals(listOf(recent, latest).map { it.instant }, storedMarks())
        assertTrue(old.instant !in storedMarks())
    }

    @Test
    fun `GET quotes history devolve as ultimas 24 horas em ordem cronologica, sem as marcas que faltaram`() {
        val now = clock.now()
        val latest = store(now, buy = "263899.00", sell = "264100.00")
        store(now.minus(Duration.ofHours(25)))
        val dayAgo = store(now.minus(Duration.ofHours(23)), buy = "250000.00", sell = "251000.00")
        val hourAgo = store(now.minus(Duration.ofHours(1)), buy = "260000.00", sell = "260500.00")

        val result = history(token)

        assertEquals(200, result.response.status, result.body())
        assertEquals(
            QuoteHistoryResponse(
                listOf(
                    QuoteHistoryPointResponse(iso(dayAgo), "250000.00", "251000.00"),
                    QuoteHistoryPointResponse(iso(hourAgo), "260000.00", "260500.00"),
                    QuoteHistoryPointResponse(iso(latest), "263899.00", "264100.00"),
                ),
            ),
            ApiJson.decodeFromString(QuoteHistoryResponse.serializer(), result.body()),
        )
    }

    @Test
    fun `sem pontos responde 200 com a lista vazia`() {
        val result = history(token)

        assertEquals(200, result.response.status, result.body())
        assertEquals(
            QuoteHistoryResponse(emptyList()),
            ApiJson.decodeFromString(QuoteHistoryResponse.serializer(), result.body()),
        )
    }

    @Test
    fun `sem token valido responde 401 UNAUTHENTICATED`() {
        listOf(null, "invalido").forEach { invalidToken ->
            val result = history(invalidToken)

            assertEquals(401, result.response.status)
            assertEquals(
                ErrorCode.UNAUTHENTICATED,
                ApiJson.decodeFromString(ErrorResponse.serializer(), result.body()).code,
            )
        }
    }

    private fun collectAt(at: String): Outcome<CollectedQuote, CollectQuoteError> =
        CollectQuote(provider, history, { Instant.parse(at) })()

    private fun store(
        at: Instant,
        buy: String = "263899.00",
        sell: String = "264100.00",
    ): TenMinuteMark {
        val mark = TenMinuteMark.containing(at)
        val quote = (Quote.of(price(buy), price(sell), mark.instant, mark.instant) as Outcome.Success).value
        history.saveIfAbsent(QuoteHistoryPoint.collected(quote, mark.instant))
        return mark
    }

    private fun storedMarks(): List<Instant> =
        jdbc.queryForList("SELECT mark_at FROM quote_history_point ORDER BY mark_at", Timestamp::class.java).map {
            it!!.toInstant()
        }

    private fun countPoints(): Int = jdbc.queryForObject("SELECT COUNT(*) FROM quote_history_point", Int::class.java)!!

    private fun clearQuoteKeys() {
        redis.keys("quote:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
    }

    private fun history(token: String?): MvcResult {
        val request = get("/api/v1/quotes/history")
        token?.let { request.header(HttpHeaders.AUTHORIZATION, "Bearer $it") }
        return mockMvc.perform(request).andReturn()
    }

    private fun enqueueTicker(
        buy: String,
        sell: String,
    ) {
        source.enqueue(
            MockResponse
                .Builder()
                .addHeader("Content-Type", "application/json")
                .body(
                    """[{"pair":"BTC-BRL","high":"$sell","low":"$buy","vol":"12.3","last":"$buy",""" +
                        """"buy":"$buy","sell":"$sell","open":"$buy","date":1796655092}]""",
                ).build(),
        )
    }

    private fun iso(mark: TenMinuteMark): String =
        mark.instant.atZone(SAO_PAULO).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value

    companion object {
        private val SAO_PAULO = ZoneId.of("America/Sao_Paulo")
        private val source = MockWebServer().apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun quoteSource(registry: DynamicPropertyRegistry) {
            registry.add("bitcoins.quotation.source.base-url") { source.url("/").toString().trimEnd('/') }
        }
    }
}
