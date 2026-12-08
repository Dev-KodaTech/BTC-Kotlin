package com.bitcoins.shared.contracts

import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import kotlinx.serialization.Serializable

/** Corpo de toda resposta de erro (contracts/errors.md). */
@Serializable
data class ErrorResponse(
    val code: ErrorCode,
    val message: String,
    val fields: List<FieldError>,
    val requestId: String,
)

/** Erro de um campo; presente apenas em `VALIDATION_FAILED`. */
@Serializable
data class FieldError(
    val field: String,
    val code: FieldErrorCode,
    val message: String,
)
