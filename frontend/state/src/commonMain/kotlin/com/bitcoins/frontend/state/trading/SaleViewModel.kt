package com.bitcoins.frontend.state.trading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.FieldErrors
import com.bitcoins.frontend.state.ScreenInput
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.formatDateTime
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.isInconclusive
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.ReinvestmentResponse
import com.bitcoins.shared.contracts.SaleResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Sobra de bitcoin reinvestida com a data e o preço da compra original (FR-034), já formatada. */
data class ReinvestmentSummary(
    val btcQuantity: String,
    val investedAmount: String,
    val purchasePrice: String,
    val purchasedAt: String,
)

/**
 * Venda concluída, com os valores da resposta da API já formatados em pt-BR.
 * [redeemedLessThanRequested] indica que o arredondamento para baixo creditou alguns centavos a
 * menos que o pedido (FR-035); [liquidatedInvestments] é quantos investimentos a venda alcançou.
 */
data class SaleConfirmation(
    val requestedAmount: String,
    val redeemedAmount: String,
    val redeemedLessThanRequested: Boolean,
    val btcQuantitySold: String,
    val price: String,
    val balance: String,
    val occurredAt: String,
    val liquidatedInvestments: Int,
    val reinvestment: ReinvestmentSummary?,
)

/**
 * Estado da tela de venda. [balance] e [quote] são exibidos para referência; [loadError] diz
 * respeito ao saldo. [amount] é o texto digitado em pt-BR (`1.234,56`), sem conversão.
 */
data class SaleUiState(
    val balance: String? = null,
    val loadError: String? = null,
    val quote: QuoteUiState = QuoteUiState.Loading,
    val amount: String = "",
    val amountError: String? = null,
    val error: String? = null,
    val submitting: Boolean = false,
    val confirmation: SaleConfirmation? = null,
)

/**
 * Venda de bitcoin (US6): mostra a cotação atual e o saldo, valida o formato do valor com
 * `/shared/validation` depois de convertê-lo do formato pt-BR ([BrInput]), chama a API e mostra o
 * resultado devolvido por ela: valor efetivamente resgatado, quantidade vendida e reinvestimento. Nada
 * é estimado aqui: a venda usa a cotação ao vivo do momento, que só o backend conhece (plan.md, Sem
 * estimativa).
 *
 * A chave de idempotência segue a mesma regra da compra (FR-055): mantida sem resposta conclusiva
 * (falha de rede, resposta inesperada, operação em andamento); descartada no sucesso, na recusa ou
 * quando o valor muda.
 */
@OptIn(ExperimentalUuidApi::class)
class SaleViewModel(
    private val tradingApi: TradingApi,
    private val accountApi: AccountApi,
    private val quotationApi: QuotationApi,
    private val newKey: () -> String = { Uuid.random().toString() },
) : ViewModel() {
    private val mutableState = MutableStateFlow(SaleUiState())
    val state: StateFlow<SaleUiState> = mutableState.asStateFlow()

    /** Chave da venda pendente de resposta conclusiva; `null` quando o próximo envio é um pedido novo. */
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
            val result = tradingApi.sell(AmountRequest(amount), key)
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
                    current.copy(loadError = UiMessages.queryFailure(result.error))
                }

                ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                    current.copy(loadError = UiMessages.transportFailure(result))
                }
            }
        }
    }

    private suspend fun refreshQuote() {
        val quote = quotationApi.current().toReferenceQuote()
        mutableState.update { it.copy(quote = quote) }
    }

    private fun SaleUiState.afterResponse(result: ApiResult<SaleResponse>): SaleUiState {
        val done = copy(submitting = false)
        return when (result) {
            is ApiResult.Success -> {
                val confirmation = result.value.toConfirmation()
                done.copy(amount = "", confirmation = confirmation, balance = confirmation.balance)
            }

            is ApiResult.ApiFailure -> {
                done.withApiError(result.error)
            }

            // Sem resposta, a venda pode ter sido gravada: a repetição usa a mesma chave.
            ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                done.copy(error = UNCONFIRMED)
            }
        }
    }

    private fun SaleUiState.withApiError(error: ErrorResponse): SaleUiState =
        when (error.code) {
            ErrorCode.VALIDATION_FAILED -> {
                val fields = FieldErrors.split(error, AMOUNT)
                copy(amountError = fields.onScreen[AMOUNT], error = fields.offScreenMessage(error))
            }

            // A fonte não respondeu a tempo: a cotação exibida também deixa de valer.
            ErrorCode.QUOTE_UNAVAILABLE -> {
                copy(error = error.message, quote = QuoteUiState.Unavailable(error.message))
            }

            // Valor acima da posição, abaixo da fração mínima, operação em andamento, chave já usada,
            // indisponibilidade ou erro interno: a mensagem do contrato, com o valor mantido no campo. Na
            // sessão expirada, a navegação leva ao login.
            ErrorCode.AMOUNT_EXCEEDS_POSITION,
            ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION,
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
            ErrorCode.NOT_FOUND,
            ErrorCode.METHOD_NOT_ALLOWED,
            ErrorCode.UNSUPPORTED_MEDIA_TYPE,
            -> {
                copy(error = UiMessages.UNEXPECTED_RESPONSE)
            }
        }

    private fun SaleResponse.toConfirmation(): SaleConfirmation =
        SaleConfirmation(
            requestedAmount = BrFormat.reais(requestedAmount),
            redeemedAmount = BrFormat.reais(redeemedAmount),
            // Os dois vêm da API com 2 casas: diferentes, o crédito ficou abaixo do pedido.
            redeemedLessThanRequested = redeemedAmount != requestedAmount,
            btcQuantitySold = BrFormat.bitcoin(btcQuantitySold),
            price = BrFormat.reais(price),
            balance = BrFormat.reais(balance),
            occurredAt = formatDateTime(occurredAt),
            liquidatedInvestments = redemptions.size,
            reinvestment = reinvestment?.toSummary(),
        )

    private fun ReinvestmentResponse.toSummary(): ReinvestmentSummary =
        ReinvestmentSummary(
            btcQuantity = BrFormat.bitcoin(btcQuantity),
            investedAmount = BrFormat.reais(investedAmount),
            purchasePrice = BrFormat.reais(purchasePrice),
            purchasedAt = formatDateTime(purchasedAt),
        )

    companion object {
        const val UNCONFIRMED =
            "Não foi possível confirmar a venda. Tente de novo: se ela já tiver sido registrada, não " +
                "será feita outra vez."

        private const val AMOUNT = "amount"
    }
}
