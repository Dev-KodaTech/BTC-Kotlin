package com.bitcoins.frontend.iosui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.iosui.common.BitcoinText
import com.bitcoins.frontend.iosui.common.CardTitle
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.FreshnessNotice
import com.bitcoins.frontend.iosui.common.LoginTiming
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.home.HomeUiState
import com.bitcoins.frontend.state.home.HomeViewModel
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.home.VolumeUiState
import com.bitcoins.frontend.state.platform.RefreshReason
import kotlinx.coroutines.flow.Flow

/**
 * Início (US1): saldo, cotação atual e volume do dia. Atualiza ao entrar, ao puxar a tela e a cada
 * gatilho (volta ao primeiro plano, rede recuperada); sem temporizador (FR-011a; US1 cenário 8).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    refreshTriggers: Flow<RefreshReason>,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    timing: LoginTiming? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // SC-002: marca uma vez por entrada no Início, quando saldo e cotação já estão na tela.
    val ready = state.balance != null && state.quote !is QuoteUiState.Loading
    LaunchedEffect(ready) { if (ready) timing?.homeReady() }
    LaunchedEffect(viewModel) { viewModel.refresh() }
    RefreshOnTriggers(refreshTriggers, viewModel::refresh)
    // O indicador do puxar só aparece quando já há saldo; a primeira leitura usa o LoadingState do cartão.
    PullToRefreshBox(
        isRefreshing = state.loading && state.balance != null,
        onRefresh = viewModel::refresh,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = MAX_CONTENT_WIDTH.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FreshnessNotice(state.freshness)
                BalanceCard(state)
                HomeActionsRow(actions)
                QuoteCard(state.quote, state.freshness)
                VolumeCard(state.volume, state.freshness)
                TextButton(onClick = actions.onLogout, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                    Text("Sair")
                }
            }
        }
    }
}

@Composable
private fun BalanceCard(
    state: HomeUiState,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier, highlighted = true) {
        CardTitle("Saldo disponível")
        val balance = state.balance
        when {
            balance != null -> CurrencyText(balance, style = MaterialTheme.typography.headlineLarge)
            state.loading -> LoadingState()
            else -> Unit
        }
        UiMessages.errorBesides(state.error, state.freshness)?.let { ErrorNotice(it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeActionsRow(
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    // FlowRow: no maior tamanho de texto, os botões descem para a linha de baixo (FR-013).
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(onClick = actions.onGoToDeposit, modifier = Modifier.heightIn(min = MinTouchTarget)) {
            ActionLabel("Depositar", BitcoinsIcons.deposit)
        }
        OutlinedButton(onClick = actions.onGoToPurchase, modifier = Modifier.heightIn(min = MinTouchTarget)) {
            ActionLabel("Comprar", BitcoinsIcons.purchase)
        }
    }
}

@Composable
private fun ActionLabel(
    text: String,
    icon: ImageVector,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null)
        Text(text)
    }
}

@Composable
private fun QuoteCard(
    quote: QuoteUiState,
    freshness: Freshness,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        CardTitle("Cotação do bitcoin")
        when (quote) {
            QuoteUiState.Loading -> {
                LoadingState()
            }

            is QuoteUiState.Available -> {
                ValueLine("Você paga para comprar") { CurrencyText(quote.sellPrice) }
                ValueLine("Você recebe ao vender") { CurrencyText(quote.buyPrice) }
                ValueLine("Cotação de") { DateTimeText(quote.quotedAt) }
                if (quote.stale) StaleQuoteNotice(quote.quotedAt)
            }

            // Sem cotação nenhuma: a mensagem da API; sem rede, o aviso do topo já explica.
            is QuoteUiState.Unavailable -> {
                UiMessages.errorBesides(quote.message, freshness)?.let { ErrorNotice(it) }
            }
        }
    }
}

@Composable
private fun VolumeCard(
    volume: VolumeUiState,
    freshness: Freshness,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        CardTitle("Volume do dia na plataforma")
        when (volume) {
            VolumeUiState.Loading -> {
                LoadingState()
            }

            is VolumeUiState.Available -> {
                ValueLine("Total comprado") { BitcoinText(volume.bought) }
                ValueLine("Total vendido") { BitcoinText(volume.sold) }
                Text(
                    "Operações de ${volume.date}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is VolumeUiState.Unavailable -> {
                UiMessages.errorBesides(volume.message, freshness)?.let { ErrorNotice(it) }
            }
        }
    }
}

private const val MAX_CONTENT_WIDTH = 720
