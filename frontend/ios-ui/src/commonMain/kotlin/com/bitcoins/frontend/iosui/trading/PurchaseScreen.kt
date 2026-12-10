package com.bitcoins.frontend.iosui.trading

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.iosui.common.BitcoinText
import com.bitcoins.frontend.iosui.common.CardTitle
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.OperationCallbacks
import com.bitcoins.frontend.iosui.common.OperationForm
import com.bitcoins.frontend.iosui.common.OperationKind
import com.bitcoins.frontend.iosui.common.OperationScaffold
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.platform.Connectivity
import com.bitcoins.frontend.state.platform.RefreshReason
import com.bitcoins.frontend.state.trading.PurchaseConfirmation
import com.bitcoins.frontend.state.trading.PurchaseUiState
import com.bitcoins.frontend.state.trading.PurchaseViewModel
import kotlinx.coroutines.flow.Flow

/**
 * Compra (US2 cenários 3 e 4): saldo e cotação de referência (com o aviso de cotação defasada) e o
 * fluxo comum de operação. Nenhuma quantidade é estimada: a confirmação mostra o valor investido, a
 * quantidade e a cotação usada que a API devolveu.
 */
@Composable
fun PurchaseScreen(
    viewModel: PurchaseViewModel,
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
                kind = OperationKind.PURCHASE,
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
            BalanceCard(state)
            ReferenceQuoteCard(state.quote)
        },
        confirmation = { state.confirmation?.let { PurchaseConfirmationCard(it) } },
    )
}

@Composable
private fun BalanceCard(
    state: PurchaseUiState,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier, highlighted = true) {
        CardTitle("Saldo disponível")
        val balance = state.balance
        when {
            balance != null -> CurrencyText(balance, style = MaterialTheme.typography.headlineSmall)
            state.loadError == null -> LoadingState()
            else -> Unit
        }
        state.loadError?.let { ErrorNotice(it) }
    }
}

@Composable
private fun ReferenceQuoteCard(
    quote: QuoteUiState,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        CardTitle("Cotação de referência")
        when (quote) {
            QuoteUiState.Loading -> {
                LoadingState()
            }

            is QuoteUiState.Available -> {
                ValueLine("Você paga para comprar") { CurrencyText(quote.sellPrice) }
                ValueLine("Cotação de") { DateTimeText(quote.quotedAt) }
                if (quote.stale) StaleQuoteNotice(quote.quotedAt)
            }

            is QuoteUiState.Unavailable -> {
                ErrorNotice(quote.message)
            }
        }
    }
}

@Composable
private fun PurchaseConfirmationCard(
    confirmation: PurchaseConfirmation,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        CardTitle("Compra realizada")
        ValueLine("Valor investido") { CurrencyText(confirmation.investedAmount) }
        ValueLine("Quantidade comprada") { BitcoinText(confirmation.btcQuantity) }
        ValueLine("Cotação usada") { CurrencyText(confirmation.price) }
        ValueLine("Novo saldo") { CurrencyText(confirmation.balance) }
        ValueLine("Data e hora") { DateTimeText(confirmation.occurredAt) }
    }
}
