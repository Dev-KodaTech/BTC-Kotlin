package com.bitcoins.frontend.state.home

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.account.FakeAccountApi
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val api = FakeAccountApi()
    private lateinit var viewModel: HomeViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = HomeViewModel(api, FakeQuotationApi(), FakeTradingApi())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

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
}
