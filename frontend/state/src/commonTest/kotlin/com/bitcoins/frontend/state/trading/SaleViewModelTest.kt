package com.bitcoins.frontend.state.trading

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.OperationOutcome
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.account.FakeAccountApi
import com.bitcoins.frontend.state.cache.TestCache
import com.bitcoins.frontend.state.home.FakeQuotationApi
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.identity.MemorySessionStorage
import com.bitcoins.frontend.state.identity.apiError
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.BalanceResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SaleViewModelTest {
    private val trading = FakeTradingApi()
    private val accounts = FakeAccountApi()
    private val quotes = FakeQuotationApi()
    private var generatedKeys = 0
    private val storage = MemorySessionStorage()
    private var customer: String? = "ana@exemplo.com"
    private val pending = PendingRequests(storage, { customer }) { "chave-${generatedKeys++}" }
    private val clock = TestCache()
    private lateinit var viewModel: SaleViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = SaleViewModel(trading, accounts, quotes, pending, clock.cache)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshShowsTheCurrentQuoteAndTheBalance() =
        runTest {
            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals("R$ 1.234,56", state.balance)
            assertEquals(
                QuoteUiState.Available(
                    buyPrice = "R$ 263.899,00",
                    sellPrice = "R$ 264.100,00",
                    quotedAt = "07/12/2026 14:31",
                    stale = false,
                ),
                state.quote,
            )
        }

    @Test
    fun staleOrUnavailableQuoteIsShownAsSuch() =
        runTest {
            quotes.result = ApiResult.Success(FakeQuotationApi.fresh.copy(stale = true))
            viewModel.refresh()
            assertEquals(true, (viewModel.state.value.quote as QuoteUiState.Available).stale)

            quotes.result = apiError(ErrorCode.QUOTE_UNAVAILABLE)
            viewModel.refresh()
            assertEquals(QuoteUiState.Unavailable(ErrorCode.QUOTE_UNAVAILABLE.message), viewModel.state.value.quote)
        }

    @Test
    fun typingDoesNotEstimateTheSale() =
        runTest {
            viewModel.refresh()

            viewModel.onAmountChange("500,00")

            assertNull(viewModel.state.value.confirmation)
            assertEquals(emptyList(), trading.saleRequests)
        }

    @Test
    fun successShowsTheRedeemedAmountAndTheReinvestmentFromTheApi() =
        runTest {
            viewModel.refresh()
            viewModel.onAmountChange("750,00")

            viewModel.submit()

            assertEquals(listOf(AmountRequest("750.00")), trading.saleRequests)
            val state = viewModel.state.value
            assertEquals(
                SaleConfirmation(
                    requestedAmount = "R$ 750,00",
                    redeemedAmount = "R$ 749,98",
                    btcQuantitySold = "0,00150000 BTC",
                    price = "R$ 499.999,99",
                    balance = "R$ 1.984,54",
                    occurredAt = "07/12/2026 14:45",
                    liquidatedInvestments = 2,
                    reinvestment =
                        ReinvestmentSummary(
                            btcQuantity = "0,00050000 BTC",
                            investedAmount = "R$ 225,00",
                            purchasePrice = "R$ 450.000,00",
                            purchasedAt = "02/01/2026 10:00",
                        ),
                ),
                state.confirmation,
            )
            assertEquals("R$ 1.984,54", state.balance)
            assertEquals("", state.amount)
            assertNull(state.error)
        }

    @Test
    fun saleWithoutReinvestmentAndExactAmountIsShownAsSuch() =
        runTest {
            trading.saleResult =
                ApiResult.Success(
                    FakeTradingApi.sale.copy(
                        requestedAmount = "500.00",
                        redeemedAmount = "500.00",
                        redemptions = FakeTradingApi.sale.redemptions.take(1),
                        reinvestment = null,
                    ),
                )
            viewModel.onAmountChange("500,00")

            viewModel.submit()

            val confirmation = viewModel.state.value.confirmation!!
            assertEquals("R$ 500,00", confirmation.requestedAmount)
            assertEquals("R$ 500,00", confirmation.redeemedAmount)
            assertEquals(1, confirmation.liquidatedInvestments)
            assertNull(confirmation.reinvestment)
        }

    @Test
    fun invalidAmountIsShownWithoutCallingTheApi() =
        runTest {
            val cases =
                mapOf(
                    "" to FieldErrorCode.REQUIRED.message,
                    "10.50" to BrInput.INVALID_AMOUNT_FORMAT,
                    "0" to FieldErrorCode.AMOUNT_NOT_POSITIVE.message,
                    "-1" to FieldErrorCode.AMOUNT_NOT_POSITIVE.message,
                    "10,001" to FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS.message,
                    "10.000.000,01" to FieldErrorCode.AMOUNT_ABOVE_LIMIT.message,
                )
            cases.forEach { (amount, message) ->
                viewModel.onAmountChange(amount)
                viewModel.submit()
                assertEquals(message, viewModel.state.value.amountError, "valor: $amount")
            }
            assertEquals(emptyList(), trading.saleRequests)
        }

    @Test
    fun validationFailedFromTheApiIsShownOnTheField() =
        runTest {
            trading.saleResult = apiError(ErrorCode.VALIDATION_FAILED, "amount" to FieldErrorCode.AMOUNT_ABOVE_LIMIT)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertEquals(FieldErrorCode.AMOUNT_ABOVE_LIMIT.message, viewModel.state.value.amountError)
            assertNull(viewModel.state.value.error)
        }

    @Test
    fun eachBusinessRefusalShowsItsMessageAndKeepsTheAmount() =
        runTest {
            val refusals =
                listOf(
                    ErrorCode.AMOUNT_EXCEEDS_POSITION,
                    ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION,
                    ErrorCode.QUOTE_UNAVAILABLE,
                    ErrorCode.OPERATION_IN_PROGRESS,
                    ErrorCode.IDEMPOTENCY_KEY_REUSED,
                    ErrorCode.SERVICE_UNAVAILABLE,
                )
            refusals.forEach { code ->
                viewModel.onAmountChange("100")
                trading.saleResult = apiError(code)

                viewModel.submit()

                val state = viewModel.state.value
                assertEquals(code.message, state.error, "$code")
                assertEquals("100", state.amount, "$code")
                assertNull(state.confirmation, "$code")
                assertEquals(false, state.submitting, "$code")
            }
        }

    @Test
    fun quoteUnavailableOnSaleAlsoMarksTheQuoteAsUnavailable() =
        runTest {
            viewModel.refresh()
            trading.saleResult = apiError(ErrorCode.QUOTE_UNAVAILABLE)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertEquals(QuoteUiState.Unavailable(ErrorCode.QUOTE_UNAVAILABLE.message), viewModel.state.value.quote)
        }

    @Test
    fun validationFailedOnTheIdempotencyKeyShowsTheFieldMessage() =
        runTest {
            trading.saleResult = apiError(ErrorCode.VALIDATION_FAILED, "Idempotency-Key" to FieldErrorCode.REQUIRED)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertNull(viewModel.state.value.amountError)
            assertEquals(
                "${ErrorCode.VALIDATION_FAILED.message} Idempotency-Key: ${FieldErrorCode.REQUIRED.message}",
                viewModel.state.value.error,
            )
        }

    @Test
    fun aCodeTheRouteDoesNotReturnIsAnUnexpectedResponse() =
        runTest {
            trading.saleResult = apiError(ErrorCode.INSUFFICIENT_BALANCE)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)
        }

    @Test
    fun withoutAResponseTheCustomerCanRetrySafely() =
        runTest {
            listOf(
                ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                ApiResult.UnexpectedResponse(502),
            ).forEach { failure ->
                viewModel.onAmountChange("100")
                trading.saleResult = failure

                viewModel.submit()

                assertEquals(SaleViewModel.UNCONFIRMED, viewModel.state.value.error)
                assertEquals("100", viewModel.state.value.amount)
            }
        }

    @Test
    fun failureToLoadBalanceOrQuoteIsShown() =
        runTest {
            accounts.balanceResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            quotes.result = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)

            viewModel.refresh()

            assertNull(viewModel.state.value.balance)
            assertEquals(UiMessages.NETWORK_FAILURE, viewModel.state.value.loadError)
            assertEquals(QuoteUiState.Unavailable(UiMessages.NETWORK_FAILURE), viewModel.state.value.quote)
        }

    // Chave de idempotência (FR-055; T174)

    @Test
    fun eachNewSaleSendsANewKey() =
        runTest {
            viewModel.onAmountChange("100")
            viewModel.submit()
            viewModel.onAmountChange("100")
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1"), trading.saleKeys)
        }

    @Test
    fun thePendingKeySurvivesLeavingTheScreenOrReloadingThePage() =
        runTest {
            viewModel.onAmountChange("100")
            trading.saleResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()

            // Nova tela (voltar ao início, recarregar a página): outro ViewModel, o mesmo armazenamento da sessão.
            val again =
                SaleViewModel(
                    trading,
                    accounts,
                    quotes,
                    PendingRequests(storage, { customer }) { "chave-${generatedKeys++}" },
                    clock.cache,
                )
            again.onAmountChange("100,00")
            trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
            again.submit()

            assertEquals(listOf("chave-0", "chave-0"), trading.saleKeys)
        }

    @Test
    fun anotherCustomerInTheSameTabDoesNotTakeThePendingKey() =
        runTest {
            // A venda de R$ 100,00 de Ana fica sem resposta conclusiva; Ana sai e Bruno entra na mesma aba
            // e vende R$ 100,00 com chave própria. Ao entrar de novo, Ana repete o pedido com a chave
            // original, e a operação não é feita duas vezes (FR-055).
            viewModel.onAmountChange("100")
            trading.saleResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()

            customer = "bruno@exemplo.com"
            val bruno = SaleViewModel(trading, accounts, quotes, pending, clock.cache)
            bruno.onAmountChange("100")
            trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
            bruno.submit()

            customer = "ana@exemplo.com"
            val ana = SaleViewModel(trading, accounts, quotes, pending, clock.cache)
            ana.onAmountChange("100")
            ana.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-0"), trading.saleKeys)
        }

    @Test
    fun withoutAConclusiveAnswerTheRetryReusesTheKey() =
        runTest {
            val inconclusive =
                listOf(
                    ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                    ApiResult.UnexpectedResponse(502),
                    apiError(ErrorCode.OPERATION_IN_PROGRESS),
                    apiError(ErrorCode.SERVICE_UNAVAILABLE),
                    apiError(ErrorCode.INTERNAL_ERROR),
                )
            inconclusive.forEach { failure ->
                trading.saleKeys.clear()
                viewModel.onAmountChange("100")
                trading.saleResult = failure
                viewModel.submit()

                trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
                viewModel.submit()

                assertEquals(2, trading.saleKeys.size, "$failure")
                assertEquals(trading.saleKeys[0], trading.saleKeys[1], "$failure")
            }
        }

    @Test
    fun aRefusalDiscardsTheKeyAndAnotherAmountGetsItsOwn() =
        runTest {
            viewModel.onAmountChange("100")
            trading.saleResult = apiError(ErrorCode.AMOUNT_EXCEEDS_POSITION)
            viewModel.submit()
            viewModel.submit()

            trading.saleResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()
            viewModel.onAmountChange("150")
            viewModel.submit()
            viewModel.onAmountChange("100")
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-2", "chave-3", "chave-2"), trading.saleKeys)
        }

    @Test
    fun anotherAmountDoesNotOverwriteThePendingKey() =
        runTest {
            viewModel.onAmountChange("100")
            trading.saleResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()

            viewModel.onAmountChange("200")
            trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
            viewModel.submit()

            viewModel.onAmountChange("100")
            viewModel.submit()
            // Concluído com sucesso, o próximo pedido do mesmo valor é um pedido novo.
            viewModel.onAmountChange("100")
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-0", "chave-2"), trading.saleKeys)
        }

    @Test
    fun internalErrorShowsTheRequestIdAndKeepsTheKey() =
        runTest {
            viewModel.onAmountChange("100")
            trading.saleResult = apiError(ErrorCode.INTERNAL_ERROR)

            viewModel.submit()

            assertEquals(
                "Erro inesperado. Informe o código da requisição ao suporte. Código da requisição: req-1",
                viewModel.state.value.error,
            )
            viewModel.submit()
            assertEquals(listOf("chave-0", "chave-0"), trading.saleKeys)
        }

    @Test
    fun aSecondSubmitWhileSendingIsIgnored() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            trading.gate = gate
            viewModel.onAmountChange("100")

            viewModel.submit()
            assertTrue(viewModel.state.value.submitting)
            viewModel.submit()
            gate.complete(Unit)

            assertEquals(1, trading.saleRequests.size)
            assertEquals(false, viewModel.state.value.submitting)
        }

    // Resultado do envio para a tela de operação (specs/002-ios-app/data-model.md §5; FR-025, FR-026)

    @Test
    fun anInconclusiveAnswerLeavesTheSaleUnconfirmedAndTheRetrySendsTheSameKeyAndAmount() =
        runTest {
            inconclusiveResults().forEach { failure ->
                trading.saleKeys.clear()
                trading.saleRequests.clear()
                viewModel.onAmountChange("100,00")
                trading.saleResult = failure
                viewModel.submit()

                assertEquals(OperationOutcome.UNCONFIRMED, viewModel.state.value.outcome, "$failure")
                assertEquals("100,00", viewModel.state.value.amount, "$failure")

                viewModel.submit()

                assertEquals(OperationOutcome.UNCONFIRMED, viewModel.state.value.outcome, "$failure")
                assertEquals(listOf(AmountRequest("100.00"), AmountRequest("100.00")), trading.saleRequests)
                assertEquals(trading.saleKeys[0], trading.saleKeys[1], "$failure")

                trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
                viewModel.submit()
                assertEquals(OperationOutcome.CONFIRMED, viewModel.state.value.outcome, "$failure")
            }
        }

    @Test
    fun afterAConclusiveAnswerTheSameAmountIsANewIntentWithANewKey() =
        runTest {
            viewModel.onAmountChange("100")
            viewModel.submit()
            assertEquals(OperationOutcome.CONFIRMED, viewModel.state.value.outcome)

            viewModel.onAmountChange("100")
            trading.saleResult = apiError(ErrorCode.AMOUNT_EXCEEDS_POSITION)
            viewModel.submit()
            assertEquals(OperationOutcome.REFUSED, viewModel.state.value.outcome)
            assertEquals("100", viewModel.state.value.amount)

            viewModel.onAmountChange("100")
            trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-2"), trading.saleKeys)
        }

    /** "Sair" no aviso de operação não confirmada abandona o pedido: o mesmo valor depois é outra intenção (FR-025). */
    @Test
    fun abandoningAnUnconfirmedRequestMakesTheSameAmountANewIntentWithANewKey() =
        runTest {
            viewModel.onAmountChange("100")
            trading.saleResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()
            assertEquals(OperationOutcome.UNCONFIRMED, viewModel.state.value.outcome)

            viewModel.abandon()
            viewModel.onAmountChange("100")
            trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1"), trading.saleKeys)
        }

    /**
     * Sair da tela abandona todo pedido dela ainda sem resposta conclusiva, não só o mostrado: o
     * pedido pendente só existe enquanto o cliente permanece na tela da operação (FR-025; T122).
     */
    @Test
    fun abandoningDiscardsEveryRequestOfThisScreenLeftWithoutAnswer() =
        runTest {
            trading.saleResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.onAmountChange("100")
            viewModel.submit()
            viewModel.onAmountChange("200")
            viewModel.submit()

            viewModel.abandon()
            trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
            viewModel.onAmountChange("100")
            viewModel.submit()
            viewModel.onAmountChange("200")
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-2", "chave-3"), trading.saleKeys)
        }

    /** Editar o valor depois da resposta inconclusiva não encerra o pedido: ele continua pendente (T122). */
    @Test
    fun editingTheAmountAfterAnUnconfirmedRequestKeepsItPendingUntilAbandoned() =
        runTest {
            viewModel.onAmountChange("100")
            trading.saleResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()
            assertTrue(viewModel.state.value.pendingRequest)

            viewModel.onAmountChange("150")
            assertNull(viewModel.state.value.outcome)
            assertTrue(viewModel.state.value.pendingRequest)

            viewModel.abandon()
            assertFalse(viewModel.state.value.pendingRequest)
            // Outra tela, depois: o mesmo valor é outra intenção, com chave nova.
            val next = SaleViewModel(trading, accounts, quotes, pending, clock.cache)
            next.onAmountChange("100")
            trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
            next.submit()

            assertEquals(listOf("chave-0", "chave-1"), trading.saleKeys)
        }

    /** A resposta conclusiva da repetição encerra o pedido; a de outro valor, não (T122). */
    @Test
    fun onlyAConclusiveAnswerToTheSameRequestEndsItsPendingState() =
        runTest {
            viewModel.onAmountChange("100")
            trading.saleResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()

            trading.saleResult = ApiResult.Success(FakeTradingApi.sale)
            viewModel.onAmountChange("200")
            viewModel.submit()
            assertTrue(viewModel.state.value.pendingRequest)

            viewModel.onAmountChange("100")
            viewModel.submit()
            assertFalse(viewModel.state.value.pendingRequest)
        }

    @Test
    fun anExpiredSessionDuringTheSubmissionIsReportedAsSuch() =
        runTest {
            viewModel.onAmountChange("100")
            trading.saleResult = apiError(ErrorCode.UNAUTHENTICATED)

            viewModel.submit()

            assertEquals(OperationOutcome.SESSION_EXPIRED, viewModel.state.value.outcome)
            assertEquals("100", viewModel.state.value.amount)
        }

    @Test
    fun typingOrSubmittingAgainClearsThePreviousOutcome() =
        runTest {
            viewModel.onAmountChange("100")
            trading.saleResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)
            viewModel.submit()

            viewModel.onAmountChange("150")
            assertNull(viewModel.state.value.outcome)

            val gate = CompletableDeferred<Unit>()
            trading.gate = gate
            viewModel.submit()
            assertNull(viewModel.state.value.outcome)
            gate.complete(Unit)
        }

    private fun inconclusiveResults() =
        listOf(
            ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
            ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE),
            ApiResult.UnexpectedResponse(502),
            apiError(ErrorCode.OPERATION_IN_PROGRESS),
            apiError(ErrorCode.SERVICE_UNAVAILABLE),
            apiError(ErrorCode.INTERNAL_ERROR),
        )

    // Cópia local para leitura (specs/002-ios-app data-model.md §2.2; US5).

    @Test
    fun theBalanceAndQuoteReadAreStoredForReadOnlyMode() =
        runTest {
            viewModel.refresh()

            assertEquals(
                BalanceResponse("1234.56"),
                clock.cache.balance
                    .get()
                    ?.value,
            )
            assertEquals(
                FakeQuotationApi.fresh,
                clock.cache.quote
                    .get()
                    ?.value,
            )
        }

    @Test
    fun aConfirmedOperationStoresTheNewBalance() =
        runTest {
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertEquals(
                BalanceResponse(FakeTradingApi.sale.balance),
                clock.cache.balance
                    .get()
                    ?.value,
            )
        }

    @Test
    fun theOperationNeverReadsTheCache() =
        runTest {
            clock.cache.balance.put(BalanceResponse("9999.00"))
            clock.cache.quote.put(FakeQuotationApi.fresh)
            val fresh = SaleViewModel(trading, accounts, quotes, pending, clock.cache)
            assertNull(fresh.state.value.balance)
            assertEquals(QuoteUiState.Loading, fresh.state.value.quote)
            trading.saleResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)
            fresh.onAmountChange("100")

            fresh.submit()

            // Sem resposta da API, a operação fica "não confirmada"; nada vem do cache.
            assertEquals(OperationOutcome.UNCONFIRMED, fresh.state.value.outcome)
            assertEquals(SaleViewModel.UNCONFIRMED, fresh.state.value.error)
            assertNull(fresh.state.value.confirmation)
            assertNull(fresh.state.value.balance)
        }

    @Test
    fun aRefusedOperationAndAFailedReadStoreNothing() =
        runTest {
            accounts.balanceResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)
            quotes.result = apiError(ErrorCode.QUOTE_UNAVAILABLE)
            viewModel.refresh()
            trading.saleResult = apiError(ErrorCode.QUOTE_UNAVAILABLE)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertNull(clock.cache.balance.get())
            assertNull(clock.cache.quote.get())
        }
}
