package com.betterguests.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.betterguests.app.R
import com.betterguests.app.data.CELEBRATION_FRAMES
import com.betterguests.app.data.CashBackNews
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.pickCelebration
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCelebration
import com.betterguests.ui.BGCelebrationLayer
import com.betterguests.ui.BGCelebrationRequest
import com.betterguests.ui.BGRadius
import com.betterguests.ui.rememberBGCelebrationState
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

private const val FIREWORK_SHELLS = 7
private const val BILLS = 70
private const val COINS = 36
private const val RAIN_DELAY_MS = 1_400L

class CelebrationViewModel(private val member: MemberSource) : ViewModel() {
    private val mutableNews = MutableStateFlow<CashBackNews?>(null)
    val news: StateFlow<CashBackNews?> = mutableNews
    private val shown = mutableSetOf<String>()

    fun check() {
        viewModelScope.launch {
            val items = try {
                member.notifications()
            } catch (_: IOException) {
                return@launch
            }
            if (mutableNews.value != null) return@launch
            val next = pickCelebration(items, shown) ?: return@launch
            shown += next.notificationId
            mutableNews.value = next
        }
    }

    fun close() {
        val done = mutableNews.value ?: return
        mutableNews.value = null
        viewModelScope.launch {
            try {
                member.markNotificationRead(done.notificationId)
            } catch (_: IOException) {
                return@launch
            }
            check()
        }
    }
}

@Composable
fun CashBackCelebration(model: CelebrationViewModel, member: MemberSource, onReadReview: () -> Unit) {
    val news by model.news.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model, member, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.check()
            member.realtime.frames().filter { it.type in CELEBRATION_FRAMES }.collect { model.check() }
        }
    }
    val current = news ?: return
    Dialog(model::close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val celebration = rememberBGCelebrationState()
        LaunchedEffect(current.notificationId) {
            celebration.play(BGCelebrationRequest(BGCelebration.Fireworks, shells = FIREWORK_SHELLS))
            delay(RAIN_DELAY_MS)
            celebration.play(BGCelebrationRequest(BGCelebration.MoneyRain, bills = BILLS, coins = COINS))
        }
        Box(Modifier.fillMaxSize().background(Color(0x731F1B16)), contentAlignment = Alignment.BottomCenter) {
            CelebrationCard(current, model::close) {
                model.close()
                onReadReview()
            }
            BGCelebrationLayer(celebration)
        }
    }
}

@Composable
private fun CelebrationCard(news: CashBackNews, onClose: () -> Unit, onReadReview: () -> Unit) {
    val shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet)
    Column(
        Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .background(BG.colors.card, shape)
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 24.dp)
            .semantics { paneTitle = "Cash back" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(112.dp).background(BG.colors.sunken, CircleShape), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.trust_cash_stack), null, Modifier.size(80.dp))
        }
        Text(
            buildAnnotatedString {
                if (news.amount.isEmpty()) {
                    append("Cash")
                } else {
                    withStyle(SpanStyle(color = BG.colors.verifiedInk)) { append("+${news.amount}") }
                }
                append(" back.")
            },
            style = type(40.sp, weight = FontWeight.Medium)
                .copy(letterSpacing = (-0.05).em, textAlign = TextAlign.Center),
            modifier = Modifier.semantics { heading() },
        )
        Text("Arrives in 5–10 days.", style = type(15.sp, BG.colors.ink2))
        BGButton("Done", onClose, Modifier.padding(top = 8.dp), fullWidth = true)
        if (news.hostReviewed) {
            BGButton("Read your review", onReadReview, variant = BGButtonVariant.Ghost, size = BGButtonSize.Sm)
        }
    }
}
