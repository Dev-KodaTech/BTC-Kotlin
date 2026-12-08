package com.bitcoins.frontend.state.home

import com.bitcoins.frontend.state.REAIS_SCALE
import com.bitcoins.frontend.state.decimalToUnits
import com.bitcoins.frontend.state.unitsToDecimal
import com.bitcoins.shared.formatting.BrFormat

/**
 * Patrimônio total do dashboard: saldo disponível mais o valor bruto atual dos investimentos, os
 * dois no formato neutro da API (`"1234.56"`). Devolve o total formatado em reais, ou `null` enquanto
 * um dos dois não tiver sido lido (ou não puder ser avaliado, sem cotação).
 */
fun totalPatrimony(
    balanceAmount: String?,
    investmentsAmount: String?,
): String? {
    val balance = balanceAmount?.let { decimalToUnits(it, REAIS_SCALE) }
    val investments = investmentsAmount?.let { decimalToUnits(it, REAIS_SCALE) }
    return if (balance == null || investments == null) {
        null
    } else {
        BrFormat.reais(unitsToDecimal(balance + investments, REAIS_SCALE))
    }
}
