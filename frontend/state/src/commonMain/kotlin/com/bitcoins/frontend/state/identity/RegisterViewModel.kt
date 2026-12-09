package com.bitcoins.frontend.state.identity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.IdentityApi
import com.bitcoins.frontend.state.FieldErrors
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.RegisterCustomerRequest
import com.bitcoins.shared.validation.IdentityValidation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estado da tela de cadastro. Erros por campo e geral já vêm como texto pt-BR. */
data class RegisterUiState(
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val nameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val error: String? = null,
    val submitting: Boolean = false,
    val registered: Boolean = false,
) {
    override fun toString(): String = "RegisterUiState(name=$name, email=$email, submitting=$submitting)"
}

/**
 * Cadastro (US1): valida o formato com `/shared/validation`, chama a API e expõe o resultado. A
 * unicidade do email e as demais regras são decididas pelo backend.
 */
class RegisterViewModel(
    private val api: IdentityApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(RegisterUiState())
    val state: StateFlow<RegisterUiState> = mutableState.asStateFlow()

    fun onNameChange(value: String) = mutableState.update { it.copy(name = value, nameError = null, error = null) }

    fun onEmailChange(value: String) = mutableState.update { it.copy(email = value, emailError = null, error = null) }

    fun onPasswordChange(value: String) =
        mutableState.update { it.copy(password = value, passwordError = null, error = null) }

    fun submit() {
        val current = mutableState.value
        if (current.submitting) return
        val checked =
            current.copy(
                nameError = IdentityValidation.validateName(current.name)?.message,
                emailError = IdentityValidation.validateEmail(current.email)?.message,
                passwordError = IdentityValidation.validatePassword(current.password)?.message,
                error = null,
            )
        if (checked.nameError != null || checked.emailError != null || checked.passwordError != null) {
            mutableState.value = checked
            return
        }
        mutableState.value = checked.copy(submitting = true)
        viewModelScope.launch {
            val result = api.register(RegisterCustomerRequest(current.name, current.email, current.password))
            mutableState.update { it.afterResponse(result) }
        }
    }

    private fun RegisterUiState.afterResponse(result: ApiResult<*>): RegisterUiState {
        val done = copy(submitting = false)
        return when (result) {
            is ApiResult.Success -> {
                done.copy(registered = true, password = "")
            }

            is ApiResult.ApiFailure -> {
                done.withApiError(result.error)
            }

            is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                done.copy(error = UiMessages.transportFailure(result))
            }
        }
    }

    private fun RegisterUiState.withApiError(error: ErrorResponse): RegisterUiState =
        when (error.code) {
            ErrorCode.VALIDATION_FAILED -> {
                val fields = FieldErrors.split(error, NAME, EMAIL, PASSWORD)
                copy(
                    nameError = fields.onScreen[NAME],
                    emailError = fields.onScreen[EMAIL],
                    passwordError = fields.onScreen[PASSWORD],
                    error = fields.offScreenMessage(error),
                )
            }

            // O email em uso é um problema do campo: a mensagem aparece junto dele.
            ErrorCode.EMAIL_ALREADY_REGISTERED -> {
                copy(emailError = error.message)
            }

            // Corpo ilegível, indisponibilidade ou erro interno: mensagem geral da API.
            ErrorCode.MALFORMED_REQUEST,
            ErrorCode.SERVICE_UNAVAILABLE,
            ErrorCode.INTERNAL_ERROR,
            -> {
                copy(error = UiMessages.apiMessage(error))
            }

            // Códigos que esta rota não devolve (contracts/errors.md, Erros por operação).
            ErrorCode.INVALID_PERIOD,
            ErrorCode.UNAUTHENTICATED,
            ErrorCode.INVALID_CREDENTIALS,
            ErrorCode.LOGIN_TEMPORARILY_BLOCKED,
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
        const val NAME = "name"
        const val EMAIL = "email"
        const val PASSWORD = "password"
    }
}
