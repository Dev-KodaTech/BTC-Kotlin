package com.bitcoins.frontend.state.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.FieldErrors
import com.bitcoins.frontend.state.ScreenInput
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.formatDate
import com.bitcoins.frontend.state.formatDateTime
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.LedgerEntryResponse
import com.bitcoins.shared.contracts.MovementType
import com.bitcoins.shared.contracts.StatementResponse
import com.bitcoins.shared.formatting.BrFormat
import com.bitcoins.shared.validation.StatementValidation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Movimentação como a tela a mostra, com os valores da API formatados em pt-BR. [btcQuantity],
 * [price] e [priceLabel] são `null` no depósito; [priceLabel] diz se [price] é a cotação usada
 * (compra e resgate) ou o preço original (reinvestimento). [originInvestmentId] identifica o
 * investimento de origem do resgate e do reinvestimento (FR-036); `null` nos demais tipos.
 */
data class StatementItem(
    val id: String,
    val type: MovementType,
    val typeLabel: String,
    val occurredAt: String,
    val brlAmount: String,
    val btcQuantity: String?,
    val price: String?,
    val priceLabel: String?,
    val originInvestmentId: String?,
)

/** Período aplicado ao extrato, em `AAAA-MM-DD`; os dois `null` são os últimos 90 dias. */
data class StatementPeriodFilter(
    val from: String? = null,
    val to: String? = null,
)

/**
 * Estado da tela de extrato. [fromInput] e [toInput] são o texto digitado em `dd/MM/aaaa`; [applied] é o período da
 * lista exibida, que só muda ao aplicar ou limpar o filtro. Em falha, a última lista lida é mantida
 * e [error] traz a mensagem.
 */
