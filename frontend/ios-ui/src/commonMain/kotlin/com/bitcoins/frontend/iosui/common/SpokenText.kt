package com.bitcoins.frontend.iosui.common

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.core.theme.tabular

// Valores no formato da 001 com o texto falado pelo VoiceOver (FR-013, FR-014; research.md R-06).
// Algarismos tabulares e sem `maxLines`: no maior tamanho de texto, o valor quebra em vez de cortar.

/** Valor em reais (`R$ 1.234,56`), falado como "mil duzentos e trinta e quatro reais e …". */
@Composable
fun CurrencyText(
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) = SpokenText(value, SpokenValues.currency(value), modifier, style, color)

/** Quantidade em bitcoin (`0,00100000 BTC`), falada sem os zeros finais. */
@Composable
fun BitcoinText(
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) = SpokenText(value, SpokenValues.bitcoin(value), modifier, style, color)

/** Percentual com sinal (`-5,18%`), falado com "mais" ou "menos". */
@Composable
fun PercentText(
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) = SpokenText(value, SpokenValues.percent(value), modifier, style, color)

/** Data e hora (`07/12/2026 14:30`), falada por extenso. */
@Composable
fun DateTimeText(
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) = SpokenText(value, SpokenValues.dateTime(value), modifier, style, color)

@Composable
private fun SpokenText(
    value: String,
    spoken: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    Text(
        text = value,
        style = style.tabular(),
        color = color,
        modifier = modifier.semantics { contentDescription = spoken },
    )
}
