package com.bitcoins.frontend.state.home

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.account.FakeAccountApi
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.cache.StaleCause
import com.bitcoins.frontend.state.cache.TestCache
import com.bitcoins.frontend.state.cache.TestCache.Companion.FETCHED_AT
import com.bitcoins.frontend.state.identity.apiError
import com.bitcoins.frontend.state.trading.FakeTradingApi
import com.bitcoins.shared.constants.ErrorCode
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val api = FakeAccountApi()
    private val quotes = FakeQuotationApi()
    private val trading = FakeTradingApi()
    private val clock = TestCache()
    private lateinit var viewModel: HomeViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = newViewModel()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun newViewModel() = HomeViewModel(api, quotes, trading, clock.cache)

    @Test
    fun refreshShowsTheBalanceInReais() =
        runTest {
            viewModel.refresh()

            assertEquals(false, viewModel.state.value.loading)
            assertEquals("R$ 1.234,56", viewModel.state.value.balance)
            assertNull(viewModel.state.value.error)
        }

    @Test
    fun showsLoadingWhileTheBalanceIsRequested() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            api.gate = gate

            viewModel.refresh()
            assertTrue(viewModel.state.value.loading)
            gate.complete(Unit)

            assertEquals(false, viewModel.state.value.loading)
        }

    @Test
    fun refreshAfterADepositShowsTheNewBalance() =
        runTest {
            viewModel.refresh()
            api.balanceResult = ApiResult.Success(BalanceResponse("2234.56"))

            viewModel.refresh()

            assertEquals("R$ 2.234,56", viewModel.state.value.balance)
            assertEquals(2, api.balanceCalls)
        }

    @Test
    fun apiErrorShowsTheMessageAndKeepsTheLastKnownBalance() =
        runTest {
            viewModel.refresh()
            api.balanceResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(ErrorCode.SERVICE_UNAVAILABLE.message, viewModel.state.value.error)
            assertEquals("R$ 1.234,56", viewModel.state.value.balance)
        }

    @Test
    fun aCodeTheRouteDoesNotReturnIsAnUnexpectedResponse() =
        runTest {
            api.balanceResult = apiError(ErrorCode.INSUFFICIENT_BALANCE)

            viewModel.refresh()

            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)
        }

    @Test
    fun transportFailureShowsTheTransportMessage() =
        runTest {
            api.balanceResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(UiMessages.NETWORK_FAILURE, viewModel.state.value.error)
            assertNull(viewModel.state.value.balance)
        }

    @Test
    fun aSuccessfulRefreshClearsThePreviousError() =
        runTest {
            api.balanceResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.refresh()
            api.balanceResult = ApiResult.Success(BalanceResponse("0.00"))

            viewModel.refresh()

            assertEquals(false, viewModel.state.value.loading)
            assertEquals("R$ 0,00", viewModel.state.value.balance)
            assertNull(viewModel.state.value.error)
        }

    // Modo somente leitura (specs/002-ios-app data-model.md §2.2 e §2.3; US5).

    @Test
    fun successStoresBalanceQuoteAndVolumeWithTheClockInstantAndIsFresh() =
        runTest {
            viewModel.refresh()

            val cache = clock.cache
            assertEquals(BalanceResponse("1234.56"), cache.balance.get()?.value)
            assertEquals(FakeQuotationApi.fresh, cache.quote.get()?.value)
            assertEquals(FakeTradingApi.dailyVolume, cache.dailyVolume.get()?.value)
            assertEquals(clock.now, cache.balance.get()?.fetchedAt)
            assertEquals(Freshness.Fresh, viewModel.state.value.freshness)
        }

    @Test
    fun aNewViewModelStartsWithTheCachedValuesAndStillAsksTheApi() =
        runTest {
            viewModel.refresh()

            val again = newViewModel()

            val state = again.state.value
            assertEquals("R$ 1.234,56", state.balance)
            assertEquals("1234.56", state.balanceAmount)
            assertEquals(FakeQuotationApi.fresh.toQuoteUiState(), state.quote)
            assertEquals(FakeTradingApi.dailyVolume.toVolumeUiState(), state.volume)
            again.refresh()
            assertEquals(2, api.balanceCalls)
            assertEquals(2, quotes.calls)
            assertEquals(2, trading.dailyVolumeCalls)
        }

    @Test
    fun offlineKeepsTheValuesAndMarksThemStaleWithTheInstantTheyWereObtained() =
        runTest {
            viewModel.refresh()
            clock.advance(5.minutes)
            failEverything(ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE))

            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals("R$ 1.234,56", state.balance)
            assertEquals(FakeQuotationApi.fresh.toQuoteUiState(), state.quote)
            assertEquals(FakeTradingApi.dailyVolume.toVolumeUiState(), state.volume)
            assertEquals(Freshness.Stale(FETCHED_AT, StaleCause.OFFLINE), state.freshness)
        }

    @Test
    fun platformFailuresMarkTheValuesStaleWithCausePlatformUnavailable() =
        runTest {
            val failures =
                listOf(
                    ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                    ApiResult.UnexpectedResponse(502),
                    apiError(ErrorCode.SERVICE_UNAVAILABLE),
                    apiError(ErrorCode.INTERNAL_ERROR),
                )
            for (failure in failures) {
                val vm = newViewModel()
                restoreEverything()
                vm.refresh()
                failEverything(failure)

                vm.refresh()

                assertEquals(
                    Freshness.Stale(FETCHED_AT, StaleCause.PLATFORM_UNAVAILABLE),
                    vm.state.value.freshness,
                    "$failure",
                )
                assertEquals("R$ 1.234,56", vm.state.value.balance)
            }
        }

    @Test
    fun withoutCacheTheScreenHasNoDataAndSaysWhy() =
        runTest {
            failEverything(ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE))

            viewModel.refresh()

            assertEquals(Freshness.Unavailable(StaleCause.OFFLINE), viewModel.state.value.freshness)
            assertNull(viewModel.state.value.balance)
            assertIs<QuoteUiState.Unavailable>(viewModel.state.value.quote)
        }

    @Test
    fun theOldestValueShownGivesTheInstant() =
        runTest {
            viewModel.refresh()
            clock.advance(10.minutes)
            api.balanceResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)
            viewModel.refresh()
            failEverything(ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE))

            viewModel.refresh()

            // Cotação e volume foram lidos às 14:40, mas o saldo exibido é o das 14:30.
            assertEquals(Freshness.Stale(FETCHED_AT, StaleCause.OFFLINE), viewModel.state.value.freshness)
        }

    @Test
    fun aSuccessfulRefreshAfterTheNetworkReturnsIsFreshAgain() =
        runTest {
            viewModel.refresh()
            failEverything(ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE))
            viewModel.refresh()
            restoreEverything()

            viewModel.refresh()

            assertEquals(Freshness.Fresh, viewModel.state.value.freshness)
        }

    @Test
    fun anApiRefusalNeverStoresNorMarksStale() =
        runTest {
            api.balanceResult = apiError(ErrorCode.UNAUTHENTICATED)
            quotes.result = apiError(ErrorCode.QUOTE_UNAVAILABLE)
            trading.dailyVolumeResult = apiError(ErrorCode.UNAUTHENTICATED)

            viewModel.refresh()

            assertNull(clock.cache.balance.get())
            assertNull(clock.cache.quote.get())
            assertNull(clock.cache.dailyVolume.get())
            assertEquals(Freshness.Fresh, viewModel.state.value.freshness)
        }

    private fun failEverything(failure: ApiResult<Nothing>) {
        api.balanceResult = failure
        quotes.result = failure
        trading.dailyVolumeResult = failure
    }

    private fun restoreEverything() {
        api.balanceResult = ApiResult.Success(BalanceResponse("1234.56"))
        quotes.result = ApiResult.Success(FakeQuotationApi.fresh)
        trading.dailyVolumeResult = ApiResult.Success(FakeTradingApi.dailyVolume)
    }
}
