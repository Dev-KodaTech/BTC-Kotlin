package com.bitcoins.frontend.ui.account

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.bitcoins.frontend.core.components.AmountField
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.account.DepositConfirmation
import com.bitcoins.frontend.state.account.DepositUiState
import com.bitcoins.frontend.state.account.DepositViewModel
import com.bitcoins.frontend.ui.FormColumn

/** Tela de depósito (US2): valor em reais; concluído, mostra o valor depositado e o novo saldo. */
@Composable
fun DepositScreen(
    viewModel: DepositViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    DepositContent(
        state = state,
        actions =
            DepositActions(
                onAmountChange = viewModel::onAmountChange,
                onSubmit = viewModel::submit,
                onBack = onBack,
            ),
        modifier = modifier,
    )
}

/** Ações da tela de depósito. */
class DepositActions(
    val onAmountChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onBack: () -> Unit,
)

@Composable
private fun DepositContent(
    state: DepositUiState,
    actions: DepositActions,
    modifier: Modifier = Modifier,
) {
    FormColumn(modifier) {
        Text("Depositar", style = MaterialTheme.typography.headlineSmall)
        Text("O valor entra no seu saldo na hora.", style = MaterialTheme.typography.bodyMedium)
        state.error?.let { ErrorNotice(it) }
        state.confirmation?.let { DepositConfirmationCard(it) }
        AmountField(
            value = state.amount,
            onValueChange = actions.onAmountChange,
            label = "Valor do depósito",
            error = state.amountError,
            enabled = !state.submitting,
        )
        PrimaryButton(text = "Depositar", onClick = actions.onSubmit, loading = state.submitting)
        TextButton(onClick = actions.onBack) { Text("Voltar ao início") }
    }
}

@Composable
private fun DepositConfirmationCard(
    confirmation: DepositConfirmation,
    modifier: Modifier = Modifier,
) {
    val values = MaterialTheme.typography.bodyLarge.tabular()
    BitcoinsCard(modifier = modifier, highlighted = true) {
        Text("Depósito realizado", style = MaterialTheme.typography.titleMedium)
        Text("Valor depositado: ${confirmation.amount}", style = values)
        Text("Novo saldo: ${confirmation.balance}", style = values)
        Text("Em ${confirmation.occurredAt}", style = MaterialTheme.typography.bodyMedium)
    }
}
