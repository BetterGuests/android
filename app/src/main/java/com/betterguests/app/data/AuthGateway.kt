package com.betterguests.app.data

import com.betterguests.ui.BGProvider
import kotlinx.coroutines.flow.StateFlow

const val CODE_LENGTH = 6
const val CODE_LIFETIME_MINUTES = 10
const val RESEND_COOLDOWN_SECONDS = 30

val signInProviders = listOf(BGProvider.Google, BGProvider.Facebook)

enum class AuthFlowKind { SignIn, SignUp }

data class Verification(val flow: AuthFlowKind, val identifier: String)

data class AuthUser(val firstName: String, val lastName: String) {
    val needsName: Boolean get() = firstName.isBlank() || lastName.isBlank()
}

data class RememberedUser(val firstName: String, val avatarUrl: String, val identifier: String) {
    val masked: String get() = maskEmail(identifier)
}

class AuthFailure(val code: String?, val detail: String = "") : Exception(code ?: detail) {
    val isWrongCode: Boolean get() = code == "form_code_incorrect" || code == "verification_failed"
    val isAlreadySignedIn: Boolean get() = code == "session_exists"
    val isCancelled: Boolean get() = code == CANCELLED

    val copy: String get() = ERROR_COPY[code] ?: FALLBACK_COPY

    companion object {
        const val CANCELLED = "cancelled"
        const val NETWORK = "network_error"
    }
}

private const val WRONG_CODE_COPY = "Wrong code. Try again."
private const val RATE_COPY = "Too many tries. Wait a minute, then try again."
private const val CAPTCHA_COPY = "Human check failed. Try again."
private const val FALLBACK_COPY = "Something went wrong. Try again."

private val ERROR_COPY = mapOf(
    "form_code_incorrect" to WRONG_CODE_COPY,
    "verification_failed" to WRONG_CODE_COPY,
    "verification_expired" to "Code expired. Send a new one.",
    "too_many_requests" to RATE_COPY,
    "rate_limit_exceeded" to RATE_COPY,
    AuthFailure.NETWORK to "Check your connection and try again.",
    "form_param_format_invalid" to "Check it and try again.",
    "form_identifier_exists" to "Already in use. Try signing in.",
    "captcha_invalid" to CAPTCHA_COPY,
    "captcha_failed" to CAPTCHA_COPY,
    "captcha_unavailable" to CAPTCHA_COPY,
    "identifier_not_supported" to "Cannot send a code to that. Try another sign-in method.",
    "strategy_for_user_invalid" to "Cannot send a code to that. Try another sign-in method.",
    "extra_step_required" to "This account needs a step the app does not support yet. Contact support.",
    "sign_up_incomplete" to "Account setup is incomplete. Contact support.",
    "oauth_failed" to "Sign-in failed. Try again or use your email.",
    "external_account_not_found" to "No account for that login. Try your email.",
    "external_account_exists" to "Login already linked. Try signing in.",
)

private val emailPattern = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")

fun normalizeEmail(raw: String): String? = raw.trim().lowercase().takeIf(emailPattern::matches)

fun maskEmail(email: String): String {
    val at = email.lastIndexOf('@')
    return if (at < 1) email else "${email.first()}•••${email.substring(at)}"
}

interface AuthGateway {
    val ready: StateFlow<Boolean>

    val user: StateFlow<AuthUser?>

    fun remembered(): RememberedUser?

    fun forget()

    suspend fun startEmail(identifier: String): Verification

    suspend fun resend(verification: Verification)

    suspend fun verify(verification: Verification, code: String)

    suspend fun startProvider(provider: BGProvider)

    suspend fun saveName(firstName: String, lastName: String)
}
