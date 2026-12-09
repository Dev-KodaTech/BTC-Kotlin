package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.core.theme.tabular
import com.bitcoins.frontend.state.AmountEntry

/**
 * Campo de valor em reais (FR-008; research.md R-11 D-9): teclado decimal, prefixo "R$" e o texto
 * normalizado a cada tecla por [AmountEntry.normalize], que aceita `,` ou `.` como separador (o
 * teclado do iOS mostra o da região do aparelho) e agrupa os milhares (`1.000,00`). O VoiceOver lê o
 * valor por extenso; o erro de campo é anunciado ao aparecer.
 */
@Composable
fun CurrencyField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
) {
    // O cursor vai para o fim sempre que a normalização muda o texto (agrupamento de milhares).
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (field.text == value) field else TextFieldValue(value, TextRange(value.length))
    val spoken = if (value.isEmpty()) label else "$label, ${SpokenValues.currency("R$ $value")}"
    OutlinedTextField(
        value = shown,
        onValueChange = { typed ->
            val normalized = AmountEntry.normalize(typed.text)
            field = if (normalized == typed.text) typed else TextFieldValue(normalized, TextRange(normalized.length))
            if (normalized != value) onChange(normalized)
        },
        label = { Text(label) },
        prefix = { Text("R$ ") },
        placeholder = { Text("0,00") },
        isError = error != null,
        supportingText =
            error?.let {
                { Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        singleLine = true,
        enabled = enabled,
        textStyle = MaterialTheme.typography.headlineSmall.tabular(),
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(AMOUNT_FIELD_TAG)
                .semantics { contentDescription = spoken },
    )
}

/** Marca do campo de valor nos testes de interface. */
const val AMOUNT_FIELD_TAG = "amount-field"
