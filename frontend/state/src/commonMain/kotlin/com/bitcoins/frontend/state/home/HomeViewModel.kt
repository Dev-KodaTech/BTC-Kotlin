package com.bitcoins.frontend.state.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.formatDate
import com.bitcoins.frontend.state.formatDateTime
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.DailyVolumeResponse
import com.bitcoins.shared.contracts.QuoteResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado da tela inicial. [balance] já formatado em reais; `null` enquanto não houver saldo lido.
 * [balanceAmount] é o mesmo saldo no formato neutro da API, para compor o patrimônio do dashboard.
 * [loading] e [error] dizem respeito ao saldo; a cotação e o volume do dia têm estado próprio em
 * [quote] e [volume].
 */
data class HomeUiState(
    val loading: Boolean = false,
    val balance: String? = null,
    val balanceAmount: String? = null,
    val error: String? = null,
    val quote: QuoteUiState = QuoteUiState.Loading,
    val volume: VolumeUiState = VolumeUiState.Loading,
)

/** Volume do dia na plataforma (US8). */
sealed interface VolumeUiState {
    data object Loading : VolumeUiState

    /** [date] do dia em São Paulo (`07/12/2026`); [bought] e [sold] já formatados em bitcoin. */
    data class Available(
        val date: String,
        val bought: String,
        val sold: String,
    ) : VolumeUiState

    data class Unavailable(
        val message: String,
    ) : VolumeUiState
}

/** Cotação atual na tela inicial (US3). */
sealed interface QuoteUiState {
    data object Loading : QuoteUiState

    /**
     * Preços já formatados em reais e data e hora da cotação em America/Sao_Paulo. [buyPrice] é o
     * que o cliente recebe ao vender; [sellPrice], o que paga ao comprar. [stale] = `true` quando é a
     * última cotação conhecida (FR-018).
     */
    data class Available(
        val buyPrice: String,
        val sellPrice: String,
        val quotedAt: String,
        val stale: Boolean,
    ) : QuoteUiState

    data class Unavailable(
        val message: String,
    ) : QuoteUiState
}

/**
 * Tela inicial: saldo disponível (FR-015), cotação atual (FR-016 a FR-018) e volume do dia (FR-041
 * a FR-043). A tela pede [refresh] cada vez que é exibida, de modo que o saldo reflete um depósito
 * recém-feito. Em falha, mantém o último saldo lido; a cotação anterior também é mantida em falha de
 * transporte, mas não quando a API informa que não há cotação disponível; o volume anterior é mantido
 * em qualquer falha, pois traz a data a que se refere.
 */
class HomeViewModel(
    private val accountApi: AccountApi,
    private val quotationApi: QuotationApi,
    private val tradingApi: TradingApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = mutableState.asStateFlow()

    fun refresh() {
        mutableState.update { it.copy(loading = true) }
        viewModelScope.launch { refreshBalance() }
        viewModelScope.launch { refreshQuote() }
        viewModelScope.launch { refreshVolume() }
    }

    private suspend fun refreshBalance() {
        val result = accountApi.balance()
        mutableState.update { current ->
            val done = current.copy(loading = false)
            when (result) {
                is ApiResult.Success -> {
                    done.copy(
                        balance = BrFormat.reais(result.value.balance),
                        balanceAmount = result.value.balance,
                        error = null,
                    )
                }

                is ApiResult.ApiFailure -> {
                    done.copy(error = UiMessages.queryFailure(result.error))
                }

                is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                    done.copy(error = UiMessages.transportFailure(result))
                }
            }
        }
    }

    private suspend fun refreshQuote() {
        val result = quotationApi.current()
        mutableState.update { current ->
            val previous = current.quote as? QuoteUiState.Available
            val quote =
                when (result) {
                    is ApiResult.Success -> {
                        result.value.toQuoteUiState()
                    }

                    // Sem cotação nenhuma, nem a última conhecida (FR-018): a anterior deixa de valer.
                    is ApiResult.ApiFailure -> {
                        if (result.error.code == ErrorCode.QUOTE_UNAVAILABLE) {
                            QuoteUiState.Unavailable(result.error.message)
                        } else {
                            previous ?: QuoteUiState.Unavailable(UiMessages.queryFailure(result.error))
                        }
                    }

                    is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                        previous ?: QuoteUiState.Unavailable(UiMessages.transportFailure(result).orEmpty())
                    }
                }
            current.copy(quote = quote)
        }
    }

    private suspend fun refreshVolume() {
        val result = tradingApi.dailyVolume()
        mutableState.update { current ->
            val previous = current.volume as? VolumeUiState.Available
            val volume =
                when (result) {
                    is ApiResult.Success -> {
                        result.value.toVolumeUiState()
                    }

                    is ApiResult.ApiFailure -> {
                        previous ?: VolumeUiState.Unavailable(UiMessages.queryFailure(result.error))
                    }

                    is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                        previous ?: VolumeUiState.Unavailable(UiMessages.transportFailure(result).orEmpty())
                    }
                }
            current.copy(volume = volume)
        }
    }
}

/** Volume da API como a interface o mostra: data em `dd/MM/aaaa` e quantidades em bitcoin. */
fun DailyVolumeResponse.toVolumeUiState(): VolumeUiState.Available =
    VolumeUiState.Available(
        date = formatDate(date),
        bought = BrFormat.bitcoin(boughtBtc),
        sold = BrFormat.bitcoin(soldBtc),
    )

/** Cotação da API como a interface a mostra: preços em reais e data e hora em America/Sao_Paulo. */
fun QuoteResponse.toQuoteUiState(): QuoteUiState.Available =
    QuoteUiState.Available(
        buyPrice = BrFormat.reais(buyPrice),
        sellPrice = BrFormat.reais(sellPrice),
        quotedAt = formatDateTime(quotedAt),
        stale = stale,
    )
