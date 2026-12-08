package com.bitcoins.frontend.core.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.bitcoins.frontend.core.resources.Res
import com.bitcoins.frontend.core.resources.roboto_bold
import com.bitcoins.frontend.core.resources.roboto_medium
import com.bitcoins.frontend.core.resources.roboto_regular
import org.jetbrains.compose.resources.Font

/** Roboto 400, 500 e 700, empacotada em `composeResources/font` (research.md R-03). */
@Composable
fun robotoFamily(): FontFamily =
    FontFamily(
        Font(Res.font.roboto_regular, FontWeight.Normal),
        Font(Res.font.roboto_medium, FontWeight.Medium),
        Font(Res.font.roboto_bold, FontWeight.Bold),
    )

@Composable
internal fun bitcoinsTypography(): Typography {
    val roboto = robotoFamily()
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = roboto),
        displayMedium = base.displayMedium.copy(fontFamily = roboto),
        displaySmall = base.displaySmall.copy(fontFamily = roboto),
        headlineLarge = base.headlineLarge.copy(fontFamily = roboto),
        headlineMedium = base.headlineMedium.copy(fontFamily = roboto),
        headlineSmall = base.headlineSmall.copy(fontFamily = roboto),
        titleLarge = base.titleLarge.copy(fontFamily = roboto),
        titleMedium = base.titleMedium.copy(fontFamily = roboto),
        titleSmall = base.titleSmall.copy(fontFamily = roboto),
        bodyLarge = base.bodyLarge.copy(fontFamily = roboto),
        bodyMedium = base.bodyMedium.copy(fontFamily = roboto),
        bodySmall = base.bodySmall.copy(fontFamily = roboto),
        labelLarge = base.labelLarge.copy(fontFamily = roboto),
        labelMedium = base.labelMedium.copy(fontFamily = roboto),
        labelSmall = base.labelSmall.copy(fontFamily = roboto),
    )
}

/**
 * Numerais tabulares para valores (reais, bitcoin, percentuais), para que colunas de números
 * alinhem. Aplicar com `style.tabular()`.
 *
 * Verificação de research.md R-03: nos três arquivos Roboto empacotados, os dígitos 0 a 9 já têm
 * o mesmo avanço na tabela `hmtx` (numerais tabulares por padrão). O alinhamento não depende,
 * portanto, de o renderizador Skia/Wasm honrar `tnum`; a feature fica declarada por clareza.
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
