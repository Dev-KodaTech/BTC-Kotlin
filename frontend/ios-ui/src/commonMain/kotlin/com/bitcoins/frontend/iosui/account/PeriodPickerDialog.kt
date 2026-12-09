package com.bitcoins.frontend.iosui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.core.theme.MinTouchTarget
import platform.Foundation.NSLocale

/**
 * Seletor do período do extrato (US4 cenário 2): duas datas, "Data inicial" e "Data final", cada
 * uma escolhida num `DatePicker` do sistema em modo calendário, sem entrada de texto (CMP-8938).
 * Dois seletores em vez de um `DateRangePicker` (research.md R-06): o intervalo do sistema não deixa
 * escolher o fim antes do início, e a spec pede que esse período seja aceito pelo seletor e recusado
 * com a mensagem da 001 antes do envio; os cabeçalhos e botões são próprios, em pt-BR (FR-004).
 *
 * [initialFrom] e [initialTo] são o período aplicado, em `AAAA-MM-DD`. [onApply] recebe as datas
 * escolhidas em `AAAA-MM-DD` (`null` na não escolhida); "Últimos 90 dias" devolve as duas `null`,
 * o período padrão da 001. "Cancelar" só fecha ([onDismiss]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodPickerDialog(
    initialFrom: String?,
    initialTo: String?,
    onApply: (from: String?, to: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val fromState = remember { datePickerState(initialFrom) }
    val toState = remember { datePickerState(initialTo) }
    var editingTo by rememberSaveable { mutableStateOf(false) }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(
                        fromState.selectedDateMillis?.let(::isoDateOf),
                        toState.selectedDateMillis?.let(::isoDateOf),
                    )
                },
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) { Text(APPLY) }
        },
        // Os dois botões soltos, sem `Row`: a fileira de botões do diálogo quebra linha no maior
        // tamanho de texto, e um `Row` aqui impediria a quebra entre eles (FR-013).
        dismissButton = {
            TextButton(onClick = { onApply(null, null) }, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                Text(LAST_90_DAYS)
            }
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = MinTouchTarget)) { Text(CANCEL) }
        },
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                TITLE,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 16.dp).semantics { heading() },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateChoice(FROM, fromState, selected = !editingTo, { editingTo = false }, Modifier.weight(1f))
                DateChoice(TO, toState, selected = editingTo, { editingTo = true }, Modifier.weight(1f))
            }
        }
        // Um seletor por vez: o da data que está sendo escolhida. Sem título nem cabeçalho internos
        // (o texto deles segue o idioma do aparelho); as datas escolhidas aparecem nos botões acima.
        DatePicker(
            state = if (editingTo) toState else fromState,
            title = null,
            headline = null,
            showModeToggle = false,
        )
    }
}

/** Botão de uma das datas, com a data escolhida em texto e falada; o selecionado é o que o calendário edita. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateChoice(
    label: String,
    state: DatePickerState,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val date = state.selectedDateMillis?.let(::isoDateOf)?.let(::brDateOf)
    val spokenDate = date?.let(SpokenValues::date)
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) scheme.secondaryContainer else scheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) scheme.primary else scheme.outline),
        modifier =
            modifier
                .heightIn(min = MinTouchTarget)
                .selectable(selected = selected, role = Role.Tab, onClick = onSelect),
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.Start) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            // A data escolhida é falada por extenso, não dígito a dígito (FR-014).
            Text(
                date ?: NOT_CHOSEN,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { spokenDate?.let { contentDescription = it } },
            )
        }
    }
}

/** Estado de um seletor em pt-BR, com a data de [isoDate] (`AAAA-MM-DD`) já escolhida, se houver. */
@OptIn(ExperimentalMaterial3Api::class)
private fun datePickerState(isoDate: String?): DatePickerState {
    val millis = isoDate?.let(::millisOf)
    return DatePickerState(
        locale = NSLocale(localeIdentifier = "pt_BR"),
        initialSelectedDateMillis = millis,
        initialDisplayedMonthMillis = millis,
    )
}

/** `AAAA-MM-DD` da meia-noite UTC em [millis], como o `DatePicker` representa o dia escolhido. */
internal fun isoDateOf(millis: Long): String {
    val days = millis.floorDiv(MILLIS_PER_DAY)
    return civilFromDays(days)
}

/** Meia-noite UTC de [isoDate] (`AAAA-MM-DD`); `null` fora do formato. */
internal fun millisOf(isoDate: String): Long? {
    val parts = isoDate.split('-').mapNotNull { it.toIntOrNull() }
    if (parts.size != ISO_DATE_PARTS) return null
    val (year, month, day) = parts
    return daysFromCivil(year, month, day) * MILLIS_PER_DAY
}

private fun brDateOf(isoDate: String): String = isoDate.split('-').reversed().joinToString("/")

// Conversão entre dia do calendário e dias desde 1970-01-01 (algoritmo de H. Hinnant, "chrono-
// compatible low-level date algorithms"), sem depender de uma biblioteca de datas no `ios-ui`.
private fun daysFromCivil(
    year: Int,
    month: Int,
    day: Int,
): Long {
    val y = (if (month <= 2) year - 1 else year).toLong()
    val era = y.floorDiv(YEARS_PER_ERA)
    val yearOfEra = y - era * YEARS_PER_ERA
    val shiftedMonth = (month + 9) % 12
    val dayOfYear = (153 * shiftedMonth + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era * DAYS_PER_ERA + dayOfEra - EPOCH_SHIFT
}

private fun civilFromDays(days: Long): String {
    val z = days + EPOCH_SHIFT
    val era = z.floorDiv(DAYS_PER_ERA)
    val dayOfEra = z - era * DAYS_PER_ERA
    val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36524 - dayOfEra / 146096) / 365
    val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val shiftedMonth = (5 * dayOfYear + 2) / 153
    val day = dayOfYear - (153 * shiftedMonth + 2) / 5 + 1
    val month = if (shiftedMonth < 10) shiftedMonth + 3 else shiftedMonth - 9
    val year = yearOfEra + era * YEARS_PER_ERA + if (month <= 2) 1 else 0
    return "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}

internal const val TITLE = "Período do extrato"
internal const val FROM = "Data inicial"
internal const val TO = "Data final"
internal const val NOT_CHOSEN = "Não escolhida"
internal const val APPLY = "Aplicar"
internal const val CANCEL = "Cancelar"
internal const val LAST_90_DAYS = "Últimos 90 dias"
private const val ISO_DATE_PARTS = 3
private const val MILLIS_PER_DAY = 86_400_000L
private const val YEARS_PER_ERA = 400L
private const val DAYS_PER_ERA = 146_097L
private const val EPOCH_SHIFT = 719_468L
