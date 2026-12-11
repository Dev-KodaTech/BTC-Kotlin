package com.bitcoins.frontend.iosui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.core.theme.BitcoinsExtraColors
import com.bitcoins.frontend.core.theme.BitcoinsShapes
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.iosui.common.BitcoinText
import com.bitcoins.frontend.iosui.common.CardTitle
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.FreshnessNotice
import com.bitcoins.frontend.iosui.common.JoinedSignedAmount
import com.bitcoins.frontend.iosui.common.ListRow
import com.bitcoins.frontend.iosui.common.MovementIcon
import com.bitcoins.frontend.iosui.common.ReferenceLine
import com.bitcoins.frontend.iosui.common.RefreshOnTriggers
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.iosui.common.movementSign
import com.bitcoins.frontend.iosui.trading.Variation
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.account.StatementItem
import com.bitcoins.frontend.state.account.StatementViewModel
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.home.HomeUiState
import com.bitcoins.frontend.state.home.HomeViewModel
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.home.VolumeUiState
import com.bitcoins.frontend.state.home.totalPatrimony
import com.bitcoins.frontend.state.platform.RefreshReason
import com.bitcoins.frontend.state.trading.PositionTotals
import com.bitcoins.frontend.state.trading.PositionViewModel
import com.bitcoins.frontend.state.trading.VariationTrend
import kotlinx.coroutines.flow.Flow

/**
 * Início (US1), como no canvas de design "Opção A, fundo claro": o cumprimento pelo nome com o selo
 * de simulação, o patrimônio total (saldo mais o valor bruto atual da posição, como no dashboard da
 * web) em destaque com o resultado dos investimentos, os cartões "Livre para comprar" e "Em bitcoin",
 * as ações Comprar, Vender e Depositar, a cotação atual ("Bitcoin agora"), a última movimentação e o
 * volume do dia. Sem posição aberta, o patrimônio é o próprio saldo. Atualiza ao entrar, ao puxar a
 * tela e a cada gatilho (volta ao primeiro plano, rede recuperada); sem temporizador (FR-011a; US1
 * cenário 8). [positionViewModel] e [statementViewModel] são próprios da aba: a posição e o extrato
 * lidos aqui vêm da mesma cópia local que as abas Posição e Extrato usam.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    positionViewModel: PositionViewModel,
    statementViewModel: StatementViewModel,
    customerName: String,
    refreshTriggers: Flow<RefreshReason>,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val position by positionViewModel.state.collectAsStateWithLifecycle()
    val statement by statementViewModel.state.collectAsStateWithLifecycle()
    val refresh = {
        viewModel.refresh()
        positionViewModel.refresh()
        statementViewModel.refreshFromStart()
    }
    LaunchedEffect(viewModel) { refresh() }
    RefreshOnTriggers(refreshTriggers, refresh)
    // O indicador do puxar só aparece quando já há saldo; a primeira leitura usa o LoadingState do destaque.
    PullToRefreshBox(
        isRefreshing = state.loading && state.balance != null,
        onRefresh = refresh,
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
                HomeHeader(customerName)
                FreshnessNotice(state.freshness)
                val totals = position.totals?.takeIf { it.count > 0 }
                PatrimonyHero(state, totals)
                totals?.let { BalanceCards(state, it) }
                HomeActionsRow(actions)
                QuoteCard(state.quote, state.freshness, actions.onGoToQuotes)
                statement.items.firstOrNull()?.let { LastMovementCard(it) }
                VolumeCard(state.volume, state.freshness)
                TextButton(onClick = actions.onLogout, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                    Text("Sair")
                }
            }
        }
    }
}

/**
 * Patrimônio total em destaque, direto sobre o fundo, com o resultado dos investimentos abertos
 * abaixo; sem posição (ou antes de lê-la), o patrimônio é o saldo.
 */
@Composable
private fun PatrimonyHero(
    state: HomeUiState,
    totals: PositionTotals?,
) {
    val patrimony = totalPatrimony(state.balanceAmount, totals?.currentGrossAmount) ?: state.balance
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(PATRIMONY, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            patrimony != null -> CurrencyText(patrimony, style = MaterialTheme.typography.displaySmall)
            state.loading -> LoadingState()
            else -> Unit
        }
        totals?.let { PositionResult(it) }
        UiMessages.errorBesides(state.error, state.freshness)?.let { ErrorNotice(it) }
    }
}

/** Resultado dos investimentos abertos: ícone e percentual (FR-015), valor com sinal e o complemento. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PositionResult(totals: PositionTotals) {
    val result = totals.result ?: return
    val colors = BitcoinsExtraColors.current
    val color =
        when (totals.trend) {
            VariationTrend.GAIN -> colors.gain
            VariationTrend.LOSS -> colors.loss
            VariationTrend.NONE, null -> MaterialTheme.colorScheme.onSurface
        }
    // FlowRow: no maior tamanho de texto, cada parte desce de linha inteira, sem quebrar palavra (FR-013).
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Variation(totals.resultPercent, totals.trend, style = MaterialTheme.typography.titleSmall)
        CurrencyText(result, style = MaterialTheme.typography.titleSmall, color = color)
        Text(RESULT_HINT, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** Os dois cartões abaixo do patrimônio: o saldo livre para comprar e o que está em bitcoin. */
