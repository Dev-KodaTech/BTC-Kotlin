package com.bitcoins.frontend.state.identity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.IdentityApi
import com.bitcoins.frontend.state.FieldErrors
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.session.SessionStore
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.LoginRequest
import com.bitcoins.shared.contracts.LoginResponse
import com.bitcoins.shared.validation.IdentityValidation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** Estado da tela de login. */
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    val error: String? = null,
    val submitting: Boolean = false,
) {
    override fun toString(): String = "LoginUiState(email=$email, submitting=$submitting)"
}

/**
 * Login (US1): valida o formato, chama a API e, no sucesso, inicia a sessão com o token e a
 * expiração informados. A navegação para o início reage à sessão ativa.
 */
class LoginViewModel(
    private val api: IdentityApi,
    private val sessionStore: SessionStore,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = mutableState.asStateFlow()

    fun onEmailChange(value: String) = mutableState.update { it.copy(email = value, emailError = null, error = null) }

    fun onPasswordChange(value: String) =
        mutableState.update { it.copy(password = value, passwordError = null, error = null) }

    fun submit() {
        val current = mutableState.value
        if (current.submitting) return
        val checked =
            current.copy(
                emailError = IdentityValidation.validateEmail(current.email)?.message,
                passwordError = IdentityValidation.validateLoginPassword(current.password)?.message,
                error = null,
            )
        if (checked.emailError != null || checked.passwordError != null) {
            mutableState.value = checked
            return
        }
        mutableState.value = checked.copy(submitting = true)
        viewModelScope.launch {
            val result = api.login(LoginRequest(current.email, current.password))
            mutableState.update { it.afterResponse(result, current.email) }
        }
    }

    /** [email] é o do pedido enviado, que identifica o cliente da sessão iniciada. */
    private fun LoginUiState.afterResponse(
        result: ApiResult<LoginResponse>,
        email: String,
    ): LoginUiState {
        val done = copy(submitting = false)
        return when (result) {
            is ApiResult.Success -> {
                done.startSession(result.value, email)
            }

            is ApiResult.ApiFailure -> {
                done.withApiError(result.error)
            }

            is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                done.copy(error = UiMessages.transportFailure(result))
            }
        }
    }

    private fun LoginUiState.startSession(
        response: LoginResponse,
        email: String,
    ): LoginUiState {
        val expiresAt =
            Instant.parseOrNull(response.expiresAt)
                ?: return copy(error = UiMessages.UNEXPECTED_RESPONSE)
        sessionStore.start(response.accessToken, expiresAt, response.customerName, email)
        return copy(password = "")
    }

    private fun LoginUiState.withApiError(error: ErrorResponse): LoginUiState =
        when (error.code) {
            ErrorCode.VALIDATION_FAILED -> {
                val fields = FieldErrors.split(error, EMAIL, PASSWORD)
                copy(
                    emailError = fields.onScreen[EMAIL],
                    passwordError = fields.onScreen[PASSWORD],
                    error = fields.offScreenMessage(error),
                )
            }

            // Credenciais inválidas e bloqueio são erros desta tela (o 401 aqui não é sessão expirada).
            ErrorCode.INVALID_CREDENTIALS,
            ErrorCode.LOGIN_TEMPORARILY_BLOCKED,
            -> {
                copy(password = "", error = error.message)
            }

            // Indisponibilidade ou erro interno: mensagem geral da API (com o código da requisição no
            // erro interno).
            ErrorCode.SERVICE_UNAVAILABLE,
            ErrorCode.INTERNAL_ERROR,
            -> {
                copy(error = UiMessages.apiMessage(error))
            }

            // Códigos que esta rota não devolve (contracts/errors.md, Erros por operação).
            ErrorCode.MALFORMED_REQUEST,
            ErrorCode.INVALID_PERIOD,
            ErrorCode.UNAUTHENTICATED,
            ErrorCode.EMAIL_ALREADY_REGISTERED,
            ErrorCode.INSUFFICIENT_BALANCE,
            ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION,
            ErrorCode.AMOUNT_EXCEEDS_POSITION,
            ErrorCode.OPERATION_IN_PROGRESS,
            ErrorCode.IDEMPOTENCY_KEY_REUSED,
            ErrorCode.QUOTE_UNAVAILABLE,
            ErrorCode.NOT_FOUND,
            ErrorCode.METHOD_NOT_ALLOWED,
            ErrorCode.UNSUPPORTED_MEDIA_TYPE,
            -> {
                copy(error = UiMessages.UNEXPECTED_RESPONSE)
            }
        }

    private companion object {
        const val EMAIL = "email"
        const val PASSWORD = "password"
    }
}
