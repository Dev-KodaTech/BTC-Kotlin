package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.theme.BitcoinsExtraColors
import com.bitcoins.shared.contracts.MovementType

/** Ícone do tipo da movimentação: entrada (depósito), compra, resgate (venda) ou reinvestimento. */
@Composable
fun MovementIcon(type: MovementType) {
    when (type) {
        MovementType.DEPOSIT -> RowIcon(BitcoinsIcons.deposit)
        MovementType.PURCHASE -> RowIcon(BitcoinsIcons.purchase)
        MovementType.REDEMPTION -> RowIcon(BitcoinsIcons.sale, tint = BitcoinsExtraColors.current.sell)
        MovementType.REINVESTMENT -> RowIcon(BitcoinsIcons.position)
    }
}

/** Sinal do valor em reais da movimentação na conta: entra (`+`), sai (`-`) ou nem um nem outro. */
fun movementSign(type: MovementType): String? =
    when (type) {
        MovementType.DEPOSIT, MovementType.REDEMPTION -> "+"
        MovementType.PURCHASE -> "-"
        MovementType.REINVESTMENT -> null
    }

/** Cor do valor com [sign]: o que entra na conta em verde; o resto na cor do texto. */
@Composable
fun signedAmountColor(sign: String?): Color =
    if (sign == "+") BitcoinsExtraColors.current.gain else MaterialTheme.colorScheme.onSurface

/**
 * Valor em reais com o sinal ao lado (`+ R$ 1.000,00`), falado por extenso. O sinal e o valor são
 * textos separados: o valor continua igual ao da API para quem o procura na tela.
 */
@Composable
fun SignedAmount(
    sign: String?,
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
) {
    val color = signedAmountColor(sign)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        sign?.let { Text(it, style = style, color = color) }
        CurrencyText(value, style = style, color = color)
    }
}

/** Como [SignedAmount], num texto só (`- R$ 500,00`), para resumos fora do extrato. */
@Composable
fun JoinedSignedAmount(
    sign: String?,
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
) {
    val spokenSign =
        when (sign) {
            "+" -> "mais "
            "-" -> "menos "
            else -> ""
        }
    val spoken = spokenSign + SpokenValues.currency(value)
    Text(
        listOfNotNull(sign, value).joinToString(" "),
        style = style,
        color = signedAmountColor(sign),
        modifier = modifier.semantics { contentDescription = spoken },
    )
}
