package com.bitcoins.frontend.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.ExperimentalBrowserHistoryApi
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.bindToBrowserNavigation
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bitcoins.frontend.core.resources.Res
import com.bitcoins.frontend.core.resources.roboto_bold
import com.bitcoins.frontend.core.resources.roboto_medium
import com.bitcoins.frontend.core.resources.roboto_regular
import com.bitcoins.frontend.core.theme.BitcoinsTheme
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.IdentityApi
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.state.account.DepositViewModel
import com.bitcoins.frontend.state.account.StatementViewModel
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.home.HomeViewModel
import com.bitcoins.frontend.state.identity.LoginViewModel
import com.bitcoins.frontend.state.identity.RegisterViewModel
import com.bitcoins.frontend.state.quotation.QuoteHistoryViewModel
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.frontend.state.session.SessionState
import com.bitcoins.frontend.state.session.SessionStore
import com.bitcoins.frontend.state.trading.PositionViewModel
import com.bitcoins.frontend.state.trading.PurchaseViewModel
import com.bitcoins.frontend.state.trading.SaleViewModel
import com.bitcoins.frontend.ui.account.DepositScreen
import com.bitcoins.frontend.ui.account.StatementScreen
import com.bitcoins.frontend.ui.home.DashboardViewModels
import com.bitcoins.frontend.ui.home.HomeActions
import com.bitcoins.frontend.ui.home.HomeScreen
import com.bitcoins.frontend.ui.identity.LoginScreen
import com.bitcoins.frontend.ui.identity.RegisterScreen
import com.bitcoins.frontend.ui.quotation.QuoteHistoryScreen
import com.bitcoins.frontend.ui.shell.AppShell
import com.bitcoins.frontend.ui.shell.ShellNavigation
import com.bitcoins.frontend.ui.trading.PositionScreen
import com.bitcoins.frontend.ui.trading.PurchaseScreen
import com.bitcoins.frontend.ui.trading.SaleScreen
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.preloadFont
import kotlin.time.Clock

/** Dependências compostas em [main] e entregues às telas. */
class AppDependencies(
    val sessionStore: SessionStore,
    val pendingRequests: PendingRequests,
    val readCache: ReadCache,
    val identityApi: IdentityApi,
    val accountApi: AccountApi,
    val quotationApi: QuotationApi,
    val tradingApi: TradingApi,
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

@Serializable
data object DepositRoute

@Serializable
data object PurchaseRoute

@Serializable
data object SaleRoute

@Serializable
data object PositionRoute

@Serializable
data object StatementRoute

@Serializable
data object QuoteHistoryRoute

@OptIn(ExperimentalResourceApi::class)
@Composable
fun App(dependencies: AppDependencies) {
    // Fontes carregadas antes da primeira composição, para não haver troca visível de fonte.
    val regular by preloadFont(Res.font.roboto_regular)
    val medium by preloadFont(Res.font.roboto_medium)
    val bold by preloadFont(Res.font.roboto_bold)
    if (regular == null || medium == null || bold == null) return

    BitcoinsTheme(darkTheme = false) {
        AppNavigation(dependencies)
    }
}

@OptIn(ExperimentalBrowserHistoryApi::class)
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

    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    // O menu só aparece na área logada; no instante entre o login e a navegação, ainda não.
    val navigation =
        (session as? SessionState.Active)?.takeIf { !destination.isAnonymousArea() }?.let { active ->
            ShellNavigation(
                current = destination.shellDestination(),
                customerName = active.customerName,
                onNavigate = navController::openFromMenu,
                onLogout = sessionStore::logout,
            )
        }

    // O login ocupa a janela inteira, sem o cabeçalho da moldura.
    val fullBleed = navigation == null && (destination == null || destination.hasRoute<LoginRoute>())
    AppShell(navigation = navigation, fullBleed = fullBleed) {
        NavHost(navController = navController, startDestination = startDestination) {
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
            customerArea(dependencies, navController) { (session as? SessionState.Active)?.customerName.orEmpty() }
        }
    }
}

