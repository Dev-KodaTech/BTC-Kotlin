package com.bitcoins.frontend.iosui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.bitcoins.frontend.core.theme.BitcoinsTheme
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.IdentityApi
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.platform.AppLifecycle
import com.bitcoins.frontend.state.platform.Connectivity
import com.bitcoins.frontend.state.platform.refreshTriggers
import com.bitcoins.frontend.state.session.InMemorySessionStorage
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.frontend.state.session.SessionStore
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.CustomerResponse
import com.bitcoins.shared.contracts.DailyVolumeResponse
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.LoginRequest
import com.bitcoins.shared.contracts.LoginResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.PurchaseResponse
import com.bitcoins.shared.contracts.QuoteHistoryResponse
import com.bitcoins.shared.contracts.QuoteResponse
import com.bitcoins.shared.contracts.RegisterCustomerRequest
import com.bitcoins.shared.contracts.SaleResponse
import com.bitcoins.shared.contracts.StatementResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Clock
import kotlin.time.Instant

// APIs falsas em memória para os testes de interface (specs/002-ios-app/research.md R-07). Cada
// operação registra a chave `Idempotency-Key` recebida; `hold` segura a próxima resposta até ser
// completado, para ver a tela durante o envio; `nextFailure` responde uma vez com a falha dada.

/** Saldo em centavos compartilhado entre a conta e a negociação, como no backend. */
class FakeLedger {
    var balanceCents: Long = 0

    fun balance(): String = reais(balanceCents)

    fun add(amount: String) {
        balanceCents += cents(amount)
    }

    fun subtract(amount: String) {
        balanceCents -= cents(amount)
    }

    companion object {
        fun cents(amount: String): Long {
            val (integer, fraction) = (amount.split('.') + "").let { it[0] to it[1] }
            return integer.toLong() * CENTS + fraction.padEnd(2, '0').take(2).toLong()
        }

        fun reais(cents: Long): String = "${cents / CENTS}.${(cents % CENTS).toString().padStart(2, '0')}"

        private const val CENTS = 100L
    }
}

class FakeIdentityApi : IdentityApi {
    val registerRequests = mutableListOf<RegisterCustomerRequest>()
    val loginRequests = mutableListOf<LoginRequest>()
    var registerResult: ApiResult<CustomerResponse>? = null
    var loginResult: ApiResult<LoginResponse>? = null

    override suspend fun register(request: RegisterCustomerRequest): ApiResult<CustomerResponse> {
        registerRequests += request
        return registerResult
            ?: ApiResult.Success(
                CustomerResponse(
                    id = "c-1",
                    name = request.name.orEmpty(),
                    email = request.email.orEmpty().lowercase(),
                    registeredAt = OCCURRED_AT,
                ),
            )
    }

    override suspend fun login(request: LoginRequest): ApiResult<LoginResponse> {
        loginRequests += request
        return loginResult
            ?: ApiResult.Success(
                LoginResponse(accessToken = "token-1", expiresAt = FAR_FUTURE, customerName = CUSTOMER_NAME),
            )
    }
}

