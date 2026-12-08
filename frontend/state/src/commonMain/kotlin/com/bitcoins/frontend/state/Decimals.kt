package com.bitcoins.frontend.state

import kotlin.math.abs

// Soma exata dos valores decimais da API, em unidades inteiras (centavos, satoshis), sem `Double`.

/** Casas decimais dos valores em reais da API. */
internal const val REAIS_SCALE = 2

/** Casas decimais das quantidades de bitcoin da API. */
internal const val BITCOIN_SCALE = 8

/** `"1234.56"` com 2 casas → `123456`; `null` se o texto não for um decimal com até [scale] casas. */
internal fun decimalToUnits(
    neutral: String,
    scale: Int,
): Long? {
    val unsigned = neutral.removePrefix("-")
    val integerPart = unsigned.substringBefore('.')
    val fraction = unsigned.substringAfter('.', missingDelimiterValue = "")
    val readable =
        integerPart.isNotEmpty() && fraction.length <= scale && (integerPart + fraction).all { it in '0'..'9' }
    val units = if (readable) (integerPart + fraction.padEnd(scale, '0')).toLongOrNull() else null
    return units?.let { if (neutral.startsWith("-")) -it else it }
}

/** `123456` com 2 casas → `"1234.56"`; `-5` com 2 casas → `"-0.05"`. */
internal fun unitsToDecimal(
    units: Long,
    scale: Int,
): String {
    val digits = abs(units).toString().padStart(scale + 1, '0')
    val sign = if (units < 0) "-" else ""
    return "$sign${digits.dropLast(scale)}.${digits.takeLast(scale)}"
}