/** ViewModels do dashboard: saldo, cotação e volume; posição; extrato; histórico de cotações. */
@Composable
private fun AppDependencies.dashboardViewModels(): DashboardViewModels =
    DashboardViewModels(
        home = viewModel { HomeViewModel(accountApi, quotationApi, tradingApi, readCache) },
        position = viewModel { PositionViewModel(tradingApi, readCache) },
        statement = viewModel { StatementViewModel(accountApi, readCache) },
        history = viewModel { QuoteHistoryViewModel(quotationApi, readCache) },
    )

/** Telas da área logada: início, depósito, compra, venda, posição, extrato e histórico de cotações. */
private fun NavGraphBuilder.customerArea(
    dependencies: AppDependencies,
    navController: NavHostController,
    customerName: () -> String,
) {
    composable<HomeRoute> {
        HomeScreen(
            viewModels = dependencies.dashboardViewModels(),
            customerName = customerName(),
            actions =
                HomeActions(
                    onGoToDeposit = { navController.navigate(DepositRoute) },
                    onGoToPurchase = { navController.navigate(PurchaseRoute) },
                    onGoToSale = { navController.navigate(SaleRoute) },
                    onGoToPosition = { navController.navigate(PositionRoute) },
                    onGoToStatement = { navController.navigate(StatementRoute) },
                    onGoToQuoteHistory = { navController.navigate(QuoteHistoryRoute) },
                ),
        )
    }
    composable<DepositRoute> {
        DepositScreen(
            viewModel =
                viewModel {
                    DepositViewModel(dependencies.accountApi, dependencies.pendingRequests, dependencies.readCache)
                },
            onGoToPurchase = { navController.navigate(PurchaseRoute) },
        )
    }
    composable<PurchaseRoute> {
        PurchaseScreen(
            viewModel =
                viewModel {
                    PurchaseViewModel(
                        dependencies.tradingApi,
                        dependencies.accountApi,
                        dependencies.quotationApi,
                        dependencies.pendingRequests,
                        dependencies.readCache,
                    )
                },
        )
    }
    composable<SaleRoute> {
        SaleScreen(
            viewModel =
                viewModel {
                    SaleViewModel(
                        dependencies.tradingApi,
                        dependencies.accountApi,
                        dependencies.quotationApi,
                        dependencies.pendingRequests,
                        dependencies.readCache,
                    )
                },
        )
    }
    composable<PositionRoute> {
        PositionScreen(
            viewModel = viewModel { PositionViewModel(dependencies.tradingApi, dependencies.readCache) },
        )
    }
    consultationScreens(dependencies)
}

/** Telas só de consulta da área logada: extrato e histórico de cotações. */
private fun NavGraphBuilder.consultationScreens(dependencies: AppDependencies) {
    composable<StatementRoute> {
        StatementScreen(
            viewModel = viewModel { StatementViewModel(dependencies.accountApi, dependencies.readCache) },
        )
    }
    composable<QuoteHistoryRoute> {
        QuoteHistoryScreen(
            viewModel = viewModel { QuoteHistoryViewModel(dependencies.quotationApi, dependencies.readCache) },
        )
    }
}

/**
 * Navegação guiada pela sessão: ao entrar, sai do login ou do cadastro para o início; ao terminar
 * (expirada ou saída), volta ao login. Nos dois casos o histórico é limpo, para o "voltar" não
 * reabrir a outra área. Com a sessão ativa, as telas da área logada (início, depósito, compra,
 * venda, posição, extrato, histórico de cotações) são mantidas.
 */
@Composable
private fun FollowSession(
    session: SessionState,
    navController: NavHostController,
) {
    LaunchedEffect(session) {
        val destination = navController.currentDestination
        when {
            session is SessionState.Active && destination.isAnonymousArea() -> {
                navController.navigateClearingHistory(HomeRoute)
            }

            session !is SessionState.Active && destination?.hasRoute<RegisterRoute>() != true -> {
                navController.navigateClearingHistory(LoginRoute())
            }
        }
    }
}

internal fun NavDestination?.isAnonymousArea(): Boolean =
    this == null || hasRoute<LoginRoute>() || hasRoute<RegisterRoute>()

/** Volta ao início; aberto pela URL ou após recarregar, o início pode não estar no histórico. */
internal fun NavHostController.backToHome() {
    if (!popBackStack(HomeRoute, inclusive = false)) navigateClearingHistory(HomeRoute)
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
