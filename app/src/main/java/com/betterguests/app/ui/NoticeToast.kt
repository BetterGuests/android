package com.betterguests.app.ui

import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import kotlinx.coroutines.delay

private const val NOTICE_VISIBLE_MS = 6_000L
private val noticeClearance = 96.dp
private val noticeImage = 40.dp
private val noticeMaxWidth = 360.dp
private val noticeImageShape = RoundedCornerShape(10.dp)

data class Notice(
    val message: String,
    val imageUrl: String? = null,
    val checked: Boolean = false,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

@Stable
class NoticeState {
    var shown by mutableStateOf<Notice?>(null)
        private set

    fun show(notice: Notice) {
        shown = notice
    }

    fun dismiss() {
        shown = null
    }
}

@Composable
fun NoticeToast(state: NoticeState) {
    val notice = state.shown ?: return
    LaunchedEffect(notice) {
        delay(NOTICE_VISIBLE_MS)
        if (state.shown === notice) state.dismiss()
    }
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PinAboveTabBar()
        val shape = RoundedCornerShape(BGRadius.card)
        Box(Modifier.padding(16.dp)) {
            Row(
                Modifier
                    .widthIn(max = noticeMaxWidth)
                    .shadow(12.dp, shape)
                    .background(BG.colors.card, shape)
                    .border(1.dp, BG.colors.hairline, shape)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (notice.imageUrl != null) {
                    RemotePhoto(notice.imageUrl, Modifier.size(noticeImage).clip(noticeImageShape))
                }
                if (notice.checked) BGIcon(BGGlyph.Check, size = 18.dp, color = BG.colors.verifiedInk)
                Text(
                    notice.message,
                    style = type(14.sp, weight = FontWeight.Medium, lineHeight = 20.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (notice.actionLabel != null) {
                    Text(
                        notice.actionLabel,
                        style = type(14.sp, weight = FontWeight.SemiBold).copy(textDecoration = TextDecoration.Underline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(BGRadius.chip))
                            .clickable(role = Role.Button) {
                                state.dismiss()
                                notice.onAction?.invoke()
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PinAboveTabBar() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val clearance = with(LocalDensity.current) { noticeClearance.roundToPx() }
    SideEffect {
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        )
        window.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        window.setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
        window.attributes = window.attributes.apply { y = clearance }
    }
}
