package com.bitcoins.frontend.iosapp

import com.bitcoins.frontend.state.platform.AppLifecycle
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationWillResignActiveNotification

/**
 * [AppLifecycle] com as notificações do `UIApplication` (specs/002-ios-app/research.md R-11 D-5,
 * R-14, R-18): [foreground] emite a cada volta ao primeiro plano (`didBecomeActive`;
 * data-model.md §3.2 `AppLifecycle.foreground`) e [inactive] alimenta a cobertura de privacidade,
 * ligada em `willResignActive` antes que o sistema tire a captura do seletor de aplicativos.
 * Observa fora da composição, porque `SessionExpiryWatcher` precisa dos eventos também no login.
 */
class UiApplicationLifecycle : AppLifecycle {
    private val events = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val inactiveState = MutableStateFlow(false)

    override val foreground: Flow<Unit> = events.asSharedFlow()

    val inactive: StateFlow<Boolean> = inactiveState.asStateFlow()

    init {
        val center = NSNotificationCenter.defaultCenter
        val main = NSOperationQueue.mainQueue
        center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, main) { _ ->
            inactiveState.value = false
            events.tryEmit(Unit)
        }
        center.addObserverForName(UIApplicationWillResignActiveNotification, null, main) { _ ->
            inactiveState.value = true
        }
    }
}
