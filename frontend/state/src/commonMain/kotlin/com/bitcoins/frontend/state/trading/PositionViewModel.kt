package com.bitcoins.frontend.state.trading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.shared.contracts.InvestmentResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.QuoteResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Instant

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
 * posterior, a última posição lida é mantida e [error] traz a mensagem.
 */
data class PositionUiState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val investments: List<PositionItem> = emptyList(),
    val valuation: PositionValuation? = null,
    val error: String? = null,
) {
    /** Lida com sucesso e sem investimentos abertos (spec.md US5, cenário 3). */
    val empty: Boolean get() = loaded && investments.isEmpty()
}

/**
 * Posição dos investimentos (US5): lista os investimentos abertos na ordem devolvida pela API (do
 * mais antigo para o mais recente), com variação e valor bruto atual calculados pelo backend. Nenhum
 * valor é recalculado aqui; só a formatação em pt-BR.
 */
class PositionViewModel(
    private val tradingApi: TradingApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PositionUiState())
    val state: StateFlow<PositionUiState> = mutableState.asStateFlow()

    /** Lê a posição; a tela pede cada vez que é exibida. */
    fun refresh() {
        mutableState.update { it.copy(loading = true) }
        viewModelScope.launch {
            val result = tradingApi.position()
            mutableState.update { it.afterResponse(result) }
        }
    }

    private fun PositionUiState.afterResponse(result: ApiResult<PositionResponse>): PositionUiState =
        when (result) {
            is ApiResult.Success -> {
                PositionUiState(
                    loaded = true,
                    investments = result.value.investments.map { it.toItem() },
                    valuation = result.value.quote?.toValuation() ?: PositionValuation.Unavailable,
                )
            }

            is ApiResult.ApiFailure -> {
                copy(loading = false, error = result.error.message)
            }

            ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                copy(loading = false, error = UiMessages.transportFailure(result))
            }
        }

    private fun InvestmentResponse.toItem(): PositionItem =
        PositionItem(
            id = id,
            purchasedAt = dateTime(purchasedAt),
            investedAmount = BrFormat.reais(investedAmount),
            purchasePrice = BrFormat.reais(purchasePrice),
            btcQuantity = BrFormat.bitcoin(btcQuantity),
            variation = variationPercent?.let(::signedPercent),
            trend = variationPercent?.let(::trendOf),
            currentGrossValue = currentGrossValue?.let(BrFormat::reais),
        )

    private fun QuoteResponse.toValuation(): PositionValuation.Quoted =
        PositionValuation.Quoted(buyPrice = BrFormat.reais(buyPrice), quotedAt = dateTime(quotedAt), stale = stale)

    /** `"10.00"` → `"+10,00%"`; `"-10.00"` → `"-10,00%"`; `"0.00"` → `"0,00%"`. */
    private fun signedPercent(value: String): String {
        val formatted = BrFormat.percent(value)
        return if (trendOf(value) == VariationTrend.GAIN) "+$formatted" else formatted
    }

    private fun trendOf(value: String): VariationTrend =
        when {
            value.startsWith("-") -> VariationTrend.LOSS
            value.any { it in '1'..'9' } -> VariationTrend.GAIN
            else -> VariationTrend.NONE
        }

    private fun dateTime(iso: String): String = runCatching { BrFormat.dateTime(Instant.parse(iso)) }.getOrDefault(iso)
}
