package com.heartpressed.simplehelptech.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.heartpressed.simplehelptech.AppRoute
import com.heartpressed.simplehelptech.AppViewModel
import com.heartpressed.simplehelptech.R
import com.heartpressed.simplehelptech.BuildConfig
import com.heartpressed.simplehelptech.ui.machines.DeviceInfoScreen
import com.heartpressed.simplehelptech.ui.machines.MachineBrowserScreen
import com.heartpressed.simplehelptech.ui.session.SessionScreen
import com.heartpressed.simplehelptech.ui.theme.Bg

@Composable
fun AppRoot(viewModel: AppViewModel, activity: FragmentActivity) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (state.route) {
        AppRoute.SPLASH -> SplashScreen()
        AppRoute.BIOMETRIC -> BiometricUnlockScreen(
            activity = activity,
            onUnlocked = viewModel::onBiometricUnlocked,
            onFallback = viewModel::onBiometricFallback,
        )
        AppRoute.LOGIN -> LoginScreen(viewModel)
        AppRoute.MFA -> MFAScreen(viewModel)
        AppRoute.PASSWORD_RESET -> PasswordResetScreen(viewModel)
        AppRoute.CONSOLE -> MachineBrowserScreen(viewModel)
        AppRoute.DEVICE_INFO -> {
            val machineID = state.selectedMachineID
            if (machineID != null) DeviceInfoScreen(viewModel, machineID) else MachineBrowserScreen(viewModel)
        }
        AppRoute.SETTINGS -> SettingsScreen(viewModel)
        AppRoute.SESSION -> {
            val session = viewModel.session
            if (session != null) {
                val consoleState by viewModel.console.state.collectAsStateWithLifecycle()
                SessionScreen(
                    session = session,
                    console = consoleState,
                    toolbox = viewModel.toolbox,
                    username = state.username.ifBlank { consoleState.user?.username.orEmpty() },
                    onDisconnect = viewModel::closeSession,
                    onSwitchMachine = { machine ->
                        viewModel.switchSession(machine.machineID, machine.name, machine.os)
                    },
                    pendingRestart = state.pendingRestart,
                    onPendingRestartConsumed = { viewModel.consumePendingRestart() },
                    barStore = viewModel.barStore,
                )
            } else {
                MachineBrowserScreen(viewModel)
            }
        }
    }
}

@Composable
fun SplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.hpit_logo),
                contentDescription = "Heart Pressed IT",
                modifier = Modifier.size(168.dp),
            )
            Spacer(Modifier.height(20.dp))
            Text("SimpleHelp Technician", color = MaterialTheme.colorScheme.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            CircularProgressIndicator()
        }
    }
}

@Composable
fun BiometricUnlockScreen(
    activity: FragmentActivity,
    onUnlocked: () -> Unit,
    onFallback: () -> Unit,
) {
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val manager = BiometricManager.from(activity)
        val can = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            onFallback()
            return@LaunchedEffect
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON || errorCode == BiometricPrompt.ERROR_USER_CANCELED) {
                        onFallback()
                    } else {
                        error = errString.toString()
                    }
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock SimpleHelp Technician")
                .setSubtitle("Confirm it is you to restore the trusted session")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build(),
        )
    }
    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Image(painterResource(R.drawable.hpit_logo), contentDescription = "Heart Pressed IT", modifier = Modifier.size(148.dp))
            Spacer(Modifier.height(16.dp))
            Text("Unlock to continue", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            if (error != null) {
                Spacer(Modifier.height(8.dp))
                Text(error!!, color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = onFallback) { Text("Use password") }
        }
    }
}

@Composable
fun LoginScreen(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(painterResource(R.drawable.hpit_logo), contentDescription = "Heart Pressed IT", modifier = Modifier.size(120.dp))
            Text("SimpleHelp Technician", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Sign in to your SimpleHelp server", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
            OutlinedTextField(value = state.serverURL, onValueChange = viewModel::updateServer, label = { Text("Server URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = state.username, onValueChange = viewModel::updateUsername, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = state.password,
                onValueChange = viewModel::updatePassword,
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.totp,
                onValueChange = viewModel::updateTotp,
                label = { Text("MFA / TOTP code (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            RowSwitch("Biometric unlock", state.biometricEnabled, viewModel::setBiometricEnabled)
            if (state.error != null) Text(state.error!!, color = MaterialTheme.colorScheme.error)
            Button(onClick = viewModel::login, enabled = !state.busy, modifier = Modifier.padding(top = 8.dp), shape = RoundedCornerShape(14.dp)) {
                if (state.busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Sign in")
            }
        }
    }
}

@Composable
private fun RowSwitch(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.widthIn(max = 480.dp),
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

@Composable
fun MFAScreen(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val challenge = state.mfaChallenge
    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 480.dp).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.hpit_logo), contentDescription = "Heart Pressed IT", modifier = Modifier.size(96.dp))
            Text("Two-factor authentication", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                when (challenge?.type) {
                    100, 110 -> "Enter the code sent to ${challenge.emailAddress ?: "your email"}"
                    140 -> "Enrol TOTP. Secret: ${challenge.secret ?: ""}"
                    else -> "Enter the authenticator code"
                },
            )
            OutlinedTextField(value = state.totp, onValueChange = viewModel::updateTotp, label = { Text("Code") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (state.error != null) Text(state.error!!, color = MaterialTheme.colorScheme.error)
            Button(onClick = viewModel::submitMFA, enabled = !state.busy) { Text("Verify") }
            TextButton(onClick = viewModel::onBiometricFallback) { Text("Back to login") }
        }
    }
}

@Composable
fun PasswordResetScreen(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 480.dp).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Password reset required", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Minimum length: ${state.minimumPasswordLength}")
            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("New password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            if (state.error != null) Text(state.error!!, color = MaterialTheme.colorScheme.error)
            Button(onClick = { viewModel.resetPassword(password) }, enabled = password.length >= state.minimumPasswordLength && !state.busy) {
                Text("Update password")
            }
        }
    }
}
