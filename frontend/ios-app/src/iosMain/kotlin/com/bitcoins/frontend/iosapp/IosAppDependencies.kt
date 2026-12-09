package com.bitcoins.frontend.iosapp

import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.HttpAccountApi
import com.bitcoins.frontend.data.HttpIdentityApi
import com.bitcoins.frontend.data.HttpQuotationApi
import com.bitcoins.frontend.data.HttpTradingApi
import com.bitcoins.frontend.data.IdentityApi
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.data.darwinApiClient
import com.bitcoins.frontend.iosui.IosUiDependencies
import com.bitcoins.frontend.iosui.common.LoginTiming
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.platform.Connectivity
import com.bitcoins.frontend.state.platform.RefreshReason
import com.bitcoins.frontend.state.platform.refreshTriggers
import com.bitcoins.frontend.state.session.InMemorySessionStorage
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.frontend.state.session.SessionExpiryWatcher
import com.bitcoins.frontend.state.session.SessionScope
import com.bitcoins.frontend.state.session.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Composição manual do aplicativo iOS, sem biblioteca de injeção, espelhando o `Main.kt` da web
 * (specs/002-ios-app/plan.md, Dependências entre módulos). Tudo vive só em memória (FR-018 a
 * FR-020): a sessão, a cópia local para leitura e as chaves dos pedidos pendentes. Os adaptadores de
 * plataforma ficam aqui dentro; só as portas de `state` saem desta classe.
 */
@OptIn(ExperimentalUuidApi::class)
class IosAppDependencies {
    private val storage = InMemorySessionStorage()
    private val now = { Clock.System.now() }
    private val lifecycle = UiApplicationLifecycle()
    private val appScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    val sessionStore = SessionStore(storage, now)
    val readCache = ReadCache(now)

    // Chave de idempotência como na web (research.md R-11 D-10).
    val pendingRequests = PendingRequests(storage, sessionStore::customerEmail) { Uuid.random().toString() }
    val connectivity: Connectivity = NetworkPathConnectivity()

    /** Atualizações sob demanda da tela visível: volta ao primeiro plano e rede recuperada (FR-011a). */
    val refreshTriggers: Flow<RefreshReason> = refreshTriggers(lifecycle, connectivity)

    /** Liga a cobertura de privacidade enquanto o aplicativo não está ativo (research.md R-14). */
    val inactive: StateFlow<Boolean> = lifecycle.inactive

    private val apiClient =
        darwinApiClient(
            baseUrl = AppConfig.apiBaseUrl,
            networkAvailable = { connectivity.online.value },
            tokenProvider = sessionStore::currentToken,
            onSessionExpired = sessionStore::expire,
        )

    val identityApi: IdentityApi = HttpIdentityApi(apiClient)
    val accountApi: AccountApi = HttpAccountApi(apiClient)
    val quotationApi: QuotationApi = HttpQuotationApi(apiClient)
    val tradingApi: TradingApi = HttpTradingApi(apiClient)

    init {
        // Apaga sessão, cache e chaves pendentes ao sair ou expirar (FR-019; data-model.md §4).
        SessionScope(sessionStore, storage, readCache, appScope)
        // Expiração local no instante de expiresAt e ao voltar ao primeiro plano (FR-017b).
        SessionExpiryWatcher(sessionStore, lifecycle, now, appScope)
    }
}

/** Projeção para as telas (`ios-ui`): só portas de `state` e APIs de `data`, nenhum adaptador. */
fun IosAppDependencies.forUi(): IosUiDependencies =
    IosUiDependencies(
        sessionStore = sessionStore,
        pendingRequests = pendingRequests,
        readCache = readCache,
        connectivity = connectivity,
        refreshTriggers = refreshTriggers,
        identityApi = identityApi,
        accountApi = accountApi,
        quotationApi = quotationApi,
        tradingApi = tradingApi,
        loginTiming = debugLoginTiming(),
    )

/**
 * Marcações do SC-002 no console do Xcode, só em build Debug (tasks.md T063). Vão pela saída padrão,
 * que o Xcode mostra no console; `NSLog` com argumento de formato travava o aplicativo no aparelho.
 */
@OptIn(ExperimentalNativeApi::class)
private fun debugLoginTiming(): LoginTiming? = if (Platform.isDebugBinary) LoginTiming(::println) else null
