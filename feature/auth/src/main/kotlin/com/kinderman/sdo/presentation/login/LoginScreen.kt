package com.kinderman.sdo.presentation.login

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import com.kinderman.sdo.ui.SdoButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.presentation.AuthUiState
import com.kinderman.sdo.ui.Acid
import com.kinderman.sdo.ui.Barcode
import com.kinderman.sdo.ui.ComplianceMark
import com.kinderman.sdo.ui.Grid
import com.kinderman.sdo.ui.HudBackground
import com.kinderman.sdo.ui.Ice
import com.kinderman.sdo.ui.Muted
import com.kinderman.sdo.ui.Signal
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.SdoScreenMasthead
import com.kinderman.sdo.ui.SdoPreferences
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SdoThemeVariant
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider

@Composable
fun LoginScreen(
    state: AuthUiState,
    allowDemo: Boolean,
    onGoogleLogin: () -> Unit,
    onDemo: () -> Unit,
    modifier: Modifier = Modifier,
    onDevEmailLogin: ((String, String) -> Unit)? = null,
) {
    var devArrowTapCount by remember { mutableIntStateOf(0) }
    var showDevEmailDialog by remember { mutableStateOf(false) }
    HudBackground(modifier = modifier) {
        Column(
            Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TelemetryTag("SYS.26 // ONLINE")
                TelemetryTag("AUTH_GATE", MaterialTheme.colorScheme.error)
            }
            SdoScreenMasthead("AUTH//GATE", "SOLIDÃO DOS OPRIMIDOS", "COMPANION // TERMINAL DE PERSONAGEM")
            LoginAuthCard(
                state = state,
                allowDemo = allowDemo,
                onGoogleLogin = onGoogleLogin,
                onDemo = onDemo,
                onDevSecretTap = if (onDevEmailLogin != null) {
                    {
                        devArrowTapCount += 1
                        if (devArrowTapCount >= 3) {
                            devArrowTapCount = 0
                            showDevEmailDialog = true
                        }
                    }
                } else {
                    null
                },
            )
        }
        if (showDevEmailDialog && onDevEmailLogin != null) {
            DevEmailLoginDialog(
                loading = state.loading,
                onDismiss = { showDevEmailDialog = false },
                onSubmit = { email, password ->
                    showDevEmailDialog = false
                    onDevEmailLogin(email, password)
                },
            )
        }
    }
}

@Composable
private fun LoginAuthCard(
    state: AuthUiState,
    allowDemo: Boolean,
    onGoogleLogin: () -> Unit,
    onDemo: () -> Unit,
    onDevSecretTap: (() -> Unit)?,
) {
    TechPanel(accent = MaterialTheme.colorScheme.primary) {
        Text("SOLIDÃO DOS", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Text("OPRIMIDOS", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.displayLarge)
        Text("COMPANION // TERMINAL DE PERSONAGEM", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        Barcode("SDO-COMPANION-AUTH")
        Text("Identifique-se para acessar arquivos locais e sincronizar a ficha.", color = MaterialTheme.colorScheme.onSurface)
        state.error?.let {
            Box(Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.error).background(MaterialTheme.colorScheme.error.copy(alpha = .12f)).padding(10.dp)) {
                Text("ERR_AUTH // $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
        SdoButton(
            onClick = onGoogleLogin,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            enabled = !state.loading,
            shape = CutCornerShape(topEnd = 15.dp, bottomStart = 15.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        ) {
            if (state.loading) CircularProgressIndicator(Modifier.size(22.dp), color = MaterialTheme.colorScheme.onSurface, strokeWidth = 2.dp)
            else {
                Icon(Icons.Default.AccountCircle, null)
                Spacer(Modifier.size(9.dp))
                Text("INICIAR COM GOOGLE", style = MaterialTheme.typography.labelLarge)
            }
        }
        if (allowDemo) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SdoOutlinedButton(
                onClick = onDemo,
                modifier = Modifier.fillMaxWidth(),
                shape = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) {
                Text("MODO LOCAL // OFFLINE")
            }
        }
        ComplianceMark(
            modifier = if (onDevSecretTap != null) {
                Modifier.testTag("dev_login_secret_trigger").sdoClickable(onClick = onDevSecretTap)
            } else {
                Modifier
            },
        )
    }
}

@Composable
private fun DevEmailLoginDialog(
    loading: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit,
) {
    var devEmail by remember { mutableStateOf("") }
    var devPassword by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("DEV // LOGIN EMAIL E SENHA") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = devEmail,
                    onValueChange = { devEmail = it },
                    label = { Text("Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dev_login_email"),
                )
                OutlinedTextField(
                    value = devPassword,
                    onValueChange = { devPassword = it },
                    label = { Text("Senha") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                    ),
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("dev_login_password"),
                )
            }
        },
        confirmButton = {
            SdoTextButton(
                onClick = { onSubmit(devEmail, devPassword) },
                enabled = devEmail.isNotBlank() && devPassword.isNotBlank() && !loading,
                modifier = Modifier.testTag("dev_login_submit"),
            ) { Text("ENTRAR") }
        },
        dismissButton = {
            SdoTextButton(onClick = onDismiss) { Text("CANCELAR") }
        },
    )
}

private class LoginPreviewStateProvider : PreviewParameterProvider<AuthUiState> {
    override val values: Sequence<AuthUiState> = sequenceOf(
        AuthUiState(),
        AuthUiState(loading = true),
        AuthUiState(error = "Falha ao autenticar com o Google. Verifique sua conexão."),
    )
}

@PreviewLightDark
@Composable
private fun LoginScreenPreview(
    @PreviewParameter(LoginPreviewStateProvider::class) state: AuthUiState,
) {
    SdoTheme(preferences = SdoPreferences(theme = SdoThemeVariant.SYSTEM)) {
        LoginScreen(
            state = state,
            allowDemo = true,
            onGoogleLogin = {},
            onDemo = {},
        )
    }
}
