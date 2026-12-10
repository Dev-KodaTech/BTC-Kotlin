package com.bitcoins.frontend.iosui.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.StaleQuoteNotice
import com.bitcoins.frontend.iosui.common.BitcoinText
import com.bitcoins.frontend.iosui.common.CurrencyText
import com.bitcoins.frontend.iosui.common.DateTimeText
import com.bitcoins.frontend.iosui.common.ValueLine
import com.bitcoins.frontend.state.trading.PositionItem
import com.bitcoins.frontend.state.trading.PositionValuation

/**
 * Detalhe de um investimento aberto: todos os campos, cada valor com o texto falado, e "Vender".
 * Sem estado próprio: recebe o investimento já lido pela posição, para servir tanto como destino
 * empilhado na aba Posição quanto como painel direito do layout de duas colunas no iPad (US6).
 *
 * [investment] `null` com [loaded] = `true`: o investimento não está mais aberto (vendido em outra
 * sessão, por exemplo); antes da primeira leitura, mostra carregamento.
 */
@Composable
fun InvestmentDetail(
    investment: PositionItem?,
    valuation: PositionValuation?,
    loaded: Boolean,
    onSell: () -> Unit,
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
                "Investimento",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            when {
                investment != null -> InvestmentFields(investment, valuation, onSell)
                loaded -> ErrorNotice(NOT_OPEN)
                else -> LoadingState()
            }
        }
    }
}

@Composable
private fun ColumnScope.InvestmentFields(
    investment: PositionItem,
    valuation: PositionValuation?,
    onSell: () -> Unit,
) {
    when (valuation) {
        is PositionValuation.Quoted -> if (valuation.stale) StaleQuoteNotice(valuation.quotedAt)
        PositionValuation.Unavailable -> ErrorNotice(NO_QUOTE)
        null -> Unit
    }
    BitcoinsCard {
        ValueLine("Compra em") { DateTimeText(investment.purchasedAt) }
        ValueLine("Valor investido") { CurrencyText(investment.investedAmount) }
        ValueLine("Preço de compra") { CurrencyText(investment.purchasePrice) }
        ValueLine("Quantidade") { BitcoinText(investment.btcQuantity) }
        ValueLine("Variação") { Variation(investment.variation, investment.trend) }
        ValueLine("Valor bruto atual") {
            investment.currentGrossValue?.let { CurrencyText(it) } ?: Text(UNAVAILABLE)
        }
        if (valuation is PositionValuation.Quoted) {
            ValueLine("Avaliado pela cotação de") { DateTimeText(valuation.quotedAt) }
        }
    }
    // A venda é por valor em reais sobre a posição inteira, liquidando do mais antigo (FIFO, 001).
    Text(
        "A venda resgata um valor em reais da sua posição, começando pelo investimento mais antigo.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    PrimaryButton(text = SELL, onClick = onSell, modifier = Modifier.fillMaxWidth())
}

internal const val NOT_OPEN = "Este investimento não está mais aberto. Volte à posição para ver a lista atual."
private const val MAX_CONTENT_WIDTH = 720
