package com.bitcoins.frontend.iosui.account

import com.bitcoins.frontend.state.account.StatementItem
import com.bitcoins.shared.contracts.MovementType

// Filtro por tipo e agrupamento por dia da lista do extrato (StatementScreen).

/** Filtro por tipo, só sobre a lista já lida: Tudo, Compras (com reinvestimentos), Vendas e Depósitos. */
internal enum class MovementFilter(
    val label: String,
    val types: Set<MovementType>,
) {
    ALL("Tudo", MovementType.entries.toSet()),
    PURCHASES("Compras", setOf(MovementType.PURCHASE, MovementType.REINVESTMENT)),
    SALES("Vendas", setOf(MovementType.REDEMPTION)),
    DEPOSITS("Depósitos", setOf(MovementType.DEPOSIT)),
    ;

    fun accepts(item: StatementItem): Boolean = item.type in types
}

/** Uma linha da lista: o cabeçalho de um dia ou uma movimentação. */
internal sealed interface StatementRow {
    val key: String

    class Day(
        val title: String,
    ) : StatementRow {
        override val key: String get() = "day-$title"
    }

    class Entry(
        val item: StatementItem,
    ) : StatementRow {
        override val key: String get() = item.id
    }
}

/** As movimentações, na ordem recebida, com um cabeçalho antes de cada dia diferente. */
internal fun groupedByDay(
    items: List<StatementItem>,
    today: String,
): List<StatementRow> {
    val rows = mutableListOf<StatementRow>()
    var lastDay: String? = null
    items.forEach { item ->
        val day = item.occurredAt.substringBefore(' ')
        if (day != lastDay) {
            rows += StatementRow.Day(dayTitle(day, today))
            lastDay = day
        }
        rows += StatementRow.Entry(item)
    }
    return rows
}

/** `"10/12/2026"` → `"HOJE, 10 DE DEZEMBRO"`, `"8 DE DEZEMBRO"` ou, em outro ano, `"8 DE DEZEMBRO DE 2025"`. */
internal fun dayTitle(
    brDate: String,
    today: String,
): String {
    val parts = brDate.split('/')
    val monthName = parts.getOrNull(1)?.toIntOrNull()?.let { MONTHS.getOrNull(it - 1) }
    if (parts.size != BR_DATE_PARTS || monthName == null) return brDate
    val (day, _, year) = parts
    val dayNumber = day.trimStart('0').ifEmpty { "0" }
    val title =
        when {
            isoDateOfBr(brDate) == today -> "Hoje, $dayNumber de $monthName"
            year == today.take(YEAR_LENGTH) -> "$dayNumber de $monthName"
            else -> "$dayNumber de $monthName de $year"
        }
    return title.uppercase()
}

private const val BR_DATE_PARTS = 3
private const val YEAR_LENGTH = 4
