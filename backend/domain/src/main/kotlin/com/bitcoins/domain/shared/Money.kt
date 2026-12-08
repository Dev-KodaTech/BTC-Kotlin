package com.bitcoins.domain.shared

import java.math.BigDecimal
import java.math.RoundingMode

/** Valor em reais: escala 2, nunca negativo (data-model.md seção 1). */
@JvmInline
value class Money private constructor(
    val amount: BigDecimal,
) : Comparable<Money> {
    operator fun plus(other: Money): Money = Money(amount + other.amount)

    operator fun minus(other: Money): Outcome<Money, MonetaryValueError> = of(amount - other.amount)

    /**
     * Uso interno: diferença para um [other] que não supera este valor, condição que quem chama já
     * comparou explicitamente; o resultado nunca é negativo.
     */
    internal fun reducedBy(other: Money): Money = Money(amount - other.amount)

    /** Quantidade de bitcoin comprada com este valor, arredondada para baixo na 8ª casa (FR-049). */
    operator fun div(price: BitcoinPrice): BitcoinAmount =
        BitcoinAmount.truncating(amount.divide(price.amount, BitcoinAmount.SCALE, RoundingMode.DOWN))

    override fun compareTo(other: Money): Int = amount.compareTo(other.amount)

    fun toPlainString(): String = amount.toPlainString()

    override fun toString(): String = toPlainString()

    companion object {
        const val SCALE = 2

        val ZERO = Money(BigDecimal.ZERO.setScale(SCALE))

        fun of(value: BigDecimal): Outcome<Money, MonetaryValueError> =
            when {
                value.signum() < 0 -> Outcome.Failure(MonetaryValueError.Negative)
                !value.hasAtMostDecimals(SCALE) -> Outcome.Failure(MonetaryValueError.TooManyDecimals)
                else -> Outcome.Success(Money(value.setScale(SCALE)))
            }

        /** Uso interno: resultado de produto já não negativo, arredondado para baixo na 2ª casa. */
        internal fun truncating(value: BigDecimal): Money = Money(value.setScale(SCALE, RoundingMode.DOWN))
    }
}
