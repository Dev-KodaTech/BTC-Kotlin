package com.bitcoins.frontend.iosui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bitcoins.frontend.iosui.account.DepositScreen
import com.bitcoins.frontend.iosui.account.EntryDetail
import com.bitcoins.frontend.iosui.account.StatementScreen
import com.bitcoins.frontend.iosui.common.ExitGuard
import com.bitcoins.frontend.iosui.common.OperationCallbacks
import com.bitcoins.frontend.iosui.common.abandonedWhenCleared
import com.bitcoins.frontend.iosui.home.HomeActions
import com.bitcoins.frontend.iosui.home.HomeScreen
import com.bitcoins.frontend.iosui.identity.LoginScreen
import com.bitcoins.frontend.iosui.identity.RegisterScreen
import com.bitcoins.frontend.iosui.quotation.QuotesScreen
import com.bitcoins.frontend.iosui.shell.TabsShell
import com.bitcoins.frontend.iosui.trading.InvestmentDetail
import com.bitcoins.frontend.iosui.trading.PositionActions
import com.bitcoins.frontend.iosui.trading.PositionScreen
import com.bitcoins.frontend.iosui.trading.PurchaseScreen
import com.bitcoins.frontend.iosui.trading.SaleScreen
import com.bitcoins.frontend.state.OperationOutcome
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.account.DepositViewModel
import com.bitcoins.frontend.state.account.StatementViewModel
import com.bitcoins.frontend.state.home.HomeViewModel
import com.bitcoins.frontend.state.identity.LoginViewModel
import com.bitcoins.frontend.state.identity.RegisterViewModel
import com.bitcoins.frontend.state.quotation.QuoteHistoryViewModel
import com.bitcoins.frontend.state.session.SessionState
import com.bitcoins.frontend.state.trading.PositionViewModel
import com.bitcoins.frontend.state.trading.PurchaseViewModel
import com.bitcoins.frontend.state.trading.SaleViewModel

/**
 * Aplicativo iOS: um único `NavHost`, sem `enterTransition`/`exitTransition`, para manter as
 * transições e o gesto de voltar padrão do iOS (research.md R-05). A sessão começa sempre anônima
 * (só em memória; D-13), por isso o início é o login. ViewModels por destino com `viewModel { }`
 * (R-18).
 *
 * Cada passagem pelo aplicativo, do login ao fim da sessão ([Visit]), tem a própria navegação e o
 * próprio `ViewModelStore`, descartados juntos ao sair ou expirar: a pilha guardada de cada aba
 * (`saveState` em [openTab]), os ViewModels dela e o estado `rememberSaveable` das telas não passam
 * para o cliente seguinte (FR-019; Constitution, isolamento entre tenants).
 */
@Composable
fun BitcoinsApp(
    deps: IosUiDependencies,
    modifier: Modifier = Modifier,
) {
    val session by deps.sessionStore.state.collectAsStateWithLifecycle()
    val visit = rememberVisit(session)
    key(visit) {
        VisitScope {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            // Espelho do `submitting` da tela de operação visível: desabilita a troca de aba (FR-026a).
            var operationInFlight by rememberSaveable { mutableStateOf(false) }
            // Operação sem resposta conclusiva na tela: voltar pergunta antes de sair (FR-026).
            val exitGuard = remember { ExitGuard() }
            // Trocas de aba nesta passagem: a aba restaurada sabe que voltou a ser exibida (T123).
            var tabSwitches by rememberSaveable { mutableIntStateOf(0) }
            val tabs =
                remember(navController) {
                    TabNavigation(switches = { tabSwitches }) { tab ->
                        tabSwitches++
                        navController.openTab(tab)
                    }
                }
            val operationCallbacks =
                remember(navController) {
                    OperationCallbacks(
                        onInFlightChange = { operationInFlight = it },
                        // A navegação guiada pela sessão leva ao login com o aviso; a tela de operação não navega.
                        onSessionExpired = {
                            deps.sessionStore.expire(
                                notice = UiMessages.EXPIRED_WITH_PENDING_OPERATION,
                            )
                        },
                        onCheckStatement = { tabs.open(Tab.STATEMENT) },
                        exitGuard = exitGuard,
                        onExit = { navController.popBackStack() },
                    )
                }
            FollowSession(session, navController)

            TabsShell(
                destination = backStackEntry?.destination,
                operationInFlight = operationInFlight,
                onSelectTab = tabs.open,
                onBack = { exitGuard.onBack { navController.popBackStack() } },
                modifier = modifier,
            ) {
                NavHost(navController = navController, startDestination = visit.start) {
                    anonymousArea(deps, navController)
                    customerArea(deps, navController, tabs, operationCallbacks)
                }
            }
        }
    }
}

/** Login e cadastro. */
private fun NavGraphBuilder.anonymousArea(
    deps: IosUiDependencies,
    navController: NavHostController,
) {
    composable<Login> { entry ->
        val route = entry.toRoute<Login>()
        LoginScreen(
            // Email trazido do login automático recusado (FR-015a); a senha nunca é preenchida.
            viewModel =
                viewModel {
                    LoginViewModel(deps.identityApi, deps.sessionStore).apply { route.email?.let(::onEmailChange) }
                },
            expired = route.expired,
            notice = route.notice,
            onGoToRegister = { navController.navigate(Register) },
        )
    }
    composable<Register> {
        RegisterScreen(
            viewModel = viewModel { RegisterViewModel(deps.identityApi, deps.sessionStore) },
            onAutoLoginFail = { email, cause ->
                navController.navigateClearingHistory(Login(email = email, notice = cause))
            },
            onGoToLogin = { if (!navController.popBackStack()) navController.navigateClearingHistory(Login()) },
        )
    }
}

/**
 * Ao entrar, vai ao Início e limpa o histórico, para o voltar não reabrir o login. O fim da sessão
 * troca a passagem inteira ([rememberVisit]).
 */
@Composable
private fun FollowSession(
    session: SessionState,
    navController: NavHostController,
) {
    LaunchedEffect(session) {
        if (session is SessionState.Active && navController.currentDestination.isAnonymousArea()) {
            navController.navigateClearingHistory(HomeTab)
        }
    }
}

private fun NavDestination?.isAnonymousArea(): Boolean = this == null || hasRoute<Login>() || hasRoute<Register>()

private fun NavHostController.navigateClearingHistory(route: Any) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

/**
 * Troca de aba da passagem: [open] troca e conta a troca; [switches] é o total de trocas até agora,
 * com que a aba restaurada percebe que voltou a ser exibida (T123).
 */
internal class TabNavigation(
    val switches: () -> Int,
    val open: (Tab) -> Unit,
)

/**
 * Troca de aba preservando a pilha de cada uma (research.md R-05). A raiz da área logada é o Início
 * (o login, destino inicial do grafo, sai da pilha ao entrar), por isso o `popUpTo` vai até ele.
 */
private fun NavHostController.openTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(HomeTab) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
