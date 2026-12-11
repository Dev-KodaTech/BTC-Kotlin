package com.bitcoins.frontend.iosui.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.FreshnessNotice
import com.bitcoins.frontend.iosui.common.ListRow
import com.bitcoins.frontend.iosui.common.MovementIcon
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.SignedAmount
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.iosui.common.movementSign
import com.bitcoins.frontend.iosui.home.movementDetail
import com.bitcoins.frontend.iosui.shell.TwoPaneLayout
import com.bitcoins.frontend.iosui.shell.TwoPanePlaceholder
import com.bitcoins.frontend.state.AmountMath
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.account.StatementItem
import com.bitcoins.frontend.state.account.StatementUiState
import com.bitcoins.frontend.state.account.StatementViewModel
import com.bitcoins.frontend.state.platform.RefreshReason
import com.bitcoins.shared.contracts.MovementType
import kotlinx.coroutines.flow.Flow

/**
 * Extrato (US4), como no canvas de design: o período aplicado como botão que abre o seletor de
 * datas, os filtros por tipo (só sobre a lista lida), o total de movimentações, as somas do período
 * e a lista agrupada por dia, da mais recente para a mais antiga. Ao chegar perto do fim da lista, a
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
    var filterName by rememberSaveable { mutableStateOf(MovementFilter.ALL.name) }
    val filter = MovementFilter.valueOf(filterName)
    val today = remember { todayInSaoPaulo() }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "title") { TitleRow(state, actions.onChoosePeriod, content) }
        item(key = "filters") { FilterChips(filter, onPick = { filterName = it.name }, modifier = content) }
        if (state.loaded) {
            item(key = "count") {
                Text(
                    state.totalItemsDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = content,
                )
            }
        }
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
                loadedRows(state, filter, today, actions, content)
            }
        }
    }
}

/** As somas do período, as movimentações agrupadas por dia, o rodapé da paginação e a dica. */
private fun LazyListScope.loadedRows(
    state: StatementUiState,
    filter: MovementFilter,
    today: String,
    actions: StatementListActions,
    content: Modifier,
) {
    // As somas só valem com o período inteiro lido; com páginas por ler, ficam de fora.
    if (!state.hasNext && state.items.isNotEmpty()) {
        item(key = "summary") { SummaryCards(state.items, content) }
    }
    val rows = groupedByDay(state.items.filter(filter::accepts), today)
    items(rows, key = { it.key }) { row ->
        when (row) {
            is StatementRow.Day -> {
                DayHeading(row.title, content)
            }

            is StatementRow.Entry -> {
                EntryCard(
                    entry = row.item,
                    selected = row.item.id == actions.selectedId,
                    onOpen = { actions.onOpenEntry(row.item.id) },
                    modifier = content,
                )
            }
        }
    }
    item(key = "footer") { ListFooter(state, actions.onLoadMore, content) }
    item(key = "hint") {
        Text(
            TAP_HINT,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = content,
        )
    }
}

/** O título e, à direita, o período aplicado como botão que abre o seletor de datas. */
@Composable
private fun TitleRow(
    state: StatementUiState,
    onChoosePeriod: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Extrato",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        OutlinedButton(
            onClick = onChoosePeriod,
            modifier = Modifier.heightIn(min = MinTouchTarget).semantics { contentDescription = CHOOSE_PERIOD },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BitcoinsIcons.statement, contentDescription = null)
                Text(state.periodDescription)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChips(
    current: MovementFilter,
    onPick: (MovementFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MovementFilter.entries.forEach { filter ->
            FilterChip(
                selected = filter == current,
                onClick = { onPick(filter) },
                label = { Text(filter.label) },
                modifier = Modifier.heightIn(min = MinTouchTarget).semantics { role = Role.RadioButton },
            )
        }
    }
}

/** O total comprado e o total depositado no período, somados da lista inteira. */
@Composable
private fun SummaryCards(
    items: List<StatementItem>,
    modifier: Modifier = Modifier,
) {
    val bought = AmountMath.sumReais(items.filter { it.type == MovementType.PURCHASE }.map { it.brlAmount })
    val deposited = AmountMath.sumReais(items.filter { it.type == MovementType.DEPOSIT }.map { it.brlAmount })
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BitcoinsCard(modifier = Modifier.weight(1f)) {
            ValueLine("Comprado no período") { CurrencyText(bought, style = MaterialTheme.typography.titleMedium) }
        }
        BitcoinsCard(modifier = Modifier.weight(1f)) {
            ValueLine("Depositado no período") { CurrencyText(deposited, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
private fun DayHeading(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 4.dp).semantics { heading() },
    )
}

/**
 * Uma movimentação como linha de lista: ícone do tipo, o tipo e a quantidade com a hora à esquerda,
 * o valor em reais com o sinal à direita. O cartão inteiro é o alvo de toque do detalhe. A que está no
 * painel de detalhe ([selected]) fica destacada e é anunciada como selecionada.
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
        ListRow(
            opens = true,
            leading = { MovementIcon(entry.type) },
            subtitle = {
                Text(
                    movementDetail(entry),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailing = { SignedAmount(movementSign(entry.type), entry.brlAmount) },
        ) {
            Text(entry.typeLabel, style = MaterialTheme.typography.titleSmall)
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
internal const val TAP_HINT = "Toque em uma movimentação para ver a cotação usada e o código."

private const val APPEND_THRESHOLD = 3
private const val MAX_CONTENT_WIDTH = 720
