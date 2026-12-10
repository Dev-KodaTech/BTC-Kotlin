package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.state.AmountEntry
import com.bitcoins.frontend.state.BrInput
import com.bitcoins.frontend.state.OperationOutcome
import com.bitcoins.frontend.state.ScreenInput
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.platform.Connectivity

/** O que a tela de operação mostra do seu ViewModel (depósito, compra ou venda). */
data class OperationForm(
    val kind: OperationKind,
    val amount: String,
    val amountError: String?,
    val error: String?,
    val submitting: Boolean,
    val outcome: OperationOutcome?,
    /** Há pedido desta tela sem resposta conclusiva, mesmo com o valor já editado (T122). */
    val pendingRequest: Boolean,
)

/** Ligações da tela de operação com a moldura e a navegação. */
class OperationCallbacks(
    /** Espelha o envio na moldura de abas, que desabilita a troca de aba (FR-026a). */
    val onInFlightChange: (Boolean) -> Unit,
    /** A sessão expirou com a operação em voo: encerra a sessão com o aviso (data-model.md §5). */
    val onSessionExpired: () -> Unit,
    /** "Conferir extrato" depois de uma operação sem resposta conclusiva (FR-026). */
    val onCheckStatement: () -> Unit,
    /** Guarda do voltar, armada enquanto a tela tem pedido sem resposta conclusiva (FR-026). */
    val exitGuard: ExitGuard = ExitGuard(),
    /** Sai da tela de operação depois do aviso de operação não confirmada. */
    val onExit: () -> Unit = {},
)

/**
 * Fluxo comum de depósito, compra e venda (specs/002-ios-app/data-model.md §5):
 *
 * 1. Digitação no [CurrencyField]; "Avançar" confere o formato ([BrInput.amount]) e a rede. Sem
 *    rede, avisa que a operação exige rede e não abre a folha (FR-021); a rede de volta remove o
 *    aviso sem apagar o valor (Edge Cases).
 * 2. [ConfirmationSheet]: só Confirmar chama [onSubmit] (FR-008a).
 * 3. Em envio: [SubmittingIndicator], voltar e gesto de voltar consumidos sem efeito e troca de aba
 *    desabilitada pela moldura (FR-026a).
 * 4. Resultado: [confirmation] na operação concluída; a mensagem da recusa com o valor mantido; ou,
 *    sem resposta conclusiva, o aviso de que a operação pode ter sido efetivada, com "Tentar de novo"
 *    (mesmo valor e mesma chave) e "Conferir extrato" (FR-025, FR-026). Enquanto a tela tiver pedido
 *    sem resposta conclusiva ([OperationForm.pendingRequest]), mesmo depois de editar o valor, voltar
 *    (pela barra ou pelo gesto) pergunta antes de sair: "A operação pode ter sido efetivada. Confira
 *    saldo e extrato antes de repetir." ([ExitGuard]). Sair por esse aviso chama [onAbandon], que
 *    descarta as chaves dos pedidos abandonados: o mesmo valor depois é outra intenção (FR-025; T122).
 *
 * Com `UNAUTHENTICATED` no envio, a sessão é encerrada com o aviso, e a navegação guiada pela sessão
 * leva ao login: esta tela não navega.
 */
