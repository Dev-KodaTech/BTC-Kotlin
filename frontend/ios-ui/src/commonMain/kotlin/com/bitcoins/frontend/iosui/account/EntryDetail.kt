package com.bitcoins.frontend.iosui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.iosui.common.BitcoinText
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.HeroValue
import com.bitcoins.frontend.iosui.common.ReferenceLine
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.state.account.StatementItem

/**
 * Detalhe de uma movimentação do extrato (US4 cenário 4): todos os dados, cada valor com o texto
 * falado, inclusive o investimento de origem do resgate e do reinvestimento. Sem estado próprio:
 * recebe a movimentação já lida pelo extrato, para servir tanto como destino empilhado na aba
 * Extrato quanto como painel direito do layout de duas colunas no iPad (US6).
 *
 * [entry] `null` com [loaded] = `true`: a movimentação não está mais na lista lida (outro período
 * aplicado); antes da primeira leitura, mostra carregamento.
 */
@Composable
fun EntryDetail(
    entry: StatementItem?,
    loaded: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = MAX_CONTENT_WIDTH.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                entry?.typeLabel ?: "Movimentação",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            when {
                entry != null -> EntryFields(entry)
                loaded -> ErrorNotice(NOT_LISTED)
                else -> LoadingState()
            }
        }
    }
}

@Composable
private fun EntryFields(entry: StatementItem) {
    // O valor em destaque, com tipo e data abaixo; o restante como linhas de referência (canvas de design).
    BitcoinsCard {
        HeroValue("Valor", support = { ValueLine("Data e hora") { DateTimeText(entry.occurredAt) } }) {
            CurrencyText(entry.brlAmount, style = MaterialTheme.typography.headlineLarge)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ReferenceLine("Tipo") { Text(entry.typeLabel) }
        entry.btcQuantity?.let { quantity -> ReferenceLine("Quantidade") { BitcoinText(quantity) } }
        if (entry.price != null && entry.priceLabel != null) {
            ReferenceLine(entry.priceLabel.orEmpty()) { CurrencyText(entry.price.orEmpty()) }
        }
        entry.originInvestmentId?.let { origin -> ValueLine("Investimento de origem") { Text(origin) } }
        ValueLine("Código da movimentação") { Text(entry.id) }
    }
}

internal const val NOT_LISTED =
    "Esta movimentação não está no período exibido. Volte ao extrato para ver a lista atual."
private const val MAX_CONTENT_WIDTH = 720
