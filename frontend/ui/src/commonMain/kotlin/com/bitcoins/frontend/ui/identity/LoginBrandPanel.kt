package com.bitcoins.frontend.ui.identity

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.theme.BitcoinsShapes

/** Cores do painel da marca no login: verde-escuro, âmbar de destaque e apoios. */
private object BrandPanelColors {
    val ground = Color(0xFF14342A)
    val accent = Color(0xFFF2B45A)
    val text = Color(0xFFFFFFFF)
    val mutedText = Color(0xFFC3D6CB)
    val grid = Color(0xFF2A5244)
    val chartFill = Color(0xFF1E4638)
}

/**
 * Painel da marca no login. Em janela larga ocupa a lateral, com a marca, a apresentação, um
 * gráfico decorativo e os destaques; [compact] (janela estreita) fica só com a marca e a
 * apresentação, para o formulário aparecer logo abaixo.
 */
@Composable
internal fun LoginBrandPanel(
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    if (compact) {
        Column(
            modifier = modifier.background(BrandPanelColors.ground).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            BrandMark()
            Presentation(compact = true)
        }
    } else {
        Column(
            modifier =
                modifier
                    .background(BrandPanelColors.ground)
                    .verticalScroll(rememberScrollState())
                    .padding(56.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BrandMark()
            Presentation(compact = false, modifier = Modifier.padding(vertical = 40.dp))
            Column(verticalArrangement = Arrangement.spacedBy(40.dp)) {
                TrendChart(Modifier.fillMaxWidth().height(200.dp))
                Highlights()
            }
        }
    }
}

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).background(BrandPanelColors.accent, BitcoinsShapes.navItem),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "B",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = BrandPanelColors.ground,
            )
        }
        Text(
            "Bitcoins",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Medium,
            color = BrandPanelColors.text,
        )
    }
}

@Composable
private fun Presentation(
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val typography = MaterialTheme.typography
    Column(modifier = modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "Seus investimentos em Bitcoin, claros e em um só lugar.",
            style = if (compact) typography.headlineSmall else typography.displaySmall,
            fontWeight = FontWeight.Medium,
            color = BrandPanelColors.text,
        )
        Text(
            "Deposite, compre e venda bitcoin e acompanhe sua posição e a cotação.",
            style = if (compact) typography.bodyMedium else typography.bodyLarge,
            color = BrandPanelColors.mutedText,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Highlights(modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HIGHLIGHTS.forEach { highlight ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(BrandPanelColors.accent, CircleShape))
                Text(highlight, style = MaterialTheme.typography.bodyMedium, color = BrandPanelColors.mutedText)
            }
        }
    }
}

/** Gráfico decorativo de tendência: linha âmbar sobre a área preenchida e três linhas de grade. */
@Composable
private fun TrendChart(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawGrid()
        val step = size.width / (TREND.size - 1)
        val points = TREND.mapIndexed { index, level -> Offset(index * step, size.height * level) }
        val line =
            Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
        val area =
            Path().apply {
                addPath(line)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
        drawPath(area, BrandPanelColors.chartFill)
        drawPath(
            line,
            BrandPanelColors.accent,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawGrid() {
    val dashes = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx()))
    GRID_LEVELS.forEach { level ->
        val y = size.height * level
        drawLine(
            color = BrandPanelColors.grid,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dashes,
        )
    }
}

private val HIGHLIGHTS = listOf("Compra e venda", "Meus investimentos", "Histórico de cotações")

/** Alturas da linha, de cima (0) para baixo (1), em pontos igualmente espaçados na largura. */
private val TREND = listOf(0.82f, 0.76f, 0.80f, 0.64f, 0.68f, 0.49f, 0.55f, 0.35f, 0.42f, 0.22f, 0.14f)
private val GRID_LEVELS = listOf(0.25f, 0.50f, 0.75f)
