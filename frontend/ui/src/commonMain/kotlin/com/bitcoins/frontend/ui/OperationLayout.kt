package com.bitcoins.frontend.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.theme.BitcoinsShapes
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.ScreenInput
import com.bitcoins.frontend.state.home.QuoteUiState

// Partes comuns das telas de depósito, compra e venda: cabeçalho, formulário num cartão e, ao lado
// (ou abaixo, em tela estreita), os cartões de referência.

private const val TWO_COLUMN_BREAKPOINT = 760
private const val MAX_CONTENT_WIDTH = 920
private const val ASIDE_WIDTH = 300
private const val QUICK_AMOUNT_MIN_HEIGHT = 44

/**
 * Tela de operação: título, subtítulo, [notices] (erros, confirmação, avisos) e duas colunas, com
 * [form] num cartão e [aside] ao lado. Abaixo de [TWO_COLUMN_BREAKPOINT] as colunas empilham.
 */
@Composable
internal fun OperationLayout(
    title: String,
    subtitle: String,
    aside: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    notices: @Composable ColumnScope.() -> Unit = {},
    form: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = maxWidth >= TWO_COLUMN_BREAKPOINT.dp
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(if (wide) 32.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = MAX_CONTENT_WIDTH.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    OperationHeader(title = title, subtitle = subtitle)
                    notices()
                }
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
                        FormCard(content = form, modifier = Modifier.weight(1f))
                        AsideColumn(content = aside, modifier = Modifier.width(ASIDE_WIDTH.dp))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        FormCard(content = form)
                        AsideColumn(content = aside)
                    }
                }
            }
        }
    }
}

@Composable
private fun OperationHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FormCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    BitcoinsCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp), content = content)
    }
}

@Composable
private fun AsideColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

/** Atalho de valor: [label] é o texto do botão e [amount] o que vai para o campo (`1.000,00`). */
internal class QuickAmount(
    val label: String,
    val amount: String,
)

/**
 * Atalhos de valor (R$ 100, R$ 500 e R$ 1.000, mais [extra] quando informado). O toque só preenche o
 * campo com o texto em pt-BR; a validação continua a do envio.
 */
@Composable
internal fun QuickAmounts(
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    extra: QuickAmount? = null,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QuickAmountButton(label = "R$ 100", onClick = { onPick("100,00") }, enabled = enabled)
        QuickAmountButton(label = "R$ 500", onClick = { onPick("500,00") }, enabled = enabled)
        QuickAmountButton(label = "R$ 1.000", onClick = { onPick("1.000,00") }, enabled = enabled)
        extra?.let { QuickAmountButton(label = it.label, onClick = { onPick(it.amount) }, enabled = enabled) }
    }
}

@Composable
private fun QuickAmountButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = BitcoinsShapes.pill,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSecondaryContainer),
        contentPadding = PaddingValues(horizontal = 18.dp),
        modifier = modifier.heightIn(min = QUICK_AMOUNT_MIN_HEIGHT.dp),
    ) {
        Text(label)
    }
}

/**
 * Texto do botão principal: [verb] seguido do valor digitado quando ele está no formato aceito
 * (`Comprar R$ 500,00`); só [verb] enquanto o campo está vazio ou inválido.
 */
internal fun actionLabel(
    verb: String,
    typed: String,
): String {
    val text = typed.trim()
    val valid = text.isNotEmpty() && BrInput.amount(text) is ScreenInput.Valid
    return if (valid) "$verb R$ $text" else verb
}

/** Saldo disponível em destaque; [loadError] explica quando ele não pôde ser lido. */
@Composable
internal fun BalanceCard(
    balance: String?,
    loadError: String?,
    modifier: Modifier = Modifier,
) {
    BitcoinsCard(modifier = modifier, highlighted = true) {
        Text("Saldo disponível", style = MaterialTheme.typography.labelLarge)
        Text(balance ?: "—", style = MaterialTheme.typography.headlineMedium.tabular())
        loadError?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

/**
 * Cotação de referência antes de negociar. [price] é o preço do lado da operação, lido de [quote]
 * por quem chama; [accent] colore o marcador ao lado da data da cotação.
 */
@Composable
internal fun QuoteReferenceCard(
    quote: QuoteUiState,
    label: String,
    price: String?,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    BitcoinsCard(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = muted)
        when (quote) {
            QuoteUiState.Loading -> {
                LoadingState()
            }

            is QuoteUiState.Unavailable -> {
                Text(quote.message, style = MaterialTheme.typography.bodyMedium)
            }

            is QuoteUiState.Available -> {
                Text(price ?: "—", style = MaterialTheme.typography.headlineSmall.tabular())
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).background(accent, CircleShape))
                    Text("Cotação de ${quote.quotedAt}", style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
    }
}
