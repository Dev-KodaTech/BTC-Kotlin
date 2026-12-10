package com.bitcoins.frontend.iosui.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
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
import com.bitcoins.frontend.state.account.StatementItem
import com.bitcoins.frontend.state.account.StatementUiState
import com.bitcoins.frontend.state.account.StatementViewModel
import com.bitcoins.frontend.state.platform.RefreshReason
import kotlinx.coroutines.flow.Flow

/**
 * Extrato (US4): o período aplicado em texto, o seletor de datas ("Período"), o total de
 * movimentações e a lista, da mais recente para a mais antiga. Ao chegar perto do fim da lista, a
 * página seguinte é buscada e acrescentada (D-14; US4 cenário 3); "Carregar mais" faz o mesmo sem
 * rolar (VoiceOver) e depois de uma falha. O período invertido é recusado pelo [StatementViewModel]
 * antes do envio, com a mensagem da 001 (US4 cenário 2). Toque numa movimentação abre o detalhe.
 *
 * Lê a primeira página na primeira exibição, sempre que a aba volta a ser exibida ([tabVisit] mudou:
 * pela troca de aba ou por "Conferir extrato", para mostrar as operações feitas nas outras abas; FR-026,
 * T123) e a cada atualização (puxar a lista, gatilhos). Ao voltar do detalhe, sem troca de aba no
 * meio, mantém as páginas já acrescentadas e a posição da rolagem.
 *
 * No iPad em paisagem, a lista e o detalhe da movimentação selecionada ficam lado a lado
 * ([TwoPaneLayout]; FR-007); a seleção sobrevive ao giro e some quando a movimentação deixa a lista
 * (outro período). Em largura compacta, o toque abre o detalhe empilhado na aba, como no iPhone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementScreen(
    viewModel: StatementViewModel,
    tabVisit: Int,
    refreshTriggers: Flow<RefreshReason>,
    onOpenEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var choosingPeriod by rememberSaveable { mutableStateOf(false) }
    // A lista pode começar pela cópia local (modo somente leitura): a primeira exibição lê da API mesmo
    // assim. Volta a ler quando a aba volta a ser exibida (outra [tabVisit]); ao voltar do detalhe, na
    // mesma exibição da aba, só relê se nada foi lido (T123).
    var readOnVisit by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(viewModel, tabVisit) {
        if (readOnVisit != tabVisit || !viewModel.state.value.loaded) viewModel.refreshFromStart()
        readOnVisit = tabVisit
    }
    RefreshOnTriggers(refreshTriggers, viewModel::refreshFromStart)
    val listState = rememberLazyListState()
    AppendNearTheEnd(listState, state, viewModel::appendNextPage)
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.loaded, state.loading, state.items) {
        if (state.loaded && !state.loading && state.items.none { it.id == selectedId }) selectedId = null
    }

    TwoPaneLayout(
        selected = selectedId,
        onSelect = { selectedId = it },
        onOpen = onOpenEntry,
        list = { selectedInPane, onItem ->
            PullToRefreshBox(
                isRefreshing = state.loading && state.loaded && !state.appending,
                onRefresh = viewModel::refreshFromStart,
                modifier = Modifier.fillMaxSize(),
            ) {
                StatementList(
                    state = state,
                    listState = listState,
                    actions =
                        StatementListActions(
                            onChoosePeriod = { choosingPeriod = true },
                            onOpenEntry = onItem,
                            onLoadMore = viewModel::appendNextPage,
                            selectedId = selectedInPane,
                        ),
                )
            }
        },
        detail = { id -> EntryDetail(entry = state.items.firstOrNull { it.id == id }, loaded = state.loaded) },
        placeholder = { TwoPanePlaceholder(SELECT_ENTRY) },
        modifier = modifier.fillMaxSize(),
    )
    if (choosingPeriod) {
        PeriodPickerDialog(
            initialFrom = state.applied.from,
            initialTo = state.applied.to,
            onApply = { from, to ->
                choosingPeriod = false
                viewModel.setPeriod(from, to)
            },
            onDismiss = { choosingPeriod = false },
        )
    }
}

/** Busca a próxima página quando um dos últimos itens fica visível; não insiste depois de uma falha. */
@Composable
private fun AppendNearTheEnd(
    listState: LazyListState,
    state: StatementUiState,
    onAppend: () -> Unit,
) {
    val nearTheEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - APPEND_THRESHOLD
        }
    }
    val canAppend = state.loaded && state.hasNext && !state.loading && state.error == null
    val currentOnAppend by rememberUpdatedState(onAppend)
    LaunchedEffect(nearTheEnd, canAppend) { if (nearTheEnd && canAppend) currentOnAppend() }
}

