package com.bitcoins.frontend.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.account.StatementItem
import com.bitcoins.frontend.state.account.StatementUiState
import com.bitcoins.frontend.state.trading.PositionItem
import com.bitcoins.frontend.state.trading.PositionUiState

/**
 * Investimentos abertos mais recentes, em tabela. Em janela estreita ([compact]) ficam só a data, o
 * valor atual e a variação; a lista completa, com todos os campos, está em "Meus investimentos".
 */
@Composable
internal fun InvestmentsCard(
    position: PositionUiState,
    compact: Boolean,
    onGoToPosition: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        CardHeader("Meus investimentos", "Ver todos", onGoToPosition)
        position.error?.let { CardMessage(it) }
        when {
            position.investments.isNotEmpty() -> {
                TableLine(investmentHeader(compact), MaterialTheme.typography.labelMedium)
                position.investments.takeLast(MAX_ROWS).reversed().forEach { item ->
                    HorizontalDivider()
                    TableLine(
                        cells = investmentCells(item, compact),
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        lastColor = trendColor(item.trend),
                    )
                }
            }

            position.empty -> {
                CardMessage("Você não tem investimentos abertos. Quando comprar bitcoin, eles aparecem aqui.")
            }

            position.loading -> {
                LoadingState()
            }
        }
    }
}

/** Movimentações mais recentes do extrato (últimos 90 dias). */
@Composable
internal fun RecentEntriesCard(
    statement: StatementUiState,
    onGoToStatement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        CardHeader("Últimas movimentações", "Ver extrato", onGoToStatement)
        statement.error?.let { CardMessage(it) }
        when {
            statement.items.isNotEmpty() -> {
                statement.items.take(MAX_ROWS).forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider()
                    EntryRow(item)
                }
            }

            statement.empty -> {
                CardMessage("Nenhuma movimentação nos últimos 90 dias.")
            }

            statement.loading -> {
                LoadingState()
            }
        }
    }
}

@Composable
private fun EntryRow(
    item: StatementItem,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.typeLabel, style = MaterialTheme.typography.bodyMedium)
            Text(
                item.occurredAt,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(item.brlAmount, style = MaterialTheme.typography.bodyMedium.tabular())
            item.btcQuantity?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Linha da tabela: a primeira célula à esquerda, as demais à direita; [lastColor] colore a última. */
@Composable
private fun TableLine(
    cells: List<String>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    lastColor: Color = Color.Unspecified,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cells.forEachIndexed { index, cell ->
            Box(Modifier.weight(if (index == 0) FIRST_COLUMN_WEIGHT else 1f)) {
                Text(
                    cell,
                    style = style,
                    color = if (index == cells.lastIndex) lastColor else Color.Unspecified,
                    textAlign = if (index == 0) TextAlign.Start else TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun investmentHeader(compact: Boolean): List<String> =
    if (compact) {
        listOf("Data da compra", "Valor atual", "Variação")
    } else {
        listOf("Data da compra", "Investido", "Preço de compra", "Quantidade", "Valor atual", "Variação")
    }

private fun investmentCells(
    item: PositionItem,
    compact: Boolean,
): List<String> {
    val current = item.currentGrossValue ?: UNAVAILABLE
    val variation = item.variation ?: UNAVAILABLE
    return if (compact) {
        listOf(item.purchasedAt, current, variation)
    } else {
        listOf(item.purchasedAt, item.investedAmount, item.purchasePrice, item.btcQuantity, current, variation)
    }
}

private const val MAX_ROWS = 5
private const val FIRST_COLUMN_WEIGHT = 1.3f
private const val UNAVAILABLE = "Indisponível"
