package com.betterguests.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import kotlin.math.roundToInt

private const val MENU_MS = 180
private const val REACTIONS_MS = 200
private val menuEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val reactions = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")
private val menuShape = RoundedCornerShape(16.dp)

@Composable
fun MessageRemovalLayer(removal: MessageRemoval, origin: Offset, onNotice: (String) -> Unit) {
    removal.Sand(origin)
    removal.menu?.let { target -> MessageActions(removal, target, origin, onNotice) }
}

@Composable
private fun MessageActions(
    removal: MessageRemoval,
    target: MenuTarget,
    origin: Offset,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val still = rememberStillMotion()
    var screen by remember { mutableStateOf(IntSize.Zero) }
    var reactionsSize by remember(target.message.id) { mutableStateOf(IntSize.Zero) }
    var actionsSize by remember(target.message.id) { mutableStateOf(IntSize.Zero) }
    val reactionsIn = remember(target.message.id) { Animatable(if (still) 1f else 0f) }
    val actionsIn = remember(target.message.id) { Animatable(if (still) 1f else 0f) }
    val close = { removal.menu = null }
    BackHandler(onBack = close)
    LaunchedEffect(target.message.id) { reactionsIn.animateTo(1f, tween(REACTIONS_MS, easing = menuEasing)) }
    LaunchedEffect(target.message.id) { actionsIn.animateTo(1f, tween(MENU_MS, easing = menuEasing)) }

    val edge = with(density) { 12.dp.toPx() }
    val gap = with(density) { 8.dp.toPx() }
    val anchor = target.bounds.translate(-origin)
    val reactionsGap = reactionsSize.height + gap
    val fitsAbove = anchor.top - reactionsGap >= edge
    var reactionsTop = if (fitsAbove) anchor.top - reactionsGap else anchor.bottom + gap
    var actionsTop = if (fitsAbove) anchor.bottom + gap else reactionsTop + reactionsGap
    if (actionsTop + actionsSize.height > screen.height - edge) {
        actionsTop = maxOf(edge, anchor.top - gap - actionsSize.height)
        reactionsTop = maxOf(edge, actionsTop - reactionsGap)
    }
    fun alongside(width: Int): Float {
        val preferred = if (target.mine) anchor.right - width else anchor.left
        return preferred.coerceAtMost(screen.width - width - edge).coerceAtLeast(edge)
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { screen = it }
            .pointerInput(Unit) { detectTapGestures { removal.menu = null } },
    ) {
        val widest = with(density) { (screen.width - edge * 2).coerceAtLeast(0f).toDp() }
        Row(
            Modifier
                .placedAt { IntOffset(alongside(reactionsSize.width).roundToInt(), reactionsTop.roundToInt()) }
                .onSizeChanged { reactionsSize = it }
                .graphicsLayer {
                    val shown = reactionsIn.value
                    alpha = shown
                    scaleX = 0.94f + 0.06f * shown
                    scaleY = scaleX
                    translationY = (1 - shown) * 6.dp.toPx()
                    transformOrigin = TransformOrigin(if (target.mine) 1f else 0f, 0f)
                }
                .shadow(14.dp, CircleShape)
                .background(BG.colors.card, CircleShape)
                .widthIn(max = widest)
                .clip(CircleShape)
                .horizontalScroll(rememberScrollState())
                .padding(4.dp)
                .semantics { contentDescription = "React" },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            reactions.forEach { emoji ->
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            close()
                            onNotice("Reactions aren't in the app yet.")
                        }
                        .alpha(0.45f)
                        .semantics { contentDescription = "React with $emoji, not in the app yet" },
                    Alignment.Center,
                ) {
                    Text(emoji, style = type(22.sp))
                }
            }
        }
        Column(
            Modifier
                .placedAt { IntOffset(alongside(actionsSize.width).roundToInt(), actionsTop.roundToInt()) }
                .onSizeChanged { actionsSize = it }
                .graphicsLayer {
                    val shown = actionsIn.value
                    alpha = shown
                    scaleX = 0.94f + 0.06f * shown
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(if (target.mine) 1f else 0f, 0f)
                }
                .shadow(14.dp, menuShape)
                .background(BG.colors.card, menuShape)
                .padding(6.dp)
                .width(IntrinsicSize.Max)
                .widthIn(min = 200.dp),
        ) {
            MenuItem(BGGlyph.Chat, "Reply", muted = true) {
                close()
                onNotice("Replying isn't in the app yet.")
            }
            MenuItem(BGGlyph.Copy, "Copy text") {
                close()
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Message", target.message.body))
                onNotice("Copied")
            }
            if (target.mine) {
                MenuItem(BGGlyph.Trash, "Delete", color = BG.colors.error) {
                    close()
                    removal.controller?.delete(target)
                }
            }
        }
    }
}

private fun Modifier.placedAt(position: () -> IntOffset): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) { placeable.place(position()) }
}

@Composable
internal fun MenuItem(
    glyph: BGGlyph,
    label: String,
    color: androidx.compose.ui.graphics.Color = BG.colors.ink,
    muted: Boolean = false,
    enabled: Boolean = true,
    hint: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (muted || !enabled) 0.45f else 1f)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BGIcon(glyph, size = 18.dp, color = color)
        Column {
            Text(label, style = type(15.sp, color))
            if (hint != null) Text(hint, style = type(12.sp, BG.colors.ink2))
        }
    }
}

@Composable
internal fun ConfirmRemoval(
    title: String,
    message: String,
    busy: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(onDismissRequest = { if (!busy) onCancel() }) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(BG.colors.card, RoundedCornerShape(28.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                title,
                style = type(24.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.03).em),
                modifier = Modifier.semantics { heading() },
            )
            Text(message, style = type(15.sp, BG.colors.ink2))
            BGErrorToast(error)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                BGButton("Cancel", onCancel, variant = BGButtonVariant.Deny, size = BGButtonSize.Md, enabled = !busy)
                BGButton(
                    if (busy) "Deleting…" else "Delete",
                    onConfirm,
                    variant = BGButtonVariant.DangerSoft,
                    size = BGButtonSize.Md,
                    enabled = !busy,
                )
            }
        }
    }
}
