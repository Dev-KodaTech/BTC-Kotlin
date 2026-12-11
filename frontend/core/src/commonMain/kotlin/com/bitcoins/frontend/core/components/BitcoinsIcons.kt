package com.bitcoins.frontend.core.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Ícones de traço do menu e das telas, desenhados aqui para não depender de uma biblioteca de ícones. */
object BitcoinsIcons {
    val dashboard: ImageVector by lazy {
        strokeIcon("Dashboard", "M3 3h7v7h-7z", "M14 3h7v7h-7z", "M3 14h7v7h-7z", "M14 14h7v7h-7z")
    }
    val deposit: ImageVector by lazy { strokeIcon("Depositar", "M12 4v11m0 0l-4-4m4 4l4-4M5 20h14") }
    val purchase: ImageVector by lazy { strokeIcon("Comprar", CIRCLE, "M12 8v8M8 12h8") }
    val sale: ImageVector by lazy { strokeIcon("Vender", CIRCLE, "M8 12h8") }
    val position: ImageVector by lazy { strokeIcon("Investimentos", "M4 17l5-5 4 4 7-8M15 8h5v5") }
    val statement: ImageVector by lazy {
        strokeIcon("Extrato", "M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01")
    }
    val quoteHistory: ImageVector by lazy { strokeIcon("Histórico", CIRCLE, "M12 7v5l3 2") }
    val close: ImageVector by lazy { strokeIcon("Fechar", "M6 6l12 12M18 6L6 18") }
    val arrowForward: ImageVector by lazy { strokeIcon("Avançar", "M5 12h14M13 6l6 6-6 6") }

    /** Setas do calendário: uma volta ou avança um mês; duas, um ano. */
    val previous: ImageVector by lazy { strokeIcon("Anterior", "M15 6l-6 6 6 6") }
    val next: ImageVector by lazy { strokeIcon("Seguinte", "M9 6l6 6-6 6") }
    val previousYear: ImageVector by lazy { strokeIcon("Ano anterior", "M12 6l-6 6 6 6M18 6l-6 6 6 6") }
    val nextYear: ImageVector by lazy { strokeIcon("Próximo ano", "M6 6l6 6-6 6M12 6l6 6-6 6") }

    // Marca de concluído (resultado de operação) e selo de simulação (escudo).
    val done: ImageVector by lazy { strokeIcon("Concluído", "M5 12l5 5L20 7") }
    val shield: ImageVector by lazy { strokeIcon("Simulação", "M12 3l8 4v5c0 5-3.5 8-8 9-4.5-1-8-4-8-9V7z") }

    /** Seta subindo e descendo: ganho e perda distinguíveis sem cor, ao lado do sinal (FR-015). */
    val gain: ImageVector by lazy { strokeIcon("Ganho", "M4 17l6-6 4 4 6-6M14 9h6v6") }
    val loss: ImageVector by lazy { strokeIcon("Perda", "M4 7l6 6 4-4 6 6M14 15h6v-6") }
}

/** Círculo de raio 9 centrado na área de 24 x 24. */
private const val CIRCLE = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0 -18z"
private const val VIEWPORT = 24f
private const val STROKE_WIDTH = 1.8f

private fun strokeIcon(
    name: String,
    vararg paths: String,
): ImageVector {
    val builder =
        ImageVector.Builder(
            name = name,
            defaultWidth = VIEWPORT.dp,
            defaultHeight = VIEWPORT.dp,
            viewportWidth = VIEWPORT,
            viewportHeight = VIEWPORT,
        )
    paths.forEach { path ->
        builder.addPath(
            pathData = addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_WIDTH,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return builder.build()
}
