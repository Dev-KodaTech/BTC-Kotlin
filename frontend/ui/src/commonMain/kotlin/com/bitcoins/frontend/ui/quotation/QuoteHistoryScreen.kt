package com.bitcoins.frontend.ui.quotation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.DotChartData
import com.bitcoins.frontend.core.components.DotChartPoint
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LabeledValue
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.QuoteChartTimeRange
import com.bitcoins.frontend.core.components.QuoteDotChart
import com.bitcoins.frontend.core.theme.BitcoinsAccents
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.quotation.QuoteChart
import com.bitcoins.frontend.state.quotation.QuoteHistoryItem
import com.bitcoins.frontend.state.quotation.QuoteHistoryUiState
import com.bitcoins.frontend.state.quotation.QuoteHistoryViewModel
import com.bitcoins.frontend.ui.PageLayout
import com.bitcoins.frontend.ui.TableCell

/**
 * Tela de histórico de cotações (US9, cenário 5): os pontos das últimas 24 horas em gráfico de
 * pontos e em tabela, cada um com data, hora, preço de compra e preço de venda, e ao lado do gráfico
 * a cotação mais recente. Só os pontos coletados aparecem, cada um na sua posição no tempo. Os pontos
 * não são ligados por linha: uma linha entre pontos separados por uma coleta ausente sugeriria um
 * valor numa marca que não foi coletada (US9/AC3, FR-045), e a API devolve só os pontos coletados,
 * sem a sequência de marcas que permitiria segmentá-la sem refazer na tela a regra de coleta.
 */
@Composable
fun QuoteHistoryScreen(
    viewModel: QuoteHistoryViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    QuoteHistoryContent(state = state, modifier = modifier)
}

@Composable
private fun QuoteHistoryContent(
    state: QuoteHistoryUiState,
    modifier: Modifier = Modifier,
) {
    PageLayout(title = "Histórico de cotações", modifier = modifier, subtitle = state.countDescription) { wide ->
        state.error?.let { ErrorNotice(it) }
        when {
            state.loading && !state.loaded -> {
                LoadingState()
            }

            state.empty -> {
                EmptyHistory()
            }

            state.items.isNotEmpty() -> {
                val latest = state.items.last()
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
                        ChartCard(state = state, modifier = Modifier.weight(1f))
                        LatestQuoteCard(item = latest, modifier = Modifier.width(LATEST_CARD_WIDTH.dp))
                    }
                } else {
                    LatestQuoteCard(item = latest)
                    ChartCard(state = state)
                }
                PointsTable(state.items)
            }
        }
    }
}

@Composable
private fun EmptyHistory(modifier: Modifier = Modifier) {
    BitcoinsCard(modifier = modifier) {
        Text("Nenhuma cotação coletada nas últimas 24 horas.", style = MaterialTheme.typography.titleMedium)
        Text(
            "A cotação é coletada a cada 10 minutos (hh:00, hh:10, hh:20...).",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Cartão com o gráfico de pontos dos dois preços ao longo das 24 horas, com os extremos rotulados. */
@Composable
private fun ChartCard(
    state: QuoteHistoryUiState,
    modifier: Modifier = Modifier,
) {
    val chart: QuoteChart = state.chart
    BitcoinsCard(modifier = modifier) {
        Text("Variação nas últimas 24 horas", style = MaterialTheme.typography.titleMedium)
        QuoteDotChart(
            data = chart.toDotChartData(),
            contentDescription = CHART_DESCRIPTION,
            height = CHART_HEIGHT.dp,
            timeRange = QuoteChartTimeRange(start = state.items.first().markAt, end = state.items.last().markAt),
        )
    }
}

/** O ponto mais recente do período, em destaque: os dois preços e a marca da coleta. */
@Composable
private fun LatestQuoteCard(
    item: QuoteHistoryItem,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier, highlighted = true) {
        Text("Cotação mais recente", style = MaterialTheme.typography.labelLarge)
        Column(modifier = Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LatestPrice(label = "Compra", price = item.buyPrice)
            LatestPrice(label = "Venda", price = item.sellPrice)
        }
        Text("Coletada em ${item.markAt}", style = MaterialTheme.typography.bodySmall.tabular())
    }
}

@Composable
private fun LatestPrice(
    label: String,
    price: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(price, style = MaterialTheme.typography.headlineSmall.tabular())
    }
}

/** Tabela dos pontos, em ordem cronológica: data e hora, preço de compra e preço de venda. */
@Composable
private fun PointsTable(
    items: List<QuoteHistoryItem>,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Text("Pontos coletados", style = MaterialTheme.typography.titleMedium)
        PointRow(markAt = "Data e hora", buyPrice = "Compra", sellPrice = "Venda", header = true)
        items.forEach { item ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PointRow(markAt = item.markAt, buyPrice = item.buyPrice, sellPrice = item.sellPrice)
        }
    }
}

@Composable
private fun PointRow(
    markAt: String,
    buyPrice: String,
    sellPrice: String,
    modifier: Modifier = Modifier,
    header: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium.tabular()
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = ROW_MIN_HEIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TableCell(markAt, weight = 1f, style = style, alignEnd = false, color = scheme.onSurfaceVariant)
        TableCell(buyPrice, weight = 1f, style = style, color = if (header) scheme.primary else scheme.onSurface)
        TableCell(
            sellPrice,
            weight = 1f,
            style = style,
            color = if (header) BitcoinsAccents.sell else scheme.onSurface,
        )
    }
}

private const val CHART_HEIGHT = 260
private const val LATEST_CARD_WIDTH = 280
private const val ROW_MIN_HEIGHT = 36

/** O que o leitor de tela anuncia no desenho do gráfico; a tabela ao lado traz cada ponto. */
internal const val CHART_DESCRIPTION = "Gráfico de pontos dos preços de compra e de venda coletados"

/** O gráfico do histórico no tipo de entrada do gráfico de `core`, que não conhece `state`. */
internal fun QuoteChart.toDotChartData(): DotChartData =
    DotChartData(
        points = points.map { DotChartPoint(it.minuteOffset, it.buyPrice, it.sellPrice) },
        spanMinutes = spanMinutes,
        minValue = minPrice,
        maxValue = maxPrice,
        minLabel = minPriceLabel,
        maxLabel = maxPriceLabel,
    )
