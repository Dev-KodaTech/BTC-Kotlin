package com.bitcoins.application.account

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.shared.Outcome

/** Extrato imutável (data-model.md seção 2.5): só inserção; nenhum lançamento é alterado ou removido. */
interface FinancialLedger {
    /** Insere o lançamento na transação corrente. */
    fun append(entry: LedgerEntry): Outcome<Unit, DependencyUnavailable>
}
