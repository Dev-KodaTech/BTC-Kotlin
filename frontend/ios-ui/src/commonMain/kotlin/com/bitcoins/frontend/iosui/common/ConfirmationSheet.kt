package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.theme.MinTouchTarget

/**
 * Folha de confirmação (FR-008a; research.md D-11): "Depositar R$ 1.000,00" (ou Comprar, Vender),
 * Confirmar e Cancelar, presa à base da tela. Só [onConfirm] envia; tocar fora dela é o mesmo que
 * Cancelar, e nada é enviado.
 *
 * Folha própria sobre o `Dialog` do Compose, sem a `ModalBottomSheet` do Material 3 (T119;
 * research.md R-06): no iOS os textos internos dela seguem o idioma do aparelho, e o véu é anunciado
 * pelo VoiceOver como "Close sheet" em inglês (FR-004). Aqui o véu não tem semântica e Cancelar é o
 * caminho pelo leitor de tela; a alça é só visual. A folha não é arrastada.
 */
@Composable
fun ConfirmationSheet(
    kind: OperationKind,
    amount: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = null, indication = null, onClick = onCancel)
                    .clearAndSetSemantics {},
            )
            Surface(
                shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.widthIn(max = SHEET_MAX_WIDTH.dp).fillMaxWidth(),
            ) {
                SheetContent(kind, amount, onConfirm, onCancel)
            }
        }
    }
}

@Composable
private fun SheetContent(
    kind: OperationKind,
    amount: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                ).padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 16.dp)
                .size(width = 32.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
        )
        Text(
            confirmationTitle(kind, amount),
            style = MaterialTheme.typography.headlineSmall,
            modifier =
                Modifier.semantics {
                    heading()
                    contentDescription = "${kind.verb} ${SpokenValues.currency(amount)}"
                },
        )
        PrimaryButton(text = "Confirmar", onClick = onConfirm, modifier = Modifier.fillMaxWidth())
        TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget)) {
            Text("Cancelar")
        }
    }
}

/** Título da folha: o verbo da operação e o valor em reais (`Depositar R$ 1.000,00`). */
fun confirmationTitle(
    kind: OperationKind,
    amount: String,
): String = "${kind.verb} $amount"

private const val SHEET_MAX_WIDTH = 640
