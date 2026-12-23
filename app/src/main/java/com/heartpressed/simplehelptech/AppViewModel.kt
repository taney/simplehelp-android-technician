package com.heartpressed.simplehelptech

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.heartpressed.simplehelptech.auth.AuthError
import com.heartpressed.simplehelptech.auth.AuthStatus
import com.heartpressed.simplehelptech.auth.CookiePersistence
import com.heartpressed.simplehelptech.auth.LoginResult
import com.heartpressed.simplehelptech.auth.MFAChallenge
import com.heartpressed.simplehelptech.protocol.DiskVolume
import com.heartpressed.simplehelptech.protocol.MachineNetworkInfo
import com.heartpressed.simplehelptech.protocol.RemoteMachine
import com.heartpressed.simplehelptech.protocol.SHAuthStatus
import com.heartpressed.simplehelptech.protocol.SHMFAType
import com.heartpressed.simplehelptech.session.SessionClient
import com.heartpressed.simplehelptech.session.SessionLaunch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppRoute { SPLASH, BIOMETRIC, LOGIN, MFA, PASSWORD_RESET, CONSOLE, DEVICE_INFO, SETTINGS, SESSION }

data class AppUiState(
    val route: AppRoute = AppRoute.SPLASH,
    val serverURL: String = "https://hpconnect.me",
    val username: String = "",
    val password: String = "",
    val totp: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val biometricEnabled: Boolean = false,
    val mfaChallenge: MFAChallenge? = null,
    val minimumPasswordLength: Int = 1,
    val sessionLaunch: SessionLaunch? = null,
    val selectedMachineID: String? = null,
    val integrationAPIToken: String = "",
    val pendingRestart: Boolean = false,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SimpleHelpApp
    val console = app.console
    val toolbox = app.toolbox
    val integrationAPI = app.integrationAPI
    val barStore = app.barStore
    var session: SessionClient? = null
        private set

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state

    init {
        val creds = app.settings.loadCredentials()
        _state.update {
            it.copy(
                serverURL = creds.serverURL,
                username = creds.username,
                password = creds.password,
                biometricEnabled = app.settings.biometricEnabled,
                integrationAPIToken = app.settings.integrationAPIToken,
            )
        }
        viewModelScope.launch { bootstrap() }
    }

    fun updateServer(value: String) = _state.update { it.copy(serverURL = value, error = null) }
    fun updateUsername(value: String) = _state.update { it.copy(username = value, error = null) }
    fun updatePassword(value: String) = _state.update { it.copy(password = value, error = null) }
    fun updateTotp(value: String) = _state.update { it.copy(totp = value, error = null) }
    fun setBiometricEnabled(enabled: Boolean) {
        app.settings.biometricEnabled = enabled
        _state.update { it.copy(biometricEnabled = enabled) }
    }

    fun setIntegrationAPIToken(token: String) {
        app.settings.integrationAPIToken = token
        _state.update { it.copy(integrationAPIToken = token) }
    }

    fun openSettings() {
        _state.update { it.copy(route = AppRoute.SETTINGS) }
    }

    fun closeSettings() {
        _state.update { it.copy(route = AppRoute.CONSOLE) }
    }

    fun openDeviceInfo(machine: RemoteMachine) {
        _state.update { it.copy(route = AppRoute.DEVICE_INFO, selectedMachineID = machine.machineID) }
    }

    fun closeDeviceInfo() {
        _state.update { it.copy(route = AppRoute.CONSOLE, selectedMachineID = null) }
    }

    fun liveMachine(id: String): RemoteMachine? = console.liveMachine(id)

    suspend fun fetchLANIPs(machine: RemoteMachine): List<String> {
        val live = console.liveMachine(machine.machineID) ?: machine
        val remote = integrationAPI.fetchLANIPs(machine.machineID)
        return MachineNetworkInfo.merging(live.lanIPs, remote)
    }

    suspend fun fetchDisks(machine: RemoteMachine): List<DiskVolume> {
        val live = console.liveMachine(machine.machineID) ?: machine
        return com.heartpressed.simplehelptech.protocol.MachineDiskInfo.merging(
            live.disks,
            integrationAPI.fetchDisks(machine.machineID),
        )
    }

    fun restartFromDeviceInfo(machine: RemoteMachine) {
        openSession(machine.machineID, machine.displayName, machine.os, pendingRestart = true)
    }

    fun consumePendingRestart(): Boolean {
        val pending = _state.value.pendingRestart
        if (pending) _state.update { it.copy(pendingRestart = false) }
        return pending
    }

    private suspend fun bootstrap() {
        kotlinx.coroutines.delay(700)
        val creds = app.settings.loadCredentials()
        persistServer(creds.serverURL)
        app.cookieJar.restore()
        try {
            val status = app.auth.status()
            when (status.code) {
                SHAuthStatus.loggedIn -> enterConsole()
                SHAuthStatus.mfaPending -> {
                    val challenge = app.auth.startMFA()
                    _state.update { it.copy(route = AppRoute.MFA, mfaChallenge = challenge) }
                }
                SHAuthStatus.passwordResetRequired -> _state.update { it.copy(route = AppRoute.PASSWORD_RESET) }
                else -> {
                    if (app.settings.biometricEnabled && creds.username.isNotBlank() && creds.password.isNotBlank()) {
                        _state.update { it.copy(route = AppRoute.BIOMETRIC) }
                    } else {
                        _state.update { it.copy(route = AppRoute.LOGIN) }
                    }
                }
            }
        } catch (_: Exception) {
            if (app.settings.biometricEnabled && creds.username.isNotBlank()) {
                _state.update { it.copy(route = AppRoute.BIOMETRIC) }
            } else {
                _state.update { it.copy(route = AppRoute.LOGIN) }
            }
        }
    }

    fun onBiometricUnlocked() {
        viewModelScope.launch {
            val creds = app.settings.loadCredentials()
            _state.update { it.copy(username = creds.username, password = creds.password, serverURL = creds.serverURL) }
            login()
        }
    }

    fun onBiometricFallback() {
        _state.update { it.copy(route = AppRoute.LOGIN) }
    }

    fun login() {
        viewModelScope.launch {
            val current = _state.value
            persistServer(current.serverURL)
            app.settings.saveCredentials(current.serverURL, current.username, current.password)
            _state.update { it.copy(busy = true, error = null) }
            try {
                app.cookieJar.restore()
                val status = app.auth.status()
                if (CookiePersistence.shouldSkipLogin(status.code)) {
                    enterConsole()
                    return@launch
                }
                val result = app.auth.login(current.username, current.password)
                handleLoginResult(result)
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, error = error.message ?: "Login failed", route = AppRoute.LOGIN) }
            }
        }
    }

    fun submitMFA() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                val result = app.auth.submitMFA(_state.value.totp.trim())
                handleLoginResult(result)
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, error = error.message ?: "Invalid MFA code") }
            }
        }
    }

    fun resetPassword(newPassword: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                val result = app.auth.resetPassword(newPassword)
                handleLoginResult(result)
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, error = error.message ?: "Password reset failed") }
            }
        }
    }

    fun openSession(targetID: String, title: String, osHint: String, pendingRestart: Boolean = false) {
        val launch = SessionLaunch(targetID, title, osHint)
        session?.disconnect()
        val client = SessionClient(
            launch = launch,
            auth = app.auth,
            persistence = app.persistence,
            rememberMachinePassword = app.settings.rememberMachinePassword,
        )
        session = client
        client.connect()
        if (!console.state.value.isReady) {
            console.connect()
        }
        _state.update { it.copy(route = AppRoute.SESSION, sessionLaunch = launch, pendingRestart = pendingRestart) }
    }

    fun switchSession(targetID: String, title: String, osHint: String) {
        openSession(targetID, title, osHint)
    }

    fun closeSession() {
        session?.endSession()
        session?.disconnect()
        session = null
        _state.update { it.copy(route = AppRoute.CONSOLE, sessionLaunch = null, pendingRestart = false) }
        console.connect()
    }

    fun logout() {
        viewModelScope.launch {
            console.disconnect()
            session?.disconnect()
            session = null
            app.auth.logout()
            _state.update { it.copy(route = AppRoute.LOGIN, totp = "", error = null) }
        }
    }

    private suspend fun handleLoginResult(result: LoginResult) {
        if (!result.success && !result.needsMFA && !result.passwordResetRequired) {
            throw AuthError.InvalidCredentials
        }
        if (result.passwordResetRequired) {
            _state.update {
                it.copy(
                    busy = false,
                    route = AppRoute.PASSWORD_RESET,
                    minimumPasswordLength = result.minimumPasswordLength,
                )
            }
            return
        }
        if (result.needsMFA) {
            val challenge = app.auth.startMFA()
            if (_state.value.totp.isNotBlank() && (challenge.type == SHMFAType.appRequired || challenge.type == SHMFAType.appResend)) {
                val submitted = app.auth.submitMFA(_state.value.totp.trim())
                handleLoginResult(submitted)
                return
            }
            _state.update { it.copy(busy = false, route = AppRoute.MFA, mfaChallenge = challenge) }
            return
        }
        val status: AuthStatus = app.auth.status()
        if (status.loggedIn || result.success) {
            enterConsole()
        } else {
            _state.update { it.copy(busy = false, error = "Login did not complete.", route = AppRoute.LOGIN) }
        }
    }

    private fun enterConsole() {
        persistServer(_state.value.serverURL)
        app.cookieJar.restore()
        console.connect()
        _state.update { it.copy(busy = false, route = AppRoute.CONSOLE, error = null, totp = "") }
    }

    private fun persistServer(serverURL: String) {
        val normalized = CookiePersistence.normalizeServerURL(serverURL)
        val creds = app.settings.loadCredentials()
        app.settings.saveCredentials(normalized, creds.username.ifBlank { _state.value.username }, creds.password.ifBlank { _state.value.password })
        _state.update { it.copy(serverURL = normalized) }
    }
}
