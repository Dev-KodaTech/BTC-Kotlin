package com.bitcoins.api.validation

import com.bitcoins.application.shared.IdempotencyKey
import com.bitcoins.shared.constants.FieldErrorCode
import java.util.UUID

/** Leitura do cabeçalho `Idempotency-Key` (contracts/errors.md, códigos por campo). */
sealed interface IdempotencyKeyHeader {
    data class Valid(
        val key: IdempotencyKey,
    ) : IdempotencyKeyHeader

    data class Invalid(
        val code: FieldErrorCode,
    ) : IdempotencyKeyHeader

    companion object {
        // Só a forma canônica: `UUID.fromString` aceita variações como grupos sem zeros à esquerda.
        private val CANONICAL =
            Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

        fun parse(raw: String?): IdempotencyKeyHeader =
            when {
                raw.isNullOrBlank() -> Invalid(FieldErrorCode.REQUIRED)
                !CANONICAL.matches(raw) -> Invalid(FieldErrorCode.INVALID_IDEMPOTENCY_KEY)
                else -> Valid(IdempotencyKey(UUID.fromString(raw)))
            }
    }
}
