package com.bitcoins.frontend.core.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Paleta Material 3 clara da seção "Frontend" de plan.md. Somente tema claro. */
private val BitcoinsColors =
    lightColorScheme(
        primary = Color(0xFF1B6B51),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFA6F2D1),
        onPrimaryContainer = Color(0xFF002117),
        secondaryContainer = Color(0xFFCEE9DB),
        onSecondaryContainer = Color(0xFF002117),
        background = Color(0xFFF5FBF5),
        onBackground = Color(0xFF171D1A),
        surface = Color(0xFFF5FBF5),
        onSurface = Color(0xFF171D1A),
        surfaceContainer = Color(0xFFE9EFE9),
        onSurfaceVariant = Color(0xFF404944),
        outline = Color(0xFFBFC9C2),
        outlineVariant = Color(0xFFBFC9C2),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

/** Cartões de 12 e cartão de destaque de 28 (plan.md). */
object BitcoinsShapes {
    val card = RoundedCornerShape(12.dp)
    val highlightCard = RoundedCornerShape(28.dp)
    val pill = RoundedCornerShape(percent = 50)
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
