package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.theme.BitcoinsShapes
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.Freshness

/**
 * Aviso do modo somente leitura (specs/002-ios-app data-model.md §2.3 `Freshness`):
 *
 * - [Freshness.Fresh]: nada.
 * - [Freshness.Stale]: faixa com ícone e "Possivelmente defasado, obtido em … (causa)" (FR-015: texto
 *   e ícone, não só cor; FR-022, FR-024).
 * - [Freshness.Unavailable]: "Não há dados disponíveis sem rede" ou "Plataforma indisponível; não há
 *   dados para mostrar", em destaque, no lugar da mensagem genérica de erro (US5 cenário 3; SC-009).
 *
 * O aviso é anunciado pelo VoiceOver ao aparecer e ao mudar (`liveRegion`).
 */
@Composable
fun FreshnessNotice(
    freshness: Freshness,
    modifier: Modifier = Modifier,
) {
    when (freshness) {
        Freshness.Fresh -> {
            Unit
        }

        is Freshness.Stale -> {
            NoticeBand(
                message = UiMessages.stale(freshness.fetchedAt, freshness.cause),
                icon = BitcoinsIcons.quoteHistory,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = modifier,
            )
        }

        is Freshness.Unavailable -> {
            NoticeBand(
                message = UiMessages.noData(freshness.cause),
                icon = BitcoinsIcons.close,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun NoticeBand(
    message: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = BitcoinsShapes.card,
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(FRESHNESS_NOTICE_TAG)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // O texto já diz tudo: o ícone é decorativo para o leitor de tela.
            Icon(icon, contentDescription = null, modifier = Modifier.testTag(FRESHNESS_ICON_TAG))
            Text(message, style = style)
        }
    }
}

/** Marcas do aviso nos testes de interface. */
const val FRESHNESS_NOTICE_TAG = "freshness-notice"
const val FRESHNESS_ICON_TAG = "freshness-icon"
