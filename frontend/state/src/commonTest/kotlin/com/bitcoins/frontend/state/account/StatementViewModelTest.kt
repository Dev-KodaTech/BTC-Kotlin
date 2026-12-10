package com.bitcoins.frontend.state.account

import app.cash.turbine.test
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.cache.StaleCause
import com.bitcoins.frontend.state.cache.TestCache
import com.bitcoins.frontend.state.cache.TestCache.Companion.FETCHED_AT
import com.bitcoins.frontend.state.identity.apiError
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.MovementType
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

/** Extrato na tela (spec.md US7; FR-038 a FR-040, FR-053). */
@OptIn(ExperimentalCoroutinesApi::class)
class StatementViewModelTest {
    private val api = FakeAccountApi()
    private val clock = TestCache()
    private lateinit var viewModel: StatementViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = StatementViewModel(api, clock.cache)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshLoadsTheFirstPageOfTheDefaultPeriodFormattedInPtBr() =
        runTest {
            viewModel.refresh()

            assertEquals(listOf(StatementCall(from = null, to = null, page = 0, size = 20)), api.statementCalls)
            val state = viewModel.state.value
            assertTrue(state.loaded)
            assertFalse(state.loading)
            assertNull(state.error)
            assertEquals("Últimos 90 dias", state.periodDescription)
            assertEquals(44, state.totalItems)
            assertEquals("Página 1 de 3", state.pageDescription)
            assertEquals(
                listOf(
                    StatementItem(
                        id = "e5",
                        type = MovementType.REINVESTMENT,
                        typeLabel = "Reinvestimento",
                        occurredAt = "07/12/2026 15:00",
                        brlAmount = "R$ 250,00",
                        btcQuantity = "0,00050000 BTC",
                        price = "R$ 500.000,00",
                        priceLabel = "Preço original",
                        originInvestmentId = "inv-1",
                    ),
                    StatementItem(
                        id = "e4",
                        type = MovementType.REDEMPTION,
                        typeLabel = "Resgate",
                        occurredAt = "07/12/2026 15:00",
                        brlAmount = "R$ 275,00",
                        btcQuantity = "0,00050000 BTC",
                        price = "R$ 550.000,00",
                        priceLabel = "Cotação usada",
                        originInvestmentId = "inv-1",
                    ),
                    StatementItem(
                        id = "e2",
                        type = MovementType.PURCHASE,
                        typeLabel = "Compra",
                        occurredAt = "06/12/2026 10:30",
                        brlAmount = "R$ 500,00",
                        btcQuantity = "0,00100000 BTC",
                        price = "R$ 500.000,00",
                        priceLabel = "Cotação usada",
                        originInvestmentId = null,
                    ),
                    StatementItem(
                        id = "e1",
                        type = MovementType.DEPOSIT,
                        typeLabel = "Depósito",
                        occurredAt = "05/12/2026 09:00",
                        brlAmount = "R$ 1.234,56",
                        btcQuantity = null,
                        price = null,
                        priceLabel = null,
                        originInvestmentId = null,
                    ),
                ),
                state.items,
            )
        }

    @Test
    fun loadingIsShownWhileWaitingForTheApi() =
        runTest {
            api.gate = CompletableDeferred()

            viewModel.refresh()
            assertTrue(viewModel.state.value.loading)

            api.gate!!.complete(Unit)
            assertFalse(viewModel.state.value.loading)
        }

    @Test
    fun filterWithBothDatesRequestsTheFirstPageOfThatPeriod() =
        runTest {
            viewModel.onFromChange("09/08/2026")
            viewModel.onToChange("07/12/2026")

            viewModel.applyFilter()

            assertEquals(listOf(StatementCall("2026-08-09", "2026-12-07", 0, 20)), api.statementCalls)
            assertEquals("De 09/08/2026 até 07/12/2026", viewModel.state.value.periodDescription)
        }

    @Test
    fun filterWithOnlyOneDateSendsOnlyThatDate() =
        runTest {
            viewModel.onFromChange("01/01/2026")
            viewModel.applyFilter()
            assertEquals(StatementCall("2026-01-01", null, 0, 20), api.statementCalls.last())
            assertEquals("De 01/01/2026 até hoje", viewModel.state.value.periodDescription)

            viewModel.onFromChange("")
            viewModel.onToChange("30/06/2026")
            viewModel.applyFilter()
            assertEquals(StatementCall(null, "2026-06-30", 0, 20), api.statementCalls.last())
            assertEquals("Até 30/06/2026", viewModel.state.value.periodDescription)
        }