@Composable
fun OperationScaffold(
    form: OperationForm,
    connectivity: Connectivity,
    onAmountChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onAbandon: () -> Unit,
    callbacks: OperationCallbacks,
    modifier: Modifier = Modifier,
    reference: @Composable ColumnScope.() -> Unit = {},
    confirmation: @Composable ColumnScope.() -> Unit = {},
) {
    val online by connectivity.online.collectAsStateWithLifecycle()
    var sheetAmount by rememberSaveable { mutableStateOf<String?>(null) }
    var localAmountError by rememberSaveable { mutableStateOf<String?>(null) }
    var requiresNetwork by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(online) { if (online) requiresNetwork = false }
    FollowSubmission(form, callbacks)
    GuardUnconfirmedExit(form, onAbandon, callbacks)
    // O teclado decimal do iOS não tem tecla de concluir: Avançar o fecha antes da folha.
    val focusManager = LocalFocusManager.current
    val advance = {
        focusManager.clearFocus()
        when (val input = BrInput.amount(form.amount)) {
            is ScreenInput.Invalid -> {
                localAmountError = input.message
            }

            is ScreenInput.Valid -> {
                if (online) sheetAmount = AmountEntry.display(input.neutral.orEmpty()) else requiresNetwork = true
            }
        }
    }
    val retry = { if (online) onSubmit() else requiresNetwork = true }

    OperationLayout(form.kind, modifier) {
        reference()
        if (form.outcome == OperationOutcome.CONFIRMED) confirmation()
        if (form.submitting) SubmittingIndicator()
        if (requiresNetwork) ErrorNotice(UiMessages.OPERATION_REQUIRES_NETWORK)
        form.error?.let { ErrorNotice(it) }
        if (form.outcome == OperationOutcome.UNCONFIRMED && !form.submitting) {
            UnconfirmedActions(onRetry = retry, onCheckStatement = callbacks.onCheckStatement)
        }
        CurrencyField(
            value = form.amount,
            onChange = {
                localAmountError = null
                onAmountChange(it)
            },
            label = "Valor",
            error = localAmountError ?: form.amountError,
            enabled = !form.submitting,
        )
        PrimaryButton(
            text = "Avançar",
            onClick = advance,
            enabled = form.amount.isNotEmpty(),
            loading = form.submitting,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    sheetAmount?.let { amount ->
        ConfirmationSheet(
            kind = form.kind,
            amount = amount,
            onConfirm = {
                sheetAmount = null
                onSubmit()
            },
            onCancel = { sheetAmount = null },
        )
    }
}

/**
 * Pedido da tela sem resposta conclusiva: arma a [ExitGuard], consome o gesto de voltar pedindo o
 * aviso e mostra o aviso quando o cliente pede para sair (FR-026; T122).
 */
@Composable
private fun GuardUnconfirmedExit(
    form: OperationForm,
    onAbandon: () -> Unit,
    callbacks: OperationCallbacks,
) {
    val guard = callbacks.exitGuard
    val armed = form.pendingRequest && !form.submitting
    DisposableEffect(guard, armed) {
        guard.armed = armed
        onDispose {
            guard.armed = false
            guard.requested = false
        }
    }
    if (armed) {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = true,
            onBackCompleted = { guard.requested = true },
        )
    }
    if (armed && guard.requested) {
        AlertDialog(
            onDismissRequest = { guard.requested = false },
            title = { Text(UNCONFIRMED_EXIT_TITLE) },
            text = { Text(UNCONFIRMED_EXIT_TEXT) },
            confirmButton = {
                TextButton(
                    onClick = {
                        guard.requested = false
                        guard.armed = false
                        onAbandon()
                        callbacks.onExit()
                    },
                    modifier = Modifier.heightIn(min = MinTouchTarget),
                ) { Text(UNCONFIRMED_EXIT_LEAVE) }
            },
            dismissButton = {
                TextButton(
                    onClick = { guard.requested = false },
                    modifier = Modifier.heightIn(min = MinTouchTarget),
                ) { Text(UNCONFIRMED_EXIT_STAY) }
            },
        )
    }
}

/**
 * Efeitos do envio: espelha `submitting` na moldura, consome o voltar enquanto ele dura e encerra a
 * sessão expirada durante o envio com o aviso de operação pendente.
 */
@Composable
private fun FollowSubmission(
    form: OperationForm,
    callbacks: OperationCallbacks,
) {
    val onInFlightChange by rememberUpdatedState(callbacks.onInFlightChange)
    val onSessionExpired by rememberUpdatedState(callbacks.onSessionExpired)
    DisposableEffect(form.submitting) {
        onInFlightChange(form.submitting)
        onDispose { onInFlightChange(false) }
    }
    LaunchedEffect(form.outcome) {
        if (form.outcome == OperationOutcome.SESSION_EXPIRED) onSessionExpired()
    }
    if (form.submitting) {
        // O último handler habilitado composto recebe o voltar: este vence o do NavHost (research.md R-05).
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = true,
            onBackCompleted = {},
        )
        Box(Modifier.testTag(BACK_BLOCKED_TAG))
    }
}

@Composable
private fun OperationLayout(
    kind: OperationKind,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val focusManager = LocalFocusManager.current
    Column(
        modifier =
            modifier
                .fillMaxSize()
                // A área encolhe acima do teclado e rola até Avançar (a tela não sobe inteira: ios-app).
                .imePadding()
                // Tocar fora do campo fecha o teclado decimal, que não tem tecla de concluir.
                .pointerInput(focusManager) { detectTapGestures { focusManager.clearFocus() } }
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = MAX_CONTENT_WIDTH.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                kind.verb,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnconfirmedActions(
    onRetry: () -> Unit,
    onCheckStatement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PrimaryButton(
            text = RETRY,
            onClick = {
                focusManager.clearFocus()
                onRetry()
            },
        )
        OutlinedButton(onClick = onCheckStatement, modifier = Modifier.heightIn(min = MinTouchTarget)) {
            Text(CHECK_STATEMENT)
        }
    }
}

const val RETRY = "Tentar de novo"
const val CHECK_STATEMENT = "Conferir extrato"

/** Marca do bloqueio do voltar durante o envio nos testes de interface (FR-026a). */
const val BACK_BLOCKED_TAG = "back-blocked"

private const val MAX_CONTENT_WIDTH = 720
