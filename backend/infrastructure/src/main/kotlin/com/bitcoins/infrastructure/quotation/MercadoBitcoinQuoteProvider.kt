package com.bitcoins.infrastructure.quotation

import com.bitcoins.application.shared.Clock
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.http.HttpClient
import java.time.Duration
import java.time.Instant

/**
 * Adaptador de `GET /tickers?symbols=BTC-BRL` do Mercado Bitcoin (API v4; research.md R-12).
 *
 * Toda falha vira valor, nunca exceção: tempo esgotado, falha de rede, status diferente de 200,
 * corpo que não é a lista esperada, par diferente de `BTC-BRL`, preço não numérico, zero ou
 * negativo e `buy > sell`. 403 e 429 são [QuoteSourceFailure.Blocked]; o resto,
 * [QuoteSourceFailure.Unavailable]. Não implementa a porta `QuoteProvider`: os casos de uso só
 * chegam à fonte pelo [LiveQuoteGate], que converte toda falha em `QuoteUnavailable`.
 *
 * `buy` é o preço pelo qual a fonte compra e `sell` o preço pelo qual ela vende; os dois são
 * convertidos para 2 casas, arredondando para baixo (FR-049).
 */
class MercadoBitcoinQuoteProvider(
    settings: Settings,
    private val clock: Clock,
) : QuoteSource {
    /** Configuração da fonte; tempos padrão de research.md R-16 D-11. */
    data class Settings(
        val baseUrl: String,
        val userAgent: String = "",
        val connectTimeout: Duration = Duration.ofSeconds(1),
        val readTimeout: Duration = Duration.ofSeconds(2),
    )

    private val logger = LoggerFactory.getLogger(javaClass)

    private val restClient: RestClient =
        RestClient
            .builder()
            .baseUrl(settings.baseUrl)
            .requestFactory(
                JdkClientHttpRequestFactory(
                    HttpClient
                        .newBuilder()
                        .version(HttpClient.Version.HTTP_1_1)
                        .connectTimeout(settings.connectTimeout)
                        .build(),
                ).apply { setReadTimeout(settings.readTimeout) },
            )
            // Sem User-Agent aceito, o Cloudflare na frente da fonte responde 403 com HTML.
            .defaultHeader(HttpHeaders.USER_AGENT, settings.userAgent.ifBlank { DEFAULT_USER_AGENT })
            .build()

    override fun fetch(): Outcome<Quote, QuoteSourceFailure> {
        val response =
            try {
                restClient
                    .get()
                    .uri(TICKERS_PATH, PAIR)
                    .exchange { _, response ->
                        RawResponse(
                            response.statusCode.value(),
                            response.body.readNBytes(MAX_BODY_BYTES).decodeToString(),
                        )
                    }
            } catch (exception: RestClientException) {
                logger.warn("Fonte de cotação não respondeu: {}", exception.message)
                return Outcome.Failure(QuoteSourceFailure.Unavailable)
            }
        val receivedAt = clock.now()
        return when (response.status) {
            HTTP_OK -> {
                parse(response.body, receivedAt)
            }

            HTTP_FORBIDDEN, HTTP_TOO_MANY_REQUESTS -> {
                logger.warn("Fonte de cotação recusou a chamada com status {}", response.status)
                Outcome.Failure(QuoteSourceFailure.Blocked)
            }

            else -> {
                logger.warn("Fonte de cotação respondeu com status {}", response.status)
                Outcome.Failure(QuoteSourceFailure.Unavailable)
            }
        }
    }

    private fun parse(
        body: String,
        receivedAt: Instant,
    ): Outcome<Quote, QuoteSourceFailure> {
        val ticker = firstTicker(body)
        val buy = price(ticker?.text("buy"))
        val sell = price(ticker?.text("sell"))
        val quotedAt = ticker?.let { quotedAt(it["date"], receivedAt) }
        val quote =
            if (buy != null && sell != null && quotedAt != null) {
                (Quote.of(buy, sell, quotedAt, receivedAt) as? Outcome.Success)?.value
            } else {
                null
            }
        return when {
            ticker == null -> invalid("corpo não é a lista de tickers")
            ticker.text("pair") != PAIR -> invalid("par diferente de $PAIR")
            buy == null -> invalid("preço de compra inválido")
            sell == null -> invalid("preço de venda inválido")
            quotedAt == null -> invalid("data inválida")
            quote == null -> invalid("preço de compra maior que o de venda")
            else -> Outcome.Success(quote)
        }
    }

    private fun firstTicker(body: String): JsonObject? =
        try {
            (Json.parseToJsonElement(body) as? JsonArray)?.firstOrNull() as? JsonObject
        } catch (_: SerializationException) {
            null
        }

    private fun invalid(reason: String): Outcome<Quote, QuoteSourceFailure> {
        logger.warn("Resposta inválida da fonte de cotação: {}", reason)
        return Outcome.Failure(QuoteSourceFailure.Unavailable)
    }

    private fun JsonObject.text(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content

    private fun price(text: String?): BitcoinPrice? {
        val value = text?.toBigDecimalOrNull() ?: return null
        return (BitcoinPrice.of(value.setScale(BitcoinPrice.SCALE, RoundingMode.DOWN)) as? Outcome.Success)?.value
    }

    /**
     * `date` é documentado em nanossegundos, mas chega em segundos (research.md R-12): 16 dígitos ou
     * mais é tratado como nanossegundos. Sem `date`, vale o instante do recebimento (spec, Assumptions).
     */
    private fun quotedAt(
        element: JsonElement?,
        receivedAt: Instant,
    ): Instant? {
        val digits = (element as? JsonPrimitive)?.content
        val value = digits?.toLongOrNull()?.takeIf { it > 0 }
        return when {
            element == null || element is JsonNull -> receivedAt
            digits == null || value == null -> null
            digits.length >= NANOS_DIGITS -> Instant.ofEpochSecond(value / NANOS_PER_SECOND, value % NANOS_PER_SECOND)
            else -> Instant.ofEpochSecond(value)
        }
    }

    private class RawResponse(
        val status: Int,
        val body: String,
    )

    private companion object {
        const val PAIR = "BTC-BRL"
        const val TICKERS_PATH = "/tickers?symbols={symbols}"
        const val DEFAULT_USER_AGENT = "bitcoins-backend/0.1 (Java-http-client)"
        const val MAX_BODY_BYTES = 64 * 1024
        const val HTTP_OK = 200
        const val HTTP_FORBIDDEN = 403
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val NANOS_DIGITS = 16
        const val NANOS_PER_SECOND = 1_000_000_000L
    }
}

private fun String.toBigDecimalOrNull(): BigDecimal? =
    try {
        BigDecimal(this)
    } catch (_: NumberFormatException) {
        null
    }
