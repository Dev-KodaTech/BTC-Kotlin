package com.bitcoins.frontend.state.account

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.UiMessages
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
    private lateinit var viewModel: StatementViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = StatementViewModel(api)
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
            viewModel.onFromChange("2026-08-09")
            viewModel.onToChange("2026-12-07")

            viewModel.applyFilter()

            assertEquals(listOf(StatementCall("2026-08-09", "2026-12-07", 0, 20)), api.statementCalls)
            assertEquals("De 09/08/2026 até 07/12/2026", viewModel.state.value.periodDescription)
        }

    @Test
    fun filterWithOnlyOneDateSendsOnlyThatDate() =
        runTest {
            viewModel.onFromChange("2026-01-01")
            viewModel.applyFilter()
            assertEquals(StatementCall("2026-01-01", null, 0, 20), api.statementCalls.last())
            assertEquals("De 01/01/2026 até hoje", viewModel.state.value.periodDescription)

            viewModel.onFromChange("")
            viewModel.onToChange("2026-06-30")
            viewModel.applyFilter()
            assertEquals(StatementCall(null, "2026-06-30", 0, 20), api.statementCalls.last())
            assertEquals("Até 30/06/2026", viewModel.state.value.periodDescription)
        }

    @Test
    fun malformedDatesAreRejectedOnTheScreenWithoutCallingTheApi() =
        runTest {
            viewModel.onFromChange("07/12/2026")
            viewModel.onToChange("2026-02-30")

            viewModel.applyFilter()

            assertEquals(emptyList(), api.statementCalls)
            val state = viewModel.state.value
            assertEquals(FieldErrorCode.INVALID_DATE.message, state.fromError)
            assertEquals(FieldErrorCode.INVALID_DATE.message, state.toError)

            viewModel.onFromChange("2026-12-01")
            assertNull(viewModel.state.value.fromError)
        }

    @Test
    fun invertedPeriodIsRejectedOnTheScreenWithTheContractMessage() =
        runTest {
            viewModel.onFromChange("2026-12-31")
            viewModel.onToChange("2026-12-01")

            viewModel.applyFilter()

            assertEquals(emptyList(), api.statementCalls)
            assertEquals(ErrorCode.INVALID_PERIOD.message, viewModel.state.value.error)
        }

    @Test
    fun invalidPeriodFromTheApiIsShownAndKeepsTheCurrentList() =
        runTest {
            viewModel.refresh()
            api.statementResult = apiError(ErrorCode.INVALID_PERIOD)
            viewModel.onFromChange("2026-12-08")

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
            assertEquals(FieldErrorCode.INVALID_DATE.message, state.fromError)
            assertEquals(FieldErrorCode.INVALID_DATE.message, state.toError)
        }

    @Test
    fun pagesMoveForwardAndBackKeepingTheAppliedPeriod() =
        runTest {
            viewModel.onFromChange("2026-01-01")
            viewModel.applyFilter()
            assertFalse(viewModel.state.value.hasPrevious)
            assertTrue(viewModel.state.value.hasNext)

            api.statementResult = ApiResult.Success(FakeAccountApi.statement.copy(page = 1))
            viewModel.nextPage()
            assertEquals(StatementCall("2026-01-01", null, 1, 20), api.statementCalls.last())
            assertEquals("Página 2 de 3", viewModel.state.value.pageDescription)
            assertTrue(viewModel.state.value.hasPrevious)

            // O texto do campo mudou, mas o filtro só vale depois de aplicado.
            viewModel.onFromChange("2026-05-05")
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

            viewModel.onToChange("2026-12-01")
            viewModel.applyFilter()

            assertEquals(StatementCall(null, "2026-12-01", 0, 20), api.statementCalls.last())
        }

    @Test
    fun clearingTheFilterReturnsToTheDefaultPeriod() =
        runTest {
            viewModel.onFromChange("2026-01-01")
            viewModel.onToChange("2026-02-01")
            viewModel.applyFilter()

            viewModel.clearFilter()

            assertEquals(StatementCall(null, null, 0, 20), api.statementCalls.last())
            val state = viewModel.state.value
            assertEquals("", state.fromInput)
            assertEquals("", state.toInput)
            assertEquals("Últimos 90 dias", state.periodDescription)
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
            api.statementResult = ApiResult.NetworkFailure

            viewModel.nextPage()

            val state = viewModel.state.value
            assertEquals(UiMessages.NETWORK_FAILURE, state.error)
            assertEquals(4, state.items.size)
            assertEquals(0, state.page)
        }
}
