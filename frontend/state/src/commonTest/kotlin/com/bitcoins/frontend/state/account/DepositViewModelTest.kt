package com.bitcoins.frontend.state.account

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.identity.apiError
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.AmountRequest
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
class DepositViewModelTest {
    private val api = FakeAccountApi()
    private var generatedKeys = 0
    private lateinit var viewModel: DepositViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = DepositViewModel(api) { "chave-${generatedKeys++}" }
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun successShowsTheConfirmationFormattedAndClearsTheField() =
        runTest {
            viewModel.onAmountChange("1000.00")

            viewModel.submit()

            assertEquals(listOf(AmountRequest("1000.00")), api.depositRequests)
            val state = viewModel.state.value
            assertEquals(
                DepositConfirmation(amount = "R$ 1.000,00", balance = "R$ 2.234,56", occurredAt = "07/12/2026 14:30"),
                state.confirmation,
            )
            assertEquals("", state.amount)
            assertNull(state.error)
            assertNull(state.amountError)
        }

    @Test
    fun invalidAmountIsShownWithoutCallingTheApi() =
        runTest {
            val cases =
                mapOf(
                    "" to FieldErrorCode.REQUIRED,
                    "10,50" to FieldErrorCode.INVALID_AMOUNT_FORMAT,
                    "0" to FieldErrorCode.AMOUNT_NOT_POSITIVE,
                    "-1" to FieldErrorCode.AMOUNT_NOT_POSITIVE,
                    "10.001" to FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS,
                    "10000000.01" to FieldErrorCode.AMOUNT_ABOVE_LIMIT,
                )
            cases.forEach { (amount, code) ->
                viewModel.onAmountChange(amount)
                viewModel.submit()
                assertEquals(code.message, viewModel.state.value.amountError, "valor: $amount")
            }
            assertEquals(emptyList(), api.depositRequests)
        }

    @Test
    fun typingClearsTheErrorsAndThePreviousConfirmation() =
        runTest {
            viewModel.onAmountChange("100")
            viewModel.submit()
            viewModel.onAmountChange("0")
            viewModel.submit()

            viewModel.onAmountChange("5")

            val state = viewModel.state.value
            assertNull(state.amountError)
            assertNull(state.confirmation)
        }

    @Test
    fun validationFailedFromTheApiIsShownOnTheField() =
        runTest {
            api.depositResult = apiError(ErrorCode.VALIDATION_FAILED, "amount" to FieldErrorCode.AMOUNT_ABOVE_LIMIT)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertEquals(FieldErrorCode.AMOUNT_ABOVE_LIMIT.message, viewModel.state.value.amountError)
            assertNull(viewModel.state.value.error)
            assertEquals("100", viewModel.state.value.amount)
        }

    @Test
    fun operationInProgressShowsTheMessageAndKeepsTheAmountToRetry() =
        runTest {
            api.depositResult = apiError(ErrorCode.OPERATION_IN_PROGRESS)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertEquals(ErrorCode.OPERATION_IN_PROGRESS.message, viewModel.state.value.error)
            assertEquals("100", viewModel.state.value.amount)
            assertNull(viewModel.state.value.confirmation)
        }

    @Test
    fun withoutAResponseTheCustomerCanRetrySafely() =
        runTest {
            // A resposta pode ter se perdido depois de o depósito ser gravado: a repetição usa a mesma
            // chave e não deposita duas vezes (FR-055).
            listOf(ApiResult.NetworkFailure, ApiResult.UnexpectedResponse(502)).forEach { failure ->
                viewModel.onAmountChange("100")
                api.depositResult = failure

                viewModel.submit()

                assertEquals(DepositViewModel.UNCONFIRMED, viewModel.state.value.error)
                assertEquals("100", viewModel.state.value.amount)
            }
        }

    // Chave de idempotência (FR-055)

    @Test
    fun eachNewDepositSendsANewKey() =
        runTest {
            viewModel.onAmountChange("100")
            viewModel.submit()
            viewModel.onAmountChange("100")
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1"), api.depositKeys)
        }

    @Test
    fun withoutAConclusiveAnswerTheRetryReusesTheKey() =
        runTest {
            val inconclusive =
                listOf(
                    ApiResult.NetworkFailure,
                    ApiResult.UnexpectedResponse(502),
                    apiError(ErrorCode.OPERATION_IN_PROGRESS),
                )
            inconclusive.forEach { failure ->
                api.depositKeys.clear()
                viewModel.onAmountChange("100")
                api.depositResult = failure
                viewModel.submit()

                api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
                viewModel.submit()

                assertEquals(2, api.depositKeys.size, "$failure")
                assertEquals(api.depositKeys[0], api.depositKeys[1], "$failure")
            }
        }

    @Test
    fun aRefusalOrAChangedAmountDiscardsTheKey() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)
            viewModel.submit()
            viewModel.submit()

            api.depositResult = ApiResult.NetworkFailure
            viewModel.submit()
            viewModel.onAmountChange("150")
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-2", "chave-3"), api.depositKeys)
        }

    @Test
    fun aSecondSubmitWhileSendingIsIgnored() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            api.gate = gate
            viewModel.onAmountChange("100")

            viewModel.submit()
            assertTrue(viewModel.state.value.submitting)
            viewModel.submit()
            gate.complete(Unit)

            assertEquals(1, api.depositRequests.size)
            assertEquals(false, viewModel.state.value.submitting)
        }
}
