package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.state.AmountEntry
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.ScreenInput

/** Um valor sugerido na tela de operação: o rótulo do chip e o texto que entra no campo de valor. */
class QuickAmount(
    val label: String,
    val typed: String,
)

/** Valores redondos em reais (`R$ 100`, `R$ 1.000`), na ordem dada. */
fun quickAmounts(vararg reais: Int): List<QuickAmount> =
    reais.map { QuickAmount("R$ ${AmountEntry.normalize(it.toString())}", it.toString()) }

/**
 * "Máx": o maior valor possível, dado já formatado em reais (`R$ 27.599,98`, saldo ou valor da
 * posição); `null` enquanto ele não foi lido.
 */
fun maxAmount(formatted: String?): QuickAmount? =
    formatted
        ?.removePrefix("R$")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { QuickAmount("Máx", it) }

/**
 * As opções redondas mais "Máx" ([maxAmount]); quando o máximo é um dos valores redondos, o chip
 * "Máx" não entra, para não haver dois chips com o mesmo valor.
 */
fun List<QuickAmount>.plusMax(max: QuickAmount?): List<QuickAmount> {
    if (max == null) return this
    val same = any { shown(it) == shown(max) }
    return if (same) this else this + max
}

/** O valor de um chip como a folha o mostra (`R$ 1.000,00`), para comparar `1000` com `1.000,00`. */
private fun shown(option: QuickAmount): String? =
    (BrInput.amount(option.typed) as? ScreenInput.Valid)?.neutral?.let(AmountEntry::display)

/**
 * Chips de valor rápido acima do campo (canvas de design, tela Comprar/Vender): um toque preenche o
 * valor, que o cliente ainda pode editar; o chip igual ao valor digitado aparece selecionado. Os
 * chips têm o alvo de toque mínimo e cabem em mais de uma linha no maior tamanho de texto (FR-013).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAmountChips(
    options: List<QuickAmount>,
    amount: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val typed = AmountEntry.normalize(option.typed)
            FilterChip(
                selected = typed == amount,
                onClick = { onPick(typed) },
                label = { Text(option.label) },
                enabled = enabled,
                modifier = Modifier.heightIn(min = MinTouchTarget).semantics { role = Role.RadioButton },
            )
        }
    }
}
