package com.bitcoins.frontend.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.components.QuoteDotChart
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.home.HomeUiState
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.home.VolumeUiState
import com.bitcoins.frontend.state.quotation.QuoteHistoryUiState
import com.bitcoins.frontend.ui.quotation.CHART_DESCRIPTION
import com.bitcoins.frontend.ui.quotation.toDotChartData

/** Título de cartão com uma ação à direita ("Ver todos", "Ver extrato"). */
@Composable
internal fun CardHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

/** Texto de estado de um cartão: vazio, indisponível ou erro da consulta. */
@Composable
internal fun CardMessage(
    message: String,
    modifier: Modifier = Modifier,
) {
    Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** Pontos de cotação coletados nas últimas 24 horas, no mesmo gráfico do histórico de cotações. */
@Composable
internal fun QuoteHistoryCard(
    history: QuoteHistoryUiState,
    onGoToQuoteHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        CardHeader("Cotação nas últimas 24 horas", "Ver histórico", onGoToQuoteHistory)
        history.error?.let { CardMessage(it) }
        when {
            history.items.isNotEmpty() -> {
                history.countDescription?.let { CardMessage(it) }
                QuoteDotChart(
                    data = history.chart.toDotChartData(),
                    contentDescription = CHART_DESCRIPTION,
                    modifier = Modifier.padding(top = 8.dp),
                    height = CHART_HEIGHT.dp,
                )
            }

            history.empty -> {
                CardMessage("Nenhuma cotação coletada nas últimas 24 horas.")
            }

            history.loading -> {
                LoadingState()
            }
        }
    }
}

/** Cotação atual (FR-016, FR-017) e volume do dia na plataforma (FR-041 a FR-043). */
@Composable
internal fun MarketCard(
    home: HomeUiState,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Text("Cotação do bitcoin", style = MaterialTheme.typography.titleMedium)
        when (val quote = home.quote) {
            QuoteUiState.Loading -> {
                LoadingState()
            }

            is QuoteUiState.Unavailable -> {
                CardMessage(quote.message)
            }

            is QuoteUiState.Available -> {
                ValueRow(label = "Você paga para comprar", value = quote.sellPrice)
                ValueRow(label = "Você recebe ao vender", value = quote.buyPrice)
                Text(
                    "Cotação de ${quote.quotedAt}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Volume do dia na plataforma", style = MaterialTheme.typography.titleMedium)
        when (val volume = home.volume) {
            VolumeUiState.Loading -> {
                LoadingState()
            }

            is VolumeUiState.Unavailable -> {
                CardMessage(volume.message)
            }

            is VolumeUiState.Available -> {
                ValueRow(label = "Total comprado", value = volume.bought)
                ValueRow(label = "Total vendido", value = volume.sold)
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
private fun ValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), maxLines = 1)
    }
}

private const val CHART_HEIGHT = 220
