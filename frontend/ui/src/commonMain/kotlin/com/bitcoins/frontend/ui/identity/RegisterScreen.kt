package com.bitcoins.frontend.ui.identity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.PasswordField
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.TextInputField
import com.bitcoins.frontend.state.identity.RegisterUiState
import com.bitcoins.frontend.state.identity.RegisterViewModel

/** Tela de cadastro (US1). Concluído o cadastro, chama [onRegisterSuccess] (vai para o login). */
@Composable
fun RegisterScreen(
    viewModel: RegisterViewModel,
    onRegisterSuccess: () -> Unit,
    onGoToLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val currentOnRegisterSuccess by rememberUpdatedState(onRegisterSuccess)
    LaunchedEffect(state.registered) {
        if (state.registered) currentOnRegisterSuccess()
    }
    RegisterContent(
        state = state,
        actions =
            RegisterActions(
                onNameChange = viewModel::onNameChange,
                onEmailChange = viewModel::onEmailChange,
                onPasswordChange = viewModel::onPasswordChange,
                onSubmit = viewModel::submit,
                onGoToLogin = onGoToLogin,
            ),
        modifier = modifier,
    )
}

/** Ações da tela de cadastro. */
class RegisterActions(
    val onNameChange: (String) -> Unit,
    val onEmailChange: (String) -> Unit,
    val onPasswordChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onGoToLogin: () -> Unit,
)

@Composable
private fun RegisterContent(
    state: RegisterUiState,
    actions: RegisterActions,
    modifier: Modifier = Modifier,
) {
    FormColumn(modifier) {
        Text("Criar conta", style = MaterialTheme.typography.headlineSmall)
        state.error?.let { ErrorNotice(it) }
        TextInputField(
            value = state.name,
            onValueChange = actions.onNameChange,
            label = "Nome",
            error = state.nameError,
            enabled = !state.submitting,
        )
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
            label = "Senha (8 a 128 caracteres)",
            error = state.passwordError,
            enabled = !state.submitting,
        )
        PrimaryButton(text = "Cadastrar", onClick = actions.onSubmit, loading = state.submitting)
        TextButton(onClick = actions.onGoToLogin) { Text("Já tem conta? Entrar") }
    }
}

/** Coluna centralizada e com largura máxima, comum às telas de formulário. */
@Composable
internal fun FormColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}
