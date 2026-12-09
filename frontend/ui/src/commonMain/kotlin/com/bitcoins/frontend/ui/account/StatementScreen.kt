package com.bitcoins.frontend.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.bitcoins.frontend.core.components.LabeledValue
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.theme.BitcoinsAccents
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.account.StatementItem
import com.bitcoins.frontend.state.account.StatementUiState
import com.bitcoins.frontend.state.account.StatementViewModel
import com.bitcoins.frontend.ui.PageLayout
import com.bitcoins.frontend.ui.PillBadge
import com.bitcoins.frontend.ui.ValueRow
import com.bitcoins.shared.contracts.MovementType

/**
 * Tela de extrato (US7): filtro de período (vazio, os últimos 90 dias), movimentações do período da
 * mais recente para a mais antiga, cada uma com os campos do seu tipo, e paginação com o total. Em
 * tela larga o filtro fica numa linha e as movimentações numa lista única; em tela estreita, em cartões.
 */
@Composable
fun StatementScreen(
    viewModel: StatementViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    PageLayout(
        title = "Extrato",
        modifier = modifier,
        subtitle = "${state.periodDescription}: ${state.totalItemsDescription}",
    ) { wide ->
        PeriodFilter(
            state = state,
            actions =
                PeriodFilterActions(
                    onFromChange = viewModel::onFromChange,
                    onToChange = viewModel::onToChange,
                    onApply = viewModel::applyFilter,
                    onClear = viewModel::clearFilter,
                ),
            wide = wide,
        )
        state.error?.let { ErrorNotice(it) }
        when {
            state.loading && !state.loaded -> LoadingState()
            state.empty -> EmptyStatement()
            wide -> MovementList(state.items)
            else -> state.items.forEach { MovementCard(it) }
        }
        Pagination(state, onPrevious = viewModel::previousPage, onNext = viewModel::nextPage)
    }
}

@Composable
private fun EmptyStatement(modifier: Modifier = Modifier) {
    BitcoinsCard(modifier = modifier) {
        Text("Nenhuma movimentação no período.", style = MaterialTheme.typography.titleMedium)
        Text(
            "Depósitos, compras, resgates e reinvestimentos aparecem aqui.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** As movimentações numa lista única, para tela larga: uma linha por movimentação. */
@Composable
private fun MovementList(
    items: List<StatementItem>,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MovementRow(item)
        }
    }
}

/** Tipo e data à esquerda; valor, quantidade e preço do tipo em colunas alinhadas à direita. */
@Composable
private fun MovementRow(
    item: StatementItem,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(TYPE_WEIGHT), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MovementTypeBadge(item)
                OccurredAt(item)
            }
            LabeledValue("Valor", item.brlAmount, Modifier.weight(1f), alignEnd = true)
            OptionalValue("Quantidade", item.btcQuantity, Modifier.weight(1f))
            OptionalValue(item.priceLabel, item.price, Modifier.weight(1f))
        }
        item.originInvestmentId?.let { OriginInvestment(it) }
    }
}

/** Coluna de um valor que só alguns tipos têm; sem ele, o espaço da coluna fica vazio. */
@Composable
private fun OptionalValue(
    label: String?,
    value: String?,
    modifier: Modifier = Modifier,
) {
    if (label != null && value != null) {
        LabeledValue(label, value, modifier, alignEnd = true)
    } else {
        Spacer(modifier)
    }
}

/** Uma movimentação em cartão, para tela estreita (data-model.md seção 2.5). */
@Composable
private fun MovementCard(
    item: StatementItem,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MovementTypeBadge(item)
            OccurredAt(item)
        }
        ValueRow("Valor", item.brlAmount)
        item.btcQuantity?.let { ValueRow("Quantidade", it) }
        val price = item.price
        val priceLabel = item.priceLabel
        if (price != null && priceLabel != null) ValueRow(priceLabel, price)
        item.originInvestmentId?.let { OriginInvestment(it) }
    }
}

/** Selo do tipo; o nome vai no texto, a cor só ajuda a distinguir entradas, compras e resgates. */
@Composable
private fun MovementTypeBadge(
    item: StatementItem,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) =
        when (item.type) {
            MovementType.DEPOSIT -> colors.secondaryContainer to colors.onSecondaryContainer
            MovementType.PURCHASE -> colors.primaryContainer to colors.onPrimaryContainer
            MovementType.REDEMPTION -> BitcoinsAccents.sellContainer to BitcoinsAccents.onSellContainer
            MovementType.REINVESTMENT -> colors.surfaceContainerHighest to colors.onSurfaceVariant
        }
    PillBadge(text = item.typeLabel, containerColor = container, contentColor = content, modifier = modifier)
}

@Composable
private fun OccurredAt(
    item: StatementItem,
    modifier: Modifier = Modifier,
) {
    Text(
        item.occurredAt,
        style = MaterialTheme.typography.bodySmall.tabular(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** Identificador do investimento de origem do reinvestimento, numa linha própria para não quebrar. */
@Composable
private fun OriginInvestment(
    id: String,
    modifier: Modifier = Modifier,
) {
    Text(
        "Investimento de origem: $id",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun Pagination(
    state: StatementUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = state.pageDescription ?: return
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = onPrevious, enabled = state.hasPrevious && !state.loading) { Text("Anterior") }
        Text(description, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onNext, enabled = state.hasNext && !state.loading) { Text("Próxima") }
    }
}

private const val TYPE_WEIGHT = 1.3f
