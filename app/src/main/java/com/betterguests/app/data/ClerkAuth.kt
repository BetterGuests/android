package com.betterguests.app.data

import android.content.Context
import com.betterguests.ui.BGProvider
import com.clerk.api.Clerk
import com.clerk.api.auth.types.VerificationType
import com.clerk.api.network.model.error.ClerkErrorResponse
import com.clerk.api.network.serialization.ClerkResult
import com.clerk.api.session.Session as ClerkSession
import com.clerk.api.signin.SignIn
import com.clerk.api.signin.sendEmailCode
import com.clerk.api.signin.verifyCode
import com.clerk.api.signup.SignUp
import com.clerk.api.signup.sendEmailCode
import com.clerk.api.signup.verifyCode
import com.clerk.api.sso.OAuthProvider
import com.clerk.api.sso.OAuthResult
import com.clerk.api.sso.SSOCancellationException
import com.clerk.api.user.User
import com.clerk.api.user.update
import com.clerk.api.user.updateMetadata
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

private const val VERIFICATION_PATH = "/api/v1/verification/status"

class ClerkSessionProvider(context: Context, baseUrl: String) : SessionProvider {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val api = ApiClient(baseUrl, ::bearerToken)
    private val member = HttpMemberSource(api, RealtimeClient(baseUrl, ::bearerToken, scope))
    private val verifiedUserId = MutableStateFlow<String?>(null)
    private val remembered = RememberedUserStore(context)

    private val activeUser = combine(Clerk.userFlow, Clerk.sessionFlow) { user, session ->
        user.takeIf { session?.status == ClerkSession.SessionStatus.ACTIVE }
    }

    override val session: StateFlow<Session> = combine(activeUser, verifiedUserId) { user, verifiedId ->
        if (user == null) {
            Session.SignedOut
        } else {
            Session.SignedIn(user.toAccount(verified = user.id == verifiedId), member)
        }
    }.stateIn(scope, SharingStarted.Eagerly, Session.SignedOut)

    override val auth: AuthGateway = ClerkAuthGateway(scope, remembered)

    init {
        scope.launch {
            activeUser.map { it?.id }.distinctUntilChanged().collectLatest { id ->
                verifiedUserId.value = null
                if (id != null && baseUrl.isNotEmpty()) verifiedUserId.value = id.takeIf { isVerified() }
            }
        }
        scope.launch {
            Clerk.userFlow.collectLatest { user -> user?.toRemembered()?.let(remembered::write) }
        }
    }

    override fun signIn(): String? = null

    override fun signOut() {
        scope.launch { Clerk.auth.signOut() }
    }

    override suspend fun refreshVerification() {
        val id = Clerk.userFlow.value?.id ?: return
        verifiedUserId.value = id.takeIf { isVerified() }
    }

    override suspend fun saveProfile(edit: ProfileEdit) {
        val current = Clerk.userFlow.value ?: throw AuthFailure(null)
        val clean = edit.cleaned()
        val renamed = current
            .update(User.UpdateParams(firstName = clean.firstName, lastName = clean.lastName))
            .orThrow()
        val profile = buildJsonObject {
            put("bio", clean.bio)
            put("work", clean.work)
            put("lives", clean.lives)
        }
        val metadata = JsonObject(renamed.unsafeMetadata.orEmpty() + ("profile" to profile))
        renamed.updateMetadata(metadata).orThrow()
    }

    private suspend fun isVerified(): Boolean = try {
        api.get(VERIFICATION_PATH).optBoolean("verified")
    } catch (_: IOException) {
        false
    }

    private suspend fun bearerToken(): String? = when (val result = Clerk.auth.getToken()) {
        is ClerkResult.Success -> result.value
        is ClerkResult.Failure -> throw IOException("Could not get a session token.", result.throwable)
    }
}

