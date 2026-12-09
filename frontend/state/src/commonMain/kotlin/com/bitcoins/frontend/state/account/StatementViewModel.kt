package com.bitcoins.frontend.state.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.FieldErrors
import com.bitcoins.frontend.state.ScreenInput
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.CachedValue
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.cache.StaleCause
import com.bitcoins.frontend.state.cache.freshnessAfterFailure
import com.bitcoins.frontend.state.cache.staleCause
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
import kotlin.time.Instant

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
) {
    /** Data inicial posterior à final; `AAAA-MM-DD` ordena como data na comparação de texto. */
    val inverted: Boolean get() = from != null && to != null && from > to
}

/**
 * Estado da tela de extrato. [fromInput] e [toInput] são o texto digitado em `dd/MM/aaaa`; [applied] é o período da
 * lista exibida, que só muda ao aplicar ou limpar o filtro. Em falha, a última lista lida é mantida
 * e [error] traz a mensagem. [appending] diz que a leitura em curso é a da página seguinte, a ser
 * acrescentada à lista (iOS), e não a troca da lista. [freshness] diz se a lista veio da última leitura
 * ou da cópia local; [nextPageUnavailable], que a página seguinte não pôde ser lida e espera a rede
 * (modo somente leitura; specs/002-ios-app data-model.md §2.2 "Páginas do extrato", §2.3).
 */
