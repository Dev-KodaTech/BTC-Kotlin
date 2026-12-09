package com.bitcoins.frontend.iosui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.iosui.account.DepositScreen
import com.bitcoins.frontend.iosui.common.OperationCallbacks
import com.bitcoins.frontend.iosui.home.HomeActions
import com.bitcoins.frontend.iosui.home.HomeScreen
import com.bitcoins.frontend.iosui.identity.LoginScreen
import com.bitcoins.frontend.iosui.identity.RegisterScreen
import com.bitcoins.frontend.iosui.shell.TabsShell
import com.bitcoins.frontend.iosui.trading.PurchaseScreen
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.account.DepositViewModel
import com.bitcoins.frontend.state.home.HomeViewModel
import com.bitcoins.frontend.state.identity.LoginViewModel
import com.bitcoins.frontend.state.identity.RegisterViewModel
import com.bitcoins.frontend.state.session.SessionState
import com.bitcoins.frontend.state.trading.PurchaseViewModel

/**
 * Aplicativo iOS: um único `NavHost`, sem `enterTransition`/`exitTransition`, para manter as
 * transições e o gesto de voltar padrão do iOS (research.md R-05). A sessão começa sempre anônima
 * (só em memória; D-13), por isso o início é o login. ViewModels por destino com `viewModel { }`
 * (R-18).
 */
@Composable
fun BitcoinsApp(
    deps: IosUiDependencies,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val session by deps.sessionStore.state.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    // Espelho do `submitting` da tela de operação visível: desabilita a troca de aba (FR-026a).
    var operationInFlight by rememberSaveable { mutableStateOf(false) }
    FollowSession(session, navController)

    TabsShell(
        destination = backStackEntry?.destination,
        customerName = (session as? SessionState.Active)?.customerName.orEmpty(),
        operationInFlight = operationInFlight,
        onSelectTab = navController::openTab,
        onBack = { navController.popBackStack() },
        modifier = modifier,
    ) {
        NavHost(navController = navController, startDestination = Login()) {
            anonymousArea(deps, navController)
            customerArea(deps, navController) { operationInFlight = it }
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
            timing = deps.loginTiming,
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

/** As quatro abas e os destinos empilhados nelas; os ainda não implementados mostram carregamento. */
private fun NavGraphBuilder.customerArea(
    deps: IosUiDependencies,
    navController: NavHostController,
    onInFlightChange: (Boolean) -> Unit,
) {
    val operationCallbacks =
        OperationCallbacks(
            onInFlightChange = onInFlightChange,
            // A navegação guiada pela sessão leva ao login com o aviso; a tela de operação não navega.
            onSessionExpired = { deps.sessionStore.expire(notice = UiMessages.EXPIRED_WITH_PENDING_OPERATION) },
            onCheckStatement = { navController.openTab(Tab.STATEMENT) },
        )
    composable<HomeTab> {
        HomeScreen(
            viewModel = viewModel { HomeViewModel(deps.accountApi, deps.quotationApi, deps.tradingApi) },
            refreshTriggers = deps.refreshTriggers,
            actions =
                HomeActions(
                    onGoToDeposit = { navController.navigate(Deposit) },
                    onGoToPurchase = { navController.navigate(Purchase) },
                    onLogout = deps.sessionStore::logout,
                ),
            timing = deps.loginTiming,
        )
    }
    // Operações empilhadas no Início (FR-006a); ao voltar, o Início é recomposto e atualiza o saldo.
    composable<Deposit> {
        DepositScreen(
            viewModel = viewModel { DepositViewModel(deps.accountApi, deps.pendingRequests) },
            connectivity = deps.connectivity,
            refreshTriggers = deps.refreshTriggers,
            callbacks = operationCallbacks,
        )
    }
    composable<Purchase> {
        PurchaseScreen(
            viewModel =
                viewModel {
                    PurchaseViewModel(deps.tradingApi, deps.accountApi, deps.quotationApi, deps.pendingRequests)
                },
            connectivity = deps.connectivity,
            refreshTriggers = deps.refreshTriggers,
            callbacks = operationCallbacks,
        )
    }
    // Destinos das próximas histórias (US3, US4): registrados para nenhuma rota ficar sem destino.
    composable<PositionTab> { LoadingState() }
    composable<StatementTab> { LoadingState() }
    composable<QuotesTab> { LoadingState() }
}

/**
 * Navegação guiada pela sessão, como na web: ao entrar, vai ao Início; ao expirar, ao login com o
 * aviso e o motivo ([SessionState.Expired.notice]); ao sair, ao login limpo. O histórico é limpo nos
 * dois sentidos, para o voltar não reabrir a outra área. É o único ponto que leva ao login por fim
 * de sessão (data-model.md §1.1).
 */
@Composable
private fun FollowSession(
    session: SessionState,
    navController: NavHostController,
) {
    LaunchedEffect(session) {
        val destination = navController.currentDestination
        when (session) {
            is SessionState.Active -> {
                if (destination.isAnonymousArea()) navController.navigateClearingHistory(HomeTab)
            }

            is SessionState.Expired -> {
                navController.navigateClearingHistory(Login(expired = true, notice = session.notice))
            }

            SessionState.Anonymous -> {
                if (!destination.isAnonymousArea()) navController.navigateClearingHistory(Login())
            }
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
