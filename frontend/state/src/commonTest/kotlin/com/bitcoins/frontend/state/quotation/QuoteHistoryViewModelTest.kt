package com.bitcoins.frontend.state.quotation

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.cache.StaleCause
import com.bitcoins.frontend.state.cache.TestCache
import com.bitcoins.frontend.state.cache.TestCache.Companion.FETCHED_AT
import com.bitcoins.frontend.state.home.FakeQuotationApi
import com.bitcoins.frontend.state.identity.apiError
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.QuoteHistoryPointResponse
import com.bitcoins.shared.contracts.QuoteHistoryResponse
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

/** Histórico de cotações na tela (spec.md US9, cenários 2, 3 e 5; FR-046, FR-048). */
@OptIn(ExperimentalCoroutinesApi::class)
class QuoteHistoryViewModelTest {
    private val api = FakeQuotationApi()
    private val clock = TestCache()
    private lateinit var viewModel: QuoteHistoryViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = QuoteHistoryViewModel(api, clock.cache)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun pointsAreShownInChronologicalOrderFormattedInPtBr() =
        runTest {
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800, at0810, at0820)))

            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(1, api.historyCalls)
            assertTrue(state.loaded)
            assertFalse(state.loading)
            assertFalse(state.empty)
            assertNull(state.error)
            assertEquals(
                listOf(
                    QuoteHistoryItem("07/12/2026 08:00", "R$ 263.000,00", "R$ 263.500,00"),
                    QuoteHistoryItem("07/12/2026 08:10", "R$ 263.899,00", "R$ 264.100,00"),
                    QuoteHistoryItem("07/12/2026 08:20", "R$ 264.000,50", "R$ 264.300,00"),
                ),
                state.items,
            )
            assertEquals("3 pontos nas últimas 24 horas", state.countDescription)
        }

    @Test
    fun chartHasTheRawPricesPositionedByTheMark() =
        runTest {
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800, at0810)))

            viewModel.refresh()

            val chart = viewModel.state.value.chart
            assertEquals(
                listOf(
                    QuoteChartPoint(minuteOffset = 0, buyPrice = 263000.00, sellPrice = 263500.00),
                    QuoteChartPoint(minuteOffset = 10, buyPrice = 263899.00, sellPrice = 264100.00),
                ),
                chart.points,
            )
            assertEquals(263000.00, chart.minPrice)
            assertEquals(264100.00, chart.maxPrice)
            assertEquals("R$ 263.000,00", chart.minPriceLabel)
            assertEquals("R$ 264.100,00", chart.maxPriceLabel)
            assertEquals(10, chart.spanMinutes)
        }

    @Test
    fun partialListShowsOnlyTheCollectedPointsWithoutInventingValues() =
        runTest {
            // A coleta das 08h10 falhou: o ponto não existe na tabela nem no gráfico (FR-045).
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800, at0820)))

            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(listOf("07/12/2026 08:00", "07/12/2026 08:20"), state.items.map { it.markAt })
            assertEquals(listOf(0, 20), state.chart.points.map { it.minuteOffset })
            assertEquals("2 pontos nas últimas 24 horas", state.countDescription)
        }

    @Test
    fun pointOutOfTheFormatIsAnUnexpectedResponseAndKeepsThePreviousPoints() =
        runTest {
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800)))
            viewModel.refresh()

            listOf(
                point("ontem", "1.00", "2.00"),
                point("2026-12-07T08:10:00-03:00", "abc", "2.00"),
                point("2026-12-07T08:10:00-03:00", "1.00", ""),
            ).forEach { malformed ->
                api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800, malformed)))

                viewModel.refresh()

                val state = viewModel.state.value
                assertEquals(UiMessages.UNEXPECTED_RESPONSE, state.error, "$malformed")
                assertEquals(listOf("07/12/2026 08:00"), state.items.map { it.markAt }, "$malformed")
                assertFalse(state.loading)
            }
        }

    @Test
    fun emptyHistoryIsReportedAsEmpty() =
        runTest {
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(emptyList()))

            viewModel.refresh()

            val state = viewModel.state.value
            assertTrue(state.loaded)
            assertTrue(state.empty)
            assertEquals(emptyList(), state.items)
            assertEquals(emptyList(), state.chart.points)
            assertNull(state.countDescription)
        }

    @Test
    fun failureKeepsThePreviousPointsAndShowsTheMessage() =
        runTest {
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800)))
            viewModel.refresh()

            api.historyResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(UiMessages.NETWORK_FAILURE, state.error)
            assertEquals(listOf("07/12/2026 08:00"), state.items.map { it.markAt })
            assertFalse(state.loading)
        }

    @Test
    fun aCodeTheRouteDoesNotReturnIsAnUnexpectedResponse() =
        runTest {
            api.historyResult = apiError(ErrorCode.INVALID_PERIOD)

            viewModel.refresh()

            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)
        }

    @Test
    fun apiFailureShowsTheContractMessage() =
        runTest {
            api.historyResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)

            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(ErrorCode.SERVICE_UNAVAILABLE.message, state.error)
            assertFalse(state.loaded)
            assertFalse(state.empty)
        }

    private companion object {
        val at0800 = point("2026-12-07T08:00:00-03:00", "263000.00", "263500.00")
        val at0810 = point("2026-12-07T08:10:00-03:00", "263899.00", "264100.00")
        val at0820 = point("2026-12-07T08:20:00-03:00", "264000.50", "264300.00")

        fun point(
            markAt: String,
            buy: String,
            sell: String,
        ) = QuoteHistoryPointResponse(markAt = markAt, buyPrice = buy, sellPrice = sell)
    }

    // Modo somente leitura (specs/002-ios-app data-model.md §2.2 chave `quoteHistory`, §2.3; US5).

    @Test
    fun successStoresTheHistoryAndIsFresh() =
        runTest {
            val history = QuoteHistoryResponse(listOf(at0800, at0810))
            api.historyResult = ApiResult.Success(history)

            viewModel.refresh()

            assertEquals(
                history,
                clock.cache.quoteHistory
                    .get()
                    ?.value,
            )
            assertEquals(Freshness.Fresh, viewModel.state.value.freshness)
        }

    @Test
    fun aNewViewModelStartsWithTheCachedHistory() =
        runTest {
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800, at0810)))
            viewModel.refresh()
            val shown = viewModel.state.value

            val again = QuoteHistoryViewModel(api, clock.cache)

            assertTrue(again.state.value.loaded)
            assertEquals(shown.items, again.state.value.items)
            assertEquals(shown.chart, again.state.value.chart)
        }

    @Test
    fun offlineKeepsThePointsMarkedStale() =
        runTest {
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800, at0810)))
            viewModel.refresh()
            api.historyResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)

            viewModel.refresh()

            assertEquals(2, viewModel.state.value.items.size)
            assertEquals(Freshness.Stale(FETCHED_AT, StaleCause.OFFLINE), viewModel.state.value.freshness)
        }

    @Test
    fun platformFailuresMarkTheHistoryStaleWithCausePlatformUnavailable() =
        runTest {
            viewModel.refresh()
            val failures =
                listOf(
                    ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                    ApiResult.UnexpectedResponse(502),
                    apiError(ErrorCode.SERVICE_UNAVAILABLE),
                    apiError(ErrorCode.INTERNAL_ERROR),
                )
            for (failure in failures) {
                api.historyResult = failure

                viewModel.refresh()

                assertEquals(
                    Freshness.Stale(FETCHED_AT, StaleCause.PLATFORM_UNAVAILABLE),
                    viewModel.state.value.freshness,
                    "$failure",
                )
            }
        }

    @Test
    fun withoutCacheTheHistoryIsUnavailable() =
        runTest {
            api.historyResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(Freshness.Unavailable(StaleCause.PLATFORM_UNAVAILABLE), viewModel.state.value.freshness)
        }

    @Test
    fun anUnreadablePointIsNotStoredAndCountsAsPlatformUnavailable() =
        runTest {
            api.historyResult =
                ApiResult.Success(QuoteHistoryResponse(listOf(at0800.copy(buyPrice = "abc"))))

            viewModel.refresh()

            assertNull(clock.cache.quoteHistory.get())
            assertEquals(Freshness.Unavailable(StaleCause.PLATFORM_UNAVAILABLE), viewModel.state.value.freshness)
        }

    @Test
    fun anApiRefusalNeverStoresTheHistory() =
        runTest {
            api.historyResult = apiError(ErrorCode.UNAUTHENTICATED)

            viewModel.refresh()

            assertNull(clock.cache.quoteHistory.get())
            assertEquals(Freshness.Fresh, viewModel.state.value.freshness)
        }
}