@Composable
private fun BalanceCards(
    state: HomeUiState,
    totals: PositionTotals,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BitcoinsCard(modifier = Modifier.weight(1f)) {
            ValueLine(FREE_BALANCE) {
                state.balance?.let { CurrencyText(it, style = MaterialTheme.typography.titleMedium) }
            }
        }
        BitcoinsCard(modifier = Modifier.weight(1f)) {
            ValueLine(IN_BITCOIN) {
                totals.currentGrossValue?.let { CurrencyText(it, style = MaterialTheme.typography.titleMedium) }
                BitcoinText(
                    totals.btcQuantity,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Comprar, Vender e Depositar numa linha, como no canvas "Botões da Home · iPhone 16e": os três com
 * 52 de altura e cantos de 14; Comprar em verde, Vender e Depositar tonais, e Depositar só com o
 * ícone (o VoiceOver lê "Depositar"), para a linha não quebrar com o texto maior do sistema. Nos
 * tamanhos de acessibilidade, Comprar ocupa a linha inteira e Vender e Depositar descem (FR-013).
 */
@Composable
private fun HomeActionsRow(
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val purchase =
        @Composable { rowModifier: Modifier ->
            Button(
                onClick = actions.onGoToPurchase,
                shape = BitcoinsShapes.action,
                contentPadding = ACTION_PADDING,
                modifier = rowModifier.heightIn(min = ACTION_HEIGHT),
            ) {
                ActionLabel("Comprar", BitcoinsIcons.purchase)
            }
        }
    val saleAndDeposit =
        @Composable { saleModifier: Modifier ->
            OutlinedButton(
                onClick = actions.onGoToSale,
                shape = BitcoinsShapes.action,
                colors = tonalActionColors(),
                border = tonalActionBorder(),
                contentPadding = ACTION_PADDING,
                modifier = saleModifier.heightIn(min = ACTION_HEIGHT),
            ) {
                ActionLabel("Vender", BitcoinsIcons.sale)
            }
            OutlinedButton(
                onClick = actions.onGoToDeposit,
                shape = BitcoinsShapes.action,
                colors = tonalActionColors(),
                border = tonalActionBorder(),
                contentPadding = PaddingValues(0.dp),
                modifier =
                    Modifier
                        .size(ACTION_HEIGHT)
                        .semantics { contentDescription = DEPOSIT },
            ) {
                Icon(BitcoinsIcons.deposit, contentDescription = null)
            }
        }
    if (LocalDensity.current.fontScale >= ACCESSIBILITY_FONT_SCALE) {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ACTION_GAP)) {
            purchase(Modifier.fillMaxWidth())
            Row(
                horizontalArrangement = Arrangement.spacedBy(ACTION_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                saleAndDeposit(Modifier.weight(1f))
            }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ACTION_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            purchase(Modifier.weight(1f))
            saleAndDeposit(Modifier.weight(1f))
        }
    }
}

/** Fundo tonal de Vender e Depositar: o contêiner mais alto da superfície, com o texto da superfície. */
@Composable
private fun tonalActionColors() =
    ButtonDefaults.outlinedButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
    )

@Composable
private fun tonalActionBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun ActionLabel(
    text: String,
    icon: ImageVector,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ACTION_ICON))
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "Bitcoin agora": os dois preços, a hora da cotação e o atalho para o histórico (aba Cotações). */
@Composable
private fun QuoteCard(
    quote: QuoteUiState,
    freshness: Freshness,
    onGoToQuotes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BitcoinMark()
            CardTitle(BITCOIN_NOW, modifier = Modifier.weight(1f))
            TextButton(onClick = onGoToQuotes, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                Text(SEE_CHART)
            }
        }
        when (quote) {
            QuoteUiState.Loading -> {
                LoadingState()
            }

            is QuoteUiState.Available -> {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ValueLine("Você paga para comprar", modifier = Modifier.weight(1f)) {
                        CurrencyText(quote.sellPrice, style = MaterialTheme.typography.titleMedium)
                    }
                    ValueLine("Você recebe ao vender", modifier = Modifier.weight(1f)) {
                        CurrencyText(quote.buyPrice, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        BitcoinsIcons.quoteHistory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(BADGE_ICON.dp),
                    )
                    Text(
                        UPDATED_AT,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DateTimeText(
                        quote.quotedAt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (quote.stale) StaleQuoteNotice(quote.quotedAt)
            }

            // Sem cotação nenhuma: a mensagem da API; sem rede, o aviso do topo já explica.
            is QuoteUiState.Unavailable -> {
                UiMessages.errorBesides(quote.message, freshness)?.let { ErrorNotice(it) }
            }
        }
    }
}

/** O símbolo do bitcoin num círculo, só decoração. */
@Composable
private fun BitcoinMark() {
    Box(
        modifier = Modifier.size(MARK.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(BITCOIN_SYMBOL, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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
                ReferenceLine("Total comprado") { BitcoinText(volume.bought) }
                ReferenceLine("Total vendido") { BitcoinText(volume.sold) }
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

internal const val PATRIMONY = "Patrimônio total"
internal const val FREE_BALANCE = "Livre para comprar"
internal const val IN_BITCOIN = "Em bitcoin"
internal const val BITCOIN_NOW = "Bitcoin agora"
internal const val SEE_CHART = "Ver gráfico"
internal const val UPDATED_AT = "Atualizada em"
internal const val RESULT_HINT = "nos investimentos"
private const val BITCOIN_SYMBOL = "₿"
private const val BADGE_ICON = 16
private const val MARK = 32
private const val MAX_CONTENT_WIDTH = 720
private const val DEPOSIT = "Depositar"
private val ACTION_HEIGHT = 52.dp
private val ACTION_GAP = 10.dp
private val ACTION_ICON = 18.dp
private val ACTION_PADDING = PaddingValues(horizontal = 12.dp)

/**
 * A partir daqui (o primeiro tamanho de acessibilidade do iOS, 28 de 17), Comprar desce para a
 * linha inteira.
 */
private const val ACCESSIBILITY_FONT_SCALE = 1.6f
