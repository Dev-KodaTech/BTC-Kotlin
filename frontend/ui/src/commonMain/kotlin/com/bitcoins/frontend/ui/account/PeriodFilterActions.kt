package com.bitcoins.frontend.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.TextInputField
import com.bitcoins.frontend.state.account.StatementUiState

// Filtro de período do extrato: numa linha em tela larga, empilhado em tela estreita.

/** Ações do filtro de período, entregues pela tela a partir do ViewModel. */
internal class PeriodFilterActions(
    val onFromChange: (String) -> Unit,
    val onToChange: (String) -> Unit,
    val onApply: () -> Unit,
    val onClear: () -> Unit,
)

@Composable
internal fun PeriodFilter(
    state: StatementUiState,
    actions: PeriodFilterActions,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Text("Período", style = MaterialTheme.typography.titleMedium)
        Text(
            "Datas no formato DD/MM/AAAA. Sem datas, mostra os últimos 90 dias.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                FromField(state, actions, Modifier.weight(1f))
                ToField(state, actions, Modifier.weight(1f))
                // O campo com rótulo reserva 8 dp acima da borda; os botões descem o mesmo tanto.
                PrimaryButton(
                    text = "Filtrar",
                    onClick = actions.onApply,
                    loading = state.loading,
                    modifier =
                        Modifier
                            .padding(
                                top = FIELD_LABEL_INSET.dp,
                            ).width(FILTER_BUTTON_WIDTH.dp)
                            .height(FIELD_HEIGHT.dp),
                )
                TextButton(
                    onClick = actions.onClear,
                    enabled = !state.loading,
                    modifier = Modifier.padding(top = FIELD_LABEL_INSET.dp).height(FIELD_HEIGHT.dp),
                ) { Text("Últimos 90 dias") }
            }
        } else {
            FromField(state, actions)
            ToField(state, actions)
            PrimaryButton(text = "Filtrar", onClick = actions.onApply, loading = state.loading)
            TextButton(onClick = actions.onClear, enabled = !state.loading) { Text("Últimos 90 dias") }
        }
    }
}

@Composable
private fun FromField(
    state: StatementUiState,
    actions: PeriodFilterActions,
    modifier: Modifier = Modifier,
) {
    TextInputField(
        value = state.fromInput,
        onValueChange = actions.onFromChange,
        label = "Data inicial",
        placeholder = "DD/MM/AAAA",
        error = state.fromError,
        modifier = modifier,
    )
}

@Composable
private fun ToField(
    state: StatementUiState,
    actions: PeriodFilterActions,
    modifier: Modifier = Modifier,
) {
    TextInputField(
        value = state.toInput,
        onValueChange = actions.onToChange,
        label = "Data final",
        placeholder = "DD/MM/AAAA",
        error = state.toError,
        modifier = modifier,
    )
}

private const val FIELD_LABEL_INSET = 8
private const val FIELD_HEIGHT = 56
private const val FILTER_BUTTON_WIDTH = 140
