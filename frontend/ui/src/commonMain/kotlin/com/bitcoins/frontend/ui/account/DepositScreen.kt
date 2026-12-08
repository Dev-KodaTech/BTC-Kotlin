package com.bitcoins.frontend.ui.account

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.bitcoins.frontend.ui.BalanceCard
import com.bitcoins.frontend.ui.OperationLayout
import com.bitcoins.frontend.ui.QuickAmount
import com.bitcoins.frontend.ui.QuickAmounts
import com.bitcoins.frontend.ui.actionLabel

/**
 * Tela de depósito (US2): valor em reais, com atalhos de valor e o saldo ao lado; concluído, mostra o
 * valor depositado e o novo saldo.
 */
@Composable
fun DepositScreen(
    viewModel: DepositViewModel,
    onGoToPurchase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    DepositContent(
        state = state,
        actions =
            DepositActions(
                onAmountChange = viewModel::onAmountChange,
                onSubmit = viewModel::submit,
                onGoToPurchase = onGoToPurchase,
            ),
        modifier = modifier,
    )
}

/** Ações da tela de depósito. */
class DepositActions(
    val onAmountChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onGoToPurchase: () -> Unit,
)

@Composable
private fun DepositContent(
    state: DepositUiState,
    actions: DepositActions,
    modifier: Modifier = Modifier,
) {
    OperationLayout(
        title = "Depositar",
        subtitle = "O valor entra no seu saldo na hora.",
        aside = {
            BalanceCard(balance = state.balance, loadError = state.loadError)
            NextStepCard(onGoToPurchase = actions.onGoToPurchase)
        },
        modifier = modifier,
        notices = {
            state.error?.let { ErrorNotice(it) }
            state.confirmation?.let { DepositConfirmationCard(it) }
        },
    ) {
        AmountField(
            value = state.amount,
            onValueChange = actions.onAmountChange,
            label = "Valor do depósito",
            error = state.amountError,
            enabled = !state.submitting,
        )
        QuickAmounts(
            onPick = actions.onAmountChange,
            enabled = !state.submitting,
            extra = QuickAmount(label = "R$ 5.000", amount = "5.000,00"),
        )
        PrimaryButton(
            text = actionLabel("Depositar", state.amount),
            onClick = actions.onSubmit,
            loading = state.submitting,
        )
    }
}

@Composable
private fun NextStepCard(
    onGoToPurchase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Text("Depois de depositar", style = MaterialTheme.typography.titleSmall)
        Text(
            "Com o saldo na conta você já pode comprar bitcoin pela cotação do momento.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onGoToPurchase) { Text("Comprar bitcoin") }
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