private class StatementListActions(
    val onChoosePeriod: () -> Unit,
    val onOpenEntry: (String) -> Unit,
    val onLoadMore: () -> Unit,
    /** Movimentação marcada no painel de detalhe; `null` sem painel. */
    val selectedId: String?,
)

@Composable
private fun StatementList(
    state: StatementUiState,
    listState: LazyListState,
    actions: StatementListActions,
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
            Text("Extrato", style = MaterialTheme.typography.headlineMedium, modifier = content.semantics { heading() })
        }
        item(key = "period") { PeriodCard(state, actions.onChoosePeriod, content) }
        item(key = "freshness") { FreshnessNotice(state.freshness, content) }
        UiMessages.errorBesides(state.error, state.freshness)?.let { error ->
            item(key = "error") { ErrorNotice(error, modifier = content) }
        }
        when {
            state.loading && !state.loaded -> {
                item(key = "loading") { LoadingState(content) }
            }

            state.empty -> {
                item(key = "empty") { BitcoinsCard(modifier = content) { Text(EMPTY_STATEMENT) } }
            }

            state.loaded -> {
                items(state.items, key = { it.id }) { entry ->
                    EntryCard(
                        entry = entry,
                        selected = entry.id == actions.selectedId,
                        onOpen = { actions.onOpenEntry(entry.id) },
                        modifier = content,
                    )
                }
                item(key = "footer") { ListFooter(state, actions.onLoadMore, content) }
            }
        }
    }
}

/** Período aplicado e total, em texto lido pelo VoiceOver, e o botão do seletor de datas. */
@Composable
private fun PeriodCard(
    state: StatementUiState,
    onChoosePeriod: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        ValueLine("Período") { Text(state.periodDescription, style = MaterialTheme.typography.titleMedium) }
        if (state.loaded) Text(state.totalItemsDescription, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onChoosePeriod, modifier = Modifier.heightIn(min = MinTouchTarget)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BitcoinsIcons.statement, contentDescription = null)
                Text(CHOOSE_PERIOD)
            }
        }
    }
}

/**
 * Uma movimentação com os valores do seu tipo; o cartão inteiro é o alvo de toque do detalhe. A que
 * está no painel de detalhe ([selected]) fica destacada e é anunciada como selecionada.
 */
@Composable
private fun EntryCard(
    entry: StatementItem,
    selected: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(
        highlighted = selected,
        modifier =
            modifier
                .semantics { this.selected = selected }
                .clickable(onClickLabel = "Ver detalhes da movimentação", role = Role.Button, onClick = onOpen),
    ) {
        CardTitle(entry.typeLabel)
        DateTimeText(entry.occurredAt, style = MaterialTheme.typography.bodyMedium)
        ValueLine("Valor") { CurrencyText(entry.brlAmount) }
        entry.btcQuantity?.let { quantity -> ValueLine("Quantidade") { BitcoinText(quantity) } }
        if (entry.price != null && entry.priceLabel != null) {
            ValueLine(entry.priceLabel.orEmpty()) { CurrencyText(entry.price.orEmpty()) }
        }
    }
}

/** Carregando a próxima página, "Carregar mais" ou o fim da lista. */
@Composable
private fun ListFooter(
    state: StatementUiState,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        state.appending -> {
            LoadingState(modifier)
        }

        // Sem rede: as páginas lidas ficam, a seguinte espera a rede; "Carregar mais" tenta de novo.
        state.nextPageUnavailable -> {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    UiMessages.NEXT_PAGE_UNAVAILABLE,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                TextButton(onClick = onLoadMore, modifier = Modifier.heightIn(min = MinTouchTarget)) { Text(LOAD_MORE) }
            }
        }

        state.hasNext -> {
            TextButton(onClick = onLoadMore, modifier = modifier.heightIn(min = MinTouchTarget)) { Text(LOAD_MORE) }
        }

        else -> {
            Text(
                END_OF_LIST,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier,
            )
        }
    }
}

internal const val CHOOSE_PERIOD = "Período"
internal const val LOAD_MORE = "Carregar mais"
internal const val EMPTY_STATEMENT = "Nenhuma movimentação no período."
internal const val END_OF_LIST = "Fim do extrato no período."
internal const val SELECT_ENTRY = "Selecione uma movimentação"
private const val APPEND_THRESHOLD = 3
private const val MAX_CONTENT_WIDTH = 720
