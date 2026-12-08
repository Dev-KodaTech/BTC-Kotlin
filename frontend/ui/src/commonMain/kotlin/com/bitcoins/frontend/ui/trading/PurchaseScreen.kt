package com.bitcoins.frontend.ui.trading

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.bitcoins.frontend.core.components.AmountField
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.trading.PurchaseConfirmation
import com.bitcoins.frontend.state.trading.PurchaseUiState
import com.bitcoins.frontend.state.trading.PurchaseViewModel
import com.bitcoins.frontend.ui.BalanceCard
import com.bitcoins.frontend.ui.OperationLayout
import com.bitcoins.frontend.ui.QuickAmount
import com.bitcoins.frontend.ui.QuickAmounts
import com.bitcoins.frontend.ui.QuoteReferenceCard
import com.bitcoins.frontend.ui.actionLabel

/**
 * Tela de compra (US4): valor em reais, com atalhos de valor, e ao lado o saldo e a cotação atual.
 * Não há estimativa de quantidade: a compra usa a cotação do momento em que é efetivada, e o
 * resultado vem da resposta da API.
 */
@Composable
fun PurchaseScreen(
    viewModel: PurchaseViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    PurchaseContent(
        state = state,
        actions = PurchaseActions(onAmountChange = viewModel::onAmountChange, onSubmit = viewModel::submit),
        modifier = modifier,
    )
}

/** Ações da tela de compra. */
class PurchaseActions(
    val onAmountChange: (String) -> Unit,
    val onSubmit: () -> Unit,
)

@Composable
private fun PurchaseContent(
    state: PurchaseUiState,
    actions: PurchaseActions,
    modifier: Modifier = Modifier,
) {
    val quote = state.quote
    val available = quote as? QuoteUiState.Available
    OperationLayout(
        title = "Comprar bitcoin",
        subtitle =
            "A compra usa a cotação da fonte no momento da confirmação; a quantidade comprada aparece ao concluir.",
        aside = {
            BalanceCard(balance = state.balance, loadError = state.loadError)
            QuoteReferenceCard(
                quote = quote,
                label = "Preço do bitcoin para compra",
                price = available?.sellPrice,
                accent = MaterialTheme.colorScheme.primary,
            )
        },
        modifier = modifier,
        notices = {
            state.error?.let { ErrorNotice(it) }
            state.confirmation?.let { PurchaseConfirmationCard(it) }
            available?.takeIf { it.stale }?.let { StaleQuoteNotice(it.quotedAt) }
        },
    ) {
        AmountField(
            value = state.amount,
            onValueChange = actions.onAmountChange,
            label = "Valor a investir",
            error = state.amountError,
            enabled = !state.submitting,
        )
        QuickAmounts(
            onPick = actions.onAmountChange,
            enabled = !state.submitting,
            // O saldo já vem formatado (`R$ 5.000,00`); sem o prefixo é o texto que o campo aceita.
            extra = state.balance?.let { QuickAmount(label = "Tudo", amount = it.removePrefix("R$ ")) },
        )
        PrimaryButton(
            text = actionLabel("Comprar", state.amount),
            onClick = actions.onSubmit,
            loading = state.submitting,
        )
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
