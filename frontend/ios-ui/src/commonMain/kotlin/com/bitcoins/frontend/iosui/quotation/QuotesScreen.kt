package com.bitcoins.frontend.iosui.quotation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.DotChartData
import com.bitcoins.frontend.core.components.DotChartPoint
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.QuoteChartTimeRange
import com.bitcoins.frontend.core.components.QuoteDotChart
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.FreshnessNotice
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.platform.RefreshReason
import com.bitcoins.frontend.state.quotation.QuoteChart
import com.bitcoins.frontend.state.quotation.QuoteHistoryItem
import com.bitcoins.frontend.state.quotation.QuoteHistoryUiState
import com.bitcoins.frontend.state.quotation.QuoteHistoryViewModel
import kotlinx.coroutines.flow.Flow

/**
 * Cotações (US4 cenários 5 e 6): os pontos das últimas 24 horas no gráfico de pontos de `core`, com
 * os dois preços, e abaixo a "Lista de cotações", um cartão por ponto, para chegar a cada ponto com
 * o VoiceOver. O gráfico anuncia o resumo ([quoteChartSummary]). Uma coleta que falhou não vira
 * ponto: aparece como lacuna no gráfico e não está na lista (FR-011). Atualiza ao entrar, ao puxar a
 * lista e a cada gatilho.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuotesScreen(
    viewModel: QuoteHistoryViewModel,
    refreshTriggers: Flow<RefreshReason>,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    RefreshOnTriggers(refreshTriggers, viewModel::refresh)
    PullToRefreshBox(
        isRefreshing = state.loading && state.loaded,
        onRefresh = viewModel::refresh,
        modifier = modifier.fillMaxSize(),
    ) {
        QuotesList(state)
    }
}

@Composable
private fun QuotesList(
    state: QuoteHistoryUiState,
    modifier: Modifier = Modifier,
) {
    val content = Modifier.widthIn(max = MAX_CONTENT_WIDTH.dp).fillMaxWidth()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "title") {
            Text(
                "Cotações",
                style = MaterialTheme.typography.headlineMedium,
                modifier = content.semantics { heading() },
            )
        }
        item(key = "freshness") { FreshnessNotice(state.freshness, content) }
        UiMessages.errorBesides(state.error, state.freshness)?.let { error ->
            item(key = "error") { ErrorNotice(error, modifier = content) }
        }
        when {
            state.loading && !state.loaded -> {
                item(key = "loading") { LoadingState(content) }
            }

            state.empty -> {
                item(key = "empty") { BitcoinsCard(modifier = content) { Text(NO_POINTS) } }
            }

            state.loaded -> {
                item(key = "chart") { ChartCard(state, content) }
                item(key = "list-title") {
                    Text(
                        QUOTE_LIST,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = content.semantics { heading() },
                    )
                }
                itemsIndexed(state.items, key = { index, _ -> index }) { _, item -> QuoteCard(item, content) }
            }
        }
    }
}

@Composable
private fun ChartCard(
    state: QuoteHistoryUiState,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        state.countDescription?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        QuoteDotChart(
            data = state.chart.toDotChartData(),
            contentDescription = quoteChartSummary(state.items),
            timeRange = QuoteChartTimeRange(state.items.first().markAt, state.items.last().markAt),
        )
    }
}

/** Um ponto coletado: a data e hora e os dois preços, cada um falado. */
@Composable
private fun QuoteCard(
    item: QuoteHistoryItem,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        DateTimeText(item.markAt, style = MaterialTheme.typography.titleSmall)
        ValueLine("Compra") { CurrencyText(item.buyPrice) }
        ValueLine("Venda") { CurrencyText(item.sellPrice) }
    }
}

/** O gráfico do histórico no tipo de entrada do gráfico de `core`, que não conhece `state` (espelho do de `ui`). */
internal fun QuoteChart.toDotChartData(): DotChartData =
    DotChartData(
        points = points.map { DotChartPoint(it.minuteOffset, it.buyPrice, it.sellPrice) },
        spanMinutes = spanMinutes,
        minValue = minPrice,
        maxValue = maxPrice,
        minLabel = minPriceLabel,
        maxLabel = maxPriceLabel,
    )

internal const val QUOTE_LIST = "Lista de cotações"
private const val MAX_CONTENT_WIDTH = 720
