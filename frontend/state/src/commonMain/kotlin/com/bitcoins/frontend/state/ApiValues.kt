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
 * em andamento, e a repetição exige a mesma chave de idempotência (FR-055). Além da falha de rede e
 * da resposta inesperada, entram a operação em andamento e as falhas do servidor (`INTERNAL_ERROR`,
 * `SERVICE_UNAVAILABLE`): não são recusa de regra, e a operação pode ter sido gravada antes da
 * falha (por exemplo, conexão perdida no commit). Manter a chave é sempre seguro, porque um pedido
 * que não foi gravado é processado como novo.
 */
internal fun ApiResult<*>.isInconclusive(): Boolean =
    when (this) {
        is ApiResult.NetworkFailure, is ApiResult.UnexpectedResponse -> true
        is ApiResult.Success -> false
        is ApiResult.ApiFailure -> error.code in INCONCLUSIVE_CODES
    }

private val INCONCLUSIVE_CODES =
    setOf(ErrorCode.OPERATION_IN_PROGRESS, ErrorCode.SERVICE_UNAVAILABLE, ErrorCode.INTERNAL_ERROR)
