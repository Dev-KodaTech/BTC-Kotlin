package com.bitcoins.frontend.state.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.formatting.BrFormat
import com.bitcoins.shared.validation.AmountValidation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Depósito concluído, com os valores da resposta da API já formatados em pt-BR. */
data class DepositConfirmation(
    val amount: String,
    val balance: String,
    val occurredAt: String,
)

/** Estado da tela de depósito. [amount] é o texto digitado, sem conversão. */
data class DepositUiState(
    val amount: String = "",
    val amountError: String? = null,
    val error: String? = null,
    val submitting: Boolean = false,
    val confirmation: DepositConfirmation? = null,
)

/**
 * Depósito (US2): valida o formato do valor com `/shared/validation`, chama a API e mostra o valor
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
        val amountError = AmountValidation.validate(current.amount)?.message
        if (amountError != null) {
            mutableState.value = current.copy(amountError = amountError, error = null, confirmation = null)
            return
        }
        mutableState.value = current.copy(submitting = true, error = null, confirmation = null)
        val key = pendingKey ?: newKey().also { pendingKey = it }
        viewModelScope.launch {
            val result = api.deposit(AmountRequest(current.amount), key)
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
                val amountField = error.fields.firstOrNull { it.field == AMOUNT }
                copy(amountError = amountField?.message, error = error.message.takeIf { amountField == null })
            }

            // Outra operação em andamento: o valor fica no campo para tentar de novo.
            ErrorCode.OPERATION_IN_PROGRESS -> {
                copy(error = error.message)
            }

            // Sessão expirada (tratada pela navegação), indisponibilidade ou erro interno.
            else -> {
                copy(error = error.message)
            }
        }

    /** O depósito pode ter sido gravado ou ainda estar em andamento: repetir exige a mesma chave. */
    private fun ApiResult<DepositResponse>.isInconclusive(): Boolean =
        this == ApiResult.NetworkFailure ||
            this is ApiResult.UnexpectedResponse ||
            (this is ApiResult.ApiFailure && error.code == ErrorCode.OPERATION_IN_PROGRESS)

    private fun DepositResponse.toConfirmation(): DepositConfirmation =
        DepositConfirmation(
            amount = BrFormat.reais(amount),
            balance = BrFormat.reais(balance),
            occurredAt = runCatching { BrFormat.dateTime(Instant.parse(occurredAt)) }.getOrDefault(occurredAt),
        )

    companion object {
        const val UNCONFIRMED =
            "Não foi possível confirmar o depósito. Tente de novo: se ele já tiver sido registrado, não " +
                "será feito outra vez."

        private const val AMOUNT = "amount"
    }
}
