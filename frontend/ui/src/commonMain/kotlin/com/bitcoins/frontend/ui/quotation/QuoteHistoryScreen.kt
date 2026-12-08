package com.bitcoins.frontend.ui.quotation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.quotation.QuoteChart
import com.bitcoins.frontend.state.quotation.QuoteHistoryItem
import com.bitcoins.frontend.state.quotation.QuoteHistoryViewModel
import com.bitcoins.frontend.ui.FormColumn

/**
 * Tela de histórico de cotações (US9, cenário 5): os pontos das últimas 24 horas em gráfico de
 * pontos e em tabela, cada um com data, hora, preço de compra e preço de venda. Só os pontos
 * coletados aparecem, cada um na sua posição no tempo. Os pontos não são ligados por linha: uma
 * linha entre pontos separados por uma coleta ausente sugeriria um valor numa marca que não foi
 * coletada (US9/AC3, FR-045), e a API devolve só os pontos coletados, sem a sequência de marcas que
 * permitiria segmentá-la sem refazer na tela a regra de coleta.
 */
@Composable
fun QuoteHistoryScreen(
    viewModel: QuoteHistoryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    FormColumn(modifier) {
        Text("Histórico de cotações", style = MaterialTheme.typography.headlineSmall)
        state.error?.let { ErrorNotice(it) }
        state.countDescription?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            state.loading && !state.loaded -> {
                LoadingState()
            }

            state.empty -> {
                EmptyHistory()
            }

            state.items.isNotEmpty() -> {
                ChartCard(state.chart)
                PointsTable(state.items)
            }
        }
        TextButton(onClick = onBack) { Text("Voltar ao início") }
    }
}

@Composable
private fun EmptyHistory(modifier: Modifier = Modifier) {
    BitcoinsCard(modifier = modifier) {
        Text("Nenhuma cotação coletada nas últimas 24 horas.", style = MaterialTheme.typography.titleMedium)
        Text(
            "A cotação é coletada a cada 10 minutos (hh:00, hh:10, hh:20...).",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Cartão com o gráfico de pontos dos dois preços ao longo das 24 horas. */
@Composable
private fun ChartCard(
    chart: QuoteChart,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        Text("Variação nas últimas 24 horas", style = MaterialTheme.typography.titleMedium)
        QuoteDotChart(chart)
    }
}

/** Tabela dos pontos, em ordem cronológica: data e hora, preço de compra e preço de venda. */
@Composable
private fun PointsTable(
    items: List<QuoteHistoryItem>,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier) {
        TableRow("Data e hora", "Compra", "Venda", header = true)
        items.forEach { item ->
            HorizontalDivider()
            TableRow(item.markAt, item.buyPrice, item.sellPrice)
        }
    }
}

@Composable
private fun TableRow(
    markAt: String,
    buyPrice: String,
    sellPrice: String,
    modifier: Modifier = Modifier,
    header: Boolean = false,
) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium.tabular()
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Text(markAt, style = style) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { Text(buyPrice, style = style) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { Text(sellPrice, style = style) }
    }
}
