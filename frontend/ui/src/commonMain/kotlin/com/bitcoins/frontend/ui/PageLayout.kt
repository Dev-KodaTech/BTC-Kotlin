package com.bitcoins.frontend.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.theme.BitcoinsShapes
import com.bitcoins.frontend.core.theme.tabular

// Estrutura comum das telas da área logada: página centralizada com cabeçalho, e as peças que as
// telas de consulta repetem (cartão de indicador, selo, valor rotulado e célula de tabela).

/** Largura a partir da qual a página usa duas colunas, linhas de indicadores e tabelas. */
internal const val WIDE_PAGE_BREAKPOINT = 760
private const val MAX_PAGE_WIDTH = 920

/**
 * Página com rolagem, largura máxima e cabeçalho ([title] e [subtitle]). [content] recebe `wide`,
 * verdadeiro a partir de [WIDE_PAGE_BREAKPOINT], para escolher entre o layout largo e o empilhado.
 */
@Composable
internal fun PageLayout(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.(wide: Boolean) -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_PAGE_BREAKPOINT.dp
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(if (wide) 32.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = MAX_PAGE_WIDTH.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PageHeader(title = title, subtitle = subtitle, modifier = Modifier.padding(bottom = 8.dp))
                content(wide)
            }
        }
    }
}

@Composable
private fun PageHeader(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Indicador: rótulo, valor em destaque e legenda opcional; [valueColor] reforça ganho ou perda. */
@Composable
internal fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    highlighted: Boolean = false,
    valueColor: Color = Color.Unspecified,
) {
    BitcoinsCard(modifier = modifier, highlighted = highlighted) {
        val muted = if (highlighted) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant
        Text(label, style = MaterialTheme.typography.labelLarge, color = muted)
        Text(value, style = MaterialTheme.typography.headlineSmall.tabular(), color = valueColor)
        caption?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
    }
}

/** Selo em pílula com as cores informadas. */
@Composable
internal fun PillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(color = containerColor, contentColor = contentColor, shape = BitcoinsShapes.pill, modifier = modifier) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge.tabular(),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

/** Valor com o rótulo pequeno em cima; [alignEnd] alinha os dois à direita, como coluna de números. */
@Composable
internal fun LabeledValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge.tabular())
    }
}

/** Linha de rótulo e valor, o valor alinhado à direita; usada nos cartões de tela estreita. */
@Composable
internal fun ValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge.tabular())
    }
}

/** Célula de texto de uma linha de tabela, com o peso da coluna; números alinham à direita. */
@Composable
internal fun RowScope.TableCell(
    text: String,
    weight: Float,
    style: TextStyle,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = true,
    color: Color = Color.Unspecified,
) {
    Box(
        modifier = modifier.weight(weight),
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Text(text, style = style, color = color)
    }
}
