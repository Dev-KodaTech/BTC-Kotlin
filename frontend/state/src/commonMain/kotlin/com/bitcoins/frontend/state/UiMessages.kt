package com.bitcoins.frontend.state

import com.bitcoins.frontend.data.ApiResult

/** Mensagens da interface para falhas sem corpo de erro da API. */
object UiMessages {
    const val NETWORK_FAILURE = "Não foi possível conectar ao servidor. Verifique sua conexão e tente novamente."
    const val UNEXPECTED_RESPONSE = "O servidor respondeu de forma inesperada. Tente novamente em instantes."

    /** Mensagem de uma falha de transporte; `null` para os resultados que trazem `ErrorResponse`. */
    fun transportFailure(result: ApiResult<*>): String? =
        when (result) {
            ApiResult.NetworkFailure -> NETWORK_FAILURE
            is ApiResult.UnexpectedResponse -> UNEXPECTED_RESPONSE
            is ApiResult.ApiFailure, is ApiResult.Success -> null
        }
}
