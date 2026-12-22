package com.heartpressed.simplehelptech.auth

data class AuthStatus(val code: Int) {
    val loggedIn: Boolean get() = code == 1
    val loggedOut: Boolean get() = code == 0
    val mfaPending: Boolean get() = code == 2
    val passwordResetRequired: Boolean get() = code == 4
}

data class LoginResult(
    val success: Boolean,
    val sessionToken: String?,
    val passwordResetRequired: Boolean,
    val minimumPasswordLength: Int,
    val mfaSetupSecret: String?,
    val emailMFARequired: Boolean,
    val appMFARequired: Boolean,
) {
    val needsMFA: Boolean
        get() = emailMFARequired || appMFARequired || !mfaSetupSecret.isNullOrEmpty()
}

data class MFAChallenge(
    val type: Int,
    val emailAddress: String?,
    val login: String?,
    val hostname: String?,
    val secret: String?,
    val codeLength: Int?,
    val issuer: String?,
    val sessionToken: String?,
    val success: Boolean?,
)

data class LoginOption(
    val name: String,
    val type: String,
)

sealed class AuthError(message: String) : Exception(message) {
    data object InvalidServer : AuthError("Enter a valid SimpleHelp server URL.")
    data object Rejected : AuthError("The server rejected this session. Sign in again.")
    data object InvalidCredentials : AuthError("Username or password was rejected.")
    data object InvalidMFA : AuthError("The MFA code was invalid.")
    class Transport(detail: String) : AuthError(detail)
    class Unexpected(detail: String) : AuthError(detail)
}

object AuthPayloads {
    fun login(username: String, password: String) = mapOf(
        "username" to username,
        "password" to password,
    )

    fun mfaStart() = emptyMap<String, Any?>()

    fun mfaSubmit(code: String) = mapOf("code" to code)

    fun resetPassword(newPassword: String) = mapOf("newPassword" to newPassword)

    fun logout() = emptyMap<String, Any?>()
}
