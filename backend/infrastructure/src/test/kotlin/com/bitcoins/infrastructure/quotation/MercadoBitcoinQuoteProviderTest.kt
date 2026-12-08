package com.bitcoins.infrastructure.quotation

import com.bitcoins.application.shared.Clock
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.Outcome
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Adaptador da fonte contra um servidor simulado (research.md R-12, R-15). */
class MercadoBitcoinQuoteProviderTest {
    private val server = MockWebServer()
    private val receivedAt = Instant.parse("2026-12-07T17:30:00Z")
    private val clock = Clock { receivedAt }

    @BeforeTest
    fun start() {
        server.start()
    }

    @AfterTest
    fun stop() {
        server.close()
    }

    @Test
    fun `resposta valida vira cotacao com buy, sell, data da fonte e instante do recebimento`() {
        enqueueJson(ticker())

        val quote = assertSuccess(provider().fetch())

        assertEquals("263899.00", quote.buyPrice.toPlainString())
        assertEquals("264100.00", quote.sellPrice.toPlainString())
        assertEquals(Instant.ofEpochSecond(SOURCE_DATE), quote.quotedAt)
        assertEquals(receivedAt, quote.receivedAt)
        val request = server.takeRequest(1, TimeUnit.SECONDS)!!
        assertEquals("GET", request.method)
        assertEquals("/tickers?symbols=BTC-BRL", request.target)
    }

    @Test
    fun `envia o User-Agent configurado`() {
        enqueueJson(ticker())

        provider(userAgent = "bitcoins-teste/1.0").fetch()

        assertEquals("bitcoins-teste/1.0", server.takeRequest(1, TimeUnit.SECONDS)!!.headers["User-Agent"])
    }

    @Test
    fun `sem User-Agent configurado envia um padrao aceito pela fonte`() {
        enqueueJson(ticker())

        provider(userAgent = " ").fetch()

        val userAgent = server.takeRequest(1, TimeUnit.SECONDS)!!.headers["User-Agent"].orEmpty()
        assertTrue(userAgent.startsWith("bitcoins-backend"), userAgent)
    }

    @Test
    fun `resposta lenta estoura o tempo maximo e vira indisponivel`() {
        server.enqueue(
            MockResponse
                .Builder()
                .body("[${ticker()}]")
                .headersDelay(2, TimeUnit.SECONDS)
                .build(),
        )
        val started = System.nanoTime()

        val result = provider(readTimeout = Duration.ofMillis(300)).fetch()

        assertEquals(Outcome.Failure(QuoteSourceFailure.Unavailable), result)
        assertTrue(Duration.ofNanos(System.nanoTime() - started) < Duration.ofMillis(1500))
    }

    @Test
    fun `fonte fora do ar vira indisponivel`() {
        val settings = MercadoBitcoinQuoteProvider.Settings(baseUrl = server.url("/").toString().trimEnd('/'))
        server.close()

        val result = MercadoBitcoinQuoteProvider(settings, clock).fetch()

        assertEquals(Outcome.Failure(QuoteSourceFailure.Unavailable), result)
    }

    @Test
    fun `corpo malformado vira indisponivel`() {
        listOf("isto não é json", """{"pair":"BTC-BRL"}""", "[]", "[1]").forEach { body ->
            enqueueBody(body)

            assertEquals(Outcome.Failure(QuoteSourceFailure.Unavailable), provider().fetch(), body)
        }
    }

    @Test
    fun `403 com pagina HTML vira bloqueio`() {
        server.enqueue(
            MockResponse
                .Builder()
                .code(403)
                .addHeader("Content-Type", "text/html")
                .body("<html><body>Attention Required! | Cloudflare</body></html>")
                .build(),
        )

        assertEquals(Outcome.Failure(QuoteSourceFailure.Blocked), provider().fetch())
    }

    @Test
    fun `429 vira bloqueio`() {
        server.enqueue(
            MockResponse
                .Builder()
                .code(429)
                .body("""{"code":"REQUEST_RATE_EXCEEDED"}""")
                .build(),
        )

        assertEquals(Outcome.Failure(QuoteSourceFailure.Blocked), provider().fetch())
    }

