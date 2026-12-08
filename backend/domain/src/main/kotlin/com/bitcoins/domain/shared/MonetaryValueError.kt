package com.bitcoins.domain.shared

import java.math.BigDecimal

/** Violação de invariante ao criar ou combinar valores monetários (data-model.md seção 1). */
sealed interface MonetaryValueError {
    data object Negative : MonetaryValueError

    data object NotPositive : MonetaryValueError

    data object TooManyDecimals : MonetaryValueError
}

internal fun BigDecimal.hasAtMostDecimals(scale: Int): Boolean = stripTrailingZeros().scale() <= scale
