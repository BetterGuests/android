package com.betterguests.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.data.AuthFailure
import com.betterguests.app.data.AuthGateway
import com.betterguests.app.data.CODE_LENGTH
import com.betterguests.app.data.CODE_LIFETIME_MINUTES
import com.betterguests.app.data.RESEND_COOLDOWN_SECONDS
import com.betterguests.app.data.RememberedUser
import com.betterguests.app.data.Verification
import com.betterguests.app.data.maskEmail
import com.betterguests.app.data.normalizeEmail
import com.betterguests.app.data.signInProviders
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGBanner
import com.betterguests.ui.BGBannerTone
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGOtpInput
import com.betterguests.ui.BGProvider
import com.betterguests.ui.BGSocialButton
import com.betterguests.ui.BGTextField
import com.betterguests.ui.BGTopBar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LOAD_TIMEOUT_MS = 10_000L
private const val SLOW_LOAD_MESSAGE = "This is taking longer than usual. Check your connection."
private const val INVALID_EMAIL = "Enter an email like name@example.com."
private const val NAME_REQUIRED = "Add your first and last name so hosts know who is coming."
private const val NAME_FAILED = "We could not save your name. Try again."

private sealed interface Busy {
    data object Identify : Busy

    data object Verify : Busy

    data object Resend : Busy

    data class Provider(val provider: BGProvider) : Busy
}

private class AuthFormState(
    private val auth: AuthGateway,
    private val scope: CoroutineScope,
    private val notify: (String) -> Unit,
) {
    var remembered by mutableStateOf(auth.remembered())
    var showWelcome by mutableStateOf(remembered != null)
    var email by mutableStateOf("")
    var emailError by mutableStateOf<String?>(null)
    var verification by mutableStateOf<Verification?>(null)
    var code by mutableStateOf("")
    var codeError by mutableStateOf<String?>(null)
    var cooldownRound by mutableIntStateOf(0)
    var busy by mutableStateOf<Busy?>(null)

    fun editEmail(next: String) {
        email = next
        emailError = null
    }

    fun editCode(next: String) {
        code = next
        if (next.isNotEmpty()) codeError = null
    }

    fun submitEmail() {
        val identifier = normalizeEmail(email)
        if (identifier == null) {
            emailError = INVALID_EMAIL
        } else {
            sendCode(identifier)
        }
    }

    fun continueRemembered() {
        val identifier = remembered?.identifier ?: return
        sendCode(identifier)
    }

    fun notYou() {
        auth.forget()
        remembered = null
        showWelcome = false
    }

    fun back() {
        verification = null
        code = ""
        codeError = null
        showWelcome = false
    }

    fun verify(entered: String) {
        val current = verification ?: return
        attempt(Busy.Verify, onFailure = { failure ->
            code = ""
            if (failure.isWrongCode) codeError = failure.copy else notify(failure.copy)
        }) { auth.verify(current, entered) }
    }

    fun resend() {
        val current = verification ?: return
        codeError = null
        attempt(Busy.Resend) {
            auth.resend(current)
            code = ""
            cooldownRound++
        }
    }

    fun signInWith(provider: BGProvider) {
        attempt(Busy.Provider(provider)) { auth.startProvider(provider) }
    }

    private fun sendCode(identifier: String) {
        attempt(Busy.Identify, onFailure = { failure ->
            showWelcome = false
            notify(failure.copy)
        }) {
            verification = auth.startEmail(identifier)
            code = ""
            codeError = null
            cooldownRound++
        }
    }

    private fun attempt(
        kind: Busy,
        onFailure: (AuthFailure) -> Unit = { notify(it.copy) },
        action: suspend () -> Unit,
    ) {
        if (busy != null) return
        busy = kind
        scope.launch {
            try {
                action()
            } catch (failure: AuthFailure) {
                if (!failure.isAlreadySignedIn && !failure.isCancelled) onFailure(failure)
            } finally {
                busy = null
            }
        }
    }
}

@Composable
fun AuthScreen(auth: AuthGateway, onClose: () -> Unit, onNotice: (String) -> Unit) {
    val ready by auth.ready.collectAsStateWithLifecycle()
    val user by auth.user.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val form = remember(auth) { AuthFormState(auth, scope, onNotice) }
    val current = user
    val welcome = form.remembered.takeIf { form.showWelcome }
    val verification = form.verification

    LaunchedEffect(current) {
        if (current != null && !current.needsName) onClose()
    }
    LaunchedEffect(ready) {
        if (!ready) {
            delay(LOAD_TIMEOUT_MS)
            onNotice(SLOW_LOAD_MESSAGE)
        }
    }
    BackHandler(enabled = current == null && verification != null) { form.back() }

    val title = when {
        current != null && current.needsName -> "Finish your account"
        current != null -> "One moment"
        verification != null -> "Confirm it’s you"
        welcome != null -> "Log in"
        else -> "Log in or sign up"
    }

    Column(
        Modifier.fillMaxSize().background(BG.colors.ground).statusBarsPadding().imePadding(),
    ) {
        BGTopBar(Modifier.padding(horizontal = 16.dp), title = title, heading = true, onBack = onClose, close = true)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .wrapContentWidth()
                .widthIn(max = 480.dp)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                current != null && current.needsName -> NameStep(auth, current.firstName, current.lastName)
                current != null -> Unit
                verification != null -> CodeStep(form, verification)
                welcome != null -> WelcomeStep(form, welcome, ready)
                else -> ChooseStep(form, ready)
            }
        }
    }
}

