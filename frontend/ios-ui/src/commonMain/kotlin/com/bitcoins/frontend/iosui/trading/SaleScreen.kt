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
import com.bitcoins.frontend.state.trading.SaleConfirmation
import com.bitcoins.frontend.state.trading.SaleViewModel
import kotlinx.coroutines.flow.Flow

/**
 * Venda (US3 cenários 4, 5, 6 e 8): alternância Comprar | Vender, valor atual da posição e cotação
 * de referência (com o aviso de cotação defasada), valores rápidos (com "Máx" = a posição inteira) e
 * o fluxo comum de operação, com o valor em destaque e a quantidade aproximada de bitcoin pela
 * cotação de referência. A estimativa é só orientação: a confirmação mostra a quantidade vendida, o valor
 * efetivamente resgatado (que pode ser alguns centavos menor que o pedido, FR-035) e o
 * reinvestimento residual, como a API os devolveu.
 *
 * [positionValue] é o valor bruto atual da posição já lida na aba (`null` sem cotação ou antes da
 * leitura). Depois da venda confirmada, [onBackToPosition] volta à lista, já atualizada.
 * [onSwitchToPurchase] leva à compra, na aba Início (FR-006a).
 */
@Composable
fun SaleScreen(
    viewModel: SaleViewModel,
    positionValue: String?,
    connectivity: Connectivity,
    refreshTriggers: Flow<RefreshReason>,
    callbacks: OperationCallbacks,
    onBackToPosition: () -> Unit,
    onSwitchToPurchase: () -> Unit,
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
        quickAmounts = quickAmounts(QUICK_100, QUICK_500, QUICK_1000).plusMax(maxAmount(positionValue)),
        switcher = {
            OperationSwitcher(
                current = OperationKind.SALE,
                onSwitch = { onSwitchToPurchase() },
                enabled = !state.submitting && !state.pendingRequest,
            )
        },
        question = "Quanto você quer resgatar?",
        estimate = { neutral ->
            (state.quote as? QuoteUiState.Available)?.let { AmountMath.bitcoinFor(neutral, it.buyPrice) }
        },
        footnote = QUOTE_MAY_CHANGE,
        reference = { ReferenceCard(positionValue, state.quote) },
        confirmation = {
            state.confirmation?.let { SaleConfirmationCard(it) }
            OutlinedButton(onClick = onBackToPosition, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                Text(BACK_TO_POSITION)
            }
        },
    )
}

@Composable
private fun ReferenceCard(
    positionValue: String?,
    quote: QuoteUiState,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        ReferenceLine("Valor atual da posição") {
            positionValue?.let { CurrencyText(it, style = MaterialTheme.typography.titleMedium) }
                ?: Text(UNAVAILABLE)
        }
        when (quote) {
            QuoteUiState.Loading -> {
                LoadingState()
            }

            is QuoteUiState.Available -> {
                ReferenceLine("Você recebe por 1 BTC") {
                    CurrencyText(quote.buyPrice, style = MaterialTheme.typography.titleMedium)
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
private fun SaleConfirmationCard(
    confirmation: SaleConfirmation,
    modifier: Modifier = Modifier,
) {
    OutcomeCard(SALE_DONE, modifier = modifier) {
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
