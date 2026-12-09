package com.bitcoins.frontend.state.quotation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.cache.StaleCause
import com.bitcoins.frontend.state.cache.freshnessAfterFailure
import com.bitcoins.frontend.state.cache.staleCause
import com.bitcoins.frontend.state.formatDateTime
import com.bitcoins.shared.contracts.QuoteHistoryPointResponse
import com.bitcoins.shared.contracts.QuoteHistoryResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** Ponto do histórico como a tabela o mostra: marca e preços formatados em pt-BR (America/Sao_Paulo). */
data class QuoteHistoryItem(
    val markAt: String,
    val buyPrice: String,
    val sellPrice: String,
)

/**
 * Ponto do gráfico: [minuteOffset] é a distância, em minutos, do primeiro ponto. Os preços em
 * `Double` só servem para desenhar; o texto exibido vem de [QuoteHistoryItem], sem arredondamento.
 */
data class QuoteChartPoint(
    val minuteOffset: Int,
    val buyPrice: Double,
    val sellPrice: Double,
)

/**
 * Gráfico de pontos do histórico: os pontos na ordem devolvida pela API, cada um posicionado pela
 * distância da sua marca à primeira. Os pontos não são ligados por linha, e nenhum ponto é criado
 * para uma marca sem coleta (FR-045); a tabela mostra exatamente os pontos recebidos.
 * [minPriceLabel] e [maxPriceLabel] são o menor e o maior preço do período, já formatados.
 */
data class QuoteChart(
    val points: List<QuoteChartPoint> = emptyList(),
    val spanMinutes: Int = 0,
    val minPrice: Double = 0.0,
    val maxPrice: Double = 0.0,
    val minPriceLabel: String = "",
    val maxPriceLabel: String = "",
)

/**
 * Estado da tela de histórico. Em falha, inclusive resposta com ponto ilegível, os últimos pontos
 * lidos são mantidos e [error] traz a mensagem.
 */
data class QuoteHistoryUiState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val items: List<QuoteHistoryItem> = emptyList(),
    val chart: QuoteChart = QuoteChart(),
    val error: String? = null,
    val freshness: Freshness = Freshness.Fresh,
) {
    val empty: Boolean get() = loaded && items.isEmpty()

    /** `"3 pontos nas últimas 24 horas"`; `null` sem pontos. */
    val countDescription: String?
        get() =
            when (items.size) {
                0 -> null
                1 -> "1 ponto nas últimas 24 horas"
                else -> "${items.size} pontos nas últimas 24 horas"
            }
}

/**
 * Histórico de cotações (US9): pontos das últimas 24 horas em ordem cronológica, como a API os
 * devolve, para o gráfico e a tabela. As marcas ausentes não são preenchidas (FR-045, FR-046).
 *
 * O histórico lido é gravado em [cache] (chave `quoteHistory`); um novo ViewModel começa com ele e,
 * em falha de transporte ou do servidor, a tela o mantém marcado como possivelmente defasado
 * (specs/002-ios-app data-model.md §2.2 e §2.3).
 */
class QuoteHistoryViewModel(
    private val api: QuotationApi,
    private val cache: ReadCache,
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(
            cache.quoteHistory
                .get()
                ?.value
                ?.let { QuoteHistoryUiState().afterResponse(ApiResult.Success(it)) }
                ?: QuoteHistoryUiState(),
        )
    val state: StateFlow<QuoteHistoryUiState> = mutableState.asStateFlow()

    /** Só a resposta da última chamada atualiza a tela. */
    private var latestRequest = 0

    /** Lê o histórico; a tela pede cada vez que é exibida. */
    fun refresh() {
        val request = ++latestRequest
        mutableState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = api.history()
            if (request == latestRequest) mutableState.update { it.afterResponse(result, store = true) }
        }
    }

    /**
     * Estado depois da resposta. Só um histórico legível é gravado no cache ([store]); o ilegível
     * conta como resposta fora do contrato (plataforma indisponível).
     */
    private fun QuoteHistoryUiState.afterResponse(
        result: ApiResult<QuoteHistoryResponse>,
        store: Boolean = false,
    ): QuoteHistoryUiState =
        when (result) {
            is ApiResult.Success -> {
                val points = result.value.points
                val chart = chartOf(points)
                if (chart == null) {
                    copy(
                        loading = false,
                        error = UiMessages.UNEXPECTED_RESPONSE,
                        freshness = staleAfter(StaleCause.PLATFORM_UNAVAILABLE),
                    )
                } else {
                    if (store) cache.quoteHistory.put(result.value)
                    copy(
                        loading = false,
                        loaded = true,
                        items = points.map { it.toItem() },
                        chart = chart,
                        error = null,
                        freshness = Freshness.Fresh,
                    )
                }
            }

            is ApiResult.ApiFailure -> {
                copy(
                    loading = false,
                    error = UiMessages.queryFailure(result.error),
                    freshness = result.staleCause()?.let(::staleAfter) ?: freshness,
                )
            }

            is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                copy(
                    loading = false,
                    error = UiMessages.transportFailure(result),
                    freshness = result.staleCause()?.let(::staleAfter) ?: freshness,
                )
            }
        }

    /** Defasagem depois de uma falha: os pontos em cache, se houver, continuam na tela. */
    private fun staleAfter(cause: StaleCause): Freshness =
        freshnessAfterFailure(cache.quoteHistory.get()?.fetchedAt, cause)

    private fun QuoteHistoryPointResponse.toItem(): QuoteHistoryItem =
        QuoteHistoryItem(
            markAt = formatDateTime(markAt),
            buyPrice = BrFormat.reais(buyPrice),
            sellPrice = BrFormat.reais(sellPrice),
        )

    /** Gráfico dos pontos; `null` se algum deles não puder ser lido (marca ou preço fora do formato). */
    private fun chartOf(points: List<QuoteHistoryPointResponse>): QuoteChart? {
        val readings = points.map { it.read() }
        if (readings.any { it == null }) return null
        val chartPoints = readings.filterNotNull().let { read -> read.map { it.relativeTo(read.first()) } }
        // Os extremos são exibidos com o texto da API, sem passar pelo `Double` do desenho.
        val prices = points.flatMap { listOf(it.buyPrice, it.sellPrice) }
        return if (chartPoints.isEmpty()) {
            QuoteChart()
        } else {
            QuoteChart(
                points = chartPoints,
                spanMinutes = chartPoints.last().minuteOffset,
                minPrice = chartPoints.minOf { minOf(it.buyPrice, it.sellPrice) },
                maxPrice = chartPoints.maxOf { maxOf(it.buyPrice, it.sellPrice) },
                minPriceLabel = BrFormat.reais(prices.minBy { it.toDouble() }),
                maxPriceLabel = BrFormat.reais(prices.maxBy { it.toDouble() }),
            )
        }
    }

    private fun QuoteHistoryPointResponse.read(): Reading? {
        val mark = Instant.parseOrNull(markAt)
        val buy = buyPrice.toDoubleOrNull()
        val sell = sellPrice.toDoubleOrNull()
        return if (mark != null && buy != null && sell != null) Reading(mark, buy, sell) else null
    }

    /** Ponto lido da API, só para desenhar. */
    private data class Reading(
        val markAt: Instant,
        val buyPrice: Double,
        val sellPrice: Double,
    ) {
        fun relativeTo(first: Reading): QuoteChartPoint =
            QuoteChartPoint((markAt - first.markAt).inWholeMinutes.toInt(), buyPrice, sellPrice)
    }
}
