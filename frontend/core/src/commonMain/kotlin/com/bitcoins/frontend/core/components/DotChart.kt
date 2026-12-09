package com.bitcoins.frontend.core.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.theme.BitcoinsExtraColors
import com.bitcoins.frontend.core.theme.tabular

/** Um ponto coletado: [x] é a distância em minutos ao primeiro ponto; os dois preços em reais. */
data class DotChartPoint(
    val x: Int,
    val buy: Double,
    val sell: Double,
)

/**
 * Dados do gráfico de pontos, independentes de `state` (`core` não o conhece; specs/002-ios-app
 * research.md R-08). [minLabel] e [maxLabel] são o menor e o maior preço do período, já formatados.
 */
data class DotChartData(
    val points: List<DotChartPoint>,
    val spanMinutes: Int,
    val minValue: Double,
    val maxValue: Double,
    val minLabel: String,
    val maxLabel: String,
)

/**
 * Gráfico de pontos dos dois preços ao longo das 24 horas, com legenda; usado no histórico de
 * cotações e no dashboard da web e na aba Cotações do iOS. Os pontos não são ligados por linha: uma
 * linha entre pontos separados por uma coleta ausente sugeriria um valor numa marca que não foi
 * coletada (US9/AC3, FR-045). [contentDescription] é o que o leitor de tela anuncia no desenho.
 * As cores das séries vêm de [BitcoinsExtraColors] e têm 3:1 sobre a superfície nos dois esquemas.
 */
@Composable
fun QuoteDotChart(
    data: DotChartData,
    contentDescription: String,
    modifier: Modifier = Modifier,
    height: Dp = DEFAULT_CHART_HEIGHT.dp,
    timeRange: QuoteChartTimeRange? = null,
) {
    val buyColor = BitcoinsExtraColors.current.chartBuy
    val sellColor = BitcoinsExtraColors.current.chartSell
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (timeRange != null) AxisLabel("Máxima ${data.maxLabel}")
            Canvas(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(height)
                        .semantics { this.contentDescription = contentDescription },
            ) {
                drawGrid(gridColor)
                drawSeries(data, buyColor) { it.buy }
                drawSeries(data, sellColor) { it.sell }
            }
            if (timeRange != null) {
                AxisLabel("Mínima ${data.minLabel}")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    AxisLabel(timeRange.start)
                    AxisLabel(timeRange.end)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendEntry("Compra (fonte compra)", buyColor)
            LegendEntry("Venda (fonte vende)", sellColor)
        }
    }
}

/**
 * Extremos do eixo do tempo, já formatados: a marca do primeiro e a do último ponto. Informado, o
 * gráfico mostra também a máxima (linha de cima) e a mínima (linha de baixo) do período.
 */
class QuoteChartTimeRange(
    val start: String,
    val end: String,
)

@Composable
private fun AxisLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall.tabular(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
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

/** Os pontos coletados de um preço, sem linha entre eles (nenhum valor sugerido entre coletas). */
private fun DrawScope.drawSeries(
    data: DotChartData,
    color: Color,
    price: (DotChartPoint) -> Double,
) {
    data.points.forEach {
        drawCircle(
            color,
            radius = POINT_RADIUS.dp.toPx(),
            center = Offset(x(it.x, data), y(price(it), data)),
        )
    }
}

/** Os pontos ficam afastados das bordas pelo próprio raio, para não serem cortados. */
private fun DrawScope.x(
    minuteOffset: Int,
    data: DotChartData,
): Float {
    val inset = POINT_RADIUS.dp.toPx()
    val width = size.width - 2 * inset
    return if (data.spanMinutes == 0) size.width / 2 else inset + width * minuteOffset / data.spanMinutes
}

private fun DrawScope.y(
    price: Double,
    data: DotChartData,
): Float {
    val inset = POINT_RADIUS.dp.toPx()
    val range = data.maxValue - data.minValue
    val height = size.height - 2 * inset
    return if (range == 0.0) size.height / 2 else (inset + height * (1 - (price - data.minValue) / range)).toFloat()
}

private const val DEFAULT_CHART_HEIGHT = 200
private const val GRID_LINES = 4
private const val POINT_RADIUS = 4
private const val LEGEND_SWATCH = 10
