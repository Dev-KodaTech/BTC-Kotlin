package com.bitcoins.shared.constants

/** Rotas de contracts/openapi.yaml. Os caminhos são relativos a [BASE]. */
object ApiRoutes {
    const val BASE = "/api/v1"

    const val CUSTOMERS = "/customers"
    const val AUTH_LOGIN = "/auth/login"
    const val ACCOUNT_BALANCE = "/account/balance"
    const val ACCOUNT_DEPOSITS = "/account/deposits"
    const val QUOTES_CURRENT = "/quotes/current"
    const val QUOTES_HISTORY = "/quotes/history"
    const val INVESTMENTS_PURCHASES = "/investments/purchases"
    const val INVESTMENTS_POSITION = "/investments/position"
    const val INVESTMENTS_SALES = "/investments/sales"
    const val STATEMENT = "/statement"
    const val MARKET_DAILY_VOLUME = "/market/daily-volume"

    /** Rota operacional, fora de [BASE] e sem autenticação. */
    const val HEALTH = "/api/health"
}