    @Test
    fun malformedDatesAreRejectedOnTheScreenWithoutCallingTheApi() =
        runTest {
            viewModel.onFromChange("2026-12-07")
            viewModel.onToChange("30/02/2026")

            viewModel.applyFilter()

            assertEquals(emptyList(), api.statementCalls)
            val state = viewModel.state.value
            assertEquals(BrInput.INVALID_DATE, state.fromError)
            assertEquals(BrInput.INVALID_DATE, state.toError)

            viewModel.onFromChange("01/12/2026")
            assertNull(viewModel.state.value.fromError)
        }

    @Test
    fun invertedPeriodTypedIsRejectedOnTheScreenWithoutCallingTheApi() =
        runTest {
            // Verificação local prevista na spec do iOS (D-8), com a mensagem da 001.
            viewModel.onFromChange("08/12/2026")
            viewModel.onToChange("01/12/2026")

            viewModel.applyFilter()

            assertEquals(emptyList(), api.statementCalls)
            val state = viewModel.state.value
            assertEquals(ErrorCode.INVALID_PERIOD.message, state.error)
            assertFalse(state.loading)
            assertEquals("Últimos 90 dias", state.periodDescription)
        }

    @Test
    fun invertedPeriodFromThePickerIsRejectedWithoutCallingTheApi() =
        runTest {
            viewModel.refresh()
            val calls = api.statementCalls.size

            viewModel.setPeriod("2026-12-08", "2026-12-01")

            assertEquals(calls, api.statementCalls.size)
            val state = viewModel.state.value
            assertEquals(ErrorCode.INVALID_PERIOD.message, state.error)
            assertEquals(4, state.items.size)
            assertEquals("Últimos 90 dias", state.periodDescription)
        }

    @Test
    fun sameDayIsAValidPeriod() =
        runTest {
            viewModel.setPeriod("2026-12-08", "2026-12-08")

            assertEquals(listOf(StatementCall("2026-12-08", "2026-12-08", 0, 20)), api.statementCalls)
            assertNull(viewModel.state.value.error)
        }

    @Test
    fun periodFromThePickerRequestsTheFirstPageAndFillsTheTypedDates() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.Success(FakeAccountApi.statement.copy(page = 1))
            viewModel.appendNextPage()

            api.statementResult = ApiResult.Success(FakeAccountApi.statement)
            viewModel.setPeriod("2026-08-09", "2026-12-07")

            assertEquals(StatementCall("2026-08-09", "2026-12-07", 0, 20), api.statementCalls.last())
            val state = viewModel.state.value
            assertEquals("De 09/08/2026 até 07/12/2026", state.periodDescription)
            assertEquals("09/08/2026", state.fromInput)
            assertEquals("07/12/2026", state.toInput)
            assertEquals(4, state.items.size)

