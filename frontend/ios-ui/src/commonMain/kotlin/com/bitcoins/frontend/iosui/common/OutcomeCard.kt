package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.BitcoinsIcons

/**
 * Cartão do resultado de uma operação concluída ("Depósito realizado", "Compra realizada", "Venda
 * realizada"): o título com a marca de concluído e as linhas que a API devolveu.
 */
@Composable
fun OutcomeCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    BitcoinsCard(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(BitcoinsIcons.done, background = MaterialTheme.colorScheme.primaryContainer)
            CardTitle(title)
        }
        content()
    }
}
