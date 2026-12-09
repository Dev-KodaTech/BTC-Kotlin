package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Indicador da operação em envio (FR-026a; research.md D-12): barra de progresso e o aviso de que a
 * resposta está a caminho, anunciado de imediato pelo VoiceOver.
 */
@Composable
fun SubmittingIndicator(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(SUBMITTING_TAG)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(SUBMITTING_TEXT, style = MaterialTheme.typography.bodyMedium)
    }
}

const val SUBMITTING_TEXT = "Enviando… aguarde a resposta"

/** Marca do indicador de envio nos testes de interface. */
const val SUBMITTING_TAG = "submitting"