    @Test
    fun `outros status viram indisponivel`() {
        server.enqueue(
            MockResponse
                .Builder()
                .code(500)
                .body("erro")
                .build(),
        )

        assertEquals(Outcome.Failure(QuoteSourceFailure.Unavailable), provider().fetch())
    }

    @Test
    fun `preco zero, negativo ou nao numerico vira indisponivel`() {
        listOf(
            ticker(buy = "0.00000000"),
            ticker(sell = "0.00400000"),
            ticker(buy = "-1.00000000"),
            ticker(sell = "abc"),
            ticker(buy = null),
        ).forEach { json ->
            enqueueJson(json)

            assertEquals(Outcome.Failure(QuoteSourceFailure.Unavailable), provider().fetch(), json)
        }
    }

    @Test
    fun `preco de compra maior que o de venda vira indisponivel`() {
        enqueueJson(ticker(buy = "264100.01000000", sell = "264100.00000000"))

        assertEquals(Outcome.Failure(QuoteSourceFailure.Unavailable), provider().fetch())
    }

    @Test
    fun `buy maior que sell nos valores crus vira indisponivel mesmo que o corte os iguale`() {
        enqueueJson(ticker(buy = "100.00900000", sell = "100.00100000"))

        assertEquals(Outcome.Failure(QuoteSourceFailure.Unavailable), provider().fetch())
    }

    @Test
    fun `par diferente de BTC-BRL vira indisponivel`() {
        enqueueJson(ticker(pair = "ETH-BRL"))

        assertEquals(Outcome.Failure(QuoteSourceFailure.Unavailable), provider().fetch())
    }

    @Test
    fun `date em segundos e em nanossegundos indicam o mesmo instante`() {
        enqueueJson(ticker(date = "$SOURCE_DATE"))
        enqueueJson(ticker(date = "${SOURCE_DATE}000000000"))

        assertEquals(Instant.ofEpochSecond(SOURCE_DATE), assertSuccess(provider().fetch()).quotedAt)
        assertEquals(Instant.ofEpochSecond(SOURCE_DATE), assertSuccess(provider().fetch()).quotedAt)
    }

    @Test
    fun `sem date vale o instante do recebimento`() {
        enqueueJson(ticker(date = null))

        assertEquals(receivedAt, assertSuccess(provider().fetch()).quotedAt)
    }

    @Test
    fun `precos com mais de 2 casas sao arredondados para baixo (FR-049)`() {
        enqueueJson(ticker(buy = "263899.99999999", sell = "264100.00900000"))

        val quote = assertSuccess(provider().fetch())

        assertEquals("263899.99", quote.buyPrice.toPlainString())
        assertEquals("264100.00", quote.sellPrice.toPlainString())
    }

    private fun provider(
        userAgent: String = "bitcoins-teste",
        readTimeout: Duration = Duration.ofSeconds(2),
    ): MercadoBitcoinQuoteProvider =
        MercadoBitcoinQuoteProvider(
            MercadoBitcoinQuoteProvider.Settings(
                baseUrl = server.url("/").toString().trimEnd('/'),
                userAgent = userAgent,
                readTimeout = readTimeout,
            ),
            clock,
        )

    private fun enqueueJson(ticker: String) = enqueueBody("[$ticker]")

    private fun enqueueBody(body: String) {
        server.enqueue(
            MockResponse
                .Builder()
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build(),
        )
    }

    private fun assertSuccess(result: Outcome<Quote, QuoteSourceFailure>): Quote =
        assertIs<Outcome.Success<Quote>>(result).value

    private companion object {
        const val SOURCE_DATE = 1796655092L

        fun ticker(
            pair: String = "BTC-BRL",
            buy: String? = "263899.00000000",
            sell: String? = "264100.00000000",
            date: String? = "$SOURCE_DATE",
        ): String {
            val fields =
                listOfNotNull(
                    """"pair":"$pair"""",
                    """"high":"265000.00000000"""",
                    """"low":"260000.00000000"""",
                    """"vol":"12.34567890"""",
                    """"last":"264000.00000000"""",
                    buy?.let { """"buy":"$it"""" },
                    sell?.let { """"sell":"$it"""" },
                    """"open":"262000.00000000"""",
                    date?.let { """"date":$it""" },
                )
            return fields.joinToString(",", prefix = "{", postfix = "}")
        }
    }
}
