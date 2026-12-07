package com.bitcoins.frontend.state.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.shared.formatting.BrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estado da tela inicial. [balance] já formatado em reais; `null` enquanto não houver saldo lido. */
data class HomeUiState(
    val loading: Boolean = false,
    val balance: String? = null,
    val error: String? = null,
)

/**
 * Tela inicial (US2): saldo disponível do cliente (FR-015). A tela pede [refresh] cada vez que é
 * exibida, de modo que o saldo reflete um depósito recém-feito. Em falha, mantém o último saldo lido.
 */
class HomeViewModel(
    private val api: AccountApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = mutableState.asStateFlow()

    fun refresh() {
        mutableState.update { it.copy(loading = true) }
        viewModelScope.launch {
            val result = api.balance()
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
    }
}
