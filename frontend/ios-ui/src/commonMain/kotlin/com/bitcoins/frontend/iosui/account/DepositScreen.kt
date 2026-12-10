package com.bitcoins.frontend.iosui.account

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.iosui.common.CardTitle
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.OperationCallbacks
import com.bitcoins.frontend.iosui.common.OperationForm
import com.bitcoins.frontend.iosui.common.OperationKind
import com.bitcoins.frontend.iosui.common.OperationScaffold
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.state.account.DepositConfirmation
import com.bitcoins.frontend.state.account.DepositViewModel
import com.bitcoins.frontend.state.platform.Connectivity
import com.bitcoins.frontend.state.platform.RefreshReason
import kotlinx.coroutines.flow.Flow

/**
 * Depósito (US2 cenário 1): saldo atual para referência e o fluxo comum de operação; a confirmação
 * mostra o valor depositado, o novo saldo e a data e hora devolvidos pela API.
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
        reference = {
            BitcoinsCard(highlighted = true) {
                CardTitle("Saldo disponível")
                val balance = state.balance
                when {
                    balance != null -> CurrencyText(balance, style = MaterialTheme.typography.headlineSmall)
                    state.loadError == null -> LoadingState()
                    else -> Unit
                }
                state.loadError?.let { ErrorNotice(it) }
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
    BitcoinsCard(modifier = modifier) {
        CardTitle("Depósito realizado")
        ValueLine("Valor depositado") { CurrencyText(confirmation.amount) }
        ValueLine("Novo saldo") { CurrencyText(confirmation.balance) }
        ValueLine("Data e hora") { DateTimeText(confirmation.occurredAt) }
    }
}
