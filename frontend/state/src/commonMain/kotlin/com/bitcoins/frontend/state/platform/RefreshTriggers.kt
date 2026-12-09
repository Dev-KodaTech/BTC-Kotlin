package com.bitcoins.frontend.state.platform

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * Gatilhos de atualização (specs/002-ios-app/data-model.md §3.4): [RefreshReason.FOREGROUND] a cada
 * volta ao primeiro plano e [RefreshReason.NETWORK_RESTORED] só na transição de sem rede para com
 * rede, nunca no valor inicial. Não há intervalo fixo nem atualização em segundo plano (FR-011a).
 */
fun refreshTriggers(
    lifecycle: AppLifecycle,
    connectivity: Connectivity,
): Flow<RefreshReason> = merge(lifecycle.foreground.map { RefreshReason.FOREGROUND }, networkRestored(connectivity))

private fun networkRestored(connectivity: Connectivity): Flow<RefreshReason> =
    flow {
        var previous: Boolean? = null
        connectivity.online.collect { online ->
            if (previous == false && online) emit(RefreshReason.NETWORK_RESTORED)
            previous = online
        }
    }
