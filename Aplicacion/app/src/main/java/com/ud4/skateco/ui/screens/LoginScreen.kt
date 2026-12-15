package com.ud4.skateco.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ud4.skateco.ui.theme.AsphaltDark
import com.ud4.skateco.ui.theme.ConcreteSurface
import com.ud4.skateco.ui.theme.ConcreteSurfaceVariant
import com.ud4.skateco.ui.theme.DangerRed
import com.ud4.skateco.ui.theme.LimeOnContainer
import com.ud4.skateco.ui.theme.SCOTheme
import com.ud4.skateco.ui.theme.SurfaceBorder
import com.ud4.skateco.ui.theme.TextMuted
import com.ud4.skateco.ui.theme.TextWhite
import com.ud4.skateco.ui.theme.UrethaneLime
import com.ud4.skateco.ui.viewmodel.AuthMode
import com.ud4.skateco.ui.viewmodel.LoginUiState
import com.ud4.skateco.ui.viewmodel.LoginViewModel

/**
 * VISTA-01: Autenticación y Acceso (Login / Registro / Invitado)
 * Plataforma: Android Jetpack Compose (Material Theme 3)
 */
@Composable
fun LoginScreen(
    onAuthenticated: () -> Unit = {},
    onForgotPasswordClick: () -> Unit = {},
    viewModel: LoginViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.authenticatedRole, uiState.isGuest) {
        if (uiState.authenticatedRole != null || uiState.isGuest) {
            onAuthenticated()
        }
    }

    LoginScreenContent(
        uiState = uiState,
        onModeChanged = viewModel::onModeChanged,
        onUsernameChanged = viewModel::onUsernameChanged,
        onEmailChanged = viewModel::onEmailChanged,
        onPasswordChanged = viewModel::onPasswordChanged,
        onConfirmPasswordChanged = viewModel::onConfirmPasswordChanged,
        onSubmitClick = viewModel::submit,
        onContinueAsGuestClick = viewModel::continueAsGuest,
        onForgotPasswordClick = onForgotPasswordClick
    )
}

