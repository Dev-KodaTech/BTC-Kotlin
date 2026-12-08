package com.bitcoins.domain.trading

import com.bitcoins.domain.shared.BitcoinPrice
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Variação percentual entre o preço de compra e o preço atual (data-model.md seção 1): escala 2,
 * pode ser negativa. Sempre arredondada para o valor mais baixo (`FLOOR`): −5,1724% vira −5,18% e
 * +5,1724% vira +5,17% (FR-028; research.md R-16 D-1).
 */
@JvmInline
value class VariationPercent private constructor(
    val value: BigDecimal,
) : Comparable<VariationPercent> {
    override fun compareTo(other: VariationPercent): Int = value.compareTo(other.value)

    fun toPlainString(): String = value.toPlainString()

    override fun toString(): String = toPlainString()

    companion object {
        const val SCALE = 2

        private val HUNDRED = BigDecimal(100)

        /** `floor2(((current − purchase) / purchase) × 100)`, calculado sobre o quociente exato. */
        fun between(
            purchasePrice: BitcoinPrice,
            currentPrice: BitcoinPrice,
        ): VariationPercent =
            VariationPercent(
                (currentPrice.amount - purchasePrice.amount)
                    .multiply(HUNDRED)
                    .divide(purchasePrice.amount, SCALE, RoundingMode.FLOOR),
            )
    }
}
