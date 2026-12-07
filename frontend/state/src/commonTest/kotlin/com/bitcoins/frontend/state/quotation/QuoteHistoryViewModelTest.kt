package com.bitcoins.frontend.state.quotation

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.UiMessages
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
    private lateinit var viewModel: QuoteHistoryViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = QuoteHistoryViewModel(api)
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
            assertNull(state.gapDescription)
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
    fun chartHasOneSegmentWithTheRawPricesWhenNoMarkIsMissing() =
        runTest {
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800, at0810)))

            viewModel.refresh()

            val chart = viewModel.state.value.chart
            assertEquals(
                listOf(
                    listOf(
                        QuoteChartPoint(minuteOffset = 0, buyPrice = 263000.00, sellPrice = 263500.00),
                        QuoteChartPoint(minuteOffset = 10, buyPrice = 263899.00, sellPrice = 264100.00),
                    ),
                ),
                chart.segments,
            )
            assertEquals(263000.00, chart.minPrice)
            assertEquals(264100.00, chart.maxPrice)
            assertEquals(10, chart.spanMinutes)
        }

    @Test
    fun partialListKeepsTheGapWithoutInventingValues() =
        runTest {
            // A coleta das 08h10 falhou: o ponto não existe e a linha do gráfico é interrompida.
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800, at0820)))

            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(listOf("07/12/2026 08:00", "07/12/2026 08:20"), state.items.map { it.markAt })
            assertEquals(1, state.missingMarks)
            assertEquals("1 marca sem coleta no período", state.gapDescription)
            assertEquals(
                listOf(listOf(0), listOf(20)),
                state.chart.segments.map { segment ->
                    segment.map { it.minuteOffset }
                },
            )
        }

    @Test
    fun severalMissingMarksArePlural() =
        runTest {
            api.historyResult =
                ApiResult.Success(
                    QuoteHistoryResponse(listOf(at0800, point("2026-12-07T08:40:00-03:00", "1.00", "2.00"))),
                )

            viewModel.refresh()

            assertEquals("3 marcas sem coleta no período", viewModel.state.value.gapDescription)
            assertEquals("2 pontos nas últimas 24 horas", viewModel.state.value.countDescription)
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
            assertEquals(emptyList(), state.chart.segments)
            assertNull(state.countDescription)
            assertNull(state.gapDescription)
        }

    @Test
    fun failureKeepsThePreviousPointsAndShowsTheMessage() =
        runTest {
            api.historyResult = ApiResult.Success(QuoteHistoryResponse(listOf(at0800)))
            viewModel.refresh()

            api.historyResult = ApiResult.NetworkFailure
            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(UiMessages.NETWORK_FAILURE, state.error)
            assertEquals(listOf("07/12/2026 08:00"), state.items.map { it.markAt })
            assertFalse(state.loading)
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
}
