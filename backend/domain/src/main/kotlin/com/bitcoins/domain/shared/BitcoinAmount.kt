package com.bitcoins.domain.shared

import java.math.BigDecimal
import java.math.RoundingMode

/** Quantidade de bitcoin: escala 8, nunca negativa (data-model.md seção 1). */
@JvmInline
value class BitcoinAmount private constructor(
    val quantity: BigDecimal,
) : Comparable<BitcoinAmount> {
    operator fun plus(other: BitcoinAmount): BitcoinAmount = BitcoinAmount(quantity + other.quantity)

    operator fun minus(other: BitcoinAmount): Outcome<BitcoinAmount, MonetaryValueError> = of(quantity - other.quantity)

    /**
     * Uso interno: diferença para um [other] que não supera esta quantidade, condição que quem
     * chama já comparou explicitamente; o resultado nunca é negativo.
     */
    internal fun reducedBy(other: BitcoinAmount): BitcoinAmount = BitcoinAmount(quantity - other.quantity)

    /** Valor desta quantidade ao preço informado, arredondado para baixo na 2ª casa (FR-049). */
    operator fun times(price: BitcoinPrice): Money = Money.truncating(quantity * price.amount)

    fun isZero(): Boolean = quantity.signum() == 0

    override fun compareTo(other: BitcoinAmount): Int = quantity.compareTo(other.quantity)

    fun toPlainString(): String = quantity.toPlainString()

    override fun toString(): String = toPlainString()

    companion object {
        const val SCALE = 8

        val ZERO = BitcoinAmount(BigDecimal.ZERO.setScale(SCALE))

        fun of(value: BigDecimal): Outcome<BitcoinAmount, MonetaryValueError> =
            when {
                value.signum() < 0 -> Outcome.Failure(MonetaryValueError.Negative)
                !value.hasAtMostDecimals(SCALE) -> Outcome.Failure(MonetaryValueError.TooManyDecimals)
                else -> Outcome.Success(BitcoinAmount(value.setScale(SCALE)))
            }

        /** Uso interno: resultado de divisão já não negativo, arredondado para baixo na 8ª casa. */
        internal fun truncating(value: BigDecimal): BitcoinAmount =
            BitcoinAmount(value.setScale(SCALE, RoundingMode.DOWN))
    }
}
