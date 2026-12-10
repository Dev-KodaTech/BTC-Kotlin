package com.bitcoins.frontend.iosui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.bitcoins.frontend.core.theme.BitcoinsTheme
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.IdentityApi
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.platform.AppLifecycle
import com.bitcoins.frontend.state.platform.Connectivity
import com.bitcoins.frontend.state.platform.refreshTriggers
import com.bitcoins.frontend.state.session.InMemorySessionStorage
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.frontend.state.session.SessionScope
import com.bitcoins.frontend.state.session.SessionStore
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.CustomerResponse
import com.bitcoins.shared.contracts.DailyVolumeResponse
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.InvestmentResponse
import com.bitcoins.shared.contracts.LedgerEntryResponse
import com.bitcoins.shared.contracts.LoginRequest
import com.bitcoins.shared.contracts.LoginResponse
import com.bitcoins.shared.contracts.MovementType
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.PurchaseResponse
import com.bitcoins.shared.contracts.QuoteHistoryResponse
import com.bitcoins.shared.contracts.QuoteResponse
import com.bitcoins.shared.contracts.RedemptionResponse
import com.bitcoins.shared.contracts.RegisterCustomerRequest
import com.bitcoins.shared.contracts.ReinvestmentResponse
import com.bitcoins.shared.contracts.SaleResponse
import com.bitcoins.shared.contracts.StatementResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Clock
import kotlin.time.Instant

// APIs falsas em memória para os testes de interface (specs/002-ios-app/research.md R-07). Cada
// operação registra a chave `Idempotency-Key` recebida; `hold` segura a próxima resposta até ser
// completado, para ver a tela durante o envio; `nextFailure` responde uma vez com a falha dada;
// `holdReads` segura as leituras (extrato e posição) até ser completado.

/**
 * Saldo em centavos e movimentações compartilhados entre a conta e a negociação, como no backend.
 * [entries] fica na ordem em que as operações aconteceram; o extrato as devolve da mais recente
 * para a mais antiga.
 */
class FakeLedger {
    var balanceCents: Long = 0
    val entries = mutableListOf<LedgerEntryResponse>()

    fun record(
        type: MovementType,
        operationId: String,
        brlAmount: String,
        btcQuantity: String? = null,
        price: String? = null,
        investmentId: String? = null,
        sourceInvestmentId: String? = null,
    ) {
        entries +=
            LedgerEntryResponse(
                id = "e-${entries.size + 1}",
                type = type,
                occurredAt = OCCURRED_AT,
                operationId = operationId,
                // `BrlAmount` do contrato (openapi.yaml): sempre 2 casas, como o backend devolve.
                brlAmount = reais(cents(brlAmount)),
                btcQuantity = btcQuantity,
                price = price,
                investmentId = investmentId,
                sourceInvestmentId = sourceInvestmentId,
            )
    }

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
    var holdReads: CompletableDeferred<Unit>? = null
    var nextFailure: ApiResult<DepositResponse>? = null

    /** Executa o próximo depósito e perde a resposta: a operação foi efetivada, mas a tela não sabe (FR-026). */
    var loseNextResponse = false

    /** Leituras do extrato recebidas. */
    var statementCalls = 0
    private val executed = mutableMapOf<String, DepositResponse>()

