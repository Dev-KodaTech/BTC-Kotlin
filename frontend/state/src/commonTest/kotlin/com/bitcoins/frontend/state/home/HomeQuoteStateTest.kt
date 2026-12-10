package com.bitcoins.frontend.state.home

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.account.FakeAccountApi
import com.bitcoins.frontend.state.cache.TestCache
import com.bitcoins.frontend.state.identity.apiError
import com.bitcoins.frontend.state.trading.FakeTradingApi
import com.bitcoins.shared.constants.ErrorCode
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

/** Cotação na tela inicial (US3): fresca, defasada com data e hora, indisponível. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeQuoteStateTest {
    private val quotes = FakeQuotationApi()
    private lateinit var viewModel: HomeViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = HomeViewModel(FakeAccountApi(), quotes, FakeTradingApi(), TestCache().cache)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startsLoadingTheQuote() {
        assertEquals(QuoteUiState.Loading, viewModel.state.value.quote)
    }

    @Test
    fun freshQuoteShowsBothPricesAndTheSourceDateTime() =
        runTest {
            viewModel.refresh()

            assertEquals(
                QuoteUiState.Available(
                    buyPrice = "R$ 263.899,00",
                    sellPrice = "R$ 264.100,00",
                    quotedAt = "07/12/2026 14:31",
                    stale = false,
                ),
                viewModel.state.value.quote,
            )
            assertEquals(1, quotes.calls)
        }

    @Test
    fun staleQuoteIsFlaggedWithTheDateTimeOfTheLastKnownQuote() =
        runTest {
            quotes.result =
                ApiResult.Success(
                    FakeQuotationApi.fresh.copy(
                        buyPrice = "250000.00",
                        quotedAt = "2026-12-07T13:00:00-03:00",
                        stale = true,
                    ),
                )

            viewModel.refresh()

            assertEquals(
                QuoteUiState.Available(
                    buyPrice = "R$ 250.000,00",
                    sellPrice = "R$ 264.100,00",
                    quotedAt = "07/12/2026 13:00",
                    stale = true,
                ),
                viewModel.state.value.quote,
            )
        }

    @Test
    fun quoteUnavailableShowsTheApiMessage() =
        runTest {
            quotes.result = apiError(ErrorCode.QUOTE_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(QuoteUiState.Unavailable(ErrorCode.QUOTE_UNAVAILABLE.message), viewModel.state.value.quote)
        }

    @Test
    fun quoteUnavailableReplacesAPreviouslyShownQuote() =
        runTest {
            viewModel.refresh()
            quotes.result = apiError(ErrorCode.QUOTE_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(QuoteUiState.Unavailable(ErrorCode.QUOTE_UNAVAILABLE.message), viewModel.state.value.quote)
        }

    @Test
    fun transportFailureKeepsThePreviousQuote() =
        runTest {
            viewModel.refresh()
            val shown = viewModel.state.value.quote
            quotes.result = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(shown, viewModel.state.value.quote)
        }

    @Test
    fun transportFailureWithoutAPreviousQuoteShowsTheTransportMessage() =
        runTest {
            quotes.result = ApiResult.UnexpectedResponse(502)

            viewModel.refresh()

            assertEquals(QuoteUiState.Unavailable(UiMessages.UNEXPECTED_RESPONSE), viewModel.state.value.quote)
        }

    @Test
    fun quoteFailureDoesNotAffectTheBalance() =
        runTest {
            quotes.result = apiError(ErrorCode.QUOTE_UNAVAILABLE)

            viewModel.refresh()

            assertEquals("R$ 1.234,56", viewModel.state.value.balance)
            assertEquals(null, viewModel.state.value.error)
        }
}
