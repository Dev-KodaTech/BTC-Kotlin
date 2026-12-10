package com.bitcoins.frontend.state.account

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.OperationOutcome
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.TestCache
import com.bitcoins.frontend.state.identity.MemorySessionStorage
import com.bitcoins.frontend.state.identity.apiError
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.AmountRequest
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DepositViewModelTest {
    private val api = FakeAccountApi()
    private var generatedKeys = 0
    private val storage = MemorySessionStorage()
    private var customer: String? = "ana@exemplo.com"
    private val pending = PendingRequests(storage, { customer }) { "chave-${generatedKeys++}" }
    private val clock = TestCache()
    private lateinit var viewModel: DepositViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = DepositViewModel(api, pending, clock.cache)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshShowsTheBalanceFormatted() =
        runTest {
            viewModel.refresh()

            assertEquals("R$ 1.234,56", viewModel.state.value.balance)
            assertNull(viewModel.state.value.loadError)
        }

    @Test
    fun refreshFailureKeepsTheScreenUsableAndExplains() =
        runTest {
            api.balanceResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)

            viewModel.refresh()

            assertNull(viewModel.state.value.balance)
            assertEquals(
                UiMessages.transportFailure(ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)),
                viewModel.state.value.loadError,
            )
        }

    @Test
    fun successReplacesTheBalanceWithTheOneFromTheResponse() =
        runTest {
            viewModel.refresh()
            viewModel.onAmountChange("1.000,00")

            viewModel.submit()

            assertEquals("R$ 2.234,56", viewModel.state.value.balance)
        }

    @Test
    fun successShowsTheConfirmationFormattedAndClearsTheField() =
        runTest {
            viewModel.onAmountChange("1.000,00")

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
                    "" to FieldErrorCode.REQUIRED.message,
                    "10.50" to BrInput.INVALID_AMOUNT_FORMAT,
                    "0" to FieldErrorCode.AMOUNT_NOT_POSITIVE.message,
                    "-1" to FieldErrorCode.AMOUNT_NOT_POSITIVE.message,
                    "10,001" to FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS.message,
                    "10.000.000,01" to FieldErrorCode.AMOUNT_ABOVE_LIMIT.message,
                )
            cases.forEach { (amount, message) ->
                viewModel.onAmountChange(amount)
                viewModel.submit()
                assertEquals(message, viewModel.state.value.amountError, "valor: $amount")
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
    fun amountTypedInBrazilianFormatIsSentInTheNeutralFormat() =
        runTest {
            listOf("1234,56", "1.234,56").forEach { typed ->
                viewModel.onAmountChange(typed)
                viewModel.submit()
            }

            assertEquals(listOf(AmountRequest("1234.56"), AmountRequest("1234.56")), api.depositRequests)
        }

    @Test
    fun formatErrorFromTheApiIsShownWithTheScreenFormat() =
        runTest {
            api.depositResult = apiError(ErrorCode.VALIDATION_FAILED, "amount" to FieldErrorCode.INVALID_AMOUNT_FORMAT)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertEquals(BrInput.INVALID_AMOUNT_FORMAT, viewModel.state.value.amountError)
        }

    @Test
    fun validationFailedOnTheIdempotencyKeyShowsTheFieldMessage() =
        runTest {
            api.depositResult =
                apiError(ErrorCode.VALIDATION_FAILED, "Idempotency-Key" to FieldErrorCode.INVALID_IDEMPOTENCY_KEY)
            viewModel.onAmountChange("100")

            viewModel.submit()

            val state = viewModel.state.value
            assertNull(state.amountError)
            val reason = FieldErrorCode.INVALID_IDEMPOTENCY_KEY.message
            assertEquals("${ErrorCode.VALIDATION_FAILED.message} Idempotency-Key: $reason", state.error)
        }

    @Test
    fun eachContractErrorOfTheRouteShowsItsMessage() =
        runTest {
            listOf(
                ErrorCode.IDEMPOTENCY_KEY_REUSED,
                ErrorCode.SERVICE_UNAVAILABLE,
                ErrorCode.UNAUTHENTICATED,
            ).forEach { code ->
                api.depositResult = apiError(code)
                viewModel.onAmountChange("100")
                viewModel.submit()
                assertEquals(code.message, viewModel.state.value.error, "$code")
            }
        }

    @Test
    fun aCodeTheRouteDoesNotReturnIsAnUnexpectedResponse() =
        runTest {
            api.depositResult = apiError(ErrorCode.INSUFFICIENT_BALANCE)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)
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
            listOf(
                ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                ApiResult.UnexpectedResponse(502),
            ).forEach { failure ->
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
                    ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                    ApiResult.UnexpectedResponse(502),
                    apiError(ErrorCode.OPERATION_IN_PROGRESS),
                    apiError(ErrorCode.SERVICE_UNAVAILABLE),
                    apiError(ErrorCode.INTERNAL_ERROR),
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
    fun aRefusalDiscardsTheKeyAndAnotherAmountGetsItsOwn() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = apiError(ErrorCode.IDEMPOTENCY_KEY_REUSED)
            viewModel.submit()
            viewModel.submit()

            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()
            viewModel.onAmountChange("150")
            viewModel.submit()
            viewModel.onAmountChange("100")
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-2", "chave-3", "chave-2"), api.depositKeys)
        }

    @Test
    fun anotherAmountDoesNotOverwriteThePendingKey() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()

            viewModel.onAmountChange("200")
            api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
            viewModel.submit()

            viewModel.onAmountChange("100")
            viewModel.submit()
            // Concluído com sucesso, o próximo depósito do mesmo valor é um pedido novo.
            viewModel.onAmountChange("100")
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-0", "chave-2"), api.depositKeys)
        }

    @Test
    fun internalErrorShowsTheRequestIdAndKeepsTheKey() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = apiError(ErrorCode.INTERNAL_ERROR)

            viewModel.submit()

            assertEquals(
                "Erro inesperado. Informe o código da requisição ao suporte. Código da requisição: req-1",
                viewModel.state.value.error,
            )
            viewModel.submit()
            assertEquals(listOf("chave-0", "chave-0"), api.depositKeys)
        }

    @Test
    fun erasingAndRetypingTheSameAmountKeepsThePendingKey() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()

            viewModel.onAmountChange("")
            viewModel.onAmountChange("100,00")
            api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-0"), api.depositKeys)
        }

    @Test
    fun thePendingKeySurvivesLeavingTheScreenOrReloadingThePage() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()

            // Nova tela (voltar ao início, recarregar a página): outro ViewModel, o mesmo armazenamento da sessão.
            val again =
                DepositViewModel(
                    api,
                    PendingRequests(storage, { customer }) { "chave-${generatedKeys++}" },
                    clock.cache,
                )
            again.onAmountChange("100")
            api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
            again.submit()
            val afterSuccess =
                DepositViewModel(
                    api,
                    PendingRequests(storage, { customer }) { "chave-${generatedKeys++}" },
                    clock.cache,
                )
            afterSuccess.onAmountChange("100")
            afterSuccess.submit()

            assertEquals(listOf("chave-0", "chave-0", "chave-1"), api.depositKeys)
        }

    @Test
    fun anotherCustomerInTheSameTabDoesNotTakeThePendingKey() =
        runTest {
            // O depósito de R$ 100,00 de Ana fica sem resposta conclusiva; Ana sai e Bruno entra na mesma aba
            // e deposita R$ 100,00 com chave própria. Ao entrar de novo, Ana repete o pedido com a chave
            // original, e a operação não é feita duas vezes (FR-055).
            viewModel.onAmountChange("100")
            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()

            customer = "bruno@exemplo.com"
            val bruno = DepositViewModel(api, pending, clock.cache)
            bruno.onAmountChange("100")
            api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
            bruno.submit()

            customer = "ana@exemplo.com"
            val ana = DepositViewModel(api, pending, clock.cache)
            ana.onAmountChange("100")
            ana.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-0"), api.depositKeys)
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

    // Resultado do envio para a tela de operação (specs/002-ios-app/data-model.md §5; FR-025, FR-026)

    @Test
    fun anInconclusiveAnswerLeavesTheDepositUnconfirmedAndTheRetrySendsTheSameKeyAndAmount() =
        runTest {
            inconclusiveResults().forEach { failure ->
                api.depositKeys.clear()
                api.depositRequests.clear()
                viewModel.onAmountChange("1.000,00")
                api.depositResult = failure
                viewModel.submit()

                assertEquals(OperationOutcome.UNCONFIRMED, viewModel.state.value.outcome, "$failure")
                assertEquals("1.000,00", viewModel.state.value.amount, "$failure")

                viewModel.submit()

                assertEquals(OperationOutcome.UNCONFIRMED, viewModel.state.value.outcome, "$failure")
                assertEquals(listOf(AmountRequest("1000.00"), AmountRequest("1000.00")), api.depositRequests)
                assertEquals(api.depositKeys[0], api.depositKeys[1], "$failure")

                api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
                viewModel.submit()
                assertEquals(OperationOutcome.CONFIRMED, viewModel.state.value.outcome, "$failure")
            }
        }

    @Test
    fun afterAConclusiveAnswerTheSameAmountIsANewIntentWithANewKey() =
        runTest {
            viewModel.onAmountChange("100")
            viewModel.submit()
            assertEquals(OperationOutcome.CONFIRMED, viewModel.state.value.outcome)

            viewModel.onAmountChange("100")
            api.depositResult = apiError(ErrorCode.IDEMPOTENCY_KEY_REUSED)
            viewModel.submit()
            assertEquals(OperationOutcome.REFUSED, viewModel.state.value.outcome)

            viewModel.onAmountChange("100")
            api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-2"), api.depositKeys)
        }

    /** "Sair" no aviso de operação não confirmada abandona o pedido: o mesmo valor depois é outra intenção (FR-025). */
    @Test
    fun abandoningAnUnconfirmedRequestMakesTheSameAmountANewIntentWithANewKey() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()
            assertEquals(OperationOutcome.UNCONFIRMED, viewModel.state.value.outcome)

            viewModel.abandon()
            viewModel.onAmountChange("100")
            api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1"), api.depositKeys)
        }

    /**
     * Sair da tela abandona todo pedido dela ainda sem resposta conclusiva, não só o mostrado: o
     * pedido pendente só existe enquanto o cliente permanece na tela da operação (FR-025; T122).
     */
    @Test
    fun abandoningDiscardsEveryRequestOfThisScreenLeftWithoutAnswer() =
        runTest {
            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.onAmountChange("100")
            viewModel.submit()
            viewModel.onAmountChange("200")
            viewModel.submit()

            viewModel.abandon()
            api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
            viewModel.onAmountChange("100")
            viewModel.submit()
            viewModel.onAmountChange("200")
            viewModel.submit()

            assertEquals(listOf("chave-0", "chave-1", "chave-2", "chave-3"), api.depositKeys)
        }

    /** Editar o valor depois da resposta inconclusiva não encerra o pedido: ele continua pendente (T122). */
    @Test
    fun editingTheAmountAfterAnUnconfirmedRequestKeepsItPendingUntilAbandoned() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()
            assertTrue(viewModel.state.value.pendingRequest)

            viewModel.onAmountChange("150")
            assertNull(viewModel.state.value.outcome)
            assertTrue(viewModel.state.value.pendingRequest)

            viewModel.abandon()
            assertFalse(viewModel.state.value.pendingRequest)
            // Outra tela, depois: o mesmo valor é outra intenção, com chave nova.
            val next = DepositViewModel(api, pending, clock.cache)
            next.onAmountChange("100")
            api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
            next.submit()

            assertEquals(listOf("chave-0", "chave-1"), api.depositKeys)
        }

    /** A resposta conclusiva da repetição encerra o pedido; a de outro valor, não (T122). */
    @Test
    fun onlyAConclusiveAnswerToTheSameRequestEndsItsPendingState() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()

            api.depositResult = ApiResult.Success(FakeAccountApi.deposit)
            viewModel.onAmountChange("200")
            viewModel.submit()
            assertTrue(viewModel.state.value.pendingRequest)

            viewModel.onAmountChange("100")
            viewModel.submit()
            assertFalse(viewModel.state.value.pendingRequest)
        }

    @Test
    fun anExpiredSessionDuringTheSubmissionIsReportedAsSuch() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = apiError(ErrorCode.UNAUTHENTICATED)

            viewModel.submit()

            assertEquals(OperationOutcome.SESSION_EXPIRED, viewModel.state.value.outcome)
            assertEquals("100", viewModel.state.value.amount)
        }

    @Test
    fun typingOrSubmittingAgainClearsThePreviousOutcome() =
        runTest {
            viewModel.onAmountChange("100")
            api.depositResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)
            viewModel.submit()

            viewModel.onAmountChange("150")
            assertNull(viewModel.state.value.outcome)

            val gate = CompletableDeferred<Unit>()
            api.gate = gate
            viewModel.submit()
            assertNull(viewModel.state.value.outcome)
            gate.complete(Unit)
        }

    private fun inconclusiveResults() =
        listOf(
            ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
            ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE),
            ApiResult.UnexpectedResponse(502),
            apiError(ErrorCode.OPERATION_IN_PROGRESS),
            apiError(ErrorCode.SERVICE_UNAVAILABLE),
            apiError(ErrorCode.INTERNAL_ERROR),
        )

    // Cópia local para leitura (specs/002-ios-app data-model.md §2.2; US5).

    @Test
    fun theBalanceReadIsStoredForReadOnlyMode() =
        runTest {
            viewModel.refresh()

            assertEquals(
                BalanceResponse("1234.56"),
                clock.cache.balance
                    .get()
                    ?.value,
            )
        }

    @Test
    fun aConfirmedDepositStoresTheNewBalance() =
        runTest {
            viewModel.onAmountChange("1000")

            viewModel.submit()

            assertEquals(
                BalanceResponse(FakeAccountApi.deposit.balance),
                clock.cache.balance
                    .get()
                    ?.value,
            )
        }

    @Test
    fun theDepositNeverReadsTheCache() =
        runTest {
            clock.cache.balance.put(BalanceResponse("9999.00"))
            val fresh = DepositViewModel(api, pending, clock.cache)
            assertNull(fresh.state.value.balance)
            api.depositResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)
            fresh.onAmountChange("100")

            fresh.submit()

            // Sem resposta da API, o depósito fica "não confirmado"; nada vem do cache.
            assertEquals(OperationOutcome.UNCONFIRMED, fresh.state.value.outcome)
            assertEquals(DepositViewModel.UNCONFIRMED, fresh.state.value.error)
            assertNull(fresh.state.value.confirmation)
            assertNull(fresh.state.value.balance)
            assertEquals(
                BalanceResponse("9999.00"),
                clock.cache.balance
                    .get()
                    ?.value,
            )
        }

    @Test
    fun aRefusedDepositStoresNothing() =
        runTest {
            api.depositResult = apiError(ErrorCode.OPERATION_IN_PROGRESS)
            viewModel.onAmountChange("100")

            viewModel.submit()

            assertNull(clock.cache.balance.get())
        }
}
