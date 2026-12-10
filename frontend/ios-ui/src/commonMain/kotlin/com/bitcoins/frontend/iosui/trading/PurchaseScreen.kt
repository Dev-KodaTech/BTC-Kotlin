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
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.OperationCallbacks
import com.bitcoins.frontend.iosui.common.OperationForm
import com.bitcoins.frontend.iosui.common.OperationKind
import com.bitcoins.frontend.iosui.common.OperationScaffold
import com.bitcoins.frontend.iosui.common.OperationSwitcher
import com.bitcoins.frontend.iosui.common.OutcomeCard
import com.bitcoins.frontend.iosui.common.QUOTE_MAY_CHANGE
import com.bitcoins.frontend.iosui.common.ReferenceLine
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.iosui.common.maxAmount
import com.bitcoins.frontend.iosui.common.plusMax
import com.bitcoins.frontend.iosui.common.quickAmounts
import com.bitcoins.frontend.state.AmountMath
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.platform.Connectivity
import com.bitcoins.frontend.state.platform.RefreshReason
import com.bitcoins.frontend.state.trading.PurchaseConfirmation
import com.bitcoins.frontend.state.trading.PurchaseUiState
import com.bitcoins.frontend.state.trading.PurchaseViewModel
import kotlinx.coroutines.flow.Flow

/**
 * Compra (US2 cenários 3 e 4): alternância Comprar | Vender, o valor em destaque com a quantidade
 * aproximada de bitcoin pela cotação de referência, valores rápidos (com "Máx" = o saldo), saldo e
 * cotação de referência (com o aviso de cotação defasada) e o fluxo comum de operação. A estimativa
 * é só orientação: a confirmação mostra o valor investido, a quantidade e a cotação usada que a API
 * devolveu. [onSwitchToSale] leva à venda, na aba Posição (FR-006a).
 */
@Composable
fun PurchaseScreen(
    viewModel: PurchaseViewModel,
    connectivity: Connectivity,
    refreshTriggers: Flow<RefreshReason>,
    callbacks: OperationCallbacks,
    onSwitchToSale: () -> Unit,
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
        quickAmounts = quickAmounts(QUICK_100, QUICK_500, QUICK_1000).plusMax(maxAmount(state.balance)),
        switcher = {
            OperationSwitcher(
                current = OperationKind.PURCHASE,
                onSwitch = { onSwitchToSale() },
                enabled = !state.submitting && !state.pendingRequest,
            )
        },
        question = "Quanto você quer investir?",
        estimate = { neutral ->
            (state.quote as? QuoteUiState.Available)?.let { AmountMath.bitcoinFor(neutral, it.sellPrice) }
        },
        footnote = QUOTE_MAY_CHANGE,
        reference = { ReferenceCard(state) },
        confirmation = { state.confirmation?.let { PurchaseConfirmationCard(it) } },
    )
}

@Composable
private fun ReferenceCard(
    state: PurchaseUiState,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        ReferenceLine("Livre para comprar") {
            val balance = state.balance
            when {
                balance != null -> CurrencyText(balance, style = MaterialTheme.typography.titleMedium)
                state.loadError == null -> LoadingState()
                else -> Unit
            }
        }
        state.loadError?.let { ErrorNotice(it) }
        when (val quote = state.quote) {
            QuoteUiState.Loading -> {
                LoadingState()
            }

            is QuoteUiState.Available -> {
                ReferenceLine("Você paga por 1 BTC") {
                    CurrencyText(quote.sellPrice, style = MaterialTheme.typography.titleMedium)
                }
                ReferenceLine("Cotação de") { DateTimeText(quote.quotedAt) }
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
    OutcomeCard("Compra realizada", modifier = modifier) {
        ValueLine("Valor investido") { CurrencyText(confirmation.investedAmount) }
        ValueLine("Quantidade comprada") { BitcoinText(confirmation.btcQuantity) }
        ValueLine("Cotação usada") { CurrencyText(confirmation.price) }
        ValueLine("Novo saldo") { CurrencyText(confirmation.balance) }
        ValueLine("Data e hora") { DateTimeText(confirmation.occurredAt) }
    }
}

internal const val QUICK_100 = 100
internal const val QUICK_500 = 500
internal const val QUICK_1000 = 1_000
