package com.bitcoins.frontend.iosui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.core.theme.MinTouchTarget

/**
 * Seletor do período do extrato (US4 cenário 2): duas datas, "Data inicial" e "Data final", cada
 * uma escolhida no [MonthCalendar], um calendário por vez, sem entrada de texto. Duas datas em vez
 * de um intervalo (research.md R-06): a spec pede que o fim antes do início seja aceito pelo seletor
 * e recusado com a mensagem da 001 antes do envio. Diálogo, calendário, cabeçalhos e botões são
 * próprios, em pt-BR (FR-004; T119): nenhum texto interno do Material 3, que no iOS segue o idioma
 * do aparelho.
 *
 * [initialFrom] e [initialTo] são o período aplicado, em `AAAA-MM-DD`. [onApply] recebe as datas
 * escolhidas em `AAAA-MM-DD` (`null` na não escolhida); "Últimos 90 dias" devolve as duas `null`,
 * o período padrão da 001. "Cancelar" só fecha ([onDismiss]). [today] (`AAAA-MM-DD`) marca o dia de
 * hoje e é o mês inicial sem data escolhida.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeriodPickerDialog(
    initialFrom: String?,
    initialTo: String?,
    onApply: (from: String?, to: String?) -> Unit,
    onDismiss: () -> Unit,
    today: String = todayInSaoPaulo(),
) {
    var from by rememberSaveable { mutableStateOf(initialFrom) }
    var to by rememberSaveable { mutableStateOf(initialTo) }
    var editingTo by rememberSaveable { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(16.dp).widthIn(max = MAX_WIDTH.dp).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(TITLE, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateChoice(FROM, from, selected = !editingTo, { editingTo = false }, Modifier.weight(1f))
                    DateChoice(TO, to, selected = editingTo, { editingTo = true }, Modifier.weight(1f))
                }
                // Um calendário por vez, o da data que está sendo escolhida, cada um com o seu mês.
                key(editingTo) {
                    MonthCalendar(
                        selected = if (editingTo) to else from,
                        today = today,
                        onSelect = { if (editingTo) to = it else from = it },
                    )
                }
                // Botões numa `FlowRow`: quebram linha no maior tamanho de texto (FR-013).
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DialogButton(LAST_90_DAYS) { onApply(null, null) }
                    DialogButton(CANCEL, onDismiss)
                    DialogButton(APPLY) { onApply(from, to) }
                }
            }
        }
    }
}

@Composable
private fun DialogButton(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = MinTouchTarget)) { Text(text) }
}

/** Botão de uma das datas, com a data escolhida em texto e falada; o selecionado é o que o calendário edita. */
@Composable
private fun DateChoice(
    label: String,
    isoDate: String?,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val date = isoDate?.let(::brDateOf)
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

internal const val TITLE = "Período do extrato"
internal const val FROM = "Data inicial"
internal const val TO = "Data final"
internal const val NOT_CHOSEN = "Não escolhida"
internal const val APPLY = "Aplicar"
internal const val CANCEL = "Cancelar"
internal const val LAST_90_DAYS = "Últimos 90 dias"
private const val MAX_WIDTH = 560
