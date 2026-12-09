package com.bitcoins.frontend.state.identity

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.RegisterCustomerRequest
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
class RegisterViewModelTest {
    private val api = FakeIdentityApi()
    private lateinit var viewModel: RegisterViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = RegisterViewModel(api)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun fill(
        name: String = "Ana Souza",
        email: String = "ana@exemplo.com",
        password: String = "senha-segura",
    ) {
        viewModel.onNameChange(name)
        viewModel.onEmailChange(email)
        viewModel.onPasswordChange(password)
    }

    @Test
    fun invalidFieldsShowTheCauseByFieldWithoutCallingTheApi() =
        runTest {
            fill(name = "  ", email = "ana@", password = "1234567")

            viewModel.submit()

            val state = viewModel.state.value
            assertEquals(FieldErrorCode.REQUIRED.message, state.nameError)
            assertEquals(FieldErrorCode.INVALID_EMAIL.message, state.emailError)
            assertEquals(FieldErrorCode.PASSWORD_TOO_SHORT.message, state.passwordError)
            assertEquals(emptyList(), api.registerRequests)
        }

    @Test
    fun editingAFieldClearsItsError() =
        runTest {
            fill(name = "")
            viewModel.submit()

            viewModel.onNameChange("Ana")

            assertNull(viewModel.state.value.nameError)
        }

    @Test
    fun successSendsTheTypedDataAndMarksTheAccountAsRegistered() =
        runTest {
            fill()

            viewModel.submit()

            assertEquals(
                listOf(RegisterCustomerRequest("Ana Souza", "ana@exemplo.com", "senha-segura")),
                api.registerRequests,
            )
            val state = viewModel.state.value
            assertTrue(state.registered)
            assertFalse(state.submitting)
            assertEquals("", state.password)
        }

    @Test
    fun submittingIsShownWhileWaitingAndRepeatedClicksAreIgnored() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            api.gate = gate
            fill()

            viewModel.submit()
            viewModel.submit()

            assertTrue(viewModel.state.value.submitting)
            assertEquals(1, api.registerRequests.size)
            gate.complete(Unit)
            assertFalse(viewModel.state.value.submitting)
        }

    @Test
    fun emailInUseIsShownOnTheEmailField() =
        runTest {
            api.registerResult = apiError(ErrorCode.EMAIL_ALREADY_REGISTERED)
            fill()

            viewModel.submit()

            val state = viewModel.state.value
            assertEquals("Este email já está em uso.", state.emailError)
            assertFalse(state.registered)
            assertNull(state.error)
        }

    @Test
    fun validationFailedFromTheApiIsShownByField() =
        runTest {
            api.registerResult = apiError(ErrorCode.VALIDATION_FAILED, "name" to FieldErrorCode.TOO_LONG)
            fill()

            viewModel.submit()

            assertEquals(FieldErrorCode.TOO_LONG.message, viewModel.state.value.nameError)
            assertNull(viewModel.state.value.error)
        }

    @Test
    fun otherApiErrorsShowTheApiMessage() =
        runTest {
            api.registerResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)
            fill()

            viewModel.submit()

            assertEquals(ErrorCode.SERVICE_UNAVAILABLE.message, viewModel.state.value.error)
        }

    @Test
    fun internalErrorShowsTheRequestIdToReportToSupport() =
        runTest {
            api.registerResult = apiError(ErrorCode.INTERNAL_ERROR)
            fill()

            viewModel.submit()

            assertEquals(
                "Erro inesperado. Informe o código da requisição ao suporte. Código da requisição: req-1",
                viewModel.state.value.error,
            )
        }

    @Test
    fun aCodeTheRouteDoesNotReturnIsAnUnexpectedResponse() =
        runTest {
            api.registerResult = apiError(ErrorCode.INVALID_CREDENTIALS)
            fill()

            viewModel.submit()

            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)
        }

    @Test
    fun networkFailureShowsAConnectionMessage() =
        runTest {
            api.registerResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            fill()

            viewModel.submit()

            assertEquals(UiMessages.NETWORK_FAILURE, viewModel.state.value.error)
            assertFalse(viewModel.state.value.submitting)
        }

    @Test
    fun stateNeverExposesThePasswordInToString() {
        fill(password = "senha-segura")

        assertFalse("senha-segura" in viewModel.state.value.toString())
    }
}
