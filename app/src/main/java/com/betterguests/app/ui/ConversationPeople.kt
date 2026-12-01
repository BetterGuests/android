package com.betterguests.app.ui

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.betterguests.app.data.Conversation
import com.betterguests.ui.BG
import com.betterguests.ui.bgAvatarTone

private val spring = CubicBezierEasing(0.34f, 1.4f, 0.64f, 1f)
private val ease = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

private const val MOVE_MS = 420
private const val GROW_MS = 320
private const val TAG_FADE_MS = 200
private const val TAG_POP_MS = 260
private const val TAG_DELAY_MS = 120

@Composable
fun ConversationPeople(
    conversation: Conversation,
    cover: String?,
    open: Boolean,
    onToggle: () -> Unit,
    onStay: () -> Unit,
    onPerson: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val still = remember(open) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val personLabel = if (conversation.isHost) "Guest" else "Host"
    val stayLabel = if (conversation.isHost && conversation.stay != null) "Trip" else "Stay"

    @Composable
    fun slide(target: Dp) = animateDpAsState(target, if (still) snap() else tween(MOVE_MS, easing = spring), label = "peopleMove")

    @Composable
    fun grow(target: Dp) = animateDpAsState(target, if (still) snap() else tween(GROW_MS, easing = ease), label = "peopleSize")

    val tagAlpha by animateFloatAsState(
        if (open) 1f else 0f,
        if (still) snap() else tween(TAG_FADE_MS, if (open) TAG_DELAY_MS else 0, ease),
        label = "tagAlpha",
    )
    val tagPop by animateFloatAsState(
        if (open) 1f else 0f,
        if (still) snap() else tween(TAG_POP_MS, if (open) TAG_DELAY_MS else 0, spring),
        label = "tagPop",
    )
    val staySize by grow(if (open) 44.dp else 40.dp)
    val personSize by grow(if (open) 44.dp else 26.dp)
    val stayShift by slide(if (open) (-34).dp else 0.dp)
    val personShiftX by slide(if (open) 30.dp else 0.dp)
    val personShiftY by slide(if (open) (-4).dp else 0.dp)

    if (cover == null) {
        Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onPerson),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PersonFace(conversation, 44.dp)
                Name(conversation.counterpartyName, Modifier.padding(top = 4.dp))
            }
            Title(
                conversation.listingTitle,
                Modifier.clickable(role = Role.Button, onClick = onStay).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        return
    }

    Column(
        modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !open,
                role = Role.Button,
                onClickLabel = "Show ${personLabel.lowercase()} and ${stayLabel.lowercase()} for ${conversation.counterpartyName}",
                onClick = onToggle,
            )
            .semantics { stateDescription = if (open) "Expanded" else "Collapsed" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(52.dp)) {
            val left = Alignment.TopCenter
            Box(
                Modifier
                    .align(left)
                    .zIndex(1f)
                    .offset(x = staySize / 2 - 22.dp + stayShift)
                    .requiredSize(staySize),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val shape = RoundedCornerShape(12.dp)
                RemotePhoto(
                    cover,
                    Modifier
                        .size(staySize)
                        .clip(shape)
                        .openable(open, "Open $stayLabel", onStay),
                    conversation.listingTitle,
                )
                Tag(stayLabel, tagAlpha, tagPop)
            }
            Box(
                Modifier
                    .align(left)
                    .zIndex(2f)
                    .offset(
                        x = 28.dp - personSize / 2 + personShiftX,
                        y = 48.dp - personSize + personShiftY,
                    )
                    .requiredSize(personSize),
                contentAlignment = Alignment.BottomCenter,
            ) {
                PersonFace(
                    conversation,
                    personSize,
                    Modifier
                        .border(2.dp, BG.colors.ground, CircleShape)
                        .openable(open, "Open $personLabel", onPerson),
                )
                Tag(personLabel, tagAlpha, tagPop)
            }
        }
        Name(conversation.counterpartyName, Modifier.padding(top = 4.dp))
        Title(conversation.listingTitle)
    }
}

private fun Modifier.openable(open: Boolean, label: String, onClick: () -> Unit): Modifier =
    if (open) clickable(role = Role.Button, onClickLabel = label, onClick = onClick) else this

@Composable
private fun PersonFace(conversation: Conversation, size: Dp, modifier: Modifier = Modifier) {
    val url = conversation.counterpartyAvatarUrl
    Box(
        Modifier.size(size).clip(CircleShape).background(bgAvatarTone(conversation.counterpartyName)).then(modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            RemotePhoto(url, Modifier.size(size).clip(CircleShape))
        } else {
            Text(
                conversation.counterpartyName.trim().take(1).uppercase(),
                style = type((size.value * 0.45f).sp, androidx.compose.ui.graphics.Color.White, FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun Tag(label: String, alpha: Float, pop: Float) {
    Text(
        label,
        style = type(10.sp, BG.colors.ground, FontWeight.SemiBold).copy(letterSpacing = 0.02.em),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .offset(y = 6.dp)
            .graphicsLayer {
                this.alpha = alpha
                translationY = (1f - pop) * 4.dp.toPx()
                scaleX = 0.9f + 0.1f * pop
                scaleY = 0.9f + 0.1f * pop
            }
            .background(BG.colors.ink, CircleShape)
            .padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

@Composable
private fun Name(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = type(18.sp, weight = FontWeight.SemiBold).copy(letterSpacing = (-0.02).em),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = type(13.sp, BG.colors.ink2),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
