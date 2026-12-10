package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Número principal de uma tela (patrimônio, valor da posição, valor da movimentação): rótulo
 * pequeno, o [value] em destaque e, abaixo, o [support] (resultado, variação, data). O valor quebra
 * linha em vez de ser cortado no maior tamanho de texto (FR-013).
 */
@Composable
fun HeroValue(
    label: String,
    modifier: Modifier = Modifier,
    support: (@Composable () -> Unit)? = null,
    value: @Composable () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        value()
        support?.invoke()
    }
}
