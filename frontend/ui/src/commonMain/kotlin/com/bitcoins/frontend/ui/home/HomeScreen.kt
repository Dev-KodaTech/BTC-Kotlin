package com.bitcoins.frontend.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.BitcoinsShapes
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.state.account.StatementUiState
import com.bitcoins.frontend.state.account.StatementViewModel
import com.bitcoins.frontend.state.home.HomeUiState
import com.bitcoins.frontend.state.home.HomeViewModel
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.quotation.QuoteHistoryUiState
import com.bitcoins.frontend.state.quotation.QuoteHistoryViewModel
import com.bitcoins.frontend.state.trading.PositionUiState
import com.bitcoins.frontend.state.trading.PositionViewModel

/** ViewModels do dashboard: os da tela inicial, da posição, do extrato e do histórico de cotações. */
class DashboardViewModels(
    val home: HomeViewModel,
    val position: PositionViewModel,
    val statement: StatementViewModel,
    val history: QuoteHistoryViewModel,
)

/** Navegação a partir do dashboard. */
class HomeActions(
    val onGoToDeposit: () -> Unit,
    val onGoToPurchase: () -> Unit,
    val onGoToSale: () -> Unit,
    val onGoToPosition: () -> Unit,
    val onGoToStatement: () -> Unit,
    val onGoToQuoteHistory: () -> Unit,
)

/** Estado do dashboard, um por consulta; cada parte carrega e falha por conta própria. */
internal class DashboardState(
    val home: HomeUiState,
    val position: PositionUiState,
    val statement: StatementUiState,
    val history: QuoteHistoryUiState,
)

/**
 * Tela inicial em forma de dashboard: resumo (patrimônio, saldo, valor em bitcoin e resultado),
 * cotação das últimas 24 horas, cotação atual, volume do dia, investimentos abertos e últimas
 * movimentações. Tudo é lido de novo cada vez que a tela é exibida, inclusive ao voltar de uma
 * operação, pelas mesmas consultas das telas de posição, extrato e histórico.
 */
@Composable
fun HomeScreen(
    viewModels: DashboardViewModels,
    customerName: String,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val home by viewModels.home.state.collectAsState()
    val position by viewModels.position.state.collectAsState()
    val statement by viewModels.statement.state.collectAsState()
    val history by viewModels.history.state.collectAsState()
    LaunchedEffect(viewModels) {
        viewModels.home.refresh()
        viewModels.position.refresh()
        viewModels.statement.refresh()
        viewModels.history.refresh()
    }
    DashboardContent(
        state = DashboardState(home, position, statement, history),
        customerName = customerName,
        actions = actions,
        modifier = modifier,
    )
}

@Composable
private fun DashboardContent(
    state: DashboardState,
    customerName: String,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_BREAKPOINT.dp
        val summaryColumns =
            when {
                wide -> WIDE_SUMMARY_COLUMNS
                maxWidth >= MEDIUM_BREAKPOINT.dp -> 2
                else -> 1
            }
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(if (wide) 32.dp else 16.dp),
        ) {
            Column(
                modifier = Modifier.widthIn(max = MAX_CONTENT_WIDTH.dp),
                verticalArrangement = Arrangement.spacedBy(if (wide) 24.dp else 16.dp),
            ) {
                DashboardHeader(customerName = customerName, actions = actions, stacked = !wide)
                state.home.error?.let { ErrorNotice(it) }
                (state.home.quote as? QuoteUiState.Available)?.takeIf { it.stale }?.let {
                    StaleQuoteNotice(it.quotedAt)
                }
                SummaryCards(state = state, columns = summaryColumns)
                DashboardPanes(
                    wide = wide,
                    main = { QuoteHistoryCard(state.history, actions.onGoToQuoteHistory, it) },
                    side = { MarketCard(state.home, it) },
                )
                DashboardPanes(
                    wide = wide,
                    main = { InvestmentsCard(state.position, !wide, actions.onGoToPosition, it) },
                    side = { RecentEntriesCard(state.statement, actions.onGoToStatement, it) },
                )
            }
        }
    }
}

/** Saudação e as três operações; em janela estreita os botões ficam sob a saudação. */
@Composable
private fun DashboardHeader(
    customerName: String,
    actions: HomeActions,
    stacked: Boolean,
    modifier: Modifier = Modifier,
) {
    if (stacked) {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Greeting(customerName)
            Button(
                onClick = actions.onGoToPurchase,
                shape = BitcoinsShapes.pill,
                modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
            ) { Text("Comprar bitcoin") }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HeaderOutlinedButton("Depositar", actions.onGoToDeposit, Modifier.weight(1f))
                HeaderOutlinedButton("Vender bitcoin", actions.onGoToSale, Modifier.weight(1f))
            }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Greeting(customerName, Modifier.weight(1f))
            HeaderOutlinedButton("Depositar", actions.onGoToDeposit)
            HeaderOutlinedButton("Vender bitcoin", actions.onGoToSale)
            Button(
                onClick = actions.onGoToPurchase,
                shape = BitcoinsShapes.pill,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) { Text("Comprar bitcoin") }
        }
    }
}

@Composable
private fun Greeting(
    customerName: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Olá, $customerName", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Resumo da sua conta",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HeaderOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        shape = BitcoinsShapes.pill,
        modifier = modifier.heightIn(min = MinTouchTarget),
    ) { Text(text, maxLines = 1) }
}

/**
 * Dois cartões do dashboard: lado a lado e com a mesma altura em janela larga ([main] com o dobro
 * da largura de [side]); empilhados em janela estreita.
 */
@Composable
private fun DashboardPanes(
    wide: Boolean,
    main: @Composable (Modifier) -> Unit,
    side: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Os cartões são os mesmos nas duas formas: não são recriados ao redimensionar a janela.
    val currentMain by rememberUpdatedState(main)
    val currentSide by rememberUpdatedState(side)
    val mainPane = remember { movableContentOf<Modifier> { currentMain(it) } }
    val sidePane = remember { movableContentOf<Modifier> { currentSide(it) } }
    if (wide) {
        Row(
            modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            mainPane(Modifier.weight(2f).fillMaxHeight())
            sidePane(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            mainPane(Modifier)
            sidePane(Modifier)
        }
    }
}

private const val WIDE_BREAKPOINT = 840
private const val MEDIUM_BREAKPOINT = 480
private const val WIDE_SUMMARY_COLUMNS = 4
private const val MAX_CONTENT_WIDTH = 1200
