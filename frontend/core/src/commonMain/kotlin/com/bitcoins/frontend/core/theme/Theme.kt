package com.bitcoins.frontend.core.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Paleta Material 3 clara do redesign "verde claro": fundo verde-acinzentado, cartões brancos com
 * contorno, verde-floresta como cor principal e menta no destaque. Somente tema claro.
 */
private val BitcoinsColors =
    lightColorScheme(
        primary = Color(0xFF1F5C45),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFA9EFCF),
        onPrimaryContainer = Color(0xFF0B2A1E),
        secondaryContainer = Color(0xFFDDF5E8),
        onSecondaryContainer = Color(0xFF123B2C),
        background = Color(0xFFF3F7F4),
        onBackground = Color(0xFF12261D),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF12261D),
        surfaceVariant = Color(0xFFE3ECE6),
        onSurfaceVariant = Color(0xFF4B5F55),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7FAF8),
        surfaceContainer = Color(0xFFF1F5F2),
        surfaceContainerHigh = Color(0xFFEBF1ED),
        surfaceContainerHighest = Color(0xFFE5ECE7),
        outline = Color(0xFF7A8C82),
        outlineVariant = Color(0xFFDCE7E0),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

/** Cartões de 16, campos de 12, item de menu de 10 e botões em pílula. */
object BitcoinsShapes {
    val card = RoundedCornerShape(16.dp)
    val field = RoundedCornerShape(12.dp)
    val navItem = RoundedCornerShape(10.dp)
    val highlightCard = RoundedCornerShape(28.dp)
    val pill = RoundedCornerShape(percent = 50)
}

/** Cores de apoio fora do esquema Material: a venda usa o laranja do gráfico de cotações. */
object BitcoinsAccents {
    val sell = Color(0xFFB4561F)
    val sellContainer = Color(0xFFFBE4D5)
    val onSellContainer = Color(0xFF6B2F0C)
}

private val MaterialShapes =
    Shapes(
        small = BitcoinsShapes.card,
        medium = BitcoinsShapes.card,
        large = BitcoinsShapes.highlightCard,
        extraLarge = BitcoinsShapes.highlightCard,
    )

/** Alvo de toque mínimo (plan.md: 44 ou mais). */
val MinTouchTarget = 48.dp

@Composable
fun BitcoinsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BitcoinsColors,
        typography = bitcoinsTypography(),
        shapes = MaterialShapes,
        content = content,
    )
}
