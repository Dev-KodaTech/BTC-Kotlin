package com.bitcoins.frontend.iosui.trading

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.iosui.common.BitcoinText
import com.bitcoins.frontend.iosui.common.CardTitle
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.FreshnessNotice
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.iosui.shell.TwoPaneLayout
import com.bitcoins.frontend.iosui.shell.TwoPanePlaceholder
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.platform.RefreshReason
import com.bitcoins.frontend.state.trading.PositionItem
import com.bitcoins.frontend.state.trading.PositionTotals
import com.bitcoins.frontend.state.trading.PositionUiState
import com.bitcoins.frontend.state.trading.PositionValuation
import com.bitcoins.frontend.state.trading.PositionViewModel
import kotlinx.coroutines.flow.Flow

/**
 * Posição (US3): os investimentos abertos na ordem da API (do mais antigo para o mais recente), com
 * data da compra, valor investido, preço de compra, variação com sinal e ícone (FR-015) e valor bruto
 * atual, mais os totais. Avisa da cotação defasada com data e hora (US3 cenário 3) ou da falta de
 * cotação. Atualiza ao entrar, ao puxar a lista e a cada gatilho (FR-011a; US3 cenário 7).
 *
 * No iPad em paisagem, a lista e o detalhe do investimento selecionado ficam lado a lado
 * ([TwoPaneLayout]; FR-007); a seleção sobrevive ao giro e some quando o investimento deixa a lista
 * (vendido). Em largura compacta, o toque abre o detalhe empilhado na aba, como no iPhone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PositionScreen(
    viewModel: PositionViewModel,
    refreshTriggers: Flow<RefreshReason>,
    actions: PositionActions,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    RefreshOnTriggers(refreshTriggers, viewModel::refresh)
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.loaded, state.loading, state.investments) {
        if (state.loaded && !state.loading && state.investments.none { it.id == selectedId }) selectedId = null
    }
    val listState = rememberLazyListState()
    TwoPaneLayout(
        selected = selectedId,
        onSelect = { selectedId = it },
        onOpen = actions.onOpenInvestment,
        list = { selectedInPane, onItem ->
            // O indicador do puxar só aparece depois da primeira leitura; antes, o LoadingState da lista.
            PullToRefreshBox(
                isRefreshing = state.loading && state.loaded,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                PositionList(state, actions, PositionSelection(selectedInPane, onItem), listState)
            }
        },
        detail = { id ->
            InvestmentDetail(
                investment = state.investments.firstOrNull { it.id == id },
                valuation = state.valuation,
                loaded = state.loaded,
                onSell = actions.onGoToSale,
            )
        },
        placeholder = { TwoPanePlaceholder(SELECT_INVESTMENT) },
        modifier = modifier.fillMaxSize(),
    )
}

/** Investimento marcado no painel de detalhe (`null` sem painel) e a ação do toque num investimento. */
private class PositionSelection(
    val selectedId: String?,
    val onOpen: (String) -> Unit,
)

@Composable
private fun PositionList(
    state: PositionUiState,
    actions: PositionActions,
    selection: PositionSelection,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val content = Modifier.widthIn(max = MAX_CONTENT_WIDTH.dp).fillMaxWidth()
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "title") {
            Text(
                "Meus investimentos",
                style = MaterialTheme.typography.headlineMedium,
                modifier = content.semantics { heading() },
            )
        }
        item(key = "freshness") { FreshnessNotice(state.freshness, content) }
        UiMessages.errorBesides(state.error, state.freshness)?.let { error ->
            item(key = "error") { ErrorNotice(error, modifier = content) }
        }
        item(key = "valuation") { ValuationNotice(state.valuation, content) }
        when {
            state.loading && !state.loaded -> {
                item(key = "loading") { LoadingState(content) }
            }

            state.empty -> {
                item(key = "empty") { EmptyPosition(actions.onGoToPurchase, content) }
            }

            state.loaded -> {
                state.totals?.let { totals -> item(key = "totals") { TotalsCard(totals, actions.onGoToSale, content) } }
                items(state.investments, key = { it.id }) { investment ->
                    InvestmentCard(
                        item = investment,
                        selected = investment.id == selection.selectedId,
                        onOpen = { selection.onOpen(investment.id) },
                        modifier = content,
                    )
                }
            }
        }
    }
}

/** Aviso de cotação defasada, com a data e hora da cotação usada, ou de cotação indisponível. */
@Composable
private fun ValuationNotice(
    valuation: PositionValuation?,
    modifier: Modifier = Modifier,
) {
    when (valuation) {
        // Posição ainda não lida: nada a avisar.
        null -> {}

        PositionValuation.Unavailable -> {
            ErrorNotice(NO_QUOTE, modifier = modifier)
        }

        is PositionValuation.Quoted -> {
            if (valuation.stale) StaleQuoteNotice(valuation.quotedAt, modifier = modifier)
        }
    }
}

@Composable
private fun EmptyPosition(
    onGoToPurchase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        CardTitle(EMPTY)
        Text("Quando comprar bitcoin, seus investimentos aparecem aqui.", style = MaterialTheme.typography.bodyMedium)
        PrimaryButton(text = "Comprar", onClick = onGoToPurchase, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TotalsCard(
    totals: PositionTotals,
    onGoToSale: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier, highlighted = true) {
        CardTitle(if (totals.count == 1) "1 investimento aberto" else "${totals.count} investimentos abertos")
        ValueLine("Total investido") { CurrencyText(totals.investedAmount) }
        ValueLine("Quantidade total") { BitcoinText(totals.btcQuantity) }
        ValueLine("Valor bruto atual") {
            totals.currentGrossValue?.let { CurrencyText(it, style = MaterialTheme.typography.headlineSmall) }
                ?: Text(UNAVAILABLE)
        }
        totals.result?.let { result ->
            ValueLine("Resultado") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencyText(result)
                    Variation(totals.resultPercent, totals.trend)
                }
            }
        }
        OutlinedButton(onClick = onGoToSale, modifier = Modifier.heightIn(min = MinTouchTarget)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BitcoinsIcons.sale, contentDescription = null)
                Text(SELL)
            }
        }
    }
}

/**
 * Um investimento; o cartão inteiro é o alvo de toque que abre o detalhe. O que está no painel de
 * detalhe ([selected]) fica destacado e é anunciado como selecionado.
 */
@Composable
private fun InvestmentCard(
    item: PositionItem,
    selected: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(
        highlighted = selected,
        modifier =
            modifier
                .semantics { this.selected = selected }
                .clickable(onClickLabel = "Ver detalhes do investimento", role = Role.Button, onClick = onOpen),
    ) {
        ValueLine("Compra em") { DateTimeText(item.purchasedAt, style = MaterialTheme.typography.titleSmall) }
        ValueLine("Variação") { Variation(item.variation, item.trend) }
        ValueLine("Valor investido") { CurrencyText(item.investedAmount) }
        ValueLine("Preço de compra") { CurrencyText(item.purchasePrice) }
        ValueLine("Valor bruto atual") { item.currentGrossValue?.let { CurrencyText(it) } ?: Text(UNAVAILABLE) }
    }
}

internal const val SELL = "Vender"
internal const val EMPTY = "Você ainda não tem investimentos"
internal const val SELECT_INVESTMENT = "Selecione um investimento"
internal const val NO_QUOTE =
    "Não há cotação disponível: a variação e o valor atual não podem ser calculados agora."
private const val MAX_CONTENT_WIDTH = 720
