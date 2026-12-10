package com.bitcoins.frontend.iosui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.theme.MinTouchTarget

/**
 * Calendário de um mês para escolher uma data, no lugar do `DatePicker` do Material 3 (T119;
 * research.md R-06): no iOS, os rótulos internos dele ("Change to next month", "Today", o seletor de
 * ano) seguem o idioma do aparelho, e a FR-004 não admite outro idioma. Aqui tudo é próprio, em
 * pt-BR: o mês por extenso no cabeçalho, anunciado a cada troca; "Mês anterior", "Próximo mês", "Ano
 * anterior" e "Próximo ano"; e cada dia falado por extenso ("8 de dezembro de 2026", com ", hoje" no
 * dia de hoje), com o estado de selecionado. As iniciais dos dias da semana são só visuais.
 *
 * [selected] e [today] em `AAAA-MM-DD`; o calendário abre no mês de [selected] ou, sem ela, no de
 * [today]. [onSelect] recebe o dia tocado em `AAAA-MM-DD`.
 */
@Composable
internal fun MonthCalendar(
    selected: String?,
    today: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Mês exibido como `ano * 12 + (mês - 1)`, para guardar num inteiro.
    var shown by rememberSaveable { mutableIntStateOf(monthIndexOf(selected ?: today)) }
    val year = shown.floorDiv(MONTHS_PER_YEAR)
    val month = shown.mod(MONTHS_PER_YEAR) + 1
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CalendarArrow(BitcoinsIcons.previousYear, PREVIOUS_YEAR) { shown -= MONTHS_PER_YEAR }
            CalendarArrow(BitcoinsIcons.previous, PREVIOUS_MONTH) { shown -= 1 }
            Text(
                "${MONTHS[month - 1]} de $year",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier.weight(1f).semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
            )
            CalendarArrow(BitcoinsIcons.next, NEXT_MONTH) { shown += 1 }
            CalendarArrow(BitcoinsIcons.nextYear, NEXT_YEAR) { shown += MONTHS_PER_YEAR }
        }
        Row(modifier = Modifier.clearAndSetSemantics {}) {
            WEEKDAYS.forEach { initial ->
                Text(
                    initial,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        MonthDays(year, month, selected, today, onSelect)
    }
}

/** Os dias do mês em semanas de domingo a sábado; casas vazias antes do dia 1 e depois do último. */
@Composable
private fun MonthDays(
    year: Int,
    month: Int,
    selected: String?,
    today: String,
    onSelect: (String) -> Unit,
) {
    val blanks = leadingBlanks(year, month)
    val days = daysInMonth(year, month)
    val weeks = (blanks + days + DAYS_PER_WEEK - 1) / DAYS_PER_WEEK
    repeat(weeks) { week ->
        Row {
            repeat(DAYS_PER_WEEK) { weekday ->
                val day = week * DAYS_PER_WEEK + weekday - blanks + 1
                if (day in 1..days) {
                    val date = isoDateOf(year, month, day)
                    DayCell(
                        date = date,
                        day = day,
                        selected = date == selected,
                        today = date == today,
                        onSelect = { onSelect(date) },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: String,
    day: Int,
    selected: Boolean,
    today: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val spoken = SpokenValues.date(brDateOf(date)) + if (today) TODAY_SUFFIX else ""
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .heightIn(min = MinTouchTarget)
                .selectable(selected = selected, role = Role.Button, onClick = onSelect)
                .semantics { contentDescription = spoken },
    ) {
        // O dia de hoje tem contorno; o escolhido, fundo cheio: nenhum dos dois só pela cor (FR-015).
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .sizeIn(minWidth = DAY_CIRCLE.dp, minHeight = DAY_CIRCLE.dp)
                    .background(if (selected) scheme.primary else Color.Transparent, CircleShape)
                    .then(if (today && !selected) Modifier.border(1.dp, scheme.primary, CircleShape) else Modifier),
        ) {
            Text(
                day.toString(),
                color = if (selected) scheme.onPrimary else scheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun CalendarArrow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.sizeIn(minWidth = MinTouchTarget, minHeight = MinTouchTarget)) {
        Icon(icon, contentDescription = label)
    }
}

internal const val PREVIOUS_MONTH = "Mês anterior"
internal const val NEXT_MONTH = "Próximo mês"
internal const val PREVIOUS_YEAR = "Ano anterior"
internal const val NEXT_YEAR = "Próximo ano"
private const val TODAY_SUFFIX = ", hoje"
internal val MONTHS =
    listOf(
        "janeiro",
        "fevereiro",
        "março",
        "abril",
        "maio",
        "junho",
        "julho",
        "agosto",
        "setembro",
        "outubro",
        "novembro",
        "dezembro",
    )
private val WEEKDAYS = listOf("D", "S", "T", "Q", "Q", "S", "S")
internal const val DAYS_PER_WEEK = 7
internal const val MONTHS_PER_YEAR = 12
private const val DAY_CIRCLE = 40
