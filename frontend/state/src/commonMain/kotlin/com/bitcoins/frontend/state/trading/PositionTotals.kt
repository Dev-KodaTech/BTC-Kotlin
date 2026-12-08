package com.bitcoins.frontend.state.trading

import com.bitcoins.frontend.state.BITCOIN_SCALE
import com.bitcoins.frontend.state.REAIS_SCALE
import com.bitcoins.frontend.state.decimalToUnits
import com.bitcoins.frontend.state.unitsToDecimal
import com.bitcoins.shared.contracts.InvestmentResponse
import com.bitcoins.shared.formatting.BrFormat
import kotlin.math.abs

/**
 * Totais da posição para o dashboard, somados dos investimentos abertos devolvidos pela API (soma
 * exata, em centavos e satoshis). [currentGrossAmount] é o total atual no formato neutro da API,
 * para compor o patrimônio com o saldo. Os campos de avaliação são `null` quando algum investimento
 * veio sem valor atual (sem cotação, FR-029); [resultPercent] também é `null` sem valor investido.
 */
data class PositionTotals(
    val count: Int,
    val investedAmount: String,
    val btcQuantity: String,
    val currentGrossValue: String?,
    val currentGrossAmount: String?,
    val result: String?,
    val resultPercent: String?,
    val trend: VariationTrend?,
)

/** Totais dos investimentos; `null` se algum valor investido ou quantidade não puder ser lido. */
internal fun totalsOf(investments: List<InvestmentResponse>): PositionTotals? {
    val invested = investments.sumUnits(REAIS_SCALE) { it.investedAmount }
    val btc = investments.sumUnits(BITCOIN_SCALE) { it.btcQuantity }
    if (invested == null || btc == null) return null
    val current = investments.sumUnits(REAIS_SCALE) { it.currentGrossValue }
    val result = current?.let { it - invested }
    return PositionTotals(
        count = investments.size,
        investedAmount = BrFormat.reais(unitsToDecimal(invested, REAIS_SCALE)),
        btcQuantity = BrFormat.bitcoin(unitsToDecimal(btc, BITCOIN_SCALE)),
        currentGrossValue = current?.let { BrFormat.reais(unitsToDecimal(it, REAIS_SCALE)) },
        currentGrossAmount = current?.let { unitsToDecimal(it, REAIS_SCALE) },
        result = result?.let(::signedReais),
        resultPercent = result?.let { percentOf(it, invested) }?.let(::signedPercent),
        trend = result?.let { trendOf(unitsToDecimal(it, REAIS_SCALE)) },
    )
}

/** `"10.00"` → `"+10,00%"`; `"-10.00"` → `"-10,00%"`; `"0.00"` → `"0,00%"`. */
internal fun signedPercent(value: String): String {
    val formatted = BrFormat.percent(value)
    return if (trendOf(value) == VariationTrend.GAIN) "+$formatted" else formatted
}

internal fun trendOf(value: String): VariationTrend =
    when {
        value.startsWith("-") -> VariationTrend.LOSS
        value.any { it in '1'..'9' } -> VariationTrend.GAIN
        else -> VariationTrend.NONE
    }

private fun List<InvestmentResponse>.sumUnits(
    scale: Int,
    amount: (InvestmentResponse) -> String?,
): Long? {
    val units = map { investment -> amount(investment)?.let { decimalToUnits(it, scale) } }
    return if (units.any { it == null }) null else units.filterNotNull().sum()
}

/** Resultado em centavos como `"+ R$ 98,90"`, `"- R$ 73,56"` ou `"R$ 0,00"`. */
private fun signedReais(units: Long): String {
    val amount = BrFormat.reais(unitsToDecimal(abs(units), REAIS_SCALE))
    return when {
        units > 0 -> "+ $amount"
        units < 0 -> "- $amount"
        else -> amount
    }
}

/** Resultado sobre o investido, em percentual com 2 casas (arredondado ao mais próximo); `null` sem investido. */
private fun percentOf(
    result: Long,
    invested: Long,
): String? {
    if (invested <= 0) return null
    val hundredths = (abs(result) * PERCENT_HUNDREDTHS * 2 + invested) / (invested * 2)
    return unitsToDecimal(if (result < 0) -hundredths else hundredths, REAIS_SCALE)
}

/** Fator de uma razão para centésimos de ponto percentual (`0,0424` → `424`). */
private const val PERCENT_HUNDREDTHS = 10_000L