class FakeAccountApi(
    private val ledger: FakeLedger,
) : AccountApi {
    val depositRequests = mutableListOf<AmountRequest>()
    val depositKeys = mutableListOf<String>()
    var hold: CompletableDeferred<Unit>? = null
    var nextFailure: ApiResult<DepositResponse>? = null
    private val executed = mutableMapOf<String, DepositResponse>()

    override suspend fun balance(): ApiResult<BalanceResponse> = ApiResult.Success(BalanceResponse(ledger.balance()))

    override suspend fun deposit(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<DepositResponse> {
        depositRequests += request
        depositKeys += idempotencyKey
        hold?.await()
        nextFailure?.let {
            nextFailure = null
            return it
        }
        // Mesma chave já executada: o backend devolve o resultado da primeira execução, sem repetir.
        val response =
            executed.getOrPut(idempotencyKey) {
                ledger.add(request.amount.orEmpty())
                DepositResponse(
                    operationId = "op-$idempotencyKey",
                    amount = request.amount.orEmpty(),
                    balance = ledger.balance(),
                    occurredAt = OCCURRED_AT,
                )
            }
        return ApiResult.Success(response)
    }

    override suspend fun statement(
        from: String?,
        to: String?,
        page: Int,
        size: Int,
    ): ApiResult<StatementResponse> = ApiResult.Success(StatementResponse(emptyList(), page, size, 0, 0))
}

class FakeQuotationApi : QuotationApi {
    var current: ApiResult<QuoteResponse> = ApiResult.Success(QUOTE)

    override suspend fun current(): ApiResult<QuoteResponse> = current

    override suspend fun history(): ApiResult<QuoteHistoryResponse> =
        ApiResult.Success(QuoteHistoryResponse(emptyList()))
}

class FakeTradingApi(
    private val ledger: FakeLedger,
) : TradingApi {
    val purchaseRequests = mutableListOf<AmountRequest>()
    val purchaseKeys = mutableListOf<String>()
    var hold: CompletableDeferred<Unit>? = null
    var nextFailure: ApiResult<PurchaseResponse>? = null
    private val executed = mutableMapOf<String, PurchaseResponse>()

    override suspend fun purchase(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<PurchaseResponse> {
        purchaseRequests += request
        purchaseKeys += idempotencyKey
        hold?.await()
        nextFailure?.let {
            nextFailure = null
            return it
        }
        val response =
            executed.getOrPut(idempotencyKey) {
                ledger.subtract(request.amount.orEmpty())
                PurchaseResponse(
                    operationId = "op-$idempotencyKey",
                    investmentId = "inv-$idempotencyKey",
                    investedAmount = request.amount.orEmpty(),
                    btcQuantity = PURCHASED_BTC,
                    price = QUOTE.sellPrice,
                    balance = ledger.balance(),
                    occurredAt = OCCURRED_AT,
                )
            }
        return ApiResult.Success(response)
    }

    override suspend fun sell(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<SaleResponse> = ApiResult.UnexpectedResponse(NOT_IMPLEMENTED)

    override suspend fun position(): ApiResult<PositionResponse> =
        ApiResult.Success(PositionResponse(QUOTE, emptyList()))

    override suspend fun dailyVolume(): ApiResult<DailyVolumeResponse> =
        ApiResult.Success(DailyVolumeResponse(date = "2026-12-09", boughtBtc = "0.00300000", soldBtc = "0.00050000"))
}

class FakeConnectivity(
    online: Boolean = true,
) : Connectivity {
    override val online = MutableStateFlow(online)
}

class FakeAppLifecycle : AppLifecycle {
    override val foreground = MutableSharedFlow<Unit>()
}

/** O backend falso inteiro e as dependências das telas montadas sobre ele. */
class FakeBackend {
    val ledger = FakeLedger()
    val identity = FakeIdentityApi()
    val account = FakeAccountApi(ledger)
    val quotation = FakeQuotationApi()
    val trading = FakeTradingApi(ledger)
    val connectivity = FakeConnectivity()
    val lifecycle = FakeAppLifecycle()

    private val storage = InMemorySessionStorage()
    private var generatedKeys = 0
    val sessionStore = SessionStore(storage) { Clock.System.now() }

    val dependencies =
        IosUiDependencies(
            sessionStore = sessionStore,
            pendingRequests = PendingRequests(storage, sessionStore::customerEmail) { "chave-${generatedKeys++}" },
            readCache = ReadCache { Clock.System.now() },
            connectivity = connectivity,
            refreshTriggers = refreshTriggers(lifecycle, connectivity),
            identityApi = identity,
            accountApi = account,
            quotationApi = quotation,
            tradingApi = trading,
        )

    /** Entra direto, sem passar pelo login (para os testes que começam no Início). */
    fun signIn() = sessionStore.start("token-1", Instant.parse(FAR_FUTURE), CUSTOMER_NAME, CUSTOMER_EMAIL)
}

/** `IosUiDependencies` sobre um [FakeBackend] novo. */
fun fakeDependencies(): IosUiDependencies = FakeBackend().dependencies

/**
 * Tema claro e, se o ambiente de teste não fornecer um, o despachante de eventos de navegação que o
 * `NavHost` e o bloqueio do voltar usam.
 */
@Composable
fun TestHost(content: @Composable () -> Unit) {
    BitcoinsTheme(darkTheme = false) {
        if (LocalNavigationEventDispatcherOwner.current != null) {
            content()
        } else {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner, content = content)
        }
    }
}

const val CUSTOMER_NAME = "Ana Souza"
const val CUSTOMER_EMAIL = "ana@exemplo.com"
const val PURCHASED_BTC = "0.00189000"
private const val FAR_FUTURE = "2099-12-31T23:59:59-03:00"
private const val OCCURRED_AT = "2026-12-09T10:00:00-03:00"
private const val NOT_IMPLEMENTED = 501
private val QUOTE =
    QuoteResponse(buyPrice = "263899.00", sellPrice = "264100.00", quotedAt = OCCURRED_AT, stale = false)