private class ClerkAuthGateway(
    scope: CoroutineScope,
    private val store: RememberedUserStore,
) : AuthGateway {
    override val ready: StateFlow<Boolean> = Clerk.isInitialized

    override val user: StateFlow<AuthUser?> = combine(Clerk.userFlow, Clerk.sessionFlow) { user, session ->
        user?.takeIf { session?.status == ClerkSession.SessionStatus.ACTIVE }
            ?.let { AuthUser(it.firstName.orEmpty(), it.lastName.orEmpty()) }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private var signIn: SignIn? = null
    private var signUp: SignUp? = null

    override fun remembered(): RememberedUser? = store.read()

    override fun forget() = store.clear()

    override suspend fun startEmail(identifier: String): Verification {
        try {
            signIn = Clerk.auth.signInWithOtp { email = identifier }.orThrow()
            return Verification(AuthFlowKind.SignIn, identifier)
        } catch (failure: AuthFailure) {
            if (failure.code != "form_identifier_not_found") throw failure
        }
        val created = Clerk.auth.signUp { email = identifier }.orThrow()
        signUp = created.sendEmailCode().orThrow()
        return Verification(AuthFlowKind.SignUp, identifier)
    }

    override suspend fun resend(verification: Verification) {
        when (verification.flow) {
            AuthFlowKind.SignIn -> signIn = requireAttempt(signIn).sendEmailCode().orThrow()
            AuthFlowKind.SignUp -> signUp = requireAttempt(signUp).sendEmailCode().orThrow()
        }
    }

    override suspend fun verify(verification: Verification, code: String) {
        when (verification.flow) {
            AuthFlowKind.SignIn -> finish(requireAttempt(signIn).verifyCode(code).orThrow())
            AuthFlowKind.SignUp -> finish(
                requireAttempt(signUp).verifyCode(code, VerificationType.EMAIL).orThrow(),
            )
        }
    }

    override suspend fun startProvider(provider: BGProvider) {
        val oauth = when (provider) {
            BGProvider.Google -> OAuthProvider.GOOGLE
            BGProvider.Facebook -> OAuthProvider.FACEBOOK
            BGProvider.Apple -> OAuthProvider.APPLE
        }
        when (val outcome = Clerk.auth.signInWithOAuth(oauth).orThrow().outcome) {
            is OAuthResult.Outcome.SignIn -> finish(outcome.signIn)
            is OAuthResult.Outcome.SignUp -> finish(outcome.signUp)
            OAuthResult.Outcome.Empty -> throw AuthFailure("oauth_failed")
        }
    }

    override suspend fun saveName(firstName: String, lastName: String) {
        val current = Clerk.userFlow.value ?: throw AuthFailure(null)
        current.update(User.UpdateParams(firstName = firstName, lastName = lastName)).orThrow()
    }

    private suspend fun finish(attempt: SignIn) {
        if (attempt.status != SignIn.Status.COMPLETE) throw AuthFailure("extra_step_required")
        activate(attempt.createdSessionId)
    }

    private suspend fun finish(attempt: SignUp) {
        if (attempt.status != SignUp.Status.COMPLETE) throw AuthFailure("sign_up_incomplete")
        activate(attempt.createdSessionId)
    }

    private suspend fun activate(sessionId: String?) {
        Clerk.auth.setActive(sessionId ?: throw AuthFailure("extra_step_required")).orThrow()
    }

    private fun <T : Any> requireAttempt(attempt: T?): T = attempt ?: throw AuthFailure("verification_expired")
}

private fun <T : Any> ClerkResult<T, ClerkErrorResponse>.orThrow(): T = when (this) {
    is ClerkResult.Success -> value
    is ClerkResult.Failure -> throw toAuthFailure()
}

private fun ClerkResult.Failure<ClerkErrorResponse>.toAuthFailure(): AuthFailure {
    val cause = throwable
    val first = error?.errors?.firstOrNull()
    val detail = first?.longMessage ?: first?.message ?: ""
    return when {
        cause is SSOCancellationException ->
            AuthFailure(if (cause.message.orEmpty().contains("cancel", ignoreCase = true)) AuthFailure.CANCELLED else "oauth_failed")
        first?.code != null -> AuthFailure(first.code, detail)
        cause is IOException -> AuthFailure(AuthFailure.NETWORK)
        else -> AuthFailure(null, detail)
    }
}

private fun JsonObject?.text(key: String, max: Int): String {
    val value = this?.get(key) as? JsonPrimitive
    return value?.takeIf { it.isString }?.contentOrNull.orEmpty().take(max)
}

private fun User.toAccount(verified: Boolean): Account {
    val profile = unsafeMetadata?.get("profile") as? JsonObject
    val fullName = listOfNotNull(firstName, lastName).joinToString(" ").trim()
    return Account(
        id = id,
        name = fullName.ifEmpty { primaryEmailAddress?.emailAddress?.substringBefore('@').orEmpty() },
        photoUrl = imageUrl.takeIf { hasImage },
        createdAt = createdAt?.let { Instant.ofEpochMilli(it).toString() }.orEmpty(),
        verified = verified,
        bio = profile.text("bio", BIO_MAX),
        work = profile.text("work", DETAIL_MAX),
        lives = profile.text("lives", DETAIL_MAX),
        firstName = firstName.orEmpty(),
        lastName = lastName.orEmpty(),
    )
}

private fun User.toRemembered(): RememberedUser? {
    val email = primaryEmailAddress?.emailAddress ?: return null
    return RememberedUser(firstName.orEmpty().trim(), if (hasImage) imageUrl else "", email)
}

private class RememberedUserStore(context: Context) {
    private val preferences = context.getSharedPreferences("bg.auth", Context.MODE_PRIVATE)

    fun read(): RememberedUser? {
        val identifier = preferences.getString("identifier", null) ?: return null
        return RememberedUser(
            preferences.getString("firstName", "").orEmpty(),
            preferences.getString("avatarUrl", "").orEmpty(),
            identifier,
        )
    }

    fun write(user: RememberedUser) {
        preferences.edit()
            .putString("firstName", user.firstName)
            .putString("avatarUrl", user.avatarUrl)
            .putString("identifier", user.identifier)
            .apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }
}
