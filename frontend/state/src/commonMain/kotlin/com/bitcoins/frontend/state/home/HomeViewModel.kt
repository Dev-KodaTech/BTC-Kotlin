package com.bitcoins.frontend.state.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.QuoteResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Instant

/**
 * Estado da tela inicial. [balance] já formatado em reais; `null` enquanto não houver saldo lido.
 * [loading] e [error] dizem respeito ao saldo; a cotação tem estado próprio em [quote].
 */
data class HomeUiState(
    val loading: Boolean = false,
    val balance: String? = null,
    val error: String? = null,
    val quote: QuoteUiState = QuoteUiState.Loading,
)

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
 * Tela inicial: saldo disponível (FR-015) e cotação atual (FR-016 a FR-018). A tela pede [refresh]
 * cada vez que é exibida, de modo que o saldo reflete um depósito recém-feito. Em falha, mantém o
 * último saldo lido; a cotação anterior também é mantida em falha de transporte, mas não quando a
 * API informa que não há cotação disponível.
 */
class HomeViewModel(
    private val accountApi: AccountApi,
    private val quotationApi: QuotationApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = mutableState.asStateFlow()

    fun refresh() {
        mutableState.update { it.copy(loading = true) }
        viewModelScope.launch { refreshBalance() }
        viewModelScope.launch { refreshQuote() }
    }

    private suspend fun refreshBalance() {
        val result = accountApi.balance()
        mutableState.update { current ->
            val done = current.copy(loading = false)
            when (result) {
                is ApiResult.Success -> {
                    done.copy(balance = BrFormat.reais(result.value.balance), error = null)
                }

                is ApiResult.ApiFailure -> {
                    done.copy(error = result.error.message)
                }

                ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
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

                    is ApiResult.ApiFailure -> {
                        if (result.error.code == ErrorCode.QUOTE_UNAVAILABLE || previous == null) {
                            QuoteUiState.Unavailable(result.error.message)
                        } else {
                            previous
                        }
                    }

                    ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
                        previous ?: QuoteUiState.Unavailable(UiMessages.transportFailure(result).orEmpty())
                    }
                }
            current.copy(quote = quote)
        }
    }
}

/** Cotação da API como a interface a mostra: preços em reais e data e hora em America/Sao_Paulo. */
fun QuoteResponse.toQuoteUiState(): QuoteUiState.Available =
    QuoteUiState.Available(
        buyPrice = BrFormat.reais(buyPrice),
        sellPrice = BrFormat.reais(sellPrice),
        quotedAt = runCatching { BrFormat.dateTime(Instant.parse(quotedAt)) }.getOrDefault(quotedAt),
        stale = stale,
    )
