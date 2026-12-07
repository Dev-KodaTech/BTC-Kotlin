package com.bitcoins.frontend.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.ExperimentalBrowserHistoryApi
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.bindToBrowserNavigation
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.resources.Res
import com.bitcoins.frontend.core.resources.roboto_bold
import com.bitcoins.frontend.core.resources.roboto_medium
import com.bitcoins.frontend.core.resources.roboto_regular
import com.bitcoins.frontend.core.theme.BitcoinsTheme
import com.bitcoins.frontend.data.IdentityApi
import com.bitcoins.frontend.state.identity.LoginViewModel
import com.bitcoins.frontend.state.identity.RegisterViewModel
import com.bitcoins.frontend.state.session.SessionState
import com.bitcoins.frontend.state.session.SessionStore
import com.bitcoins.frontend.ui.identity.LoginScreen
import com.bitcoins.frontend.ui.identity.RegisterScreen
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.preloadFont
import kotlin.time.Clock

/** Dependências compostas em [main] e entregues às telas. */
class AppDependencies(
    val sessionStore: SessionStore,
    val identityApi: IdentityApi,
)

/** Rotas da aplicação; ficam no fragmento da URL do navegador (research.md R-03). */
@Serializable
data class LoginRoute(
    val registered: Boolean = false,
)

@Serializable
data object RegisterRoute

@Serializable
data object HomeRoute

@OptIn(ExperimentalResourceApi::class)
@Composable
fun App(dependencies: AppDependencies) {
    // Fontes carregadas antes da primeira composição, para não haver troca visível de fonte.
    val regular by preloadFont(Res.font.roboto_regular)
    val medium by preloadFont(Res.font.roboto_medium)
    val bold by preloadFont(Res.font.roboto_bold)
    if (regular == null || medium == null || bold == null) return

    BitcoinsTheme {
        AppNavigation(dependencies)
    }
}

@OptIn(ExperimentalBrowserHistoryApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AppNavigation(dependencies: AppDependencies) {
    val sessionStore = dependencies.sessionStore
    val navController = rememberNavController()
    val session by sessionStore.state.collectAsState()
    // Definido uma vez: as mudanças de sessão navegam por FollowSession, sem refazer o grafo.
    val startDestination: Any =
        remember { if (sessionStore.state.value is SessionState.Active) HomeRoute else LoginRoute() }

    LaunchedEffect(navController) { navController.bindToBrowserNavigation() }
    FollowSession(session, navController)
    ExpireAtLocalDeadline(session, sessionStore)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Bitcoins") },
                actions = {
                    if (session is SessionState.Active) {
                        TextButton(onClick = sessionStore::logout) { Text("Sair") }
                    }
                },
            )
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding),
        ) {
            composable<LoginRoute> { entry ->
                LoginScreen(
                    viewModel = viewModel { LoginViewModel(dependencies.identityApi, sessionStore) },
                    sessionExpired = session is SessionState.Expired,
                    justRegistered = entry.toRoute<LoginRoute>().registered,
                    onGoToRegister = { navController.navigate(RegisterRoute) },
                )
            }
            composable<RegisterRoute> {
                RegisterScreen(
                    viewModel = viewModel { RegisterViewModel(dependencies.identityApi) },
                    onRegisterSuccess = { navController.navigateClearingHistory(LoginRoute(registered = true)) },
                    onGoToLogin = { navController.navigateClearingHistory(LoginRoute()) },
                )
            }
            composable<HomeRoute> { HomePlaceholder(session) }
        }
    }
}

/**
 * Navegação guiada pela sessão: ao entrar, vai para o início; ao terminar (expirada ou saída),
 * volta ao login. Nos dois casos o histórico é limpo, para o "voltar" não reabrir a outra área.
 */
@Composable
private fun FollowSession(
    session: SessionState,
    navController: NavHostController,
) {
    LaunchedEffect(session) {
        val destination = navController.currentDestination
        when {
            session is SessionState.Active && destination?.hasRoute<HomeRoute>() != true -> {
                navController.navigateClearingHistory(HomeRoute)
            }

            session !is SessionState.Active && destination?.hasRoute<RegisterRoute>() != true -> {
                navController.navigateClearingHistory(LoginRoute())
            }
        }
    }
}

private fun NavHostController.navigateClearingHistory(route: Any) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

/** Expiração local do token: encerra a sessão no instante de `expiresAt`, sem esperar a API. */
@Composable
private fun ExpireAtLocalDeadline(
    session: SessionState,
    sessionStore: SessionStore,
) {
    LaunchedEffect(session) {
        if (session is SessionState.Active) {
            delay(session.expiresAt - Clock.System.now())
            sessionStore.currentToken()
        }
    }
}

// Tela inicial provisória; substituída pela tela de início na User Story 2.
@Composable
private fun HomePlaceholder(session: SessionState) {
    ShellColumn {
        BitcoinsCard(highlighted = true) {
            Text("Olá, ${(session as? SessionState.Active)?.customerName.orEmpty()}")
        }
    }
}

@Composable
private fun ShellColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}
