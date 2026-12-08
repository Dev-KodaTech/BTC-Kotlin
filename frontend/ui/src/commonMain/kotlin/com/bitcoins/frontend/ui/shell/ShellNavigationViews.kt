package com.bitcoins.frontend.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.theme.BitcoinsShapes

/** Menu lateral da janela larga: marca, destinos e, no rodapé, o cliente e a saída. */
@Composable
internal fun Sidebar(
    navigation: ShellNavigation,
    modifier: Modifier = Modifier,
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Row {
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Brand(Modifier.padding(horizontal = 8.dp))
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ShellDestination.entries.forEach { destination ->
                        NavItem(
                            destination = destination,
                            selected = destination == navigation.current,
                            onClick = { navigation.onNavigate(destination) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        navigation.customerName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                    TextButton(onClick = navigation.onLogout) { Text("Sair") }
                }
            }
            VerticalDivider()
        }
    }
}

/** Cabeçalho da janela estreita e da área anônima: marca, saída e a faixa rolável de destinos. */
@Composable
internal fun CompactHeader(
    navigation: ShellNavigation?,
    modifier: Modifier = Modifier,
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Brand()
                if (navigation != null) TextButton(onClick = navigation.onLogout) { Text("Sair") }
            }
            if (navigation != null) {
                Row(
                    modifier =
                        Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ShellDestination.entries.forEach { destination ->
                        NavItem(
                            destination = destination,
                            selected = destination == navigation.current,
                            onClick = { navigation.onNavigate(destination) },
                        )
                    }
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun Brand(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(32.dp).background(MaterialTheme.colorScheme.primary, BitcoinsShapes.navItem),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "B",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Text("Bitcoins", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
    }
}

/** Destino do menu; o selecionado tem fundo e peso próprios, além da cor. */
@Composable
private fun NavItem(
    destination: ShellDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val contentColor = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant
    Row(
        modifier =
            modifier
                .clip(BitcoinsShapes.navItem)
                .background(if (selected) scheme.secondaryContainer else Color.Transparent)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(destination.icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
        Text(
            destination.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
        )
    }
}
