package com.bitcoins.frontend.iosui.account

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.OperationCallbacks
import com.bitcoins.frontend.iosui.common.OperationForm
import com.bitcoins.frontend.iosui.common.OperationKind
import com.bitcoins.frontend.iosui.common.OperationScaffold
import com.bitcoins.frontend.iosui.common.OutcomeCard
import com.bitcoins.frontend.iosui.common.ReferenceLine
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.iosui.common.quickAmounts
import com.bitcoins.frontend.state.account.DepositConfirmation
import com.bitcoins.frontend.state.account.DepositViewModel
import com.bitcoins.frontend.state.platform.Connectivity
import com.bitcoins.frontend.state.platform.RefreshReason
import kotlinx.coroutines.flow.Flow

/**
 * Depósito (US2 cenário 1): saldo atual para referência, valores rápidos e o fluxo comum de
 * operação; a confirmação mostra o valor depositado, o novo saldo e a data e hora devolvidos pela
 * API. Os reais são fictícios: o aviso deixa isso claro ao iniciante.
 */
@Composable
fun DepositScreen(
    viewModel: DepositViewModel,
    connectivity: Connectivity,
    refreshTriggers: Flow<RefreshReason>,
    callbacks: OperationCallbacks,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    RefreshOnTriggers(refreshTriggers, viewModel::refresh)
    OperationScaffold(
        form =
            OperationForm(
                kind = OperationKind.DEPOSIT,
                amount = state.amount,
                amountError = state.amountError,
                error = state.error,
                submitting = state.submitting,
                outcome = state.outcome,
                pendingRequest = state.pendingRequest,
            ),
        connectivity = connectivity,
        onAmountChange = viewModel::onAmountChange,
        onSubmit = viewModel::submit,
        onAbandon = viewModel::abandon,
        callbacks = callbacks,
        modifier = modifier,
        quickAmounts = quickAmounts(QUICK_500, QUICK_1000, QUICK_5000, QUICK_10000),
        question = "Quanto você quer depositar?",
        reference = {
            BitcoinsCard {
                ReferenceLine("Saldo disponível") {
                    val balance = state.balance
                    when {
                        balance != null -> CurrencyText(balance, style = MaterialTheme.typography.titleMedium)
                        state.loadError == null -> LoadingState()
                        else -> Unit
                    }
                }
                state.loadError?.let { ErrorNotice(it) }
                Text(
                    SIMULATED_MONEY,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmation = { state.confirmation?.let { DepositConfirmationCard(it) } },
    )
}

@Composable
private fun DepositConfirmationCard(
    confirmation: DepositConfirmation,
    modifier: Modifier = Modifier,
) {
    OutcomeCard("Depósito realizado", modifier = modifier) {
        ValueLine("Valor depositado") { CurrencyText(confirmation.amount) }
        ValueLine("Novo saldo") { CurrencyText(confirmation.balance) }
        ValueLine("Data e hora") { DateTimeText(confirmation.occurredAt) }
    }
}

internal const val SIMULATED_MONEY = "Os reais aqui são fictícios, só para treinar: nenhuma cobrança é feita."
private const val QUICK_500 = 500
private const val QUICK_1000 = 1_000
private const val QUICK_5000 = 5_000
private const val QUICK_10000 = 10_000
