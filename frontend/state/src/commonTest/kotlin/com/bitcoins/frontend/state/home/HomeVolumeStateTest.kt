package com.bitcoins.frontend.state.home

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.account.FakeAccountApi
import com.bitcoins.frontend.state.cache.TestCache
import com.bitcoins.frontend.state.identity.apiError
import com.bitcoins.frontend.state.trading.FakeTradingApi
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.DailyVolumeResponse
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

/** Volume do dia na tela inicial (US8): totais da plataforma, zeros, falhas. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeVolumeStateTest {
    private val trading = FakeTradingApi()
    private val quotes = FakeQuotationApi()
    private lateinit var viewModel: HomeViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = HomeViewModel(FakeAccountApi(), quotes, trading, TestCache().cache)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startsLoadingTheVolume() {
        assertEquals(VolumeUiState.Loading, viewModel.state.value.volume)
    }

    @Test
    fun showsBoughtAndSoldInBitcoinWithTheDay() =
        runTest {
            viewModel.refresh()

            assertEquals(
                VolumeUiState.Available(date = "07/12/2026", bought = "0,00300000 BTC", sold = "0,00050000 BTC"),
                viewModel.state.value.volume,
            )
            assertEquals(1, trading.dailyVolumeCalls)
        }

    @Test
    fun dayWithoutOperationsShowsZeroTotals() =
        runTest {
            trading.dailyVolumeResult = ApiResult.Success(DailyVolumeResponse("2026-12-08", "0.00000000", "0.00000000"))

            viewModel.refresh()

            assertEquals(
                VolumeUiState.Available(date = "08/12/2026", bought = "0,00000000 BTC", sold = "0,00000000 BTC"),
                viewModel.state.value.volume,
            )
        }

    @Test
    fun eachRefreshReadsTheVolumeAgain() =
        runTest {
            viewModel.refresh()
            trading.dailyVolumeResult = ApiResult.Success(DailyVolumeResponse("2026-12-07", "0.00400000", "0.00050000"))

            viewModel.refresh()

            assertEquals(
                VolumeUiState.Available(date = "07/12/2026", bought = "0,00400000 BTC", sold = "0,00050000 BTC"),
                viewModel.state.value.volume,
            )
            assertEquals(2, trading.dailyVolumeCalls)
        }

    @Test
    fun apiFailureWithoutAPreviousVolumeShowsTheApiMessage() =
        runTest {
            trading.dailyVolumeResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(VolumeUiState.Unavailable(ErrorCode.SERVICE_UNAVAILABLE.message), viewModel.state.value.volume)
        }

    @Test
    fun transportFailureWithoutAPreviousVolumeShowsTheTransportMessage() =
        runTest {
            trading.dailyVolumeResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(VolumeUiState.Unavailable(UiMessages.NETWORK_FAILURE), viewModel.state.value.volume)
        }

    @Test
    fun failureKeepsThePreviousVolume() =
        runTest {
            viewModel.refresh()
            val shown = viewModel.state.value.volume
            trading.dailyVolumeResult = ApiResult.UnexpectedResponse(502)

            viewModel.refresh()

            assertEquals(shown, viewModel.state.value.volume)
        }

    @Test
    fun volumeFailureDoesNotAffectTheBalanceNorTheQuote() =
        runTest {
            trading.dailyVolumeResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)

            viewModel.refresh()

            assertEquals("R$ 1.234,56", viewModel.state.value.balance)
            assertEquals(null, viewModel.state.value.error)
            assertEquals(FakeQuotationApi.fresh.toQuoteUiState(), viewModel.state.value.quote)
        }
}
