package com.bitcoins.frontend.state.trading

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.home.QuoteUiState
import com.bitcoins.frontend.state.home.toQuoteUiState
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.QuoteResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlin.time.Instant

// Partes comuns das telas de compra e de venda.

/** Cotação de referência exibida antes de negociar. */
internal fun ApiResult<QuoteResponse>.toReferenceQuote(): QuoteUiState =
    when (this) {
        is ApiResult.Success -> {
            value.toQuoteUiState()
        }

        is ApiResult.ApiFailure -> {
            QuoteUiState.Unavailable(error.message)
        }

        ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> {
            QuoteUiState.Unavailable(UiMessages.transportFailure(this).orEmpty())
        }
    }

/**
 * A operação pode ter sido gravada ou ainda estar em andamento: a repetição exige a mesma chave de
 * idempotência (FR-055).
 */
internal fun ApiResult<*>.isInconclusive(): Boolean =
    this == ApiResult.NetworkFailure ||
        this is ApiResult.UnexpectedResponse ||
        (this is ApiResult.ApiFailure && error.code == ErrorCode.OPERATION_IN_PROGRESS)

/** Data e hora da API em pt-BR, America/Sao_Paulo; o texto original se não puder ser lido. */
internal fun formatDateTime(isoDateTime: String): String =
    runCatching { BrFormat.dateTime(Instant.parse(isoDateTime)) }.getOrDefault(isoDateTime)
