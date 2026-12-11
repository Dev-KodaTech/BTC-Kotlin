package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.bitcoins.frontend.core.theme.MinTouchTarget

/**
 * Alternância Comprar | Vender no topo das duas telas (canvas de design): a compra continua na aba
 * Início e a venda na aba Posição (FR-006a); o toque na outra opção leva à tela dela. Fica
 * desabilitada enquanto a tela tem pedido em envio ou sem resposta conclusiva (FR-026a).
 */
@Composable
fun OperationSwitcher(
    current: OperationKind,
    onSwitch: (OperationKind) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val options = listOf(OperationKind.PURCHASE, OperationKind.SALE)
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth().heightIn(min = MinTouchTarget)) {
        options.forEachIndexed { index, kind ->
            SegmentedButton(
                selected = kind == current,
                onClick = { if (kind != current) onSwitch(kind) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                enabled = enabled,
                label = { Text(kind.verb) },
            )
        }
    }
}
