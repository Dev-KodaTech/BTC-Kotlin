package com.bitcoins.frontend.ui.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.state.trading.PositionTotals
import com.bitcoins.frontend.ui.StatCard
import com.bitcoins.frontend.ui.home.trendColor

// Indicadores do topo da tela de posição, com os totais já somados no estado.

/** Totais da posição: valor atual em destaque, total investido e resultado; lado a lado em tela larga. */
@Composable
internal fun TotalsRow(
    totals: PositionTotals,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    if (wide) {
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CurrentValueStat(totals, Modifier.weight(1f))
            InvestedStat(totals, Modifier.weight(1f))
            ResultStat(totals, Modifier.weight(1f))
        }
    } else {
        CurrentValueStat(totals, modifier)
        InvestedStat(totals)
        ResultStat(totals)
    }
}

@Composable
private fun CurrentValueStat(
    totals: PositionTotals,
    modifier: Modifier = Modifier,
) {
    StatCard(
        label = "Valor bruto atual",
        value = totals.currentGrossValue ?: UNAVAILABLE,
        caption = totals.btcQuantity,
        highlighted = true,
        modifier = modifier,
    )
}

@Composable
private fun InvestedStat(
    totals: PositionTotals,
    modifier: Modifier = Modifier,
) {
    StatCard(
        label = "Total investido",
        value = totals.investedAmount,
        caption = if (totals.count == 1) "Em 1 investimento aberto" else "Em ${totals.count} investimentos abertos",
        modifier = modifier,
    )
}

@Composable
private fun ResultStat(
    totals: PositionTotals,
    modifier: Modifier = Modifier,
) {
    StatCard(
        label = "Resultado",
        value = totals.result ?: UNAVAILABLE,
        caption = totals.resultPercent?.let { "$it sobre o investido" } ?: "Valor atual menos o investido",
        valueColor = trendColor(totals.trend),
        modifier = modifier,
    )
}
