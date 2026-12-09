package com.bitcoins.frontend.iosui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.bitcoins.frontend.state.platform.RefreshReason
import kotlinx.coroutines.flow.Flow

/**
 * Atualiza o destino visível a cada gatilho (volta ao primeiro plano, rede recuperada; FR-011a,
 * FR-023). Coleta só com o destino em `STARTED`: as telas empilhadas por baixo e as de outras abas
 * não reagem, e nada é atualizado em segundo plano ou por temporizador.
 */
@Composable
fun RefreshOnTriggers(
    triggers: Flow<RefreshReason>,
    onRefresh: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    LaunchedEffect(triggers, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            triggers.collect { currentOnRefresh() }
        }
    }
}
