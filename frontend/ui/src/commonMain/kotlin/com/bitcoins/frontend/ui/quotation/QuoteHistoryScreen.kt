package com.bitcoins.frontend.ui.quotation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.quotation.QuoteChart
import com.bitcoins.frontend.state.quotation.QuoteChartPoint
import com.bitcoins.frontend.state.quotation.QuoteHistoryItem
import com.bitcoins.frontend.state.quotation.QuoteHistoryViewModel
import com.bitcoins.frontend.ui.FormColumn

/**
 * Tela de histórico de cotações (US9, cenário 5): os pontos das últimas 24 horas em gráfico de
 * linha e em tabela, cada um com data, hora, preço de compra e preço de venda. Marcas sem coleta
 * interrompem a linha e não aparecem na tabela.
 */
@Composable
fun QuoteHistoryScreen(
    viewModel: QuoteHistoryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    FormColumn(modifier) {
        Text("Histórico de cotações", style = MaterialTheme.typography.headlineSmall)
        state.error?.let { ErrorNotice(it) }
        state.countDescription?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.gapDescription?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            state.loading && !state.loaded -> {
                LoadingState()
            }

            state.empty -> {
                EmptyHistory()
            }

            state.items.isNotEmpty() -> {
                ChartCard(state.chart)
                PointsTable(state.items)
            }
        }
        TextButton(onClick = onBack) { Text("Voltar ao início") }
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

/** Gráfico de linha dos dois preços ao longo das 24 horas, com legenda. */
@Composable
private fun ChartCard(
    chart: QuoteChart,
    modifier: Modifier = Modifier,
) {
    val buyColor = MaterialTheme.colorScheme.primary
    val sellColor = SELL_COLOR
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    BitcoinsCard(modifier = modifier) {
        Text("Variação nas últimas 24 horas", style = MaterialTheme.typography.titleMedium)
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(CHART_HEIGHT.dp)
                    .semantics { contentDescription = "Gráfico de linha dos preços de compra e de venda" },
        ) {
            drawGrid(gridColor)
            chart.segments.forEach { segment ->
                drawSeries(segment, chart, buyColor) { it.buyPrice }
                drawSeries(segment, chart, sellColor) { it.sellPrice }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendEntry("Compra (fonte compra)", buyColor)
            LegendEntry("Venda (fonte vende)", sellColor)
        }
    }
}

@Composable
private fun LegendEntry(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(LEGEND_SWATCH.dp)) { drawCircle(color) }
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

private fun DrawScope.drawGrid(color: Color) {
    repeat(GRID_LINES + 1) { index ->
        val y = size.height * index / GRID_LINES
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }
}

/** Uma linha por segmento de marcas consecutivas; segmento de um só ponto vira um ponto. */
private fun DrawScope.drawSeries(
    segment: List<QuoteChartPoint>,
    chart: QuoteChart,
    color: Color,
    price: (QuoteChartPoint) -> Double,
) {
    val positions = segment.map { Offset(x(it.minuteOffset, chart), y(price(it), chart)) }
    if (positions.size == 1) {
        drawCircle(color, radius = POINT_RADIUS.dp.toPx(), center = positions.single())
        return
    }
    val path =
        Path().apply {
            moveTo(positions.first().x, positions.first().y)
            positions.drop(1).forEach { lineTo(it.x, it.y) }
        }
    drawPath(path, color, style = Stroke(width = LINE_WIDTH.dp.toPx()))
}

private fun DrawScope.x(
    minuteOffset: Int,
    chart: QuoteChart,
): Float = if (chart.spanMinutes == 0) size.width / 2 else size.width * minuteOffset / chart.spanMinutes

private fun DrawScope.y(
    price: Double,
    chart: QuoteChart,
): Float {
    val range = chart.maxPrice - chart.minPrice
    if (range == 0.0) return size.height / 2
    return (size.height * (1 - (price - chart.minPrice) / range)).toFloat()
}

/** Tabela dos pontos, em ordem cronológica: data e hora, preço de compra e preço de venda. */
@Composable
private fun PointsTable(
    items: List<QuoteHistoryItem>,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        TableRow("Data e hora", "Compra", "Venda", header = true)
        items.forEach { item ->
            HorizontalDivider()
            TableRow(item.markAt, item.buyPrice, item.sellPrice)
        }
    }
}

@Composable
private fun TableRow(
    markAt: String,
    buyPrice: String,
    sellPrice: String,
    modifier: Modifier = Modifier,
    header: Boolean = false,
) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium.tabular()
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Text(markAt, style = style) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { Text(buyPrice, style = style) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { Text(sellPrice, style = style) }
    }
}

private const val CHART_HEIGHT = 200
private const val GRID_LINES = 4
private const val LINE_WIDTH = 2
private const val POINT_RADIUS = 3
private const val LEGEND_SWATCH = 10

/** Cor da série de venda, distinta da primária (compra) e legível sobre a superfície do cartão. */
private val SELL_COLOR = Color(0xFFB4561F)