@Composable
internal fun LoginScreenContent(
    uiState: LoginUiState,
    onModeChanged: (AuthMode) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onConfirmPasswordChanged: (String) -> Unit,
    onSubmitClick: () -> Unit,
    onContinueAsGuestClick: () -> Unit,
    onForgotPasswordClick: () -> Unit
) {
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var isConfirmPasswordVisible by rememberSaveable { mutableStateOf(false) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = UrethaneLime,
        unfocusedBorderColor = SurfaceBorder,
        focusedTextColor = TextWhite,
        unfocusedTextColor = TextWhite,
        cursorColor = UrethaneLime,
        focusedContainerColor = AsphaltDark,
        unfocusedContainerColor = AsphaltDark
    )

    Scaffold(
        containerColor = AsphaltDark,
        contentColor = TextWhite
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(28.dp))

            // Branding / Isotipo SCO
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ConcreteSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "⚡", fontSize = 32.sp)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "SCO",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextWhite,
                    letterSpacing = 2.sp
                )

                Text(
                    text = "THE CITY IS YOUR PARK",
                    style = MaterialTheme.typography.labelSmall,
                    color = UrethaneLime,
                    letterSpacing = 3.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Tarjeta de Acceso / Registro
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = ConcreteSurface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    // Selector segmentado: Iniciar Sesión | Crear Cuenta
                    AuthModeSegmentedToggle(
                        selectedMode = uiState.mode,
                        enabled = !uiState.isLoading,
                        onModeSelected = onModeChanged
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // Campo Usuario (solo en modo REGISTER)
                    if (uiState.mode == AuthMode.REGISTER) {
                        Text(
                            text = "USUARIO",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        OutlinedTextField(
                            value = uiState.username,
                            onValueChange = onUsernameChanged,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("skater_madrid", color = TextMuted) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Usuario",
                                    tint = TextMuted
                                )
                            },
                            supportingText = {
                                Text(
                                    text = "Entre 3 y 30 caracteres",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.username.isNotEmpty() && !uiState.isUsernameValid) {
                                        DangerRed
                                    } else {
                                        TextMuted
                                    }
                                )
                            },
                            isError = uiState.username.isNotEmpty() && !uiState.isUsernameValid,
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            colors = textFieldColors
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Campo Email
                    Text(
                        text = "CORREO ELECTRÓNICO",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    OutlinedTextField(
                        value = uiState.email,
                        onValueChange = onEmailChanged,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("skater@ejemplo.com", color = TextMuted) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = "Correo electrónico",
                                tint = TextMuted
                            )
                        },
                        isError = uiState.email.isNotEmpty() && !uiState.isEmailValid,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        colors = textFieldColors
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Campo Contraseña
                    Text(
                        text = "CONTRASEÑA",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    OutlinedTextField(
                        value = uiState.password,
                        onValueChange = onPasswordChanged,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("••••••••", color = TextMuted) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Contraseña",
                                tint = TextMuted
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                Icon(
                                    imageVector = if (isPasswordVisible) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = if (isPasswordVisible) {
                                        "Ocultar contraseña"
                                    } else {
                                        "Mostrar contraseña"
                                    },
                                    tint = TextMuted
                                )
                            }
                        },
                        supportingText = if (uiState.mode == AuthMode.REGISTER) {
                            {
                                Text(
                                    text = "Mínimo 8 caracteres",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.password.isNotEmpty() && !uiState.isPasswordValidForRegister) {
                                        DangerRed
                                    } else {
                                        TextMuted
                                    }
                                )
                            }
                        } else {
                            null
                        },
                        isError = uiState.mode == AuthMode.REGISTER &&
                            uiState.password.isNotEmpty() &&
                            !uiState.isPasswordValidForRegister,
                        visualTransformation = if (isPasswordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (uiState.mode == AuthMode.REGISTER) ImeAction.Next else ImeAction.Done
                        ),
                        colors = textFieldColors
                    )

                    // Campo Confirmar Contraseña (solo en modo REGISTER)
                    if (uiState.mode == AuthMode.REGISTER) {
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "CONFIRMAR CONTRASEÑA",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        OutlinedTextField(
                            value = uiState.confirmPassword,
                            onValueChange = onConfirmPasswordChanged,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Repite tu contraseña", color = TextMuted) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Confirmar contraseña",
                                    tint = TextMuted
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { isConfirmPasswordVisible = !isConfirmPasswordVisible }
                                ) {
                                    Icon(
                                        imageVector = if (isConfirmPasswordVisible) {
                                            Icons.Default.VisibilityOff
                                        } else {
                                            Icons.Default.Visibility
                                        },
                                        contentDescription = if (isConfirmPasswordVisible) {
                                            "Ocultar confirmación"
                                        } else {
                                            "Mostrar confirmación"
                                        },
                                        tint = TextMuted
                                    )
                                }
                            },
                            supportingText = if (uiState.confirmPassword.isNotEmpty() && !uiState.passwordsMatch) {
                                {
                                    Text(
                                        text = "Las contraseñas no coinciden",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DangerRed
                                    )
                                }
                            } else {
                                null
                            },
                            isError = uiState.confirmPassword.isNotEmpty() && !uiState.passwordsMatch,
                            visualTransformation = if (isConfirmPasswordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            colors = textFieldColors
                        )
                    } else {
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onForgotPasswordClick,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    text = "¿Olvidaste tu contraseña?",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }

                    uiState.errorMessage?.let { error ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerRed
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Botón Principal: Iniciar Sesión / Crear Cuenta
                    Button(
                        onClick = onSubmitClick,
                        enabled = uiState.canSubmit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = UrethaneLime,
                            contentColor = LimeOnContainer
                        )
                    ) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = LimeOnContainer,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = if (uiState.mode == AuthMode.REGISTER) {
                                    "CREAR CUENTA  ➔"
                                } else {
                                    "INICIAR SESIÓN  ➔"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Separador y Acceso de Invitado
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = SurfaceBorder)
                    Text(
                        text = "O",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = SurfaceBorder)
                }

                Spacer(modifier = Modifier.height(14.dp))

                TextButton(
                    onClick = onContinueAsGuestClick,
                    enabled = !uiState.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Continuar como Invitado (Explorar Mapa)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextWhite,
                        textDecoration = TextDecoration.Underline,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "SCO / BUILD 2.4.1",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
    }
}

@Composable
private fun AuthModeSegmentedToggle(
    selectedMode: AuthMode,
    enabled: Boolean,
    onModeSelected: (AuthMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AsphaltDark,
        border = BorderStroke(1.dp, SurfaceBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AuthModeTab(
                label = "Iniciar Sesión",
                selected = selectedMode == AuthMode.SIGN_IN,
                enabled = enabled,
                onClick = { onModeSelected(AuthMode.SIGN_IN) },
                modifier = Modifier.weight(1f)
            )
            AuthModeTab(
                label = "Crear Cuenta",
                selected = selectedMode == AuthMode.REGISTER,
                enabled = enabled,
                onClick = { onModeSelected(AuthMode.REGISTER) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AuthModeTab(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) UrethaneLime else ConcreteSurfaceVariant.copy(alpha = 0f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) LimeOnContainer else TextMuted
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun LoginScreenPreview() {
    SCOTheme {
        LoginScreenContent(
            uiState = LoginUiState(mode = AuthMode.REGISTER),
            onModeChanged = {},
            onUsernameChanged = {},
            onEmailChanged = {},
            onPasswordChanged = {},
            onConfirmPasswordChanged = {},
            onSubmitClick = {},
            onContinueAsGuestClick = {},
            onForgotPasswordClick = {}
        )
    }
}
