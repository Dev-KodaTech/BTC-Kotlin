package com.bitcoins.frontend.state.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.shared.constants.ErrorCode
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
import kotlin.time.Instant

/**
 * Movimentação como a tela a mostra, com os valores da API formatados em pt-BR. [btcQuantity],
 * [price] e [priceLabel] são `null` no depósito; [priceLabel] diz se [price] é a cotação usada
 * (compra e resgate) ou o preço original (reinvestimento).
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
)

/** Período aplicado ao extrato, em `AAAA-MM-DD`; os dois `null` são os últimos 90 dias. */
data class StatementPeriodFilter(
    val from: String? = null,
    val to: String? = null,
)

/**
 * Estado da tela de extrato. [fromInput] e [toInput] são o texto digitado; [applied] é o período da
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

    /** `"Página 2 de 3"`; `null` sem itens. */
    val pageDescription: String? get() = if (totalPages > 0) "Página ${page + 1} de $totalPages" else null

    val periodDescription: String
        get() {
            val from = applied.from?.let(::brDate)
            val to = applied.to?.let(::brDate)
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
 * por vez. Sem filtro, a API devolve os últimos 90 dias. As datas são conferidas com
 * `/shared/validation` antes da chamada; a ordem, o período e o total vêm da API.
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

    /** Valida as datas digitadas e, se válidas, mostra a primeira página do novo período. */
    fun applyFilter() {
        val current = mutableState.value
        val from = current.fromInput.trim()
        val to = current.toInput.trim()
        val fromError = StatementValidation.validateDate(from)?.message
        val toError = StatementValidation.validateDate(to)?.message
        val periodError = ErrorCode.INVALID_PERIOD.message.takeIf { StatementValidation.isInvertedPeriod(from, to) }
        if (fromError != null || toError != null || periodError != null) {
            mutableState.value = current.copy(fromError = fromError, toError = toError, error = periodError)
            return
        }
        load(StatementPeriodFilter(from.ifEmpty { null }, to.ifEmpty { null }), page = 0)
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
                val fields = result.error.fields
                val fromError = fields.firstOrNull { it.field == FROM }?.message
                val toError = fields.firstOrNull { it.field == TO }?.message
                copy(
                    loading = false,
                    fromError = fromError ?: this.fromError,
                    toError = toError ?: this.toError,
                    error = if (fromError != null || toError != null) null else result.error.message,
                )
            }

            ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                copy(loading = false, error = UiMessages.transportFailure(result))
            }
        }

    private fun LedgerEntryResponse.toItem(): StatementItem =
        StatementItem(
            id = id,
            type = type,
            typeLabel = labelOf(type),
            occurredAt = runCatching { BrFormat.dateTime(Instant.parse(occurredAt)) }.getOrDefault(occurredAt),
            brlAmount = BrFormat.reais(brlAmount),
            btcQuantity = btcQuantity?.let(BrFormat::bitcoin),
            price = price?.let(BrFormat::reais),
            priceLabel = price?.let { if (type == MovementType.REINVESTMENT) "Preço original" else "Cotação usada" },
        )

    private fun labelOf(type: MovementType): String =
        when (type) {
            MovementType.DEPOSIT -> "Depósito"
            MovementType.PURCHASE -> "Compra"
            MovementType.REDEMPTION -> "Resgate"
            MovementType.REINVESTMENT -> "Reinvestimento"
        }

    private companion object {
        const val FROM = "from"
        const val TO = "to"
    }
}

/** `"2026-12-07"` → `"07/12/2026"`; a data já foi validada no formato `AAAA-MM-DD`. */
private fun brDate(iso: String): String {
    val (year, month, day) = iso.split('-')
    return "$day/$month/$year"
}
