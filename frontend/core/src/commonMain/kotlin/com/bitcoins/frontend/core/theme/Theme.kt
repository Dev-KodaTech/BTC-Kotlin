package com.bitcoins.frontend.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Paleta Material 3 clara do redesign "Opção A, fundo claro" (canvas de design de 10/12/2026): fundo
 * verde-branco, cartões brancos com contorno, verde-floresta como cor principal (texto branco sobre
 * ele) e menta suave nos contêineres de destaque.
 */
internal val BitcoinsLightColors: ColorScheme =
    lightColorScheme(
        primary = Color(0xFF1E6B47),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD6F0E2),
        onPrimaryContainer = Color(0xFF0B2A1E),
        secondaryContainer = Color(0xFFDDF5E8),
        onSecondaryContainer = Color(0xFF123B2C),
        background = Color(0xFFF2F6F3),
        onBackground = Color(0xFF122018),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF122018),
        surfaceVariant = Color(0xFFE6EEE9),
        onSurfaceVariant = Color(0xFF536458),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7FAF8),
        surfaceContainer = Color(0xFFF1F5F2),
        surfaceContainerHigh = Color(0xFFEBF1ED),
        surfaceContainerHighest = Color(0xFFE5ECE7),
        outline = Color(0xFF7A8C82),
        outlineVariant = Color(0xFFD9E5DD),
        error = Color(0xFFB3261E), // o padrão do Material 3, explícito para o ContrastTest
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

/**
 * Paleta escura derivada da clara (specs/002-ios-app/research.md R-06 e R-08): o verde-floresta
 * vira contêiner, a menta vira a cor principal e os fundos são verdes quase pretos. Os pares de
 * texto têm 4,5:1 e os de ícone e gráfico 3:1, medidos por `ContrastTest` (SC-008).
 */
internal val BitcoinsDarkColors: ColorScheme =
    darkColorScheme(
        primary = Color(0xFF8DD5B3),
        onPrimary = Color(0xFF003825),
        primaryContainer = Color(0xFF1F5C45),
        onPrimaryContainer = Color(0xFFA9EFCF),
        secondaryContainer = Color(0xFF24453A),
        onSecondaryContainer = Color(0xFFDDF5E8),
        background = Color(0xFF0F1713),
        onBackground = Color(0xFFDDE7E1),
        surface = Color(0xFF151F1A),
        onSurface = Color(0xFFDDE7E1),
        surfaceVariant = Color(0xFF3F4D46),
        onSurfaceVariant = Color(0xFFBCCBC2),
        surfaceContainerLowest = Color(0xFF0A120E),
        surfaceContainerLow = Color(0xFF17211C),
        surfaceContainer = Color(0xFF1B2620),
        surfaceContainerHigh = Color(0xFF25302A),
        surfaceContainerHighest = Color(0xFF303B35),
        outline = Color(0xFF87978E),
        outlineVariant = Color(0xFF3F4D46),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
    )

/**
 * Cores fora do esquema Material, uma instância por esquema: a venda usa o laranja do gráfico de
 * cotações; ganho e perda acompanham sinal e ícone (FR-015); as duas séries do gráfico de
 * cotações. Lidas com [BitcoinsExtraColors.current].
 */
@Immutable
data class ExtraColors(
    val sell: Color,
    val sellContainer: Color,
    val onSellContainer: Color,
    val gain: Color,
    val loss: Color,
    val chartBuy: Color,
    val chartSell: Color,
)

internal val LightExtraColors =
    ExtraColors(
        sell = Color(0xFFB4561F),
        sellContainer = Color(0xFFFBE4D5),
        onSellContainer = Color(0xFF6B2F0C),
        gain = BitcoinsLightColors.primary,
        loss = BitcoinsLightColors.error,
        chartBuy = BitcoinsLightColors.primary,
        chartSell = Color(0xFFB4561F),
    )

internal val DarkExtraColors =
    ExtraColors(
        sell = Color(0xFFFFB68A),
        sellContainer = Color(0xFF6B2F0C),
        onSellContainer = Color(0xFFFBE4D5),
        gain = BitcoinsDarkColors.primary,
        loss = BitcoinsDarkColors.error,
        chartBuy = BitcoinsDarkColors.primary,
        chartSell = Color(0xFFFFB68A),
    )

private val LocalExtraColors = staticCompositionLocalOf { LightExtraColors }

/** Cores extras do esquema em uso (claro ou escuro). */
object BitcoinsExtraColors {
    val current: ExtraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalExtraColors.current
}

/** Cartões de 16, campos de 12, item de menu de 10, ações do Início de 14 e botões em pílula. */
object BitcoinsShapes {
    val card = RoundedCornerShape(16.dp)
    val field = RoundedCornerShape(12.dp)
    val navItem = RoundedCornerShape(10.dp)
    val action = RoundedCornerShape(14.dp)
    val highlightCard = RoundedCornerShape(28.dp)
    val pill = RoundedCornerShape(percent = 50)
}

/**
 * Cores de apoio do esquema claro, usadas pela web, que é só clara. Telas que seguem a aparência do
 * sistema usam [BitcoinsExtraColors].
 */
object BitcoinsAccents {
    val sell = LightExtraColors.sell
    val sellContainer = LightExtraColors.sellContainer
    val onSellContainer = LightExtraColors.onSellContainer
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

/**
 * Tema da aplicação. [darkTheme] segue a aparência do sistema por padrão (iOS); a web chama com
 * `false` e continua clara (specs/002-ios-app/research.md R-08).
 */
@Composable
fun BitcoinsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalExtraColors provides if (darkTheme) DarkExtraColors else LightExtraColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) BitcoinsDarkColors else BitcoinsLightColors,
            typography = bitcoinsTypography(),
            shapes = MaterialShapes,
            content = content,
        )
    }
}
