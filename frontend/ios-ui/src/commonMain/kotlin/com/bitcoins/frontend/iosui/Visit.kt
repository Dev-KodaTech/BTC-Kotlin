package com.bitcoins.frontend.iosui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.bitcoins.frontend.state.session.SessionState

/**
 * Passagem pelo aplicativo: começa no login [start] (com o aviso da expiração, se houver) e termina
 * quando a sessão aberta nela acaba. [signedIn]: a sessão chegou a ficar ativa nesta passagem.
 */
internal class Visit(
    val start: Login,
) {
    var signedIn = false
}

/**
 * A passagem atual, trocada por uma nova no fim da sessão: ao expirar, parte do login com o aviso e
 * o motivo ([SessionState.Expired.notice]); ao sair, do login limpo. É o único ponto que leva ao
 * login por fim de sessão (data-model.md §1.1).
 */
@Composable
internal fun rememberVisit(session: SessionState): Visit {
    var visit by remember { mutableStateOf(Visit(Login())) }
    LaunchedEffect(session) {
        when (session) {
            is SessionState.Active -> visit.signedIn = true
            is SessionState.Expired -> visit = Visit(Login(expired = true, notice = session.notice))
            SessionState.Anonymous -> if (visit.signedIn) visit = Visit(Login())
        }
    }
    return visit
}

/** `ViewModelStore` da passagem: todo ViewModel criado nela, inclusive os das abas guardadas, é limpo ao fim. */
@Composable
internal fun VisitScope(content: @Composable () -> Unit) {
    val owner =
        remember {
            object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
        }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
