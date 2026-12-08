package com.bitcoins.domain.shared

import java.math.BigDecimal

/** Preço de 1 bitcoin em reais: escala 2, sempre positivo (data-model.md seção 1). */
@JvmInline
value class BitcoinPrice private constructor(
    val amount: BigDecimal,
) : Comparable<BitcoinPrice> {
    override fun compareTo(other: BitcoinPrice): Int = amount.compareTo(other.amount)

    fun toPlainString(): String = amount.toPlainString()

    override fun toString(): String = toPlainString()

    companion object {
        const val SCALE = 2

        fun of(value: BigDecimal): Outcome<BitcoinPrice, MonetaryValueError> =
            when {
                value.signum() <= 0 -> Outcome.Failure(MonetaryValueError.NotPositive)
                !value.hasAtMostDecimals(SCALE) -> Outcome.Failure(MonetaryValueError.TooManyDecimals)
                else -> Outcome.Success(BitcoinPrice(value.setScale(SCALE)))
            }
    }
}
