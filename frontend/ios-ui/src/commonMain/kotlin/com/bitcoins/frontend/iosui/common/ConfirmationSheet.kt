package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.theme.MinTouchTarget

/**
 * Folha de confirmação (FR-008a; research.md D-11): "Depositar R$ 1.000,00" (ou Comprar, Vender),
 * Confirmar e Cancelar. Só [onConfirm] envia; arrastar a folha para baixo ou tocar fora dela é o
 * mesmo que Cancelar, e nada é enviado.
 *
 * A alça do Material 3 não é usada: o rótulo e as ações dela ("Drag handle", "Dismiss") seguem o
 * idioma do aparelho (FR-004). No lugar, uma alça só visual, sem semântica; Cancelar é o caminho
 * pelo leitor de tela (research.md R-06).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmationSheet(
    kind: OperationKind,
    amount: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState =
            rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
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
}

/** Título da folha: o verbo da operação e o valor em reais (`Depositar R$ 1.000,00`). */
fun confirmationTitle(
    kind: OperationKind,
    amount: String,
): String = "${kind.verb} $amount"
