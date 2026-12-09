package com.bitcoins.frontend.state.identity

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.session.SessionState
import com.bitcoins.frontend.state.session.SessionStore
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.LoginRequest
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
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    private val api = FakeIdentityApi()
    private val sessionStore = SessionStore(MemorySessionStorage()) { Instant.parse("2026-12-07T17:30:00Z") }
    private lateinit var viewModel: LoginViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = LoginViewModel(api, sessionStore)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun fill(
        email: String = "ana@exemplo.com",
        password: String = "senha-segura",
    ) {
        viewModel.onEmailChange(email)
        viewModel.onPasswordChange(password)
    }

    @Test
    fun successStartsTheSessionWithTheTokenAndExpiration() =
        runTest {
            fill()

            viewModel.submit()

            assertEquals(listOf(LoginRequest("ana@exemplo.com", "senha-segura")), api.loginRequests)
            assertEquals(
                SessionState.Active("jwt", Instant.parse("2026-12-07T19:30:00Z"), "Ana Souza", "ana@exemplo.com"),
                sessionStore.state.value,
            )
            assertNull(viewModel.state.value.error)
        }

    @Test
    fun theSessionIdentifiesTheCustomerByTheEmailSentInTheLogin() =
        runTest {
            // O email identifica o cliente nas chaves de idempotência pendentes (FR-055).
            fill(email = " Ana@Exemplo.com ")

            viewModel.submit()
            viewModel.onEmailChange("outro@exemplo.com")

            assertEquals("ana@exemplo.com", sessionStore.customerEmail())
        }

    @Test
    fun missingOrMalformedFieldsAreShownWithoutCallingTheApi() =
        runTest {
            fill(email = "ana@", password = "")

            viewModel.submit()

            assertEquals(FieldErrorCode.INVALID_EMAIL.message, viewModel.state.value.emailError)
            assertEquals(FieldErrorCode.REQUIRED.message, viewModel.state.value.passwordError)
            assertEquals(emptyList(), api.loginRequests)
        }

    @Test
    fun invalidCredentialsIsAnErrorOfThisScreenAndKeepsTheSessionClosed() =
        runTest {
            api.loginResult = apiError(ErrorCode.INVALID_CREDENTIALS)
            fill()

            viewModel.submit()

            assertEquals("Email ou senha inválidos.", viewModel.state.value.error)
            assertEquals("", viewModel.state.value.password)
            assertEquals(SessionState.Anonymous, sessionStore.state.value)
        }

    @Test
    fun temporaryBlockShowsTheBlockMessage() =
        runTest {
            api.loginResult = apiError(ErrorCode.LOGIN_TEMPORARILY_BLOCKED)
            fill()

            viewModel.submit()

            assertEquals(ErrorCode.LOGIN_TEMPORARILY_BLOCKED.message, viewModel.state.value.error)
            assertEquals(SessionState.Anonymous, sessionStore.state.value)
        }

    @Test
    fun internalErrorShowsTheRequestIdToReportToSupport() =
        runTest {
            api.loginResult = apiError(ErrorCode.INTERNAL_ERROR)
            fill()

            viewModel.submit()

            assertEquals(
                "Erro inesperado. Informe o código da requisição ao suporte. Código da requisição: req-1",
                viewModel.state.value.error,
            )
        }

    @Test
    fun serviceUnavailableShowsTheApiMessage() =
        runTest {
            api.loginResult = apiError(ErrorCode.SERVICE_UNAVAILABLE)
            fill()

            viewModel.submit()

            assertEquals(ErrorCode.SERVICE_UNAVAILABLE.message, viewModel.state.value.error)
        }

    @Test
    fun aCodeTheRouteDoesNotReturnIsAnUnexpectedResponse() =
        runTest {
            api.loginResult = apiError(ErrorCode.UNAUTHENTICATED)
            fill()

            viewModel.submit()

            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)
            assertEquals(SessionState.Anonymous, sessionStore.state.value)
        }

    @Test
    fun validationFailedFromTheApiIsShownByField() =
        runTest {
            api.loginResult = apiError(ErrorCode.VALIDATION_FAILED, "email" to FieldErrorCode.INVALID_EMAIL)
            fill()

            viewModel.submit()

            assertEquals(FieldErrorCode.INVALID_EMAIL.message, viewModel.state.value.emailError)
            assertNull(viewModel.state.value.error)
        }

    @Test
    fun responseWithUnreadableExpirationDoesNotStartTheSession() =
        runTest {
            api.loginResult = ApiResult.Success(FakeIdentityApi.login.copy(expiresAt = "amanhã"))
            fill()

            viewModel.submit()

            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)
            assertEquals(SessionState.Anonymous, sessionStore.state.value)
        }

    @Test
    fun unexpectedResponseAndNetworkFailureShowTransportMessages() =
        runTest {
            api.loginResult = ApiResult.UnexpectedResponse(502)
            fill()
            viewModel.submit()
            assertEquals(UiMessages.UNEXPECTED_RESPONSE, viewModel.state.value.error)

            api.loginResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()
            assertEquals(UiMessages.NETWORK_FAILURE, viewModel.state.value.error)
        }

    @Test
    fun theCauseOfTheNetworkFailureIsShown() =
        runTest {
            // FR-024: "sem rede no aparelho" × "plataforma indisponível", também no login.
            api.loginResult = ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE)
            fill()
            viewModel.submit()
            assertEquals("Sem rede no aparelho.", viewModel.state.value.error)

            api.loginResult = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            viewModel.submit()
            assertEquals(UiMessages.NETWORK_FAILURE, viewModel.state.value.error)
            assertTrue(
                viewModel.state.value.error!!
                    .startsWith(UiMessages.PLATFORM_UNAVAILABLE),
            )
        }
}
