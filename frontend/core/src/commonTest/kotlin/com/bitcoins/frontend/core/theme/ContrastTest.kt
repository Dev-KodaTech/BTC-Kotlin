package com.bitcoins.frontend.core.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Contraste WCAG 2.x medido nos dois esquemas (SC-008; specs/002-ios-app/research.md R-06): 4,5:1
 * nos pares de texto e 3:1 nos pares de ícone, variação e linhas do gráfico.
 */
class ContrastTest {
    private class Scheme(
        val name: String,
        val colors: ColorScheme,
        val extra: ExtraColors,
    )

    private val schemes =
        listOf(
            Scheme("claro", BitcoinsLightColors, LightExtraColors),
            Scheme("escuro", BitcoinsDarkColors, DarkExtraColors),
        )

    @Test
    fun textPairsReachFourAndAHalfToOne() {
        schemes.forEach { scheme ->
            val c = scheme.colors
            val e = scheme.extra
            mapOf(
                "onBackground/background" to (c.onBackground to c.background),
                "onSurface/surface" to (c.onSurface to c.surface),
                "onSurfaceVariant/surface" to (c.onSurfaceVariant to c.surface),
                "onPrimary/primary" to (c.onPrimary to c.primary),
                "onPrimaryContainer/primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
                "onSecondaryContainer/secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
                "onErrorContainer/errorContainer" to (c.onErrorContainer to c.errorContainer),
                "onSellContainer/sellContainer" to (e.onSellContainer to e.sellContainer),
                // Pares das telas iOS (specs/002-ios-app T108): aviso "sem dados", capa de privacidade,
                // textos secundários sobre o fundo (rodapés, convite do painel de detalhe do iPad),
                // rótulos em cartão destacado, variação em texto colorido e diálogo e folha do Material 3.
                "onSurfaceVariant/surfaceVariant" to (c.onSurfaceVariant to c.surfaceVariant),
                "primary/background" to (c.primary to c.background),
                "onSurfaceVariant/background" to (c.onSurfaceVariant to c.background),
                "onSurfaceVariant/primaryContainer" to (c.onSurfaceVariant to c.primaryContainer),
                "gain/surface (texto)" to (e.gain to c.surface),
                "loss/surface (texto)" to (e.loss to c.surface),
                "gain/primaryContainer" to (e.gain to c.primaryContainer),
                "loss/primaryContainer" to (e.loss to c.primaryContainer),
                "onSurface/surfaceContainerHigh" to (c.onSurface to c.surfaceContainerHigh),
                "onSurfaceVariant/surfaceContainerHigh" to (c.onSurfaceVariant to c.surfaceContainerHigh),
                "onSurface/surfaceContainerLow" to (c.onSurface to c.surfaceContainerLow),
            ).forEach { (pair, colors) -> assertContrast(scheme.name, pair, colors, TEXT_MINIMUM) }
        }
    }

    @Test
    fun iconVariationAndChartPairsReachThreeToOne() {
        schemes.forEach { scheme ->
            val c = scheme.colors
            val e = scheme.extra
            mapOf(
                "primary/surface" to (c.primary to c.surface),
                "error/surface" to (c.error to c.surface),
                "sell/surface" to (e.sell to c.surface),
                "outline/surface" to (c.outline to c.surface),
                "gain/surface" to (e.gain to c.surface),
                "loss/surface" to (e.loss to c.surface),
                "chartBuy/surface" to (e.chartBuy to c.surface),
                "chartSell/surface" to (e.chartSell to c.surface),
            ).forEach { (pair, colors) -> assertContrast(scheme.name, pair, colors, GRAPHIC_MINIMUM) }
        }
    }

    @Test
    fun theRatioMatchesTheWcagReferenceValues() {
        assertTrue(contrast(Color.Black, Color.White) in 20.99..21.0)
        assertTrue(contrast(Color.White, Color.White) == 1.0)
    }

    private fun assertContrast(
        scheme: String,
        pair: String,
        colors: Pair<Color, Color>,
        minimum: Double,
    ) {
        val ratio = contrast(colors.first, colors.second)
        assertTrue(ratio >= minimum, "Esquema $scheme, $pair: $ratio < $minimum")
    }

    /** Razão de contraste WCAG 2.x: (L1 + 0,05) / (L2 + 0,05), com L1 a luminância maior. */
    private fun contrast(
        a: Color,
        b: Color,
    ): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + LUMINANCE_OFFSET) / (minOf(la, lb) + LUMINANCE_OFFSET)
    }

    /** Luminância relativa WCAG 2.x de uma cor sRGB. */
    private fun luminance(color: Color): Double =
        RED_WEIGHT * channel(color.red) + GREEN_WEIGHT * channel(color.green) + BLUE_WEIGHT * channel(color.blue)

    private fun channel(value: Float): Double {
        val c = value.toDouble()
        return if (c <= LINEAR_THRESHOLD) c / LINEAR_DIVISOR else ((c + GAMMA_OFFSET) / GAMMA_DIVISOR).pow(GAMMA)
    }

    private companion object {
        const val TEXT_MINIMUM = 4.5
        const val GRAPHIC_MINIMUM = 3.0
        const val LUMINANCE_OFFSET = 0.05
        const val RED_WEIGHT = 0.2126
        const val GREEN_WEIGHT = 0.7152
        const val BLUE_WEIGHT = 0.0722
        const val LINEAR_THRESHOLD = 0.04045
        const val LINEAR_DIVISOR = 12.92
        const val GAMMA_OFFSET = 0.055
        const val GAMMA_DIVISOR = 1.055
        const val GAMMA = 2.4
    }
}
