package com.bitcoins.frontend.core.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.theme.BitcoinsShapes
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.core.theme.tabular

/**
 * Campo de valor em reais, digitado no formato brasileiro (`1.234,56`). O texto é o que o usuário
 * digitou, sem conversão: o ViewModel converte e valida, e o erro chega pronto em [error].
 */
@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val valueStyle = MaterialTheme.typography.headlineLarge.tabular()
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = scheme.onSecondaryContainer)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            prefix = { Text("R$ ", style = valueStyle, color = scheme.onSurfaceVariant) },
            placeholder = { Text("0,00", style = valueStyle) },
            supportingText = { Text(error ?: "Use vírgula para os centavos, por exemplo 1.234,56.") },
            isError = error != null,
            enabled = enabled,
            singleLine = true,
            textStyle = valueStyle.copy(fontWeight = FontWeight.Medium),
            shape = BitcoinsShapes.card,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = scheme.outlineVariant),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
    }
}

/**
 * Campo de texto de formulário (nome, email). O erro chega pronto em [error], com o texto pt-BR do
 * código do campo. Com [labelAbove], o rótulo fica fixo acima do campo, que ganha cantos de 12.
 */
@Composable
fun TextInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    labelAbove: Boolean = false,
) {
    FieldFrame(label = label, labelAbove = labelAbove, modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = if (labelAbove) null else ({ Text(label) }),
            placeholder = placeholder?.let { { Text(it) } },
            supportingText = error?.let { { Text(it) } },
            isError = error != null,
            enabled = enabled,
            singleLine = true,
            shape = if (labelAbove) BitcoinsShapes.field else OutlinedTextFieldDefaults.shape,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth().describedBy(label, labelAbove),
        )
    }
}

/**
 * Campo de senha com o conteúdo oculto. O texto continua sendo do ViewModel: o que o usuário digita
 * vai para [onValueChange], e um valor novo vindo do ViewModel (senha limpa após falha) volta ao
 * campo. Com [labelAbove], o rótulo fica fixo acima do campo; com [revealToggle], o campo ganha o
 * botão "Mostrar"/"Ocultar".
 */
@Composable
fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    labelAbove: Boolean = false,
    revealToggle: Boolean = false,
) {
    var revealed by remember { mutableStateOf(false) }
    val fieldState = rememberTextFieldState(value)
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(value) {
        if (fieldState.text.toString() != value) fieldState.setTextAndPlaceCursorAtEnd(value)
    }
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }.collect { typed ->
            if (typed != currentValue) currentOnValueChange(typed)
        }
    }
    FieldFrame(label = label, labelAbove = labelAbove, modifier = modifier) {
        OutlinedSecureTextField(
            state = fieldState,
            label = if (labelAbove) null else ({ Text(label) }),
            placeholder = placeholder?.let { { Text(it) } },
            trailingIcon =
                if (revealToggle) {
                    {
                        TextButton(onClick = { revealed = !revealed }, modifier = Modifier.padding(end = 4.dp)) {
                            Text(if (revealed) "Ocultar" else "Mostrar")
                        }
                    }
                } else {
                    null
                },
            supportingText = error?.let { { Text(it) } },
            isError = error != null,
            enabled = enabled,
            textObfuscationMode =
                if (revealed) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
            shape = if (labelAbove) BitcoinsShapes.field else OutlinedTextFieldDefaults.shape,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth().describedBy(label, labelAbove),
        )
    }
}

/** Moldura do campo: com [labelAbove], o rótulo vai como texto fixo acima do [field]. */
@Composable
private fun FieldFrame(
    label: String,
    labelAbove: Boolean,
    modifier: Modifier = Modifier,
    field: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (labelAbove) Text(label, style = MaterialTheme.typography.labelLarge)
        field()
    }
}

/** Sem o rótulo flutuante, o campo é descrito pelo próprio [label] para leitores de tela. */
private fun Modifier.describedBy(
    label: String,
    labelAbove: Boolean,
): Modifier = if (labelAbove) semantics { contentDescription = label } else this

/**
 * Botão principal em pílula; mostra progresso e fica desabilitado enquanto [loading].
 * [containerColor] troca o fundo (a venda usa o laranja de `BitcoinsAccents`); o texto segue branco.
 * [shape] troca a pílula e [trailingIcon] acrescenta um ícone depois do texto.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = BitcoinsShapes.pill,
    trailingIcon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = containerColor),
        modifier = modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Text(text)
            if (trailingIcon != null) {
                Spacer(Modifier.width(8.dp))
                Icon(trailingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Cartão branco com contorno; [highlighted] usa o primary container (menta), para o saldo. É um grupo
 * de leitura: o leitor de tela percorre o cartão inteiro antes de passar ao seguinte.
 */
@Composable
fun BitcoinsCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors =
        if (highlighted) {
            CardDefaults.cardColors(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
            )
        } else {
            CardDefaults.cardColors(containerColor = scheme.surface, contentColor = scheme.onSurface)
        }
    Card(
        shape = BitcoinsShapes.card,
        colors = colors,
        border = if (highlighted) null else BorderStroke(1.dp, scheme.outlineVariant),
        modifier = modifier.fillMaxWidth().semantics { isTraversalGroup = true },
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** Aviso de erro com a mensagem pt-BR recebida da API ou da validação. */
@Composable
fun ErrorNotice(
    message: String,
    modifier: Modifier = Modifier,
) {
    Notice(
        message = message,
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier,
    )
}

/**
 * Aviso de cotação defasada (`stale = true`, FR-018 e FR-029), com a data e hora da cotação já
 * formatada: a cotação exibida e os valores calculados com ela podem estar defasados.
 */
@Composable
fun StaleQuoteNotice(
    quotedAt: String,
    modifier: Modifier = Modifier,
) {
    Notice(
        message =
            "Atenção: cotação possivelmente defasada. A fonte está indisponível e exibimos a última " +
                "cotação conhecida, de $quotedAt; a cotação e os valores calculados com ela podem não " +
                "refletir o preço atual.",
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier,
    )
}

/**
 * Estado de carregamento centralizado, anunciado pelo leitor de tela (`liveRegion`;
 * specs/002-ios-app/research.md R-06).
 */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier.fillMaxWidth().padding(24.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "Carregando"
            },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun Notice(
    message: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = BitcoinsShapes.card,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
        )
    }
}
