package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.PhotoDeskState
import com.betterguests.app.data.QueuedPhoto
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGRadius

private const val FRAME_RATIO = 3f / 4f
private const val FRAME_HEIGHT_SHARE = 0.375f
private const val OUTLINE_INSET_SHARE = 0.08f
private const val OUTLINE_ALPHA = 0.75f
private const val BUSY_ALPHA = 0.7f

private data class Tip(val outlineKey: String, val title: String)

private val tips = listOf(
    Tip("run_dishwasher", "Match the outline"),
    Tip("empty_fridge", "Turn the lights on"),
    Tip("lights_thermostat", "One photo each"),
)

@Composable
fun PhotoCoach(onOpen: () -> Unit) {
    FlowPage({ FlowDock("Open the camera", onOpen) }) {
        FlowTitle("Photo tips")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tips.forEach { tip ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .restingPanel(flowCardShape)
                        .padding(12.dp)
                        .semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TaskGhost(
                        tip.outlineKey,
                        Modifier
                            .size(width = 72.dp, height = 96.dp)
                            .background(BG.colors.sand, RoundedCornerShape(BGRadius.chip))
                            .padding(6.dp),
                    )
                    Text(tip.title, style = type(17.sp, weight = FontWeight.SemiBold))
                }
            }
        }
    }
}

@Composable
fun PhotoStep(
    queued: QueuedPhoto,
    index: Int,
    total: Int,
    desk: PhotoDeskState,
    source: PhotoSource,
    onUse: () -> Unit,
    onRetake: () -> Unit,
    onSkip: () -> Unit,
) {
    val chore = queued.chore
    val draft = desk.draftFor(chore.key)
    FlowPage({}) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(
                queued.bundle.label,
                style = type(15.sp, weight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f),
            )
            Text("${index + 1} of $total", style = type(13.sp, BG.colors.ink3))
        }
        val screenHeight = LocalConfiguration.current.screenHeightDp.dp
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .width(min(screenHeight * FRAME_HEIGHT_SHARE, 440.dp))
                    .aspectRatio(FRAME_RATIO)
                    .alpha(if (desk.sending) BUSY_ALPHA else 1f)
                    .clip(RoundedCornerShape(BGRadius.photo))
                    .background(BG.colors.sand),
                contentAlignment = Alignment.Center,
            ) {
                if (draft != null) {
                    RemotePhoto(draft.path, Modifier.fillMaxSize(), "Your photo for ${chore.label.lowercase()}")
                } else {
                    val inset = min(screenHeight * FRAME_HEIGHT_SHARE, 440.dp) * OUTLINE_INSET_SHARE
                    TaskGhost(
                        chore.key,
                        Modifier.fillMaxSize().padding(inset).alpha(OUTLINE_ALPHA).clearAndSetSemantics {},
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                chore.label,
                style = type(24.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.03).em),
                modifier = Modifier.semantics { heading() },
            )
            if (chore.hint.isNotEmpty()) Text(chore.hint, style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp))
        }
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (draft != null) {
                FlowDock("Use this photo", onUse, desk.sending)
                FlowQuiet("Retake", onRetake, enabled = !desk.busy)
            } else {
                FlowDock("Open camera", { source.camera(chore.key) }, desk.preparing)
                FlowQuiet("Skip this one", onSkip, enabled = !desk.busy)
            }
        }
    }
}

@Composable
fun Cheer(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = type(14.sp, BG.colors.verifiedInk, FontWeight.SemiBold),
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 8.dp)
            .background(BG.colors.verifiedBg, CircleShape)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}
