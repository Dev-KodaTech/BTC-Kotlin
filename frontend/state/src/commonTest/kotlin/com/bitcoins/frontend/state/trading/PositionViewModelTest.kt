package com.bitcoins.frontend.state.trading

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.cache.StaleCause
import com.bitcoins.frontend.state.cache.TestCache
import com.bitcoins.frontend.state.cache.TestCache.Companion.FETCHED_AT
import com.bitcoins.frontend.state.identity.apiError
import com.bitcoins.shared.constants.ErrorCode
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
class PositionViewModelTest {
    private val trading = FakeTradingApi()
    private val clock = TestCache()
    private lateinit var viewModel: PositionViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = PositionViewModel(trading, clock.cache)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshListsTheInvestmentsInTheOrderReceivedFormattedInPtBr() =
        runTest {
            viewModel.refresh()

            val state = viewModel.state.value
            assertTrue(state.loaded)
            assertFalse(state.loading)
            assertFalse(state.empty)
            assertNull(state.error)
            assertEquals(
                listOf(
                    PositionItem(
                        id = FakeTradingApi.gain.id,
                        purchasedAt = "01/01/2026 09:15",
                        investedAmount = "R$ 500,00",
                        purchasePrice = "R$ 500.000,00",
                        btcQuantity = "0,00100000 BTC",
                        variation = "+10,00%",
                        trend = VariationTrend.GAIN,
                        currentGrossValue = "R$ 550,00",
                    ),
                    PositionItem(
                        id = FakeTradingApi.loss.id,
                        purchasedAt = "02/01/2026 10:00",
                        investedAmount = "R$ 1.234,56",
                        purchasePrice = "R$ 611.111,11",
                        btcQuantity = "0,00202000 BTC",
                        variation = "-10,00%",
                        trend = VariationTrend.LOSS,
                        currentGrossValue = "R$ 1.111,00",
                    ),
                ),
                state.investments,
            )
            assertEquals(
                PositionValuation.Quoted(buyPrice = "R$ 550.000,00", quotedAt = "07/12/2026 14:31", stale = false),
                state.valuation,
            )
        }

    @Test
    fun zeroVariationHasNoSignAndNoTrend() =
        runTest {
            trading.positionResult =
                ApiResult.Success(
                    FakeTradingApi.position.copy(
                        investments = listOf(FakeTradingApi.gain.copy(variationPercent = "0.00")),
                    ),
                )

            viewModel.refresh()

            val item =
                viewModel.state.value.investments
                    .single()
            assertEquals("0,00%", item.variation)
            assertEquals(VariationTrend.NONE, item.trend)
        }

    @Test
    fun noOpenInvestmentsIsShownAsEmpty() =
        runTest {
            trading.positionResult = ApiResult.Success(FakeTradingApi.position.copy(investments = emptyList()))

            viewModel.refresh()

            val state = viewModel.state.value
            assertTrue(state.empty)
            assertEquals(emptyList(), state.investments)
        }

    @Test
    fun staleQuoteIsFlaggedWithTheDateOfTheQuoteUsed() =
        runTest {
            val stale = FakeTradingApi.position.quote!!.copy(stale = true, quotedAt = "2026-12-07T13:00:00-03:00")
            trading.positionResult = ApiResult.Success(FakeTradingApi.position.copy(quote = stale))

            viewModel.refresh()

            assertEquals(
                PositionValuation.Quoted(buyPrice = "R$ 550.000,00", quotedAt = "07/12/2026 13:00", stale = true),
                viewModel.state.value.valuation,
            )
        }

    @Test
    fun withoutAnyQuoteTheValuationFieldsAreUnavailable() =
        runTest {
            val unvalued =
                FakeTradingApi.position.investments.map { it.copy(variationPercent = null, currentGrossValue = null) }
            trading.positionResult =
                ApiResult.Success(FakeTradingApi.position.copy(quote = null, investments = unvalued))

            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(PositionValuation.Unavailable, state.valuation)
            state.investments.forEach {
                assertNull(it.variation)
                assertNull(it.trend)
                assertNull(it.currentGrossValue)
            }
            assertEquals("R$ 500,00", state.investments.first().investedAmount)
        }

    @Test
    fun showsLoadingWhileTheRequestIsPending() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            trading.gate = gate

            viewModel.refresh()
            assertTrue(viewModel.state.value.loading)

