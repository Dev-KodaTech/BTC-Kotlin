package com.bitcoins.frontend.state.quotation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.state.UiMessages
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
 * Gráfico de linha do histórico. Cada segmento reúne pontos de marcas consecutivas; onde a coleta
 * falhou, a linha é interrompida e nada é desenhado no lugar (FR-045).
 */
data class QuoteChart(
    val segments: List<List<QuoteChartPoint>> = emptyList(),
    val spanMinutes: Int = 0,
    val minPrice: Double = 0.0,
    val maxPrice: Double = 0.0,
)

/**
 * Estado da tela de histórico. Em falha, os últimos pontos lidos são mantidos e [error] traz a
 * mensagem. [missingMarks] conta as marcas de 10 minutos sem ponto entre o primeiro e o último.
 */
data class QuoteHistoryUiState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val items: List<QuoteHistoryItem> = emptyList(),
    val chart: QuoteChart = QuoteChart(),
    val missingMarks: Int = 0,
    val error: String? = null,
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

    /** Aviso de lista parcial; `null` quando não falta nenhuma marca no período. */
    val gapDescription: String?
        get() =
            when (missingMarks) {
                0 -> null
                1 -> "1 marca sem coleta no período"
                else -> "$missingMarks marcas sem coleta no período"
            }
}

/**
 * Histórico de cotações (US9): pontos das últimas 24 horas em ordem cronológica, como a API os
 * devolve, para o gráfico e a tabela. As marcas ausentes não são preenchidas (FR-045, FR-046).
 */
class QuoteHistoryViewModel(
    private val api: QuotationApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(QuoteHistoryUiState())
    val state: StateFlow<QuoteHistoryUiState> = mutableState.asStateFlow()

    /** Só a resposta da última chamada atualiza a tela. */
    private var latestRequest = 0

    /** Lê o histórico; a tela pede cada vez que é exibida. */
    fun refresh() {
        val request = ++latestRequest
        mutableState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = api.history()
            if (request == latestRequest) mutableState.update { it.afterResponse(result) }
        }
    }

    private fun QuoteHistoryUiState.afterResponse(result: ApiResult<QuoteHistoryResponse>): QuoteHistoryUiState =
        when (result) {
            is ApiResult.Success -> {
                val points = result.value.points
                val marks = points.map { Instant.parse(it.markAt) }
                copy(
                    loading = false,
                    loaded = true,
                    items = points.map { it.toItem() },
                    chart = chartOf(points, marks),
                    missingMarks = missingMarks(marks),
                    error = null,
                )
            }

            is ApiResult.ApiFailure -> {
                copy(loading = false, error = result.error.message)
            }

            ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                copy(loading = false, error = UiMessages.transportFailure(result))
            }
        }

    private fun QuoteHistoryPointResponse.toItem(): QuoteHistoryItem =
        QuoteHistoryItem(
            markAt = runCatching { BrFormat.dateTime(Instant.parse(markAt)) }.getOrDefault(markAt),
            buyPrice = BrFormat.reais(buyPrice),
            sellPrice = BrFormat.reais(sellPrice),
        )

    private fun chartOf(
        points: List<QuoteHistoryPointResponse>,
        marks: List<Instant>,
    ): QuoteChart {
        val first = marks.firstOrNull() ?: return QuoteChart()
        val chartPoints =
            points.mapIndexed { index, point ->
                QuoteChartPoint(
                    minuteOffset = (marks[index] - first).inWholeMinutes.toInt(),
                    buyPrice = point.buyPrice.toDouble(),
                    sellPrice = point.sellPrice.toDouble(),
                )
            }
        val segments = mutableListOf<MutableList<QuoteChartPoint>>()
        chartPoints.forEach { point ->
            val current = segments.lastOrNull()
            if (current != null && point.minuteOffset - current.last().minuteOffset == MARK_MINUTES) {
                current += point
            } else {
                segments += mutableListOf(point)
            }
        }
        return QuoteChart(
            segments = segments,
            spanMinutes = chartPoints.last().minuteOffset,
            minPrice = chartPoints.minOf { minOf(it.buyPrice, it.sellPrice) },
            maxPrice = chartPoints.maxOf { maxOf(it.buyPrice, it.sellPrice) },
        )
    }

    private fun missingMarks(marks: List<Instant>): Int {
        if (marks.size < 2) return 0
        val expected = (marks.last() - marks.first()).inWholeMinutes / MARK_MINUTES + 1
        return (expected - marks.size).toInt().coerceAtLeast(0)
    }

    private companion object {
        const val MARK_MINUTES = 10
    }
}
