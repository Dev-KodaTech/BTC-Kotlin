package com.bitcoins.frontend.state.trading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.home.toQuoteUiState
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.PurchaseResponse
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

/** Compra concluída, com os valores da resposta da API já formatados em pt-BR. */
data class PurchaseConfirmation(
    val investedAmount: String,
    val btcQuantity: String,
    val price: String,
    val balance: String,
    val occurredAt: String,
)

/**
 * Estado da tela de compra. [balance] e [quote] são exibidos para referência; [loadError] diz
 * respeito ao saldo. [amount] é o texto digitado, sem conversão.
 */
data class PurchaseUiState(
    val balance: String? = null,
    val loadError: String? = null,
    val quote: QuoteUiState = QuoteUiState.Loading,
    val amount: String = "",
    val amountError: String? = null,
    val error: String? = null,
    val submitting: Boolean = false,
    val confirmation: PurchaseConfirmation? = null,
)

/**
 * Compra de bitcoin (US4): mostra a cotação atual e o saldo, valida o formato do valor com
 * `/shared/validation`, chama a API e mostra o resultado devolvido por ela. Nenhuma quantidade é
 * estimada aqui: a compra usa a cotação ao vivo do momento, que só o backend conhece (plan.md,
 * Sem estimativa).
 *
 * Cada intenção de compra tem uma chave de idempotência (FR-055; plan.md, Frontend). Sem resposta
 * conclusiva (falha de rede, resposta inesperada, operação em andamento) a chave é mantida, e a
 * repetição não compra duas vezes; sucesso, recusa ou mudança do valor a descartam.
 */
@OptIn(ExperimentalUuidApi::class)
class PurchaseViewModel(
    private val tradingApi: TradingApi,
    private val accountApi: AccountApi,
    private val quotationApi: QuotationApi,
    private val newKey: () -> String = { Uuid.random().toString() },
) : ViewModel() {
    private val mutableState = MutableStateFlow(PurchaseUiState())
    val state: StateFlow<PurchaseUiState> = mutableState.asStateFlow()

    /** Chave da compra pendente de resposta conclusiva; `null` quando o próximo envio é um pedido novo. */
    private var pendingKey: String? = null

    /** Lê o saldo e a cotação atual; a tela pede cada vez que é exibida. */
    fun refresh() {
        viewModelScope.launch { refreshBalance() }
        viewModelScope.launch { refreshQuote() }
    }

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
            val result = tradingApi.purchase(AmountRequest(current.amount), key)
            if (!result.isInconclusive()) pendingKey = null
            mutableState.update { it.afterResponse(result) }
        }
    }

    private suspend fun refreshBalance() {
        val result = accountApi.balance()
        mutableState.update { current ->
            when (result) {
                is ApiResult.Success -> {
                    current.copy(balance = BrFormat.reais(result.value.balance), loadError = null)
                }

                is ApiResult.ApiFailure -> {
                    current.copy(loadError = result.error.message)
                }

                ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                    current.copy(loadError = UiMessages.transportFailure(result))
                }
            }
        }
    }

    private suspend fun refreshQuote() {
        val result = quotationApi.current()
        val quote =
            when (result) {
                is ApiResult.Success -> {
                    result.value.toQuoteUiState()
                }

                is ApiResult.ApiFailure -> {
                    QuoteUiState.Unavailable(result.error.message)
                }

                ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                    QuoteUiState.Unavailable(UiMessages.transportFailure(result).orEmpty())
                }
            }
        mutableState.update { it.copy(quote = quote) }
    }

    private fun PurchaseUiState.afterResponse(result: ApiResult<PurchaseResponse>): PurchaseUiState {
        val done = copy(submitting = false)
        return when (result) {
            is ApiResult.Success -> {
                val confirmation = result.value.toConfirmation()
                done.copy(amount = "", confirmation = confirmation, balance = confirmation.balance)
            }

            is ApiResult.ApiFailure -> {
                done.withApiError(result.error)
            }

            // Sem resposta, a compra pode ter sido gravada: a repetição usa a mesma chave.
            ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                done.copy(error = UNCONFIRMED)
            }
        }
    }

    private fun PurchaseUiState.withApiError(error: ErrorResponse): PurchaseUiState =
        when (error.code) {
            ErrorCode.VALIDATION_FAILED -> {
                val amountField = error.fields.firstOrNull { it.field == AMOUNT }
                copy(amountError = amountField?.message, error = error.message.takeIf { amountField == null })
            }

            // A fonte não respondeu a tempo: a cotação exibida também deixa de valer.
            ErrorCode.QUOTE_UNAVAILABLE -> {
                copy(error = error.message, quote = QuoteUiState.Unavailable(error.message))
            }

            // Saldo insuficiente, valor abaixo da fração mínima, operação em andamento, chave já usada,
            // indisponibilidade ou erro interno: a mensagem do contrato, com o valor mantido no campo.
            else -> {
                copy(error = error.message)
            }
        }

    /** A compra pode ter sido gravada ou ainda estar em andamento: repetir exige a mesma chave. */
    private fun ApiResult<PurchaseResponse>.isInconclusive(): Boolean =
        this == ApiResult.NetworkFailure ||
            this is ApiResult.UnexpectedResponse ||
            (this is ApiResult.ApiFailure && error.code == ErrorCode.OPERATION_IN_PROGRESS)

    private fun PurchaseResponse.toConfirmation(): PurchaseConfirmation =
        PurchaseConfirmation(
            investedAmount = BrFormat.reais(investedAmount),
            btcQuantity = BrFormat.bitcoin(btcQuantity),
            price = BrFormat.reais(price),
            balance = BrFormat.reais(balance),
            occurredAt = runCatching { BrFormat.dateTime(Instant.parse(occurredAt)) }.getOrDefault(occurredAt),
        )

    companion object {
        const val UNCONFIRMED =
            "Não foi possível confirmar a compra. Tente de novo: se ela já tiver sido registrada, não " +
                "será feita outra vez."

        private const val AMOUNT = "amount"
    }
}