data class StatementUiState(
    val fromInput: String = "",
    val toInput: String = "",
    val fromError: String? = null,
    val toError: String? = null,
    val applied: StatementPeriodFilter = StatementPeriodFilter(),
    val loading: Boolean = false,
    val appending: Boolean = false,
    val loaded: Boolean = false,
    val items: List<StatementItem> = emptyList(),
    val page: Int = 0,
    val totalPages: Int = 0,
    val totalItems: Long = 0,
    val error: String? = null,
    val nextPageUnavailable: Boolean = false,
    val freshness: Freshness = Freshness.Fresh,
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
 * convertidas e conferidas com `/shared/validation` ([BrInput]) antes da chamada; a ordem e o total
 * vêm da API. O período invertido (data inicial posterior à final) é recusado aqui mesmo, com a
 * mensagem da 001 e sem chamar a API (specs/002-ios-app research.md D-8); a API continua decidindo
 * os demais casos.
 *
 * A web troca de página ([nextPage], [previousPage]); o iOS acrescenta páginas à lista conforme a
 * rolagem ([appendNextPage]; D-14) e escolhe o período pelo seletor de datas ([setPeriod]).
 *
 * Cada página lida é gravada em [cache] sob `(from, to, page)`. Um novo ViewModel começa com a
 * primeira página dos últimos 90 dias, se houver. Em falha de transporte ou do servidor, a lista
 * exibida continua na tela marcada como possivelmente defasada; uma página já lida antes vem do cache;
 * a página seguinte que não estiver nele fica indisponível até a rede voltar; um período nunca lido
 * não tem dados (specs/002-ios-app data-model.md §2.2 e §2.3).
 */
class StatementViewModel(
    private val api: AccountApi,
    private val cache: ReadCache,
) : ViewModel() {
    private val pages = StatementPages(cache)

    private val mutableState = MutableStateFlow(pages.restore())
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

    /** Relê a primeira página do período aplicado, descartando as páginas acrescentadas (iOS). */
    fun refreshFromStart() {
        load(mutableState.value.applied, page = 0)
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

    /**
     * Período escolhido no seletor de datas, já em `AAAA-MM-DD` (os dois `null` são os últimos 90
     * dias). As datas passam a aparecer também nos campos digitados.
     */
    fun setPeriod(
        from: String?,
        to: String?,
    ) {
        mutableState.update {
            it.copy(
                fromInput = from?.let(::formatDate).orEmpty(),
                toInput = to?.let(::formatDate).orEmpty(),
                fromError = null,
                toError = null,
            )
        }
        load(StatementPeriodFilter(from, to), page = 0)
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

    /**
     * Busca a página seguinte do período aplicado e a acrescenta aos itens exibidos, sem repetir os
     * que já estão na lista (uma movimentação nova desloca as páginas). Nada faz na última página nem
     * durante outra leitura.
     */
    fun appendNextPage() {
        val current = mutableState.value
        if (current.hasNext && !current.loading) load(current.applied, current.page + 1, append = true)
    }

    /** Lê [page] de [period]; o período invertido é recusado sem chamar a API (D-8). */
    private fun load(
        period: StatementPeriodFilter,
        page: Int,
        append: Boolean = false,
    ) {
        if (period.inverted) {
            mutableState.update { it.copy(error = ErrorCode.INVALID_PERIOD.message) }
            return
        }
        val request = ++latestRequest
        mutableState.update { it.copy(loading = true, appending = append, error = null) }
        viewModelScope.launch {
            val result = api.statement(period.from, period.to, page, StatementValidation.DEFAULT_PAGE_SIZE)
            if (request != latestRequest) return@launch
            val cause = result.staleCause()
            if (result is ApiResult.Success) pages.store(period, page, result.value, append)
            mutableState.update {
                val answered = it.afterResponse(period, result, append)
                if (cause == null) answered else pages.readOnly(answered, period, page, append, cause)
            }
        }
    }
}

/**
 * Páginas do extrato na cópia local (specs/002-ios-app data-model.md §2.2 "Páginas do extrato"):
 * grava cada página lida, restaura a primeira dos últimos 90 dias e decide o que a tela mostra em modo
 * somente leitura. Guarda o instante da página mais antiga exibida, o "obtido em" do aviso.
 */
private class StatementPages(
    private val cache: ReadCache,
) {
    private var oldestShown: Instant? = null

    /** Estado inicial: a primeira página dos últimos 90 dias, se já lida nesta sessão. */
    fun restore(): StatementUiState {
        val first = cache.statement(null, null, 0).get() ?: return StatementUiState()
        oldestShown = first.fetchedAt
        return StatementUiState().withPage(StatementPeriodFilter(), first.value, append = false)
    }

    /** Grava a página lida com sucesso. */
    fun store(
        period: StatementPeriodFilter,
        page: Int,
        response: StatementResponse,
        append: Boolean,
    ) {
        val entry = cache.statement(period.from, period.to, page)
        entry.put(response)
        showing(entry.get(), append)
    }

    /** Acompanha o instante da página mais antiga exibida. */
    private fun showing(
        page: CachedValue<StatementResponse>?,
        append: Boolean,
    ) {
        val fetchedAt = page?.fetchedAt ?: return
        oldestShown = if (append) listOfNotNull(oldestShown, fetchedAt).min() else fetchedAt
    }

    /**
     * Modo somente leitura depois de uma falha por [cause] ao ler [page] de [period]: a página do
     * cache, se houver; senão, ao acrescentar, a lista atual com a seguinte indisponível; no período
     * já exibido, a lista atual; num período nunca lido, nenhum dado.
     */
    fun readOnly(
        state: StatementUiState,
        period: StatementPeriodFilter,
        page: Int,
        append: Boolean,
        cause: StaleCause,
    ): StatementUiState = state.readOnly(period, page, append, cause)

    private fun StatementUiState.readOnly(
        period: StatementPeriodFilter,
        page: Int,
        append: Boolean,
        cause: StaleCause,
    ): StatementUiState {
        val cached = cache.statement(period.from, period.to, page).get()
        return when {
            append && cached != null -> {
                showing(cached, append = true)
                withPage(period, cached.value, append = true).copy(freshness = stale(cause))
            }

            append -> {
                copy(nextPageUnavailable = true, freshness = stale(cause))
            }

            period == applied && loaded -> {
                copy(freshness = stale(cause))
            }

            cached != null -> {
                showing(cached, append = false)
                withPage(period, cached.value, append = false).copy(freshness = stale(cause))
            }

            else -> {
                oldestShown = null
                copy(
                    applied = period,
                    loaded = false,
                    items = emptyList(),
                    page = 0,
                    totalPages = 0,
                    totalItems = 0,
                    nextPageUnavailable = false,
                    freshness = Freshness.Unavailable(cause),
                )
            }
        }
    }

    private fun stale(cause: StaleCause): Freshness = freshnessAfterFailure(oldestShown, cause)
}

/** A página [response] de [period] na tela: a lista nova, ou acrescentada sem repetir itens. */
private fun StatementUiState.withPage(
    period: StatementPeriodFilter,
    response: StatementResponse,
    append: Boolean,
): StatementUiState {
    val received = response.items.map { it.toItem() }
    return copy(
        applied = period,
        loading = false,
        appending = false,
        loaded = true,
        items = if (append) items + received.filterNot { new -> items.any { it.id == new.id } } else received,
        page = response.page,
        totalPages = response.totalPages,
        totalItems = response.totalItems,
        error = null,
        nextPageUnavailable = false,
        freshness = Freshness.Fresh,
    )
}

/** Estado depois da resposta da API: a lista nova ou acrescentada, ou o erro mantendo a lista atual. */
private fun StatementUiState.afterResponse(
    period: StatementPeriodFilter,
    result: ApiResult<StatementResponse>,
    append: Boolean,
): StatementUiState =
    when (result) {
        is ApiResult.Success -> {
            withPage(period, result.value, append)
        }

        is ApiResult.ApiFailure -> {
            copy(loading = false, appending = false).withApiError(result.error)
        }

        is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
            copy(loading = false, appending = false, error = UiMessages.transportFailure(result))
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

private const val FROM = "from"
private const val TO = "to"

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
