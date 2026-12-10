package com.bitcoins.frontend.iosui.trading

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.MinTouchTarget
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
import com.bitcoins.frontend.state.trading.SaleConfirmation
import com.bitcoins.frontend.state.trading.SaleViewModel
import kotlinx.coroutines.flow.Flow

/**
 * Venda (US3 cenários 4, 5, 6 e 8): valor atual da posição e cotação de referência (com o aviso de
 * cotação defasada) e o fluxo comum de operação. Nada é estimado: a confirmação mostra a quantidade
 * vendida, o valor efetivamente resgatado (que pode ser alguns centavos menor que o pedido, FR-035) e
 * o reinvestimento residual, como a API os devolveu.
 *
 * [positionValue] é o valor bruto atual da posição já lida na aba (`null` sem cotação ou antes da
 * leitura). Depois da venda confirmada, [onBackToPosition] volta à lista, já atualizada.
 */
@Composable
fun SaleScreen(
    viewModel: SaleViewModel,
    positionValue: String?,
    connectivity: Connectivity,
    refreshTriggers: Flow<RefreshReason>,
    callbacks: OperationCallbacks,
    onBackToPosition: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    RefreshOnTriggers(refreshTriggers, viewModel::refresh)
    OperationScaffold(
        form =
            OperationForm(
                kind = OperationKind.SALE,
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
            PositionValueCard(positionValue)
            ReferenceQuoteCard(state.quote)
        },
        confirmation = {
            state.confirmation?.let { SaleConfirmationCard(it) }
            OutlinedButton(onClick = onBackToPosition, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                Text(BACK_TO_POSITION)
            }
        },
    )
}

@Composable
private fun PositionValueCard(
    positionValue: String?,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier, highlighted = true) {
        CardTitle("Valor atual da posição")
        positionValue?.let { CurrencyText(it, style = MaterialTheme.typography.headlineSmall) }
            ?: Text(UNAVAILABLE)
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
                ValueLine("Você recebe ao vender") { CurrencyText(quote.buyPrice) }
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
private fun SaleConfirmationCard(
    confirmation: SaleConfirmation,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        CardTitle(SALE_DONE)
        ValueLine("Valor pedido") { CurrencyText(confirmation.requestedAmount) }
        ValueLine("Valor resgatado") { CurrencyText(confirmation.redeemedAmount) }
        ValueLine("Quantidade vendida") { BitcoinText(confirmation.btcQuantitySold) }
        ValueLine("Cotação usada") { CurrencyText(confirmation.price) }
        ValueLine("Novo saldo") { CurrencyText(confirmation.balance) }
        ValueLine("Data e hora") { DateTimeText(confirmation.occurredAt) }
        confirmation.reinvestment?.let { reinvestment ->
            CardTitle("Reinvestimento da sobra")
            Text(
                "A sobra de bitcoin do último investimento alcançado continua investida, com a data e o " +
                    "preço da compra original.",
                style = MaterialTheme.typography.bodySmall,
            )
            ValueLine("Quantidade reinvestida") { BitcoinText(reinvestment.btcQuantity) }
            ValueLine("Valor investido") { CurrencyText(reinvestment.investedAmount) }
            ValueLine("Preço de compra") { CurrencyText(reinvestment.purchasePrice) }
            ValueLine("Compra em") { DateTimeText(reinvestment.purchasedAt) }
        }
    }
}

internal const val SALE_DONE = "Venda realizada"
internal const val BACK_TO_POSITION = "Ver posição"
