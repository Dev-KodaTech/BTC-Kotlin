package com.bitcoins.frontend.ui.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.AmountField
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.BitcoinsAccents
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.trading.ReinvestmentSummary
import com.bitcoins.frontend.state.trading.SaleConfirmation
import com.bitcoins.frontend.state.trading.SaleUiState
import com.bitcoins.frontend.state.trading.SaleViewModel
import com.bitcoins.frontend.ui.BalanceCard
import com.bitcoins.frontend.ui.OperationLayout
import com.bitcoins.frontend.ui.QuickAmounts
import com.bitcoins.frontend.ui.QuoteReferenceCard
import com.bitcoins.frontend.ui.actionLabel

/**
 * Tela de venda (US6): valor em reais a resgatar, com atalhos de valor, e ao lado o saldo, a cotação
 * atual e o resumo de como a venda funciona. Não há estimativa: a venda usa a cotação do momento em
 * que é efetivada, e o valor resgatado, a quantidade vendida e o reinvestimento vêm da resposta da API.
 */
@Composable
fun SaleScreen(
    viewModel: SaleViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    SaleContent(
        state = state,
        actions = SaleActions(onAmountChange = viewModel::onAmountChange, onSubmit = viewModel::submit),
        modifier = modifier,
    )
}

/** Ações da tela de venda. */
class SaleActions(
    val onAmountChange: (String) -> Unit,
    val onSubmit: () -> Unit,
)

@Composable
private fun SaleContent(
    state: SaleUiState,
    actions: SaleActions,
    modifier: Modifier = Modifier,
) {
    val quote = state.quote
    val available = quote as? QuoteUiState.Available
    OperationLayout(
        title = "Vender bitcoin",
        subtitle =
            "A venda usa a cotação da fonte no momento da confirmação e o valor resgatado volta para o seu saldo.",
        aside = {
            BalanceCard(balance = state.balance, loadError = state.loadError)
            QuoteReferenceCard(
                quote = quote,
                label = "Preço do bitcoin para venda",
                price = available?.buyPrice,
                accent = BitcoinsAccents.sell,
            )
            SaleStepsCard()
        },
        modifier = modifier,
        notices = {
            state.error?.let { ErrorNotice(it) }
            state.confirmation?.let { SaleConfirmationCard(it) }
            available?.takeIf { it.stale }?.let { StaleQuoteNotice(it.quotedAt) }
        },
    ) {
        AmountField(
            value = state.amount,
            onValueChange = actions.onAmountChange,
            label = "Valor a resgatar",
            error = state.amountError,
            enabled = !state.submitting,
        )
        QuickAmounts(onPick = actions.onAmountChange, enabled = !state.submitting)
        PrimaryButton(
            text = actionLabel("Vender", state.amount),
            onClick = actions.onSubmit,
            loading = state.submitting,
            containerColor = BitcoinsAccents.sell,
        )
    }
}

/** Como a venda liquida os investimentos (FR-034), em três passos. */
@Composable
private fun SaleStepsCard(modifier: Modifier = Modifier) {
    BitcoinsCard(modifier = modifier) {
        Text("Como a venda funciona", style = MaterialTheme.typography.titleSmall)
        SaleStep(number = 1, text = "Liquida seus investimentos do mais antigo para o mais recente.")
        SaleStep(number = 2, text = "Usa a cotação da fonte no momento da confirmação.")
        SaleStep(
            number = 3,
            text = "Se sobrar bitcoin do último, ele é reinvestido com a data e o preço originais.",
        )
    }
}

@Composable
private fun SaleStep(
    number: Int,
    text: String,
    modifier: Modifier = Modifier,
) {
    val style = MaterialTheme.typography.bodyMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$number.", style = style.tabular(), color = color)
        Text(text, style = style, color = color)
    }
}

@Composable
private fun SaleConfirmationCard(
    confirmation: SaleConfirmation,
    modifier: Modifier = Modifier,
) {
    val values = MaterialTheme.typography.bodyLarge.tabular()
    BitcoinsCard(modifier = modifier, highlighted = true) {
        Text("Venda realizada", style = MaterialTheme.typography.titleMedium)
        Text("Valor pedido: ${confirmation.requestedAmount}", style = values)
        Text("Valor resgatado: ${confirmation.redeemedAmount}", style = values)
        Text("Quantidade vendida: ${confirmation.btcQuantitySold}", style = values)
        Text("Preço do bitcoin: ${confirmation.price}", style = values)
        Text("Investimentos liquidados: ${confirmation.liquidatedInvestments}", style = values)
        Text("Novo saldo: ${confirmation.balance}", style = values)
        Text("Em ${confirmation.occurredAt}", style = MaterialTheme.typography.bodyMedium)
        confirmation.reinvestment?.let { ReinvestmentDetails(it) }
    }
}

@Composable
private fun ReinvestmentDetails(
    reinvestment: ReinvestmentSummary,
    modifier: Modifier = Modifier,
) {
    val values = MaterialTheme.typography.bodyLarge.tabular()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Sobra reinvestida", style = MaterialTheme.typography.titleSmall)
        Text("Quantidade: ${reinvestment.btcQuantity}", style = values)
        Text("Valor a preço original: ${reinvestment.investedAmount}", style = values)
        Text("Preço original: ${reinvestment.purchasePrice}", style = values)
        Text("Data de compra original: ${reinvestment.purchasedAt}", style = MaterialTheme.typography.bodyMedium)
    }
}
