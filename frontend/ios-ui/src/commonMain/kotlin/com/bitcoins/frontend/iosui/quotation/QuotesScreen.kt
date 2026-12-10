package com.bitcoins.frontend.iosui.quotation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.components.DotChartData
import com.bitcoins.frontend.core.components.DotChartPoint
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.QuoteChartTimeRange
import com.bitcoins.frontend.core.components.QuoteDotChart
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.FreshnessNotice
import com.bitcoins.frontend.iosui.common.ListRow
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.state.AmountMath
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.platform.RefreshReason
import com.bitcoins.frontend.state.quotation.QuoteChart
import com.bitcoins.frontend.state.quotation.QuoteHistoryItem
import com.bitcoins.frontend.state.quotation.QuoteHistoryUiState
import com.bitcoins.frontend.state.quotation.QuoteHistoryViewModel
import kotlinx.coroutines.flow.Flow

/**
 * Cotações (US4 cenários 5 e 6), como no canvas de design: os dois preços da cotação mais recente,
 * o gráfico de pontos de `core` das últimas 24 horas com o máximo e o mínimo, a explicação da
 * diferença entre os preços e, abaixo, as últimas cotações, uma linha por ponto, para chegar a cada
 * ponto com o VoiceOver. O gráfico anuncia o resumo ([quoteChartSummary]). Uma coleta que falhou não vira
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
    val latest = state.items.lastOrNull()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "title") { TitleRow(latest, content) }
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
                latest?.let { item(key = "prices") { PriceCards(it, content) } }
                item(key = "chart") { ChartCard(state, content) }
                latest?.let { item(key = "spread") { SpreadCard(it, content) } }
                item(key = "list-title") {
                    Text(
                        QUOTE_LIST,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = content.semantics { heading() },
                    )
                }
                // Da mais recente para a mais antiga, como o extrato.
                val recentFirst = state.items.asReversed()
                itemsIndexed(recentFirst, key = { index, _ -> index }) { _, item -> QuoteCard(item, content) }
            }
        }
    }
}

/** O título e, à direita, a hora da cotação mais recente com o ícone de relógio. */
@Composable
private fun TitleRow(
    latest: QuoteHistoryItem?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            "Cotação do bitcoin",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        latest?.let {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    BitcoinsIcons.quoteHistory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(CLOCK.dp),
                )
                DateTimeText(
                    it.markAt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Os dois preços da cotação mais recente, um cartão cada. */
@Composable
private fun PriceCards(
    latest: QuoteHistoryItem,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BitcoinsCard(modifier = Modifier.weight(1f)) {
            ValueLine("Você paga para comprar") {
                CurrencyText(latest.sellPrice, style = MaterialTheme.typography.titleMedium)
            }
        }
        BitcoinsCard(modifier = Modifier.weight(1f)) {
            ValueLine("Você recebe ao vender") {
                CurrencyText(latest.buyPrice, style = MaterialTheme.typography.titleMedium)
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
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(LAST_24_HOURS, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            state.countDescription?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Máx", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CurrencyText(state.chart.maxPriceLabel, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            Text("Mín", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CurrencyText(state.chart.minPriceLabel, style = MaterialTheme.typography.bodySmall)
        }
        QuoteDotChart(
            data = state.chart.toDotChartData(),
            contentDescription = quoteChartSummary(state.items),
            timeRange = QuoteChartTimeRange(state.items.first().markAt, state.items.last().markAt),
        )
    }
}

/** Explica ao iniciante a diferença entre os dois preços, com o valor dela agora. */
@Composable
private fun SpreadCard(
    latest: QuoteHistoryItem,
    modifier: Modifier = Modifier,
) {
    val spread = AmountMath.differenceReais(latest.sellPrice, latest.buyPrice) ?: return
    BitcoinsCard(modifier = modifier) {
        Text(
            "Compra e venda têm preços diferentes. Essa diferença, de $spread agora, é a margem da corretora.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/**
 * Um ponto coletado, como linha de lista: a data e hora à esquerda e, à direita, o que se paga para
 * comprar e o que se recebe ao vender, cada um falado.
 */
@Composable
private fun QuoteCard(
    item: QuoteHistoryItem,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        ListRow(
            trailing = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CurrencyText(item.sellPrice, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "/",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    CurrencyText(item.buyPrice, style = MaterialTheme.typography.bodyMedium)
                }
            },
        ) {
            DateTimeText(item.markAt, style = MaterialTheme.typography.titleSmall)
        }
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

internal const val QUOTE_LIST = "Últimas cotações · paga / recebe"
private const val LAST_24_HOURS = "Últimas 24 horas"
private const val CLOCK = 16
private const val MAX_CONTENT_WIDTH = 720
