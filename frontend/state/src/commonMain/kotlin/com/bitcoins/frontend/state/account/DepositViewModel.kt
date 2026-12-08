package com.bitcoins.frontend.state.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.FieldErrors
import com.bitcoins.frontend.state.ScreenInput
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.formatDateTime
import com.bitcoins.frontend.state.isInconclusive
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Depósito concluído, com os valores da resposta da API já formatados em pt-BR. */
data class DepositConfirmation(
    val amount: String,
    val balance: String,
    val occurredAt: String,
)

/** Estado da tela de depósito. [amount] é o texto digitado em pt-BR (`1.234,56`), sem conversão. */
data class DepositUiState(
    val amount: String = "",
    val amountError: String? = null,
    val error: String? = null,
    val submitting: Boolean = false,
    val confirmation: DepositConfirmation? = null,
)

/**
 * Depósito (US2): converte o valor digitado em pt-BR para a representação da API e confere o formato
 * com `/shared/validation` ([BrInput]), chama a API e mostra o valor
 * depositado e o novo saldo devolvidos por ela. Nenhum cálculo de saldo é feito aqui.
 *
 * Cada intenção de depósito tem uma chave de idempotência (FR-055; plan.md, Frontend). Sem resposta
 * conclusiva (falha de rede, resposta inesperada, operação em andamento) a chave é mantida, e a
 * repetição não deposita duas vezes; sucesso, recusa ou mudança do valor a descartam.
 */
@OptIn(ExperimentalUuidApi::class)
class DepositViewModel(
    private val api: AccountApi,
    private val newKey: () -> String = { Uuid.random().toString() },
) : ViewModel() {
    private val mutableState = MutableStateFlow(DepositUiState())
    val state: StateFlow<DepositUiState> = mutableState.asStateFlow()

    /** Chave do depósito pendente de resposta conclusiva; `null` quando o próximo envio é um pedido novo. */
    private var pendingKey: String? = null

    fun onAmountChange(value: String) {
        pendingKey = null
        mutableState.update { it.copy(amount = value, amountError = null, error = null, confirmation = null) }
    }

    fun submit() {
        val current = mutableState.value
        if (current.submitting) return
        val amount =
            when (val input = BrInput.amount(current.amount)) {
                is ScreenInput.Valid -> {
                    input.neutral.orEmpty()
                }

                is ScreenInput.Invalid -> {
                    mutableState.value = current.copy(amountError = input.message, error = null, confirmation = null)
                    return
                }
            }
        mutableState.value = current.copy(submitting = true, error = null, confirmation = null)
        val key = pendingKey ?: newKey().also { pendingKey = it }
        viewModelScope.launch {
            val result = api.deposit(AmountRequest(amount), key)
            if (!result.isInconclusive()) pendingKey = null
            mutableState.update { it.afterResponse(result) }
        }
    }

    private fun DepositUiState.afterResponse(result: ApiResult<DepositResponse>): DepositUiState {
        val done = copy(submitting = false)
        return when (result) {
            is ApiResult.Success -> {
                done.copy(amount = "", confirmation = result.value.toConfirmation())
            }

            is ApiResult.ApiFailure -> {
                done.withApiError(result.error)
            }

            // Sem resposta, o depósito pode ter sido gravado: a repetição usa a mesma chave.
            ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                done.copy(error = UNCONFIRMED)
            }
        }
    }

    private fun DepositUiState.withApiError(error: ErrorResponse): DepositUiState =
        when (error.code) {
            ErrorCode.VALIDATION_FAILED -> {
                val fields = FieldErrors.split(error, AMOUNT)
                copy(amountError = fields.onScreen[AMOUNT], error = fields.offScreenMessage(error))
            }

            // Outra operação em andamento, chave já usada, indisponibilidade ou erro interno: a mensagem
            // do contrato, com o valor mantido no campo. Na sessão expirada, a navegação leva ao login.
            ErrorCode.OPERATION_IN_PROGRESS,
            ErrorCode.IDEMPOTENCY_KEY_REUSED,
            ErrorCode.SERVICE_UNAVAILABLE,
            ErrorCode.INTERNAL_ERROR,
            ErrorCode.UNAUTHENTICATED,
            -> {
                copy(error = error.message)
            }

            // Códigos que esta rota não devolve (contracts/errors.md, Erros por operação).

            ErrorCode.MALFORMED_REQUEST,
            ErrorCode.INVALID_PERIOD,
            ErrorCode.INVALID_CREDENTIALS,
            ErrorCode.LOGIN_TEMPORARILY_BLOCKED,
            ErrorCode.EMAIL_ALREADY_REGISTERED,
            ErrorCode.INSUFFICIENT_BALANCE,
            ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION,
            ErrorCode.AMOUNT_EXCEEDS_POSITION,
            ErrorCode.QUOTE_UNAVAILABLE,
            ErrorCode.NOT_FOUND,
            ErrorCode.METHOD_NOT_ALLOWED,
            ErrorCode.UNSUPPORTED_MEDIA_TYPE,
            -> {
                copy(error = UiMessages.UNEXPECTED_RESPONSE)
            }
        }

    private fun DepositResponse.toConfirmation(): DepositConfirmation =
        DepositConfirmation(
            amount = BrFormat.reais(amount),
            balance = BrFormat.reais(balance),
            occurredAt = formatDateTime(occurredAt),
        )

    companion object {
        const val UNCONFIRMED =
            "Não foi possível confirmar o depósito. Tente de novo: se ele já tiver sido registrado, não " +
                "será feito outra vez."

        private const val AMOUNT = "amount"
    }
}
