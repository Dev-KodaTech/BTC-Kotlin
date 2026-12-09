package com.bitcoins.frontend.iosui

import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.IdentityApi
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.iosui.common.LoginTiming
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.platform.Connectivity
import com.bitcoins.frontend.state.platform.RefreshReason
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.frontend.state.session.SessionStore
import kotlinx.coroutines.flow.Flow

/**
 * O que as telas iOS recebem da composição em `ios-app`: só portas e tipos de `state` e `data`,
 * nenhum tipo de `platform.*` (Constitution I). [loginTiming] só vem preenchido em build Debug.
 */
data class IosUiDependencies(
    val sessionStore: SessionStore,
    val pendingRequests: PendingRequests,
    val readCache: ReadCache,
    val connectivity: Connectivity,
    val refreshTriggers: Flow<RefreshReason>,
    val identityApi: IdentityApi,
    val accountApi: AccountApi,
    val quotationApi: QuotationApi,
    val tradingApi: TradingApi,
    val loginTiming: LoginTiming? = null,
)
