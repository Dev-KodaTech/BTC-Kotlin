package com.bitcoins.frontend.ui.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.bitcoins.frontend.core.theme.BitcoinsShapes
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.trading.PositionItem
import com.bitcoins.frontend.state.trading.PositionUiState
import com.bitcoins.frontend.state.trading.PositionValuation
import com.bitcoins.frontend.state.trading.PositionViewModel
import com.bitcoins.frontend.state.trading.VariationTrend
import com.bitcoins.frontend.ui.FormColumn

/**
 * Tela de posição (US5): investimentos abertos do mais antigo para o mais recente, com data da
 * compra, valor investido, preço de compra, variação e valor bruto atual. Avisa quando a cotação
 * usada é a última conhecida (FR-029) ou quando não há cotação, e mostra o estado vazio.
 */
@Composable
fun PositionScreen(
    viewModel: PositionViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    PositionContent(state = state, onBack = onBack, modifier = modifier)
}

@Composable
private fun PositionContent(
    state: PositionUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FormColumn(modifier) {
        Text("Meus investimentos", style = MaterialTheme.typography.headlineSmall)
        state.error?.let { ErrorNotice(it) }
        ValuationNotice(state.valuation)
        when {
            state.loading && !state.loaded -> LoadingState()
            state.empty -> EmptyPosition()
            else -> state.investments.forEach { InvestmentCard(it) }
        }
        TextButton(onClick = onBack) { Text("Voltar ao início") }
    }
}

/** Cotação usada na avaliação: preço de compra da fonte, aviso de defasagem ou indisponibilidade. */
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
            Text(
                "Avaliado pelo preço de compra do bitcoin de ${valuation.buyPrice}, cotação de ${valuation.quotedAt}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
            VariationTrend.NONE, null -> colors.surface to colors.onSurfaceVariant
        }
    Surface(color = container, contentColor = content, shape = BitcoinsShapes.pill, modifier = modifier) {
        Text(
            item.variation ?: UNAVAILABLE,
            style = MaterialTheme.typography.labelLarge.tabular(),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyLarge.tabular())
    }
}

private const val UNAVAILABLE = "Indisponível"
