package com.bitcoins.frontend.ui.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.home.HomeUiState
import com.bitcoins.frontend.state.home.HomeViewModel
import com.bitcoins.frontend.ui.FormColumn

/**
 * Tela inicial (US2): cartão de saldo e acesso ao depósito. O saldo é lido de novo cada vez que a
 * tela é exibida, inclusive ao voltar de um depósito.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    customerName: String,
    onGoToDeposit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    HomeContent(
        state = state,
        customerName = customerName,
        onGoToDeposit = onGoToDeposit,
        modifier = modifier,
    )
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    customerName: String,
    onGoToDeposit: () -> Unit,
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
        PrimaryButton(text = "Depositar", onClick = onGoToDeposit)
    }
}
