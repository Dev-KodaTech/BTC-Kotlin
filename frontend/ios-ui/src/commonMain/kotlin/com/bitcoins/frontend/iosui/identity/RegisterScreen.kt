package com.bitcoins.frontend.iosui.identity

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.PasswordField
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.TextInputField
import com.bitcoins.frontend.core.theme.MinTouchTarget
import com.bitcoins.frontend.state.identity.RegisterViewModel

/**
 * Cadastro (US1) com login automático (FR-015a). Com o login aceito, a sessão fica ativa e a
 * navegação guiada pela sessão leva ao Início, sem redigitar nada; com ele recusado ou sem
 * resposta, [onAutoLoginFail] recebe o email e a causa, para o login aparecer com o email
 * preenchido e a senha vazia. Erros de campo ficam junto do campo, e os demais campos são mantidos
 * (US1 cenário 3).
 */
@Composable
fun RegisterScreen(
    viewModel: RegisterViewModel,
    onAutoLoginFail: (email: String, cause: String) -> Unit,
    onGoToLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentOnAutoLoginFail by rememberUpdatedState(onAutoLoginFail)
    LaunchedEffect(state.registered, state.autoLoginFailure) {
        val failure = state.autoLoginFailure
        if (state.registered && failure != null) currentOnAutoLoginFail(state.email, failure)
    }
    FormScreen(title = "Criar conta", subtitle = "Cadastre-se para começar a investir.", modifier = modifier) {
        state.error?.let { ErrorNotice(it) }
        TextInputField(
            value = state.name,
            onValueChange = viewModel::onNameChange,
            label = "Nome",
            error = state.nameError,
            enabled = !state.submitting,
            labelAbove = true,
        )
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
            label = "Senha (8 a 128 caracteres)",
            error = state.passwordError,
            enabled = !state.submitting,
            labelAbove = true,
            revealToggle = true,
        )
        PrimaryButton(text = "Criar conta", onClick = viewModel::submit, loading = state.submitting)
        TextButton(
            onClick = onGoToLogin,
            enabled = !state.submitting,
            modifier = Modifier.heightIn(min = MinTouchTarget),
        ) { Text("Já tem conta? Entrar") }
    }
}
