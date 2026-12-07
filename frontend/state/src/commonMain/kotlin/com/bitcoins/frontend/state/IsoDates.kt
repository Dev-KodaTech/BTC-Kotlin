package com.bitcoins.frontend.state

private const val ISO_DATE_PARTS = 3

/**
 * `"2026-12-07"` → `"07/12/2026"`, sem fuso: a data já é um dia civil de São Paulo. Texto fora do
 * formato `AAAA-MM-DD` volta como veio.
 */
internal fun brDate(iso: String): String {
    val parts = iso.split('-')
    if (parts.size != ISO_DATE_PARTS) return iso
    val (year, month, day) = parts
    return "$day/$month/$year"
}