            gate.complete(Unit)
            assertFalse(viewModel.state.value.loading)
            assertTrue(viewModel.state.value.loaded)
        }

    @Test
    fun apiFailureShowsTheContractMessage() =
        runTest {
            trading.positionResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)

            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(ErrorCode.SERVICE_UNAVAILABLE.message, state.error)
            assertFalse(state.loaded)
            assertFalse(state.empty)
        }

    @Test
    fun internalErrorShowsTheRequestIdToReportToSupport() =
        runTest {
            trading.positionResult = apiError(ErrorCode.INTERNAL_ERROR)

            viewModel.refresh()

            assertEquals(
                "Erro inesperado. Informe o código da requisição ao suporte. Código da requisição: req-1",
                viewModel.state.value.error,
            )
        }

    @Test
    fun aCodeTheRouteDoesNotReturnIsAnUnexpectedResponse() =
        runTest {
            trading.positionResult = apiError(ErrorCode.OPERATION_IN_PROGRESS)

            viewModel.refresh()

            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)
        }

    @Test
    fun transportFailureKeepsTheLastPositionRead() =
        runTest {
            viewModel.refresh()
            val loaded = viewModel.state.value.investments

            trading.positionResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(UiMessages.NETWORK_FAILURE, state.error)
            assertEquals(loaded, state.investments)
        }

    @Test
    fun successfulRefreshClearsAPreviousError() =
        runTest {
            trading.positionResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.refresh()

            trading.positionResult = ApiResult.Success(FakeTradingApi.position)
            viewModel.refresh()

            assertNull(viewModel.state.value.error)
            assertEquals(2, trading.positionCalls)
        }

    // Modo somente leitura (specs/002-ios-app data-model.md §2.2 chave `position`, §2.3; US5).

    @Test
    fun successStoresThePositionAndIsFresh() =
        runTest {
            viewModel.refresh()

            assertEquals(
                FakeTradingApi.position,
                clock.cache.position
                    .get()
                    ?.value,
            )
            assertEquals(
                clock.now,
                clock.cache.position
                    .get()
                    ?.fetchedAt,
            )
            assertEquals(Freshness.Fresh, viewModel.state.value.freshness)
        }

    @Test
    fun aNewViewModelStartsWithTheCachedPosition() =
        runTest {
            viewModel.refresh()
            val shown = viewModel.state.value

            val again = PositionViewModel(trading, clock.cache)

            assertTrue(again.state.value.loaded)
            assertEquals(shown.investments, again.state.value.investments)
            assertEquals(shown.valuation, again.state.value.valuation)
            assertEquals(shown.totals, again.state.value.totals)
        }

    @Test
    fun offlineKeepsThePositionMarkedStale() =
        runTest {
            viewModel.refresh()
            trading.positionResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)

            viewModel.refresh()

            assertEquals(2, viewModel.state.value.investments.size)
            assertEquals(Freshness.Stale(FETCHED_AT, StaleCause.OFFLINE), viewModel.state.value.freshness)
        }

    @Test
    fun platformFailuresMarkThePositionStaleWithCausePlatformUnavailable() =
        runTest {
            viewModel.refresh()
            for (failure in platformFailures) {
                trading.positionResult = failure

                viewModel.refresh()

                assertEquals(
                    Freshness.Stale(FETCHED_AT, StaleCause.PLATFORM_UNAVAILABLE),
                    viewModel.state.value.freshness,
                    "$failure",
                )
            }
        }

    @Test
    fun withoutCacheThePositionIsUnavailable() =
        runTest {
            trading.positionResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)

            viewModel.refresh()

            assertEquals(Freshness.Unavailable(StaleCause.OFFLINE), viewModel.state.value.freshness)
            assertFalse(viewModel.state.value.loaded)
        }

    @Test
    fun anApiRefusalNeverStoresThePosition() =
        runTest {
            trading.positionResult = apiError(ErrorCode.UNAUTHENTICATED)

            viewModel.refresh()

            assertNull(clock.cache.position.get())
            assertEquals(Freshness.Fresh, viewModel.state.value.freshness)
        }

    private val platformFailures =
        listOf(
            ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
            ApiResult.UnexpectedResponse(502),
            apiError(ErrorCode.SERVICE_UNAVAILABLE),
            apiError(ErrorCode.INTERNAL_ERROR),
        )
}
