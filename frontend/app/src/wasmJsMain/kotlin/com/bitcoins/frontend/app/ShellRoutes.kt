package com.bitcoins.frontend.app

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import com.bitcoins.frontend.ui.shell.ShellDestination

// Correspondência entre os destinos do menu e as rotas da área logada.

/** Destino do menu correspondente à rota exibida; `null` fora da área logada. */
internal fun NavDestination?.shellDestination(): ShellDestination? =
    when {
        this == null -> null
        hasRoute<HomeRoute>() -> ShellDestination.DASHBOARD
        hasRoute<DepositRoute>() -> ShellDestination.DEPOSIT
        hasRoute<PurchaseRoute>() -> ShellDestination.PURCHASE
        hasRoute<SaleRoute>() -> ShellDestination.SALE
        hasRoute<PositionRoute>() -> ShellDestination.POSITION
        hasRoute<StatementRoute>() -> ShellDestination.STATEMENT
        hasRoute<QuoteHistoryRoute>() -> ShellDestination.QUOTE_HISTORY
        else -> null
    }

/** Navegação pelo menu: o dashboard fica na base do histórico e as demais telas, logo acima dele. */
internal fun NavHostController.openFromMenu(destination: ShellDestination) {
    val route: Any =
        when (destination) {
            ShellDestination.DASHBOARD -> HomeRoute
            ShellDestination.DEPOSIT -> DepositRoute
            ShellDestination.PURCHASE -> PurchaseRoute
            ShellDestination.SALE -> SaleRoute
            ShellDestination.POSITION -> PositionRoute
            ShellDestination.STATEMENT -> StatementRoute
            ShellDestination.QUOTE_HISTORY -> QuoteHistoryRoute
        }
    if (route == HomeRoute) {
        backToHome()
    } else {
        navigate(route) {
            popUpTo(HomeRoute) { inclusive = false }
            launchSingleTop = true
        }
    }
}