@Composable
private fun ChooseStep(form: AuthFormState, ready: Boolean) {
    val busy = form.busy
    val idle = busy == null
    BGTextField(
        value = form.email,
        onValueChange = form::editEmail,
        label = "Email",
        error = form.emailError,
        enabled = idle,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { if (ready) form.submitEmail() }),
    )
    BGButton(
        "Continue",
        form::submitEmail,
        fullWidth = true,
        loading = busy == Busy.Identify || !ready,
        enabled = normalizeEmail(form.email) != null && (idle || busy == Busy.Identify),
    )
    BGDivider(label = "or")
    signInProviders.forEach { provider ->
        val mine = busy == Busy.Provider(provider)
        BGSocialButton(
            provider,
            { form.signInWith(provider) },
            loading = mine,
            enabled = ready && (idle || mine),
        )
    }
}

@Composable
private fun WelcomeStep(form: AuthFormState, remembered: RememberedUser, ready: Boolean) {
    val name = remembered.firstName.ifEmpty { "back" }
    BGAvatar(
        remembered.firstName,
        size = BGAvatarSize.Lg,
        photo = remembered.avatarUrl.takeIf { it.isNotEmpty() }?.let { url ->
            { RemotePhoto(url, Modifier.fillMaxSize()) }
        },
    )
    Text(
        "Welcome back, $name",
        style = type(32.sp, weight = FontWeight.Medium, lineHeight = 34.sp).copy(letterSpacing = (-0.06).em),
    )
    Lead(remembered.masked)
    BGButton(
        "Log in",
        form::continueRemembered,
        fullWidth = true,
        loading = form.busy == Busy.Identify,
        enabled = ready,
    )
    BGButton(
        "Not you?",
        form::notYou,
        Modifier.fillMaxWidth(),
        variant = BGButtonVariant.Ghost,
        size = BGButtonSize.Md,
        fullWidth = true,
    )
}

@Composable
private fun CodeStep(form: AuthFormState, verification: Verification) {
    val busy = form.busy
    val idle = busy == null
    var secondsLeft by rememberSaveable { mutableIntStateOf(RESEND_COOLDOWN_SECONDS) }
    LaunchedEffect(form.cooldownRound) {
        secondsLeft = RESEND_COOLDOWN_SECONDS
        while (secondsLeft > 0) {
            delay(1_000)
            secondsLeft--
        }
    }
    val codeFocus = remember { FocusRequester() }
    LaunchedEffect(form.cooldownRound, idle) {
        if (idle) codeFocus.requestFocus()
    }
    val sentTo = maskEmail(verification.identifier)
    Text(
        buildAnnotatedString {
            append("We sent a code to ")
            withStyle(SpanStyle(color = BG.colors.ink, fontWeight = FontWeight.Medium)) { append(sentTo) }
            append(". It expires in $CODE_LIFETIME_MINUTES minutes.")
        },
        style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp),
    )
    BGOtpInput(
        value = form.code,
        modifier = Modifier.focusRequester(codeFocus),
        onValueChange = form::editCode,
        length = CODE_LENGTH,
        error = form.codeError,
        enabled = idle,
        onComplete = form::verify,
    )
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BGButton("Back", form::back, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md, enabled = idle)
        BGButton(
            if (secondsLeft > 0) "Resend code in ${secondsLeft}s" else "Resend code",
            form::resend,
            variant = BGButtonVariant.Ghost,
            size = BGButtonSize.Md,
            loading = busy == Busy.Resend,
            enabled = secondsLeft == 0 && (idle || busy == Busy.Resend),
        )
    }
    if (busy == Busy.Verify) {
        Text(
            "Checking your code…",
            style = type(15.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun NameStep(auth: AuthGateway, initialFirst: String, initialLast: String) {
    var firstName by rememberSaveable { mutableStateOf(initialFirst) }
    var lastName by rememberSaveable { mutableStateOf(initialLast) }
    var saving by remember { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val save = save@{
        if (saving) return@save
        if (firstName.isBlank() || lastName.isBlank()) {
            problem = NAME_REQUIRED
            return@save
        }
        saving = true
        problem = null
        scope.launch {
            try {
                auth.saveName(firstName.trim(), lastName.trim())
            } catch (failure: AuthFailure) {
                problem = failure.detail.ifEmpty { NAME_FAILED }
            } finally {
                saving = false
            }
        }
        Unit
    }
    Lead("Your name shows on your booking request.")
    problem?.let { BGBanner(tone = BGBannerTone.Error, message = it) }
    BGTextField(
        value = firstName,
        onValueChange = { firstName = it },
        label = "First name",
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
    BGTextField(
        value = lastName,
        onValueChange = { lastName = it },
        label = "Last name",
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { save() }),
    )
    BGButton("Continue", { save() }, fullWidth = true, loading = saving)
}

@Composable
private fun Lead(text: String) {
    Text(text, style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp))
}
