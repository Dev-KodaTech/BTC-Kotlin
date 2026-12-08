package com.bitcoins.frontend.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.TextInputField
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.account.StatementItem
import com.bitcoins.frontend.state.account.StatementUiState
import com.bitcoins.frontend.state.account.StatementViewModel
import com.bitcoins.frontend.ui.FormColumn

/**
 * Tela de extrato (US7): filtro de período (vazio, os últimos 90 dias), movimentações do período da
 * mais recente para a mais antiga, cada uma com os campos do seu tipo, e paginação com o total.
 */
@Composable
fun StatementScreen(
    viewModel: StatementViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    FormColumn(modifier) {
        Text("Extrato", style = MaterialTheme.typography.headlineSmall)
        PeriodFilter(
            state = state,
            actions =
                PeriodFilterActions(
                    onFromChange = viewModel::onFromChange,
                    onToChange = viewModel::onToChange,
                    onApply = viewModel::applyFilter,
                    onClear = viewModel::clearFilter,
                ),
        )
        state.error?.let { ErrorNotice(it) }
        Text(
            "${state.periodDescription}: ${state.totalItems} movimentação(ões)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            state.loading && !state.loaded -> LoadingState()
            state.empty -> EmptyStatement()
            else -> state.items.forEach { MovementCard(it) }
        }
        Pagination(state, onPrevious = viewModel::previousPage, onNext = viewModel::nextPage)
        TextButton(onClick = onBack) { Text("Voltar ao início") }
    }
}

/** Ações do filtro de período, entregues pela tela a partir do ViewModel. */
private class PeriodFilterActions(
    val onFromChange: (String) -> Unit,
    val onToChange: (String) -> Unit,
    val onApply: () -> Unit,
    val onClear: () -> Unit,
)

@Composable
private fun PeriodFilter(
    state: StatementUiState,
    actions: PeriodFilterActions,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Text("Período", style = MaterialTheme.typography.titleMedium)
        Text(
            "Datas no formato DD/MM/AAAA. Sem datas, mostra os últimos 90 dias.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextInputField(
            value = state.fromInput,
            onValueChange = actions.onFromChange,
            label = "Data inicial",
            placeholder = "DD/MM/AAAA",
            error = state.fromError,
        )
        TextInputField(
            value = state.toInput,
            onValueChange = actions.onToChange,
            label = "Data final",
            placeholder = "DD/MM/AAAA",
            error = state.toError,
        )
        PrimaryButton(text = "Filtrar", onClick = actions.onApply, loading = state.loading)
        TextButton(onClick = actions.onClear, enabled = !state.loading) { Text("Últimos 90 dias") }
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

/** Uma movimentação: tipo, data e hora e os valores do tipo (data-model.md seção 2.5). */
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
            Text(item.typeLabel, style = MaterialTheme.typography.titleSmall)
            Text(
                item.occurredAt,
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ValueRow("Valor", item.brlAmount)
        item.btcQuantity?.let { ValueRow("Quantidade", it) }
        val price = item.price
        val priceLabel = item.priceLabel
        if (price != null && priceLabel != null) ValueRow(priceLabel, price)
        item.originInvestmentId?.let { ValueRow("Investimento de origem", it) }
    }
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
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = onPrevious, enabled = state.hasPrevious && !state.loading) { Text("Anterior") }
        Text(description, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onNext, enabled = state.hasNext && !state.loading) { Text("Próxima") }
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
