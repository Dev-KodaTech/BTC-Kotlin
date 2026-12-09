package com.bitcoins.frontend.state.platform

import kotlinx.coroutines.flow.Flow

/**
 * Porta do ciclo de vida do aplicativo (specs/002-ios-app/data-model.md §3.2
 * `AppLifecycle.foreground`): [foreground] emite a cada volta ao primeiro plano. Implementada na
 * borda de cada plataforma; a web não a usa.
 */
interface AppLifecycle {
    val foreground: Flow<Unit>
}
