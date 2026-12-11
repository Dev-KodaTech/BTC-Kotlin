package com.bitcoins.frontend.state

import com.bitcoins.shared.formatting.BrFormat

/**
 * Contas das telas com valores já formatados em pt-BR (`R$ 1.234,56`), feitas em unidades inteiras
 * (centavos, satoshis), sem `Double`: estimativa de quantidade, somas e diferenças. Nada aqui
 * substitui o que a API devolve; são só números de apoio para o cliente se situar.
 */
object AmountMath {
    /** `"R$ 1.234,56"` → `"1234.56"`; `null` se o texto não for um valor em reais. */
    fun neutralOf(formattedReais: String): String? {
        val neutral =
            formattedReais
                .removePrefix("R$")
                .trim()
                .replace(".", "")
                .replace(',', '.')
        return neutral.takeIf { decimalToUnits(it, REAIS_SCALE) != null }
    }

    /**
     * Quantidade aproximada de bitcoin que [reaisNeutral] (`"500"`, `"500.00"`) compra ou rende a
     * [priceFormatted] por bitcoin, formatada (`"0,00098039 BTC"`); `null` se não der para calcular.
     */
    fun bitcoinFor(
        reaisNeutral: String,
        priceFormatted: String,
    ): String? {
        val cents = decimalToUnits(reaisNeutral, REAIS_SCALE)
        val priceCents = unitsOf(priceFormatted)
        val computable =
            cents != null && priceCents != null && priceCents > 0 && cents in 0..MAX_CENTS_FOR_ESTIMATE
        return if (computable) {
            BrFormat.bitcoin(unitsToDecimal(cents!! * SATOSHIS_PER_BITCOIN / priceCents!!, BITCOIN_SCALE))
        } else {
            null
        }
    }

    /** Soma de valores formatados, formatada; o que não for valor conta como zero. */
    fun sumReais(formatted: List<String>): String {
        val total = formatted.sumOf { unitsOf(it) ?: 0L }
        return BrFormat.reais(unitsToDecimal(total, REAIS_SCALE))
    }

    /** [minuend] menos [subtrahend], os dois formatados; `null` se algum não for valor. */
    fun differenceReais(
        minuend: String,
        subtrahend: String,
    ): String? {
        val a = unitsOf(minuend)
        val b = unitsOf(subtrahend)
        return if (a != null && b != null) BrFormat.reais(unitsToDecimal(a - b, REAIS_SCALE)) else null
    }

    /** `"R$ 1.234,56"` → `123456` centavos; `null` se o texto não for um valor em reais. */
    private fun unitsOf(formattedReais: String): Long? =
        neutralOf(formattedReais)?.let { decimalToUnits(it, REAIS_SCALE) }

    private const val SATOSHIS_PER_BITCOIN = 100_000_000L

    /** Acima disso `cents * SATOSHIS_PER_BITCOIN` não cabe em `Long` (R$ 900 milhões). */
    private const val MAX_CENTS_FOR_ESTIMATE = 90_000_000_000L
}
