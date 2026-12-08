package com.bitcoins.frontend.ui.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.trading.PositionItem
import com.bitcoins.frontend.state.trading.PositionUiState
import com.bitcoins.frontend.state.trading.PositionValuation
import com.bitcoins.frontend.state.trading.PositionViewModel
import com.bitcoins.frontend.state.trading.VariationTrend
import com.bitcoins.frontend.ui.PageLayout
import com.bitcoins.frontend.ui.PillBadge
import com.bitcoins.frontend.ui.TableCell
import com.bitcoins.frontend.ui.ValueRow

/**
 * Tela de posição (US5): totais da posição e os investimentos abertos do mais antigo para o mais
 * recente, com data da compra, valor investido, preço de compra, variação e valor bruto atual; em
 * tela larga, numa tabela. Avisa quando a cotação usada é a última conhecida (FR-029) ou quando não há
 * cotação, e mostra o estado vazio.
 */
@Composable
fun PositionScreen(
    viewModel: PositionViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    PositionContent(state = state, modifier = modifier)
}

@Composable
private fun PositionContent(
    state: PositionUiState,
    modifier: Modifier = Modifier,
) {
    val valuation = state.valuation
    PageLayout(
        title = "Meus investimentos",
        modifier = modifier,
        subtitle = (valuation as? PositionValuation.Quoted)?.let(::valuationDescription),
    ) { wide ->
        state.error?.let { ErrorNotice(it) }
        ValuationNotice(valuation)
        when {
            state.loading && !state.loaded -> {
                LoadingState()
            }

            state.empty -> {
                EmptyPosition()
            }

            else -> {
                state.totals?.let { TotalsRow(totals = it, wide = wide) }
                if (wide) {
                    InvestmentsTable(state.investments)
                } else {
                    state.investments.forEach { InvestmentCard(it) }
                }
            }
        }
    }
}

private fun valuationDescription(valuation: PositionValuation.Quoted): String =
    "Avaliado pelo preço de compra do bitcoin de ${valuation.buyPrice}, cotação de ${valuation.quotedAt}."

/** Aviso de cotação defasada ou indisponível; a cotação usada vai no subtítulo da página. */
@Composable
private fun ValuationNotice(valuation: PositionValuation?) {
    when (valuation) {
        // Posição ainda não lida: nada a avisar.
        null -> {}

        PositionValuation.Unavailable -> {
            ErrorNotice("Não há cotação disponível: a variação e o valor atual não podem ser calculados agora.")
        }

        is PositionValuation.Quoted -> {
            if (valuation.stale) StaleQuoteNotice(valuation.quotedAt)
        }
    }
}

@Composable
private fun EmptyPosition(modifier: Modifier = Modifier) {
    BitcoinsCard(modifier = modifier) {
        Text("Você não tem investimentos abertos.", style = MaterialTheme.typography.titleMedium)
        Text(
            "Quando comprar bitcoin, seus investimentos aparecem aqui.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Os investimentos numa tabela: uma linha por investimento, números alinhados à direita. */
@Composable
private fun InvestmentsTable(
    investments: List<PositionItem>,
    modifier: Modifier = Modifier,
) {
    val header = MaterialTheme.typography.labelLarge
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    BitcoinsCard(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth().heightIn(min = ROW_MIN_HEIGHT.dp), verticalAlignment = CENTER) {
            TableCell("Compra em", weight = DATE_WEIGHT, style = header, alignEnd = false, color = muted)
            TableCell("Valor investido", weight = VALUE_WEIGHT, style = header, color = muted)
            TableCell("Preço de compra", weight = VALUE_WEIGHT, style = header, color = muted)
            TableCell("Quantidade", weight = VALUE_WEIGHT, style = header, color = muted)
            TableCell("Valor bruto atual", weight = VALUE_WEIGHT, style = header, color = muted)
            TableCell("Variação", weight = BADGE_WEIGHT, style = header, color = muted)
        }
        investments.forEach { item ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InvestmentRow(item)
        }
    }
}

@Composable
private fun InvestmentRow(
    item: PositionItem,
    modifier: Modifier = Modifier,
) {
    val value = MaterialTheme.typography.bodyMedium.tabular()
    Row(modifier = modifier.fillMaxWidth().heightIn(min = ROW_MIN_HEIGHT.dp), verticalAlignment = CENTER) {
        TableCell(item.purchasedAt, weight = DATE_WEIGHT, style = value, alignEnd = false)
        TableCell(item.investedAmount, weight = VALUE_WEIGHT, style = value)
        TableCell(item.purchasePrice, weight = VALUE_WEIGHT, style = value)
        TableCell(item.btcQuantity, weight = VALUE_WEIGHT, style = value)
        TableCell(item.currentGrossValue ?: UNAVAILABLE, weight = VALUE_WEIGHT, style = value)
        Box(Modifier.weight(BADGE_WEIGHT), contentAlignment = Alignment.CenterEnd) { VariationBadge(item) }
    }
}

/** Um investimento em cartão, para tela estreita. */
@Composable
private fun InvestmentCard(
    item: PositionItem,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Compra em ${item.purchasedAt}", style = MaterialTheme.typography.titleSmall)
            VariationBadge(item)
        }
        ValueRow("Valor investido", item.investedAmount)
        ValueRow("Preço de compra", item.purchasePrice)
        ValueRow("Quantidade", item.btcQuantity)
        ValueRow("Valor bruto atual", item.currentGrossValue ?: UNAVAILABLE)
    }
}

/** Selo da variação; o sinal vai no texto, a cor só reforça (ganho, perda ou estável). */
@Composable
private fun VariationBadge(
    item: PositionItem,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) =
        when (item.trend) {
            VariationTrend.GAIN -> colors.primaryContainer to colors.onPrimaryContainer
            VariationTrend.LOSS -> colors.errorContainer to colors.onErrorContainer
            VariationTrend.NONE, null -> colors.surfaceContainerHigh to colors.onSurfaceVariant
        }
    PillBadge(
        text = item.variation ?: UNAVAILABLE,
        containerColor = container,
        contentColor = content,
        modifier = modifier,
    )
}

private val CENTER = Alignment.CenterVertically
internal const val UNAVAILABLE = "Indisponível"
private const val ROW_MIN_HEIGHT = 44
private const val DATE_WEIGHT = 1.2f
private const val VALUE_WEIGHT = 1f
private const val BADGE_WEIGHT = 0.8f
