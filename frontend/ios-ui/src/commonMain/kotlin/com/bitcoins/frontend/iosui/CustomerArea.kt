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

// Área logada do grafo de navegação ([BitcoinsApp]): as quatro abas (FR-006a) e os destinos empilhados nelas.

/** As quatro abas e os destinos empilhados nelas. */
internal fun NavGraphBuilder.customerArea(
    deps: IosUiDependencies,
    navController: NavHostController,
    tabs: TabNavigation,
    operationCallbacks: OperationCallbacks,
) {
    homeTab(deps, navController, tabs)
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
            // Alternância Comprar | Vender: a venda fica na aba Posição (FR-006a).
            onSwitchToSale = { openSale(tabs, navController) },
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
            // Alternância Comprar | Vender: a compra fica na aba Início (FR-006a).
            onSwitchToPurchase = {
                tabs.open(Tab.HOME)
                navController.navigate(Purchase) { launchSingleTop = true }
            },
        )
    }
}

/** O Início (US1). */
private fun NavGraphBuilder.homeTab(
    deps: IosUiDependencies,
    navController: NavHostController,
    tabs: TabNavigation,
) {
    composable<HomeTab> {
        val session by deps.sessionStore.state.collectAsStateWithLifecycle()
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
            // Posição própria do Início, para o patrimônio total; a cópia local é a mesma da aba Posição.
            positionViewModel =
                viewModel(
                    key = HOME_POSITION_KEY,
                ) { PositionViewModel(deps.tradingApi, deps.readCache) },
            // Extrato próprio do Início, para a última movimentação; a cópia local é a mesma da aba Extrato.
            statementViewModel =
                viewModel(key = HOME_STATEMENT_KEY) { StatementViewModel(deps.accountApi, deps.readCache) },
            customerName = (session as? SessionState.Active)?.customerName.orEmpty(),
            refreshTriggers = deps.refreshTriggers,
            actions =
                HomeActions(
                    onGoToDeposit = { navController.navigate(Deposit) },
                    onGoToPurchase = { navController.navigate(Purchase) },
                    onGoToSale = { openSale(tabs, navController) },
                    onGoToQuotes = { tabs.open(Tab.QUOTES) },
                    onLogout = deps.sessionStore::logout,
                ),
        )
    }
}

/** A venda pertence à aba Posição (FR-006a): seleciona a aba e empilha a venda nela, sem duplicar. */
private fun openSale(
    tabs: TabNavigation,
    navController: NavHostController,
) {
    tabs.open(Tab.POSITION)
    navController.navigate(Sale) { launchSingleTop = true }
}

/** Chave do [PositionViewModel] do Início, distinta do `HomeViewModel` guardado na mesma entrada. */
private const val HOME_POSITION_KEY = "home-position"

/** Chave do [StatementViewModel] do Início, distinta do `HomeViewModel` guardado na mesma entrada. */
private const val HOME_STATEMENT_KEY = "home-statement"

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
