package com.bitcoins.frontend.state

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.formatting.BrFormat
import kotlin.time.Instant

// Leitura dos valores da API para as telas, comum a todos os ViewModels.

/** Data e hora da API em pt-BR, America/Sao_Paulo; o texto original se não puder ser lido. */
internal fun formatDateTime(isoDateTime: String): String {
    val instant = Instant.parseOrNull(isoDateTime) ?: return isoDateTime
    return BrFormat.dateTime(instant)
}

/** Data civil da API (`AAAA-MM-DD`) em `dd/MM/aaaa`; o texto original se não puder ser lido. */
internal fun formatDate(isoDate: String): String = BrFormat.isoDate(isoDate) ?: isoDate

/**
 * Depósito, compra ou venda sem resposta conclusiva: a operação pode ter sido gravada ou ainda estar
 * em andamento, e a repetição exige a mesma chave de idempotência (FR-055).
 */
internal fun ApiResult<*>.isInconclusive(): Boolean =
    this == ApiResult.NetworkFailure ||
        this is ApiResult.UnexpectedResponse ||
        (this is ApiResult.ApiFailure && error.code == ErrorCode.OPERATION_IN_PROGRESS)
