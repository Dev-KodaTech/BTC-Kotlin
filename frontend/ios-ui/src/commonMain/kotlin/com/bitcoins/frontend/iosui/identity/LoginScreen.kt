package com.bitcoins.frontend.iosui.identity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.PasswordField
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.TextInputField
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.iosui.common.LoginTiming
import com.bitcoins.frontend.state.identity.LoginViewModel

/**
 * Login (US1). Com [expired], avisa que a sessão anterior expirou (research.md D-13); [notice] é o
 * motivo adicional da expiração ou a causa da recusa do login automático após o cadastro
 * (FR-015a). Os erros são anunciados pelo VoiceOver (`ErrorNotice` com `liveRegion`; FR-003). A ida
 * para o Início reage à sessão ativa (navegação), não a esta tela.
 */
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    expired: Boolean,
    notice: String?,
    onGoToRegister: () -> Unit,
    modifier: Modifier = Modifier,
    timing: LoginTiming? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // SC-002: o envio começa quando o pedido sai (validação local aprovada), não no toque.
    LaunchedEffect(state.submitting) { if (state.submitting) timing?.loginSent() }
    FormScreen(title = "Entrar", subtitle = "Acesse sua conta para continuar.", modifier = modifier) {
        if (expired || notice != null || state.error != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (expired) ErrorNotice(SESSION_EXPIRED)
                notice?.let { ErrorNotice(it) }
                state.error?.let { ErrorNotice(it) }
            }
        }
        TextInputField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = "Email",
            error = state.emailError,
            placeholder = "voce@exemplo.com",
            keyboardType = KeyboardType.Email,
            enabled = !state.submitting,
            labelAbove = true,
        )
        PasswordField(
            value = state.password,
            onValueChange = viewModel::onPasswordChange,
            label = "Senha",
            error = state.passwordError,
            placeholder = "Sua senha",
            enabled = !state.submitting,
            labelAbove = true,
            revealToggle = true,
        )
        PrimaryButton(text = "Entrar", onClick = viewModel::submit, loading = state.submitting)
        TextButton(
            onClick = onGoToRegister,
            enabled = !state.submitting,
            modifier = Modifier.heightIn(min = MinTouchTarget),
        ) { Text("Ainda não tem conta? Cadastre-se") }
    }
}

/** Mensagem da sessão expirada (US1 cenário 5). */
internal const val SESSION_EXPIRED = "Sua sessão expirou. Entre novamente."