            viewModel.setPeriod(null, null)
            assertEquals(StatementCall(null, null, 0, 20), api.statementCalls.last())
            assertEquals("Últimos 90 dias", viewModel.state.value.periodDescription)
            assertEquals("", viewModel.state.value.fromInput)
        }

    @Test
    fun appendNextPageAddsTheNextPageAfterTheCurrentItems() =
        runTest {
            viewModel.setPeriod("2026-01-01", null)
            api.statementResult =
                ApiResult.Success(
                    FakeAccountApi.statement.copy(
                        items = listOf(FakeAccountApi.depositEntry.copy(id = "e0")),
                        page = 1,
                        totalItems = 45,
                    ),
                )

            viewModel.appendNextPage()

            assertEquals(StatementCall("2026-01-01", null, 1, 20), api.statementCalls.last())
            val state = viewModel.state.value
            assertEquals(listOf("e5", "e4", "e2", "e1", "e0"), state.items.map { it.id })
            assertEquals(1, state.page)
            assertEquals(3, state.totalPages)
            assertEquals(45, state.totalItems)
            assertTrue(state.hasNext)
        }

    @Test
    fun appendNextPageDoesNotRepeatItemsAlreadyShown() =
        runTest {
            viewModel.refresh()
            // Uma movimentação nova empurra a última da página 0 para a página 1.
            api.statementResult =
                ApiResult.Success(
                    FakeAccountApi.statement.copy(
                        items = listOf(FakeAccountApi.depositEntry, FakeAccountApi.depositEntry.copy(id = "e0")),
                        page = 1,
                    ),
                )

            viewModel.appendNextPage()

            assertEquals(
                listOf("e5", "e4", "e2", "e1", "e0"),
                viewModel.state.value.items
                    .map { it.id },
            )
        }

    @Test
    fun appendNextPageDoesNothingOnTheLastPage() =
        runTest {
            api.statementResult = ApiResult.Success(FakeAccountApi.statement.copy(page = 2))
            viewModel.refresh()
            val calls = api.statementCalls.size

            viewModel.appendNextPage()

            assertEquals(calls, api.statementCalls.size)
            assertEquals(4, viewModel.state.value.items.size)
        }

    @Test
    fun appendNextPageDoesNothingWhileLoading() =
        runTest {
            viewModel.refresh()
            assertFalse(viewModel.state.value.appending)
            api.gate = CompletableDeferred()
            viewModel.appendNextPage()
            assertTrue(viewModel.state.value.appending)

            viewModel.appendNextPage()

            assertEquals(2, api.statementCalls.size)
            api.gate!!.complete(Unit)
            assertFalse(viewModel.state.value.appending)
        }

    @Test
    fun appendNextPageFailureKeepsTheItemsAlreadyShown() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)

            viewModel.appendNextPage()

            val state = viewModel.state.value
            assertEquals(UiMessages.NETWORK_FAILURE, state.error)
            assertEquals(4, state.items.size)
            assertEquals(0, state.page)
        }

    @Test
    fun refreshFromStartReloadsTheFirstPageReplacingTheAppendedItems() =
        runTest {
            viewModel.setPeriod("2026-01-01", null)
            api.statementResult =
                ApiResult.Success(
                    FakeAccountApi.statement.copy(
                        items = listOf(FakeAccountApi.depositEntry.copy(id = "e0")),
                        page = 1,
                    ),
                )
            viewModel.appendNextPage()

            api.statementResult = ApiResult.Success(FakeAccountApi.statement)
            viewModel.refreshFromStart()

            assertEquals(StatementCall("2026-01-01", null, 0, 20), api.statementCalls.last())
            assertEquals(
                listOf("e5", "e4", "e2", "e1"),
                viewModel.state.value.items
                    .map { it.id },
            )
        }

    @Test
    fun invalidPeriodFromTheApiIsShownAndKeepsTheCurrentList() =
        runTest {
            viewModel.refresh()
            api.statementResult = apiError(ErrorCode.INVALID_PERIOD)
            viewModel.onFromChange("08/12/2026")

            viewModel.applyFilter()

            val state = viewModel.state.value
            assertEquals(ErrorCode.INVALID_PERIOD.message, state.error)
            assertEquals(4, state.items.size)
            assertFalse(state.loading)
        }

    @Test
    fun fieldErrorsFromTheApiGoToTheirFields() =
        runTest {
            api.statementResult =
                apiError(
                    ErrorCode.VALIDATION_FAILED,
                    "from" to FieldErrorCode.INVALID_DATE,
                    "to" to FieldErrorCode.INVALID_DATE,
                )

            viewModel.refresh()

            val state = viewModel.state.value
            assertEquals(BrInput.INVALID_DATE, state.fromError)
            assertEquals(BrInput.INVALID_DATE, state.toError)
            assertNull(state.error)
        }

    @Test
    fun paginationErrorsFromTheApiShowTheFieldMessage() =
        runTest {
            api.statementResult = apiError(ErrorCode.VALIDATION_FAILED, "size" to FieldErrorCode.INVALID_PAGE_SIZE)

            viewModel.refresh()

            assertEquals(
                "${ErrorCode.VALIDATION_FAILED.message} size: ${FieldErrorCode.INVALID_PAGE_SIZE.message}",
                viewModel.state.value.error,
            )
        }

    @Test
    fun internalErrorShowsTheRequestIdAndOtherRouteErrorsTheApiMessage() =
        runTest {
            api.statementResult = apiError(ErrorCode.INTERNAL_ERROR)
            viewModel.refresh()
            assertEquals(
                "Erro inesperado. Informe o código da requisição ao suporte. Código da requisição: req-1",
                viewModel.state.value.error,
            )

            listOf(ErrorCode.SERVICE_UNAVAILABLE, ErrorCode.UNAUTHENTICATED).forEach { code ->
                api.statementResult = apiError(code)
                viewModel.refresh()
                assertEquals(code.message, viewModel.state.value.error, "$code")
            }
        }

    @Test
    fun everyCodeTheRouteDoesNotReturnIsAnUnexpectedResponse() =
        runTest {
            val handled =
                setOf(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.INVALID_PERIOD,
                    ErrorCode.UNAUTHENTICATED,
                    ErrorCode.SERVICE_UNAVAILABLE,
                    ErrorCode.INTERNAL_ERROR,
                )
            ErrorCode.entries.filterNot { it in handled }.forEach { code ->
                api.statementResult = apiError(code)
                viewModel.refresh()
                assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error, "$code")
            }
        }

    @Test
    fun aCodeTheRouteDoesNotReturnIsAnUnexpectedResponse() =
        runTest {
            api.statementResult = apiError(ErrorCode.QUOTE_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)
        }

    @Test
    fun pagesMoveForwardAndBackKeepingTheAppliedPeriod() =
        runTest {
            viewModel.onFromChange("01/01/2026")
            viewModel.applyFilter()
            assertFalse(viewModel.state.value.hasPrevious)
            assertTrue(viewModel.state.value.hasNext)

            api.statementResult = ApiResult.Success(FakeAccountApi.statement.copy(page = 1))
            viewModel.nextPage()
            assertEquals(StatementCall("2026-01-01", null, 1, 20), api.statementCalls.last())
            assertEquals("Página 2 de 3", viewModel.state.value.pageDescription)
            assertTrue(viewModel.state.value.hasPrevious)

            // O texto do campo mudou, mas o filtro só vale depois de aplicado.
            viewModel.onFromChange("05/05/2026")
            api.statementResult = ApiResult.Success(FakeAccountApi.statement.copy(page = 0))
            viewModel.previousPage()
            assertEquals(StatementCall("2026-01-01", null, 0, 20), api.statementCalls.last())
        }

    @Test
    fun thereIsNoPageAfterTheLastNorBeforeTheFirst() =
        runTest {
            api.statementResult = ApiResult.Success(FakeAccountApi.statement.copy(page = 2))
            viewModel.refresh()
            val calls = api.statementCalls.size

            viewModel.nextPage()
            assertFalse(viewModel.state.value.hasNext)

            api.statementResult = ApiResult.Success(FakeAccountApi.statement.copy(page = 0))
            viewModel.previousPage()
            viewModel.previousPage()
            viewModel.previousPage()

            assertEquals(calls + 1, api.statementCalls.size)
        }

    @Test
    fun applyingAFilterAlwaysStartsAtTheFirstPage() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.Success(FakeAccountApi.statement.copy(page = 1))
            viewModel.nextPage()

            viewModel.onToChange("01/12/2026")
            viewModel.applyFilter()

            assertEquals(StatementCall(null, "2026-12-01", 0, 20), api.statementCalls.last())
        }

    @Test
    fun clearingTheFilterReturnsToTheDefaultPeriod() =
        runTest {
            viewModel.onFromChange("01/01/2026")
            viewModel.onToChange("01/02/2026")
            viewModel.applyFilter()

            viewModel.clearFilter()

            assertEquals(StatementCall(null, null, 0, 20), api.statementCalls.last())
            val state = viewModel.state.value
            assertEquals("", state.fromInput)
            assertEquals("", state.toInput)
            assertEquals("Últimos 90 dias", state.periodDescription)
        }

    @Test
    fun totalOfMovementsIsFormattedInPtBr() =
        runTest {
            api.statementResult = ApiResult.Success(FakeAccountApi.statement.copy(totalItems = 1234))

            viewModel.state.test {
                assertEquals("0 movimentação(ões)", awaitItem().totalItemsDescription)

                viewModel.refresh()

                var state = awaitItem()
                while (!state.loaded) state = awaitItem()
                assertEquals("1.234 movimentação(ões)", state.totalItemsDescription)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun noMovementsIsShownAsEmpty() =
        runTest {
            api.statementResult =
                ApiResult.Success(FakeAccountApi.statement.copy(items = emptyList(), totalItems = 0, totalPages = 0))

            viewModel.refresh()

            val state = viewModel.state.value
            assertTrue(state.empty)
            assertFalse(state.hasNext)
            assertNull(state.pageDescription)
        }

    @Test
    fun networkFailureKeepsTheLastListAndShowsTheMessage() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)

            viewModel.nextPage()

            val state = viewModel.state.value
            assertEquals(UiMessages.NETWORK_FAILURE, state.error)
            assertEquals(4, state.items.size)
            assertEquals(0, state.page)
        }

    // Modo somente leitura (specs/002-ios-app data-model.md §2.2 "Páginas do extrato", §2.3; US5).

    @Test
    fun everyPageIsStoredUnderItsPeriodAndNumber() =
        runTest {
            viewModel.setPeriod("2026-01-01", null)
            api.statementResult = ApiResult.Success(secondPage)

            viewModel.appendNextPage()

            assertEquals(
                FakeAccountApi.statement,
                clock.cache
                    .statement("2026-01-01", null, 0)
                    .get()
                    ?.value,
            )
            assertEquals(
                secondPage,
                clock.cache
                    .statement("2026-01-01", null, 1)
                    .get()
                    ?.value,
            )
            assertNull(clock.cache.statement(null, null, 0).get())
            assertEquals(Freshness.Fresh, viewModel.state.value.freshness)
        }

    @Test
    fun offlineWhileScrollingKeepsThePagesShownAndTheNextOneWaitsForTheNetwork() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)

            viewModel.appendNextPage()

            val state = viewModel.state.value
            assertEquals(4, state.items.size)
            assertEquals(0, state.page)
            assertTrue(state.nextPageUnavailable)
            assertEquals(Freshness.Stale(FETCHED_AT, StaleCause.OFFLINE), state.freshness)
            assertEquals("Próxima página indisponível até a rede voltar.", UiMessages.NEXT_PAGE_UNAVAILABLE)
        }

    @Test
    fun whenTheNetworkReturnsTheNextPageIsAvailableAgain() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)
            viewModel.appendNextPage()
            api.statementResult = ApiResult.Success(secondPage)

            viewModel.appendNextPage()

            val state = viewModel.state.value
            assertFalse(state.nextPageUnavailable)
            assertEquals(Freshness.Fresh, state.freshness)
            assertEquals(listOf("e5", "e4", "e2", "e1", "e0"), state.items.map { it.id })
        }

    @Test
    fun refreshOfflineKeepsTheListMarkedStale() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)

            viewModel.refresh()

            assertEquals(4, viewModel.state.value.items.size)
            assertEquals(
                Freshness.Stale(FETCHED_AT, StaleCause.PLATFORM_UNAVAILABLE),
                viewModel.state.value.freshness,
            )
        }

    @Test
    fun aNewPeriodWithoutCacheIsUnavailable() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)

            viewModel.setPeriod("2026-11-01", "2026-11-30")

            val state = viewModel.state.value
            assertEquals(Freshness.Unavailable(StaleCause.OFFLINE), state.freshness)
            assertEquals(StatementPeriodFilter("2026-11-01", "2026-11-30"), state.applied)
            assertTrue(state.items.isEmpty())
            assertFalse(state.loaded)
        }

    @Test
    fun aPeriodSeenBeforeComesFromTheCacheWhenOffline() =
        runTest {
            viewModel.setPeriod("2026-11-01", "2026-11-30")
            viewModel.clearFilter()
            api.statementResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)

            viewModel.setPeriod("2026-11-01", "2026-11-30")

            val state = viewModel.state.value
            assertEquals(StatementPeriodFilter("2026-11-01", "2026-11-30"), state.applied)
            assertEquals(4, state.items.size)
            assertEquals(Freshness.Stale(FETCHED_AT, StaleCause.OFFLINE), state.freshness)
        }

    @Test
    fun aNewViewModelStartsWithTheCachedFirstPageOfTheDefaultPeriod() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.Success(secondPage)
            viewModel.appendNextPage()

            val again = StatementViewModel(api, clock.cache)

            // Só a primeira página: a web, que troca de página, continua começando pela primeira.
            val state = again.state.value
            assertTrue(state.loaded)
            assertEquals(listOf("e5", "e4", "e2", "e1"), state.items.map { it.id })
            assertEquals(0, state.page)
            assertEquals(3, state.totalPages)
        }

    @Test
    fun offlineTheNextPageAlreadyReadComesFromTheCache() =
        runTest {
            viewModel.refresh()
            api.statementResult = ApiResult.Success(secondPage)
            viewModel.appendNextPage()
            api.statementResult = ApiResult.Success(FakeAccountApi.statement)
            viewModel.refreshFromStart()
            api.statementResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)

            viewModel.appendNextPage()

            val state = viewModel.state.value
            assertEquals(listOf("e5", "e4", "e2", "e1", "e0"), state.items.map { it.id })
            assertFalse(state.nextPageUnavailable)
            assertEquals(Freshness.Stale(FETCHED_AT, StaleCause.OFFLINE), state.freshness)
        }

    @Test
    fun anApiRefusalNeverStoresAPage() =
        runTest {
            api.statementResult = apiError(ErrorCode.INVALID_PERIOD)

            viewModel.refresh()

            assertNull(clock.cache.statement(null, null, 0).get())
            assertEquals(Freshness.Fresh, viewModel.state.value.freshness)
        }

    private val secondPage =
        FakeAccountApi.statement.copy(items = listOf(FakeAccountApi.depositEntry.copy(id = "e0")), page = 1)
}
