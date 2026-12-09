package com.bitcoins.frontend.ui.identity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsCard
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.core.components.ErrorNotice
import com.bitcoins.frontend.core.components.PasswordField
import com.bitcoins.frontend.core.components.PrimaryButton
import com.bitcoins.frontend.core.components.TextInputField
import com.bitcoins.frontend.core.theme.BitcoinsShapes
import com.bitcoins.frontend.state.identity.LoginUiState
import com.bitcoins.frontend.state.identity.LoginViewModel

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

/**
 * Em janela larga, o painel da marca fica à esquerda e o formulário à direita; em janela estreita,
 * o painel compacto vai acima do formulário e a tela rola inteira.
 */
@Composable
private fun LoginContent(
    state: LoginUiState,
    sessionExpired: Boolean,
    justRegistered: Boolean,
    actions: LoginActions,
    modifier: Modifier = Modifier,
) {
    // O aviso de sessão expirada pode ser fechado; uma nova expiração volta a mostrá-lo.
    var expiredNoticeClosed by rememberSaveable(sessionExpired) { mutableStateOf(false) }
    val notices =
        LoginNotices(
            sessionExpired = sessionExpired && !expiredNoticeClosed,
            justRegistered = justRegistered,
            onCloseSessionExpired = { expiredNoticeClosed = true },
        )
    val surface = MaterialTheme.colorScheme.surface
    BoxWithConstraints(modifier.fillMaxSize().background(surface)) {
        if (maxWidth >= SPLIT_BREAKPOINT.dp) {
            Row(Modifier.fillMaxSize()) {
                LoginBrandPanel(compact = false, modifier = Modifier.weight(BRAND_WEIGHT).fillMaxHeight())
                Column(
                    modifier =
                        Modifier
                            .weight(FORM_WEIGHT)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LoginForm(state, notices, actions)
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LoginBrandPanel(compact = true, modifier = Modifier.fillMaxWidth())
                LoginForm(state, notices, actions, Modifier.padding(horizontal = 24.dp, vertical = 32.dp))
            }
        }
    }
}

/** Avisos acima dos campos: sessão expirada (com o fechar) e cadastro recém-concluído. */
private class LoginNotices(
    val sessionExpired: Boolean,
    val justRegistered: Boolean,
    val onCloseSessionExpired: () -> Unit,
)

@Composable
private fun LoginForm(
    state: LoginUiState,
    notices: LoginNotices,
    actions: LoginActions,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier.widthIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Entrar", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Medium)
            Text(
                "Acesse sua conta para continuar.",
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )
        }
        if (notices.sessionExpired || notices.justRegistered || state.error != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (notices.sessionExpired) SessionExpiredNotice(onClose = notices.onCloseSessionExpired)
                if (notices.justRegistered) {
                    BitcoinsCard { Text("Conta criada com sucesso. Entre com seu email e senha.") }
                }
                state.error?.let { ErrorNotice(it) }
            }
        }
        LoginFields(state, actions)
        PrimaryButton(
            text = "Entrar",
            onClick = actions.onSubmit,
            loading = state.submitting,
            shape = BitcoinsShapes.field,
            trailingIcon = BitcoinsIcons.arrowForward,
            modifier = Modifier.heightIn(min = 52.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Ainda não tem conta?",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            TextButton(onClick = actions.onGoToRegister) { Text("Cadastre-se") }
        }
    }
}

@Composable
private fun LoginFields(
    state: LoginUiState,
    actions: LoginActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TextInputField(
            value = state.email,
            onValueChange = actions.onEmailChange,
            label = "Email",
            error = state.emailError,
            placeholder = "voce@exemplo.com",
            keyboardType = KeyboardType.Email,
            enabled = !state.submitting,
            labelAbove = true,
        )
        PasswordField(
            value = state.password,
            onValueChange = actions.onPasswordChange,
            label = "Senha",
            error = state.passwordError,
            placeholder = "Sua senha",
            enabled = !state.submitting,
            labelAbove = true,
            revealToggle = true,
        )
    }
}

/** Aviso de sessão expirada, com ícone e botão de fechar. */
@Composable
private fun SessionExpiredNotice(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = BitcoinsShapes.field,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(BitcoinsIcons.quoteHistory, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                "Sua sessão expirou. Faça login novamente.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            )
            IconButton(onClick = onClose) {
                Icon(BitcoinsIcons.close, contentDescription = "Fechar aviso", modifier = Modifier.size(18.dp))
            }
        }
    }
}

private const val SPLIT_BREAKPOINT = 900
private const val BRAND_WEIGHT = 5f
private const val FORM_WEIGHT = 6f
