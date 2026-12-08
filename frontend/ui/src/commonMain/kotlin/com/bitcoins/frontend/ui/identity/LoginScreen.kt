package com.bitcoins.frontend.ui.identity

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.PasswordField
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.TextInputField
import com.bitcoins.frontend.state.identity.LoginUiState
import com.bitcoins.frontend.state.identity.LoginViewModel
import com.bitcoins.frontend.ui.FormColumn

/**
 * Tela de login (US1). Com [sessionExpired], avisa que a sessão anterior expirou; com
 * [justRegistered], confirma o cadastro. A ida para o início reage à sessão ativa (navegação).
 */
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    sessionExpired: Boolean,
    justRegistered: Boolean,
    onGoToRegister: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LoginContent(
        state = state,
        sessionExpired = sessionExpired,
        justRegistered = justRegistered,
        actions =
            LoginActions(
                onEmailChange = viewModel::onEmailChange,
                onPasswordChange = viewModel::onPasswordChange,
                onSubmit = viewModel::submit,
                onGoToRegister = onGoToRegister,
            ),
        modifier = modifier,
    )
}

/** Ações da tela de login. */
class LoginActions(
    val onEmailChange: (String) -> Unit,
    val onPasswordChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onGoToRegister: () -> Unit,
)

@Composable
private fun LoginContent(
    state: LoginUiState,
    sessionExpired: Boolean,
    justRegistered: Boolean,
    actions: LoginActions,
    modifier: Modifier = Modifier,
) {
    FormColumn(modifier) {
        Text("Entrar", style = MaterialTheme.typography.headlineSmall)
        if (sessionExpired) ErrorNotice("Sua sessão expirou. Faça login novamente.")
        if (justRegistered) {
            BitcoinsCard { Text("Conta criada com sucesso. Entre com seu email e senha.") }
        }
        state.error?.let { ErrorNotice(it) }
        TextInputField(
            value = state.email,
            onValueChange = actions.onEmailChange,
            label = "Email",
            error = state.emailError,
            keyboardType = KeyboardType.Email,
            enabled = !state.submitting,
        )
        PasswordField(
            value = state.password,
            onValueChange = actions.onPasswordChange,
            label = "Senha",
            error = state.passwordError,
            enabled = !state.submitting,
        )
        PrimaryButton(text = "Entrar", onClick = actions.onSubmit, loading = state.submitting)
        TextButton(onClick = actions.onGoToRegister) { Text("Ainda não tem conta? Cadastre-se") }
    }
}
