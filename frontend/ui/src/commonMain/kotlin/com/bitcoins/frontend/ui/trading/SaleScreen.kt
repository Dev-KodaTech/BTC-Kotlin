package com.bitcoins.frontend.ui.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.AmountField
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.trading.ReinvestmentSummary
import com.bitcoins.frontend.state.trading.SaleConfirmation
import com.bitcoins.frontend.state.trading.SaleUiState
import com.bitcoins.frontend.state.trading.SaleViewModel
import com.bitcoins.frontend.ui.FormColumn

/**
 * Tela de venda (US6): saldo, cotação atual e valor em reais a resgatar. Não há estimativa: a venda
 * usa a cotação do momento em que é efetivada, e o valor resgatado, a quantidade vendida e o
 * reinvestimento vêm da resposta da API.
 */
@Composable
fun SaleScreen(
    viewModel: SaleViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    SaleContent(
        state = state,
        actions =
            SaleActions(
                onAmountChange = viewModel::onAmountChange,
                onSubmit = viewModel::submit,
                onBack = onBack,
            ),
        modifier = modifier,
    )
}

/** Ações da tela de venda. */
class SaleActions(
    val onAmountChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onBack: () -> Unit,
)

@Composable
private fun SaleContent(
    state: SaleUiState,
    actions: SaleActions,
    modifier: Modifier = Modifier,
) {
    FormColumn(modifier) {
        Text("Vender bitcoin", style = MaterialTheme.typography.headlineSmall)
        Text(
            "A venda liquida seus investimentos do mais antigo para o mais recente, pela cotação da fonte no " +
                "momento da confirmação. Se sobrar bitcoin do último, ele é reinvestido com a data e o preço " +
                "originais.",
            style = MaterialTheme.typography.bodyMedium,
        )
        state.error?.let { ErrorNotice(it) }
        state.confirmation?.let { SaleConfirmationCard(it) }
        ReferenceCard(state)
        AmountField(
            value = state.amount,
            onValueChange = actions.onAmountChange,
            label = "Valor a resgatar",
            error = state.amountError,
            enabled = !state.submitting,
        )
        PrimaryButton(text = "Vender", onClick = actions.onSubmit, loading = state.submitting)
        TextButton(onClick = actions.onBack) { Text("Voltar ao início") }
    }
}

/** Saldo disponível e preço de compra da fonte, que é o usado na venda, para referência. */
@Composable
private fun ReferenceCard(
    state: SaleUiState,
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
                ValueRow(label = "Preço do bitcoin para venda", value = quote.buyPrice)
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
private fun SaleConfirmationCard(
    confirmation: SaleConfirmation,
    modifier: Modifier = Modifier,
) {
    val values = MaterialTheme.typography.bodyLarge.tabular()
    BitcoinsCard(modifier = modifier, highlighted = true) {
        Text("Venda realizada", style = MaterialTheme.typography.titleMedium)
        Text("Valor resgatado: ${confirmation.redeemedAmount}", style = values)
        if (confirmation.redeemedLessThanRequested) {
            Text(
                "Você pediu ${confirmation.requestedAmount}. O arredondamento para baixo da quantidade de " +
                    "bitcoin e do valor resgatado creditou um pouco menos.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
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
