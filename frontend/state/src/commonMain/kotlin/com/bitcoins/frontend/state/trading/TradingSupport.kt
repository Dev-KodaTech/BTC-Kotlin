package com.bitcoins.frontend.state.trading

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.home.toQuoteUiState
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.QuoteResponse

// Partes comuns das telas de compra e de venda.

/** Cotação de referência exibida antes de negociar. */
internal fun ApiResult<QuoteResponse>.toReferenceQuote(): QuoteUiState =
    when (this) {
        is ApiResult.Success -> {
            value.toQuoteUiState()
        }

        is ApiResult.ApiFailure -> {
            val message =
                if (error.code ==
                    ErrorCode.QUOTE_UNAVAILABLE
                ) {
                    error.message
                } else {
                    UiMessages.queryFailure(error)
                }
            QuoteUiState.Unavailable(message)
        }

        is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
            QuoteUiState.Unavailable(UiMessages.transportFailure(this).orEmpty())
        }
    }
