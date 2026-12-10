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
                customerName = (session as? SessionState.Active)?.customerName.orEmpty(),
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

/** As quatro abas e os destinos empilhados nelas. */
private fun NavGraphBuilder.customerArea(
    deps: IosUiDependencies,
    navController: NavHostController,
    tabs: TabNavigation,
    operationCallbacks: OperationCallbacks,
) {
    composable<HomeTab> {
        HomeScreen(
            viewModel =
                viewModel {
                    HomeViewModel(
                        deps.accountApi,
                        deps.quotationApi,
                        deps.tradingApi,
                        deps.readCache,
                    )
                },
            refreshTriggers = deps.refreshTriggers,
            actions =
                HomeActions(
                    onGoToDeposit = { navController.navigate(Deposit) },
                    onGoToPurchase = { navController.navigate(Purchase) },
                    onLogout = deps.sessionStore::logout,
                ),
        )
    }
    // Operações empilhadas no Início (FR-006a); ao voltar, o Início é recomposto e atualiza o saldo.
    composable<Deposit> {
        DepositScreen(
            viewModel =
                viewModel {
                    DepositViewModel(deps.accountApi, deps.pendingRequests, deps.readCache)
                        .abandonedWhenCleared(DepositViewModel::abandon)
                },
            connectivity = deps.connectivity,
            refreshTriggers = deps.refreshTriggers,
            callbacks = operationCallbacks,
        )
    }
    composable<Purchase> {
        PurchaseScreen(
            viewModel =
                viewModel {
                    PurchaseViewModel(
                        deps.tradingApi,
                        deps.accountApi,
                        deps.quotationApi,
                        deps.pendingRequests,
                        deps.readCache,
                    ).abandonedWhenCleared(PurchaseViewModel::abandon)
                },
            connectivity = deps.connectivity,
            refreshTriggers = deps.refreshTriggers,
            callbacks = operationCallbacks,
        )
    }
    positionArea(deps, navController, tabs, operationCallbacks)
    statementArea(deps, navController, tabs)
    composable<QuotesTab> {
        QuotesScreen(
            viewModel = viewModel { QuoteHistoryViewModel(deps.quotationApi, deps.readCache) },
            refreshTriggers = deps.refreshTriggers,
        )
    }
}

/**
 * Aba Extrato e o detalhe da movimentação empilhado nela (US4). Os dois usam o mesmo
 * [StatementViewModel], guardado na entrada da aba: o detalhe mostra a movimentação já lida, e ao
 * voltar a lista mantém as páginas acrescentadas. A cada troca de aba ([TabNavigation.switches]) o
 * extrato volta a ser lido ao aparecer, para mostrar as operações feitas nas outras abas (T123).
 */
private fun NavGraphBuilder.statementArea(
    deps: IosUiDependencies,
    navController: NavHostController,
    tabs: TabNavigation,
) {
    composable<StatementTab> { entry ->
        // Fixado ao entrar na composição: a troca que tira a aba da tela não a faz reler ao sair.
        val tabVisit = remember { tabs.switches() }
        StatementScreen(
            viewModel = viewModel(viewModelStoreOwner = entry) { StatementViewModel(deps.accountApi, deps.readCache) },
            tabVisit = tabVisit,
            refreshTriggers = deps.refreshTriggers,
            onOpenEntry = { navController.navigate(EntryDetail(it)) },
        )
    }
    composable<EntryDetail> { entry ->
        val id = entry.toRoute<EntryDetail>().id
        val owner = remember(entry) { navController.getBackStackEntry<StatementTab>() }
        val statementViewModel =
            viewModel(viewModelStoreOwner = owner) { StatementViewModel(deps.accountApi, deps.readCache) }
        val statement by statementViewModel.state.collectAsStateWithLifecycle()
        EntryDetail(entry = statement.items.firstOrNull { it.id == id }, loaded = statement.loaded)
    }
}

/**
 * Aba Posição e os destinos empilhados nela: detalhe do investimento e venda (US3). Os três usam o
 * mesmo [PositionViewModel], guardado na entrada da aba: o detalhe mostra o investimento já lido e a
 * venda, o valor atual da posição; a venda confirmada atualiza a posição.
 */
private fun NavGraphBuilder.positionArea(
    deps: IosUiDependencies,
    navController: NavHostController,
    tabs: TabNavigation,
    operationCallbacks: OperationCallbacks,
) {
    composable<PositionTab> { entry ->
        PositionScreen(
            viewModel = positionViewModel(entry, deps),
            refreshTriggers = deps.refreshTriggers,
            actions =
                PositionActions(
                    onOpenInvestment = { navController.navigate(InvestmentDetail(it)) },
                    onGoToSale = { navController.navigate(Sale) },
                    // A compra pertence ao Início (FR-006a): seleciona a aba e empilha a compra nela.
                    onGoToPurchase = {
                        tabs.open(Tab.HOME)
                        navController.navigate(Purchase)
                    },
                ),
        )
    }
    composable<InvestmentDetail> { entry ->
        val id = entry.toRoute<InvestmentDetail>().id
        val position by positionViewModel(navController.positionEntry(entry), deps).state.collectAsStateWithLifecycle()
        InvestmentDetail(
            investment = position.investments.firstOrNull { it.id == id },
            valuation = position.valuation,
            loaded = position.loaded,
            onSell = { navController.navigate(Sale) },
        )
    }
    composable<Sale> { entry ->
        val positionViewModel = positionViewModel(navController.positionEntry(entry), deps)
        val position by positionViewModel.state.collectAsStateWithLifecycle()
        val saleViewModel =
            viewModel {
                SaleViewModel(
                    deps.tradingApi,
                    deps.accountApi,
                    deps.quotationApi,
                    deps.pendingRequests,
                    deps.readCache,
                ).abandonedWhenCleared(SaleViewModel::abandon)
            }
        val sale by saleViewModel.state.collectAsStateWithLifecycle()
        // Venda confirmada: a posição (e o detalhe por baixo) passa a refletir a venda.
        LaunchedEffect(sale.outcome) { if (sale.outcome == OperationOutcome.CONFIRMED) positionViewModel.refresh() }
        SaleScreen(
            viewModel = saleViewModel,
            positionValue = position.totals?.currentGrossValue,
            connectivity = deps.connectivity,
            refreshTriggers = deps.refreshTriggers,
            callbacks = operationCallbacks,
            // Outro pedido da tela ainda sem resposta conclusiva: pergunta antes de sair, como o voltar (T122).
            onBackToPosition = {
                operationCallbacks.exitGuard.onBack { navController.popBackStack<PositionTab>(inclusive = false) }
            },
        )
    }
}

/** O [PositionViewModel] guardado na entrada da aba Posição ([owner]). */
@Composable
private fun positionViewModel(
    owner: NavBackStackEntry,
    deps: IosUiDependencies,
): PositionViewModel = viewModel(viewModelStoreOwner = owner) { PositionViewModel(deps.tradingApi, deps.readCache) }

/** Entrada da aba Posição abaixo de [entry], que está empilhado nela. */
@Composable
private fun NavHostController.positionEntry(entry: NavBackStackEntry): NavBackStackEntry =
    remember(entry) { getBackStackEntry<PositionTab>() }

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
private class TabNavigation(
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
