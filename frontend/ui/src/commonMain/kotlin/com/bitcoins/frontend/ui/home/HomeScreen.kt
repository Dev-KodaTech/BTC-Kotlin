package com.bitcoins.frontend.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.home.HomeUiState
import com.bitcoins.frontend.state.home.HomeViewModel
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.home.VolumeUiState
import com.bitcoins.frontend.ui.FormColumn

/**
 * Tela inicial: cartão de saldo, cotação atual, volume do dia na plataforma e acesso ao depósito, à compra, à venda, à
 * posição e ao extrato. Saldo, cotação e volume são lidos de novo cada vez que a tela é exibida, inclusive ao voltar de
 * uma operação.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    customerName: String,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    HomeContent(
        state = state,
        customerName = customerName,
        actions = actions,
        modifier = modifier,
    )
}

/** Navegação a partir da tela inicial. */
class HomeActions(
    val onGoToDeposit: () -> Unit,
    val onGoToPurchase: () -> Unit,
    val onGoToSale: () -> Unit,
    val onGoToPosition: () -> Unit,
    val onGoToStatement: () -> Unit,
    val onGoToQuoteHistory: () -> Unit,
)

@Composable
private fun HomeContent(
    state: HomeUiState,
    customerName: String,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    FormColumn(modifier) {
        Text("Olá, $customerName", style = MaterialTheme.typography.headlineSmall)
        state.error?.let { ErrorNotice(it) }
        BitcoinsCard(highlighted = true) {
            Text("Saldo disponível", style = MaterialTheme.typography.labelLarge)
            val balance = state.balance
            when {
                balance != null -> Text(balance, style = MaterialTheme.typography.displaySmall.tabular())
                state.loading -> LoadingState()
            }
        }
        (state.quote as? QuoteUiState.Available)?.takeIf { it.stale }?.let { StaleQuoteNotice(it.quotedAt) }
        QuoteCard(state.quote)
        VolumeCard(state.volume)
        PrimaryButton(text = "Depositar", onClick = actions.onGoToDeposit)
        PrimaryButton(text = "Comprar bitcoin", onClick = actions.onGoToPurchase)
        PrimaryButton(text = "Vender bitcoin", onClick = actions.onGoToSale)
        PrimaryButton(text = "Meus investimentos", onClick = actions.onGoToPosition)
        PrimaryButton(text = "Extrato", onClick = actions.onGoToStatement)
        PrimaryButton(text = "Histórico de cotações", onClick = actions.onGoToQuoteHistory)
    }
}

/** Cotação atual: os dois preços da fonte e a data e hora da cotação (FR-016, FR-017). */
@Composable
private fun QuoteCard(
    quote: QuoteUiState,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Text("Cotação do bitcoin", style = MaterialTheme.typography.titleMedium)
        when (quote) {
            QuoteUiState.Loading -> {
                LoadingState()
            }

            is QuoteUiState.Unavailable -> {
                Text(quote.message, style = MaterialTheme.typography.bodyMedium)
            }

            is QuoteUiState.Available -> {
                PriceRow(label = "Você paga para comprar", value = quote.sellPrice)
                PriceRow(label = "Você recebe ao vender", value = quote.buyPrice)
                Text(
                    "Cotação de ${quote.quotedAt}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Volume do dia: total comprado e vendido por todos os clientes no dia corrente (FR-041 a FR-043). */
@Composable
private fun VolumeCard(
    volume: VolumeUiState,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Text("Volume do dia na plataforma", style = MaterialTheme.typography.titleMedium)
        when (volume) {
            VolumeUiState.Loading -> {
                LoadingState()
            }

            is VolumeUiState.Unavailable -> {
                Text(volume.message, style = MaterialTheme.typography.bodyMedium)
            }

            is VolumeUiState.Available -> {
                PriceRow(label = "Total comprado", value = volume.bought)
                PriceRow(label = "Total vendido", value = volume.sold)
                Text(
                    "Operações de ${volume.date}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PriceRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleMedium.tabular())
    }
}
