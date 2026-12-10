package com.bitcoins.frontend.state.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.FieldErrors
import com.bitcoins.frontend.state.OperationOutcome
import com.bitcoins.frontend.state.ScreenInput
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.formatDateTime
import com.bitcoins.frontend.state.isInconclusive
import com.bitcoins.frontend.state.operationOutcome
import com.bitcoins.frontend.state.session.PendingOperation
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.frontend.state.session.ScreenRequests
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Depósito concluído, com os valores da resposta da API já formatados em pt-BR. */
data class DepositConfirmation(
    val amount: String,
    val balance: String,
    val occurredAt: String,
)

/**
 * Estado da tela de depósito. [balance] é exibido para referência e [loadError] diz respeito a ele.
 * [amount] é o texto digitado em pt-BR (`1.234,56`), sem conversão.
 */
data class DepositUiState(
    val balance: String? = null,
    val loadError: String? = null,
    val amount: String = "",
    val amountError: String? = null,
    val error: String? = null,
    val submitting: Boolean = false,
    val confirmation: DepositConfirmation? = null,
    /** Resultado do último envio; `null` antes de enviar, durante o envio e depois de editar o valor. */
    val outcome: OperationOutcome? = null,
    /**
     * Há pedido enviado nesta tela sem resposta conclusiva, mesmo depois de editar o valor: sair da
     * tela pede o aviso de que a operação pode ter sido efetivada (FR-026; T122).
     */
    val pendingRequest: Boolean = false,
)

/**
 * Depósito (US2): converte o valor digitado em pt-BR para a representação da API e confere o formato
 * com `/shared/validation` ([BrInput]), chama a API e mostra o valor
 * depositado e o novo saldo devolvidos por ela. O saldo exibido vem de `GET /account/balance` e, após
 * o depósito, da resposta dele. Nenhum cálculo de saldo é feito aqui.
 *
 * Cada intenção de depósito tem uma chave de idempotência (FR-055; plan.md, Frontend). Sem resposta
 * conclusiva (falha de rede, resposta inesperada, operação em andamento, indisponibilidade ou erro
 * interno) a chave fica guardada em [PendingRequests], fora do ciclo de vida da tela, e a repetição do
 * mesmo valor, mesmo depois de sair da tela ou recarregar a página, não deposita duas vezes; sucesso
 * ou recusa a descartam. Outro valor recebe chave própria, sem descartar a do pedido pendente.
 *
 * O saldo lido e o devolvido pelo depósito são gravados em [cache] para o modo
 * somente leitura das outras telas; a operação nunca lê o cache: sem resposta da API ela fica "não
 * confirmada" (specs/002-ios-app data-model.md §2.2 "Operações nunca leem o cache").
 */
class DepositViewModel(
    private val api: AccountApi,
    private val pending: PendingRequests,
    private val cache: ReadCache,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DepositUiState())
    val state: StateFlow<DepositUiState> = mutableState.asStateFlow()

    /** Lê o saldo; a tela pede cada vez que é exibida. */
    fun refresh() {
        viewModelScope.launch {
            val result = api.balance()
            if (result is ApiResult.Success) cache.balance.put(result.value)
            mutableState.update { current ->
                when (result) {
                    is ApiResult.Success -> {
                        current.copy(balance = BrFormat.reais(result.value.balance), loadError = null)
                    }

                    is ApiResult.ApiFailure -> {
                        current.copy(loadError = UiMessages.queryFailure(result.error))
                    }

                    is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                        current.copy(loadError = UiMessages.transportFailure(result))
                    }
                }
            }
        }
    }

    /** Pedidos desta tela sem resposta conclusiva e as chaves deles (T122). */
    private val requests = ScreenRequests(pending, PendingOperation.DEPOSIT)

    /**
     * O cliente saiu da tela (FR-026): todo pedido dela sem resposta conclusiva é abandonado, e as
     * chaves são descartadas. Um novo depósito do mesmo valor depois é outra intenção, com chave nova (FR-025).
     */
    fun abandon() {
        requests.abandon()
        mutableState.update { it.copy(pendingRequest = false) }
    }

    fun onAmountChange(value: String) {
        mutableState.update {
            it.copy(amount = value, amountError = null, error = null, confirmation = null, outcome = null)
        }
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
        mutableState.value = current.copy(submitting = true, error = null, confirmation = null, outcome = null)
        val key = requests.keyFor(amount)
        viewModelScope.launch {
            val result = api.deposit(AmountRequest(amount), key.value)
            if (result is ApiResult.Success) cache.balance.put(BalanceResponse(result.value.balance))
            requests.answered(key, inconclusive = result.isInconclusive())
            mutableState.update { it.afterResponse(result).copy(pendingRequest = requests.any) }
        }
    }

    private fun DepositUiState.afterResponse(result: ApiResult<DepositResponse>): DepositUiState {
        val done = copy(submitting = false, outcome = result.operationOutcome())
        return when (result) {
            is ApiResult.Success -> {
                val confirmation = result.value.toConfirmation()
                done.copy(amount = "", confirmation = confirmation, balance = confirmation.balance, loadError = null)
            }

            is ApiResult.ApiFailure -> {
                done.withApiError(result.error)
            }

            // Sem resposta, o depósito pode ter sido gravado: a repetição usa a mesma chave.
            is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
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
                copy(error = UiMessages.apiMessage(error))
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
                "será feito outra vez. " + UiMessages.CHECK_STATEMENT_BEFORE_RETRYING

        private const val AMOUNT = "amount"
    }
}
