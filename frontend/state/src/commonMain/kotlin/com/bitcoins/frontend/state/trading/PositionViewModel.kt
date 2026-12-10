package com.bitcoins.frontend.state.trading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.cache.freshnessAfterFailure
import com.bitcoins.frontend.state.cache.staleCause
import com.bitcoins.frontend.state.formatDateTime
import com.bitcoins.shared.contracts.InvestmentResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.QuoteResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Sentido da variação, para o selo da tela. */
enum class VariationTrend {
    GAIN,
    LOSS,
    NONE,
}

/**
 * Investimento aberto como a tela o mostra, com os valores da API formatados em pt-BR.
 * [variation], [trend] e [currentGrossValue] são `null` quando não há cotação para avaliar (FR-029).
 */
data class PositionItem(
    val id: String,
    val purchasedAt: String,
    val investedAmount: String,
    val purchasePrice: String,
    val btcQuantity: String,
    val variation: String?,
    val trend: VariationTrend?,
    val currentGrossValue: String?,
)

/** Cotação usada na avaliação da posição. */
sealed interface PositionValuation {
    /** [buyPrice] é o preço de compra da fonte; [stale] = `true` quando é a última conhecida (FR-029). */
    data class Quoted(
        val buyPrice: String,
        val quotedAt: String,
        val stale: Boolean,
    ) : PositionValuation

    /** Nunca houve cotação: variação e valor bruto atual indisponíveis. */
    data object Unavailable : PositionValuation
}

/**
 * Estado da tela de posição. [loaded] passa a `true` na primeira resposta de sucesso; em falha
 * posterior, a última posição lida é mantida e [error] traz a mensagem. [totals] soma os investimentos
 * lidos, para o dashboard. [freshness] diz se a lista veio da última leitura ou da cópia local (modo
 * somente leitura; specs/002-ios-app data-model.md §2.3).
 */
data class PositionUiState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val investments: List<PositionItem> = emptyList(),
    val valuation: PositionValuation? = null,
    val totals: PositionTotals? = null,
    val error: String? = null,
    val freshness: Freshness = Freshness.Fresh,
) {
    /** Lida com sucesso e sem investimentos abertos (spec.md US5, cenário 3). */
    val empty: Boolean get() = loaded && investments.isEmpty()
}

/**
 * Posição dos investimentos (US5): lista os investimentos abertos na ordem devolvida pela API (do
 * mais antigo para o mais recente), com variação e valor bruto atual calculados pelo backend. Nenhum
 * valor é recalculado aqui; só a formatação em pt-BR.
 *
 * A posição lida é gravada em [cache] (chave `position`); um novo ViewModel começa com ela e, em
 * falha de transporte ou do servidor, a tela a mantém marcada como possivelmente defasada
 * (specs/002-ios-app data-model.md §2.2 e §2.3).
 */
class PositionViewModel(
    private val tradingApi: TradingApi,
    private val cache: ReadCache,
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(
            cache.position
                .get()
                ?.value
                ?.toUiState() ?: PositionUiState(),
        )
    val state: StateFlow<PositionUiState> = mutableState.asStateFlow()

    /** Lê a posição; a tela pede cada vez que é exibida. */
    fun refresh() {
        mutableState.update { it.copy(loading = true) }
        viewModelScope.launch {
            val result = tradingApi.position()
            if (result is ApiResult.Success) cache.position.put(result.value)
            mutableState.update { it.afterResponse(result) }
        }
    }

    private fun PositionUiState.afterResponse(result: ApiResult<PositionResponse>): PositionUiState {
        val freshness =
            result.staleCause()?.let { freshnessAfterFailure(cache.position.get()?.fetchedAt, it) } ?: freshness
        return when (result) {
            is ApiResult.Success -> {
                result.value.toUiState()
            }

            is ApiResult.ApiFailure -> {
                copy(loading = false, error = UiMessages.queryFailure(result.error), freshness = freshness)
            }

            is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                copy(loading = false, error = UiMessages.transportFailure(result), freshness = freshness)
            }
        }
    }

    private fun PositionResponse.toUiState(): PositionUiState =
        PositionUiState(
            loaded = true,
            investments = investments.map { it.toItem() },
            valuation = quote?.toValuation() ?: PositionValuation.Unavailable,
            totals = totalsOf(investments),
        )

    private fun InvestmentResponse.toItem(): PositionItem =
        PositionItem(
            id = id,
            purchasedAt = formatDateTime(purchasedAt),
            investedAmount = BrFormat.reais(investedAmount),
            purchasePrice = BrFormat.reais(purchasePrice),
            btcQuantity = BrFormat.bitcoin(btcQuantity),
            variation = variationPercent?.let(::signedPercent),
            trend = variationPercent?.let(::trendOf),
            currentGrossValue = currentGrossValue?.let(BrFormat::reais),
        )

    private fun QuoteResponse.toValuation(): PositionValuation.Quoted =
        PositionValuation.Quoted(
            buyPrice = BrFormat.reais(buyPrice),
            quotedAt = formatDateTime(quotedAt),
            stale = stale,
        )
}
