package com.bitcoins.frontend.iosui.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.theme.BitcoinsExtraColors
import com.bitcoins.frontend.iosui.common.PercentText
import com.bitcoins.frontend.state.trading.VariationTrend

/**
 * Variação com sinal no texto **e** ícone de ganho ou perda, falado como "ganho" ou "perda": a cor só
 * reforça (FR-015). Sem cotação ([variation] `null`), mostra "Indisponível" (FR-029).
 */
@Composable
internal fun Variation(
    variation: String?,
    trend: VariationTrend?,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
) {
    val colors = BitcoinsExtraColors.current
    val (icon, description, color) =
        when (trend) {
            VariationTrend.GAIN -> Triple(BitcoinsIcons.gain, GAIN, colors.gain)
            VariationTrend.LOSS -> Triple(BitcoinsIcons.loss, LOSS, colors.loss)
            VariationTrend.NONE, null -> Triple(null, null, Color.Unspecified)
        }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = description, tint = color)
        if (variation != null) {
            PercentText(variation, style = style, color = color)
        } else {
            Text(UNAVAILABLE, style = style)
        }
    }
}

internal const val GAIN = "ganho"
internal const val LOSS = "perda"
internal const val UNAVAILABLE = "Indisponível"
