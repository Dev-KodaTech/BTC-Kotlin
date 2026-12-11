package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsIcons

/**
 * Linha de lista do redesign: [leading] (ícone num círculo), [title] e [subtitle] à esquerda,
 * [trailing] (valor, variação) à direita e, quando a linha abre algo, a seta. Os textos da esquerda
 * ocupam o espaço restante e quebram linha antes de cortar (FR-013).
 */
@Composable
fun ListRow(
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    subtitle: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    opens: Boolean = false,
    title: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            title()
            subtitle?.invoke()
        }
        trailing?.let { Column(horizontalAlignment = Alignment.End, content = { it() }) }
        if (opens) {
            Icon(
                BitcoinsIcons.next,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(ARROW_SIZE.dp),
            )
        }
    }
}

/** Ícone decorativo num círculo de fundo suave, para o começo da linha. */
@Composable
fun RowIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    background: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    Box(
        modifier = modifier.size(ICON_CIRCLE.dp).background(background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(ICON_SIZE.dp))
    }
}

private const val ARROW_SIZE = 18
private const val ICON_CIRCLE = 40
private const val ICON_SIZE = 20
