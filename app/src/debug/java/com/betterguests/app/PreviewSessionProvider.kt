package com.betterguests.app

import com.betterguests.app.data.AuthFailure
import com.betterguests.app.data.AuthFlowKind
import com.betterguests.app.data.AuthGateway
import com.betterguests.app.data.AuthUser
import com.betterguests.app.data.RememberedUser
import com.betterguests.app.data.Session
import com.betterguests.app.data.SessionProvider
import com.betterguests.app.data.Verification
import com.betterguests.ui.BGProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val ACCEPTED_CODE = "000000"

class PreviewSessionProvider(private val step: String) : SessionProvider {
    override val session: StateFlow<Session> = MutableStateFlow(Session.SignedOut)

    override val auth: AuthGateway = object : AuthGateway {
        override val ready: StateFlow<Boolean> = MutableStateFlow(true)

        override val user = MutableStateFlow(AuthUser("", "").takeIf { step == "name" })

        private var saved = RememberedUser("Maya", "", "maya@example.com").takeIf { step == "welcome" }

        override fun remembered(): RememberedUser? = saved

        override fun forget() {
            saved = null
        }

        override suspend fun startEmail(identifier: String) = Verification(AuthFlowKind.SignIn, identifier)

        override suspend fun resend(verification: Verification) = Unit

        override suspend fun verify(verification: Verification, code: String) {
            if (code != ACCEPTED_CODE) throw AuthFailure("form_code_incorrect")
            user.value = AuthUser("", "")
        }

        override suspend fun startProvider(provider: BGProvider) = throw AuthFailure("oauth_failed")

        override suspend fun saveName(firstName: String, lastName: String) {
            user.value = AuthUser(firstName, lastName)
        }
    }

    override fun signIn(): String? = null

    override fun signOut() = Unit
}
