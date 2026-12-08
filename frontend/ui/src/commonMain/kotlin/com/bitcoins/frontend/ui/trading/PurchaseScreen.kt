package com.bitcoins.frontend.ui.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bitcoins.frontend.core.components.AmountField
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.trading.PurchaseConfirmation
import com.bitcoins.frontend.state.trading.PurchaseUiState
import com.bitcoins.frontend.state.trading.PurchaseViewModel
import com.bitcoins.frontend.ui.FormColumn

/**
 * Tela de compra (US4): saldo, cotação atual e valor em reais. Não há estimativa de quantidade: a
 * compra usa a cotação do momento em que é efetivada, e o resultado vem da resposta da API.
 */
@Composable
fun PurchaseScreen(
    viewModel: PurchaseViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    PurchaseContent(
        state = state,
        actions =
            PurchaseActions(
                onAmountChange = viewModel::onAmountChange,
                onSubmit = viewModel::submit,
                onBack = onBack,
            ),
        modifier = modifier,
    )
}

/** Ações da tela de compra. */
class PurchaseActions(
    val onAmountChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onBack: () -> Unit,
)

@Composable
private fun PurchaseContent(
    state: PurchaseUiState,
    actions: PurchaseActions,
    modifier: Modifier = Modifier,
) {
    FormColumn(modifier) {
        Text("Comprar bitcoin", style = MaterialTheme.typography.headlineSmall)
        Text(
            "A compra usa a cotação da fonte no momento da confirmação; a quantidade comprada aparece ao concluir.",
            style = MaterialTheme.typography.bodyMedium,
        )
        state.error?.let { ErrorNotice(it) }
        state.confirmation?.let { PurchaseConfirmationCard(it) }
        ReferenceCard(state)
        AmountField(
            value = state.amount,
            onValueChange = actions.onAmountChange,
            label = "Valor a investir",
            error = state.amountError,
            enabled = !state.submitting,
        )
        PrimaryButton(text = "Comprar", onClick = actions.onSubmit, loading = state.submitting)
        TextButton(onClick = actions.onBack) { Text("Voltar ao início") }
    }
}

/** Saldo disponível e preço de venda da fonte, para referência antes de comprar. */
@Composable
private fun ReferenceCard(
    state: PurchaseUiState,
    modifier: Modifier = Modifier,
) {
    val quote = state.quote
    (quote as? QuoteUiState.Available)?.takeIf { it.stale }?.let { StaleQuoteNotice(it.quotedAt) }
    BitcoinsCard(modifier = modifier) {
        state.loadError?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        ValueRow(label = "Saldo disponível", value = state.balance)
        when (quote) {
            QuoteUiState.Loading -> {
                LoadingState()
            }

            is QuoteUiState.Unavailable -> {
                Text(quote.message, style = MaterialTheme.typography.bodyMedium)
            }

            is QuoteUiState.Available -> {
                ValueRow(label = "Preço do bitcoin para compra", value = quote.sellPrice)
                Text(
                    "Cotação de ${quote.quotedAt}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ValueRow(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value ?: "—", style = MaterialTheme.typography.titleMedium.tabular())
    }
}

@Composable
private fun PurchaseConfirmationCard(
    confirmation: PurchaseConfirmation,
    modifier: Modifier = Modifier,
) {
    val values = MaterialTheme.typography.bodyLarge.tabular()
    BitcoinsCard(modifier = modifier, highlighted = true) {
        Text("Compra realizada", style = MaterialTheme.typography.titleMedium)
        Text("Valor investido: ${confirmation.investedAmount}", style = values)
        Text("Quantidade comprada: ${confirmation.btcQuantity}", style = values)
        Text("Preço do bitcoin: ${confirmation.price}", style = values)
        Text("Novo saldo: ${confirmation.balance}", style = values)
        Text("Em ${confirmation.occurredAt}", style = MaterialTheme.typography.bodyMedium)
    }
}
