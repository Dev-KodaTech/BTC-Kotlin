package com.bitcoins.frontend.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.home.totalPatrimony
import com.bitcoins.frontend.state.trading.PositionTotals
import com.bitcoins.frontend.state.trading.VariationTrend

/** Indicador do resumo. [value] `null` é "carregando" enquanto [loading], e "indisponível" depois. */
private class SummaryItem(
    val label: String,
    val value: String?,
    val caption: String,
    val loading: Boolean,
    val trend: VariationTrend? = null,
    val highlighted: Boolean = false,
)

/** Os quatro indicadores do topo, em [columns] colunas de mesma largura e altura. */
@Composable
internal fun SummaryCards(
    state: DashboardState,
    columns: Int,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        summaryItems(state).chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                rowItems.forEach { SummaryCard(it, Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    item: SummaryItem,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier, highlighted = item.highlighted) {
        val captionColor =
            if (item.highlighted) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant
        Text(item.label, style = MaterialTheme.typography.bodyMedium, color = captionColor)
        Text(
            item.value ?: if (item.loading) LOADING else UNAVAILABLE,
            style = MaterialTheme.typography.headlineSmall.tabular(),
            color = trendColor(item.trend),
        )
        Text(item.caption, style = MaterialTheme.typography.bodySmall, color = captionColor)
    }
}

/** Cor do valor pelo sentido; o sinal vai no texto, a cor só reforça. */
@Composable
internal fun trendColor(trend: VariationTrend?): Color =
    when (trend) {
        VariationTrend.GAIN -> MaterialTheme.colorScheme.primary
        VariationTrend.LOSS -> MaterialTheme.colorScheme.error
        VariationTrend.NONE, null -> Color.Unspecified
    }

private fun summaryItems(state: DashboardState): List<SummaryItem> {
    val totals = state.position.totals
    val positionLoading = state.position.loading && !state.position.loaded
    val balanceLoading = state.home.loading && state.home.balance == null
    return listOf(
        SummaryItem(
            label = "Patrimônio total",
            value = totalPatrimony(state.home.balanceAmount, totals?.currentGrossAmount),
            caption = "Saldo mais o valor atual dos investimentos",
            loading = positionLoading || balanceLoading,
        ),
        SummaryItem(
            label = "Saldo disponível",
            value = state.home.balance,
            caption = "Livre para comprar bitcoin",
            loading = balanceLoading,
            highlighted = true,
        ),
        SummaryItem(
            label = "Em bitcoin",
            value = totals?.currentGrossValue,
            caption = totals?.let(::holdingsCaption) ?: NO_POSITION_CAPTION,
            loading = positionLoading,
        ),
        SummaryItem(
            label = "Resultado dos investimentos",
            value = totals?.result,
            caption = totals?.let(::resultCaption) ?: NO_POSITION_CAPTION,
            loading = positionLoading,
            trend = totals?.trend,
        ),
    )
}

private fun holdingsCaption(totals: PositionTotals): String =
    when (totals.count) {
        0 -> "Nenhum investimento aberto"
        1 -> "${totals.btcQuantity} em 1 investimento"
        else -> "${totals.btcQuantity} em ${totals.count} investimentos"
    }

private fun resultCaption(totals: PositionTotals): String {
    val percent = totals.resultPercent
    return if (percent ==
        null
    ) {
        "Valor atual menos o investido"
    } else {
        "$percent sobre ${totals.investedAmount} investidos"
    }
}

private const val LOADING = "…"
private const val UNAVAILABLE = "Indisponível"
private const val NO_POSITION_CAPTION = "Investimentos abertos"
