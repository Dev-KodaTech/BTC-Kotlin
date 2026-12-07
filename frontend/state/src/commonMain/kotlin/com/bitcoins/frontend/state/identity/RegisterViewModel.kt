package com.bitcoins.frontend.state.identity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.IdentityApi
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

            ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                done.copy(error = UiMessages.transportFailure(result))
            }
        }
    }

    private fun RegisterUiState.withApiError(error: ErrorResponse): RegisterUiState =
        when (error.code) {
            ErrorCode.VALIDATION_FAILED -> {
                val byField = error.fields.associate { it.field to it.message }
                copy(
                    nameError = byField[NAME],
                    emailError = byField[EMAIL],
                    passwordError = byField[PASSWORD],
                    error = error.message.takeIf { byField.keys.none { key -> key in FIELDS } },
                )
            }

            // O email em uso é um problema do campo: a mensagem aparece junto dele.
            ErrorCode.EMAIL_ALREADY_REGISTERED -> {
                copy(emailError = error.message)
            }

            // Demais códigos (corpo ilegível, indisponibilidade, erro interno): mensagem geral da API.
            else -> {
                copy(error = error.message)
            }
        }

    private companion object {
        const val NAME = "name"
        const val EMAIL = "email"
        const val PASSWORD = "password"
        val FIELDS = setOf(NAME, EMAIL, PASSWORD)
    }
}