    private companion object {
        val LOST_RESPONSE = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
    }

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
                ledger.record(MovementType.DEPOSIT, "op-$idempotencyKey", request.amount.orEmpty())
                DepositResponse(
                    operationId = "op-$idempotencyKey",
                    amount = request.amount.orEmpty(),
                    balance = ledger.balance(),
                    occurredAt = OCCURRED_AT,
                )
            }
        val lost = loseNextResponse
        loseNextResponse = false
        return if (lost) LOST_RESPONSE else ApiResult.Success(response)
    }

    override suspend fun statement(
        from: String?,
        to: String?,
        page: Int,
        size: Int,
    ): ApiResult<StatementResponse> {
        statementCalls++
        holdReads?.await()
        val entries = ledger.entries.reversed()
        val pageItems = entries.drop(page * size).take(size)
        val totalPages = (entries.size + size - 1) / size
        return ApiResult.Success(StatementResponse(pageItems, page, size, entries.size.toLong(), totalPages))
    }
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
    var holdReads: CompletableDeferred<Unit>? = null
    var nextFailure: ApiResult<PurchaseResponse>? = null
    val saleRequests = mutableListOf<AmountRequest>()
    val saleKeys = mutableListOf<String>()

    /** Investimentos abertos, do mais antigo para o mais recente, como a posição da API. */
    val investments = mutableListOf<InvestmentResponse>()
    private val executed = mutableMapOf<String, PurchaseResponse>()
    private val executedSales = mutableMapOf<String, SaleResponse>()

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
                ledger.record(
                    MovementType.PURCHASE,
                    "op-$idempotencyKey",
                    request.amount.orEmpty(),
                    btcQuantity = PURCHASED_BTC,
                    price = QUOTE.sellPrice,
                    investmentId = "inv-$idempotencyKey",
                )
                investments +=
                    InvestmentResponse(
                        id = "inv-$idempotencyKey",
                        purchasedAt = OCCURRED_AT,
                        investedAmount = request.amount.orEmpty(),
                        purchasePrice = QUOTE.sellPrice,
                        btcQuantity = PURCHASED_BTC,
                        variationPercent = PURCHASE_VARIATION,
                        currentGrossValue = PURCHASE_CURRENT_VALUE,
                    )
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
    ): ApiResult<SaleResponse> {
        saleRequests += request
        saleKeys += idempotencyKey
        hold?.await()
        // Venda fixa sobre o investimento mais antigo: resgata o valor pedido e reinveste a sobra.
        val response =
            executedSales.getOrPut(idempotencyKey) {
                val source = investments.removeFirstOrNull() ?: return ApiResult.UnexpectedResponse(NO_POSITION)
                ledger.add(request.amount.orEmpty())
                ledger.record(
                    MovementType.REDEMPTION,
                    "op-$idempotencyKey",
                    request.amount.orEmpty(),
                    btcQuantity = SOLD_BTC,
                    price = QUOTE.buyPrice,
                    investmentId = source.id,
                )
                ledger.record(
                    MovementType.REINVESTMENT,
                    "op-$idempotencyKey",
                    REINVESTED_AMOUNT,
                    btcQuantity = REINVESTED_BTC,
                    price = source.purchasePrice,
                    investmentId = "inv-r-$idempotencyKey",
                    sourceInvestmentId = source.id,
                )
                val reinvestment =
                    ReinvestmentResponse(
                        investmentId = "inv-r-$idempotencyKey",
                        sourceInvestmentId = source.id,
                        btcQuantity = REINVESTED_BTC,
                        investedAmount = REINVESTED_AMOUNT,
                        purchasePrice = source.purchasePrice,
                        purchasedAt = source.purchasedAt,
                    )
                investments.add(
                    0,
                    source.copy(
                        id = reinvestment.investmentId,
                        investedAmount = REINVESTED_AMOUNT,
                        btcQuantity = REINVESTED_BTC,
                        currentGrossValue = REINVESTED_CURRENT_VALUE,
                    ),
                )
                SaleResponse(
                    operationId = "op-$idempotencyKey",
                    requestedAmount = request.amount.orEmpty(),
                    redeemedAmount = request.amount.orEmpty(),
                    btcQuantitySold = SOLD_BTC,
                    price = QUOTE.buyPrice,
                    balance = ledger.balance(),
                    occurredAt = OCCURRED_AT,
                    redemptions = listOf(RedemptionResponse(source.id, SOLD_BTC, request.amount.orEmpty())),
                    reinvestment = reinvestment,
                )
            }
        return ApiResult.Success(response)
    }

    override suspend fun position(): ApiResult<PositionResponse> {
        holdReads?.await()
        return ApiResult.Success(PositionResponse(QUOTE, investments.toList()))
    }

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
    private val readCache = ReadCache { Clock.System.now() }

    init {
        // Como em IosAppDependencies: sair ou expirar apaga a sessão e a cópia para leitura (FR-019).
        // Unconfined: a limpeza roda dentro de logout()/expire(), antes do login seguinte.
        SessionScope(sessionStore, storage, readCache, CoroutineScope(Dispatchers.Unconfined))
    }

    val dependencies =
        IosUiDependencies(
            sessionStore = sessionStore,
            pendingRequests = PendingRequests(storage, sessionStore::customerEmail) { "chave-${generatedKeys++}" },
            readCache = readCache,
            connectivity = connectivity,
            refreshTriggers = refreshTriggers(lifecycle, connectivity),
            identityApi = identity,
            accountApi = account,
            quotationApi = quotation,
            tradingApi = trading,
        )

    /** Entra direto, sem passar pelo login (para os testes que começam no Início). */
    fun signIn(
        name: String = CUSTOMER_NAME,
        email: String = CUSTOMER_EMAIL,
    ) = sessionStore.start("token-$email", Instant.parse(FAR_FUTURE), name, email)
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
private const val NO_POSITION = 422
private const val PURCHASE_VARIATION = "-0.08"
private const val PURCHASE_CURRENT_VALUE = "499.62"
const val SOLD_BTC = "0.00037893"
private const val REINVESTED_BTC = "0.00151107"
const val REINVESTED_AMOUNT = "399.07"
private const val REINVESTED_CURRENT_VALUE = "398.76"
private val QUOTE =
    QuoteResponse(buyPrice = "263899.00", sellPrice = "264100.00", quotedAt = OCCURRED_AT, stale = false)