data class StatementUiState(
    val fromInput: String = "",
    val toInput: String = "",
    val fromError: String? = null,
    val toError: String? = null,
    val applied: StatementPeriodFilter = StatementPeriodFilter(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val items: List<StatementItem> = emptyList(),
    val page: Int = 0,
    val totalPages: Int = 0,
    val totalItems: Long = 0,
    val error: String? = null,
) {
    val empty: Boolean get() = loaded && items.isEmpty()

    val hasPrevious: Boolean get() = page > 0

    val hasNext: Boolean get() = page + 1 < totalPages

    /** Total de movimentações do período em pt-BR: `"1.234 movimentação(ões)"` (FR-054). */
    val totalItemsDescription: String get() = "${BrFormat.count(totalItems)} movimentação(ões)"

    /** `"Página 2 de 3"`; `null` sem itens. */
    val pageDescription: String? get() = if (totalPages > 0) "Página ${page + 1} de $totalPages" else null

    val periodDescription: String
        get() {
            val from = applied.from?.let(::formatDate)
            val to = applied.to?.let(::formatDate)
            return when {
                from != null && to != null -> "De $from até $to"
                from != null -> "De $from até hoje"
                to != null -> "Até $to"
                else -> "Últimos 90 dias"
            }
        }
}

/**
 * Extrato (US7): lista as movimentações do período, da mais recente para a mais antiga, uma página
 * por vez. Sem filtro, a API devolve os últimos 90 dias. As datas digitadas em `dd/MM/aaaa` são
 * convertidas e conferidas com `/shared/validation` ([BrInput]) antes da chamada; a ordem, a validade
 * do período (data inicial não posterior à final) e o total vêm da API.
 */
class StatementViewModel(
    private val api: AccountApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(StatementUiState())
    val state: StateFlow<StatementUiState> = mutableState.asStateFlow()

    /** Só a resposta da última chamada atualiza a tela (trocas rápidas de página ou de filtro). */
    private var latestRequest = 0

    fun onFromChange(value: String) {
        mutableState.update { it.copy(fromInput = value, fromError = null, error = null) }
    }

    fun onToChange(value: String) {
        mutableState.update { it.copy(toInput = value, toError = null, error = null) }
    }

    /** Lê a página atual do período aplicado; a tela pede cada vez que é exibida. */
    fun refresh() {
        val current = mutableState.value
        load(current.applied, current.page)
    }

    /** Converte e valida as datas digitadas e, se válidas, pede a primeira página do novo período. */
    fun applyFilter() {
        val current = mutableState.value
        val from = BrInput.date(current.fromInput)
        val to = BrInput.date(current.toInput)
        if (from is ScreenInput.Valid && to is ScreenInput.Valid) {
            load(StatementPeriodFilter(from.neutral, to.neutral), page = 0)
            return
        }
        mutableState.value =
            current.copy(
                fromError = (from as? ScreenInput.Invalid)?.message,
                toError = (to as? ScreenInput.Invalid)?.message,
                error = null,
            )
    }

    /** Volta aos últimos 90 dias, na primeira página. */
    fun clearFilter() {
        mutableState.update { it.copy(fromInput = "", toInput = "", fromError = null, toError = null) }
        load(StatementPeriodFilter(), page = 0)
    }

    fun nextPage() {
        val current = mutableState.value
        if (current.hasNext && !current.loading) load(current.applied, current.page + 1)
    }

    fun previousPage() {
        val current = mutableState.value
        if (current.hasPrevious && !current.loading) load(current.applied, current.page - 1)
    }

    private fun load(
        period: StatementPeriodFilter,
        page: Int,
    ) {
        val request = ++latestRequest
        mutableState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = api.statement(period.from, period.to, page, StatementValidation.DEFAULT_PAGE_SIZE)
            if (request == latestRequest) mutableState.update { it.afterResponse(period, result) }
        }
    }

    private fun StatementUiState.afterResponse(
        period: StatementPeriodFilter,
        result: ApiResult<StatementResponse>,
    ): StatementUiState =
        when (result) {
            is ApiResult.Success -> {
                copy(
                    applied = period,
                    loading = false,
                    loaded = true,
                    items = result.value.items.map { it.toItem() },
                    page = result.value.page,
                    totalPages = result.value.totalPages,
                    totalItems = result.value.totalItems,
                    error = null,
                )
            }

            is ApiResult.ApiFailure -> {
                copy(loading = false).withApiError(result.error)
            }

            is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                copy(loading = false, error = UiMessages.transportFailure(result))
            }
        }

    private fun StatementUiState.withApiError(error: ErrorResponse): StatementUiState =
        when (error.code) {
            ErrorCode.VALIDATION_FAILED -> {
                val fields = FieldErrors.split(error, FROM, TO)
                copy(
                    fromError = fields.onScreen[FROM] ?: fromError,
                    toError = fields.onScreen[TO] ?: toError,
                    error = fields.offScreenMessage(error),
                )
            }

            // Data inicial posterior à final: só o domínio decide (FR-039).
            ErrorCode.INVALID_PERIOD -> {
                copy(error = error.message)
            }

            // Sessão expirada, indisponibilidade ou erro interno: a mensagem da API (com o código da
            // requisição no erro interno). Na sessão expirada, a navegação leva ao login.
            ErrorCode.UNAUTHENTICATED,
            ErrorCode.SERVICE_UNAVAILABLE,
            ErrorCode.INTERNAL_ERROR,
            -> {
                copy(error = UiMessages.apiMessage(error))
            }

            // Códigos que esta rota não devolve (contracts/errors.md, Erros por operação).
            ErrorCode.MALFORMED_REQUEST,
            ErrorCode.INVALID_CREDENTIALS,
            ErrorCode.LOGIN_TEMPORARILY_BLOCKED,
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
        const val FROM = "from"
        const val TO = "to"
    }
}

/** Movimentação da API como a tela a mostra. */
private fun LedgerEntryResponse.toItem(): StatementItem =
    StatementItem(
        id = id,
        type = type,
        typeLabel = labelOf(type),
        occurredAt = formatDateTime(occurredAt),
        brlAmount = BrFormat.reais(brlAmount),
        btcQuantity = btcQuantity?.let(BrFormat::bitcoin),
        price = price?.let(BrFormat::reais),
        priceLabel = price?.let { if (type == MovementType.REINVESTMENT) "Preço original" else "Cotação usada" },
        originInvestmentId = originOf(this),
    )

/** Investimento de origem do resgate e do reinvestimento (FR-036). */
private fun originOf(entry: LedgerEntryResponse): String? =
    when (entry.type) {
        MovementType.REDEMPTION -> entry.investmentId
        MovementType.REINVESTMENT -> entry.sourceInvestmentId
        MovementType.DEPOSIT, MovementType.PURCHASE -> null
    }

private fun labelOf(type: MovementType): String =
    when (type) {
        MovementType.DEPOSIT -> "Depósito"
        MovementType.PURCHASE -> "Compra"
        MovementType.REDEMPTION -> "Resgate"
        MovementType.REINVESTMENT -> "Reinvestimento"
    }
