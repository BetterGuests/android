package com.betterguests.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGMotion
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass

enum class Tab(val route: String, val label: String, val glyph: BGGlyph) {
    Explore("explore", "Explore", BGGlyph.Search),
    Hosting("hosting", "Hosting", BGGlyph.House),
    Trips("trips", "Trips", BGGlyph.Calendar),
    Messages("messages", "Messages", BGGlyph.Chat),
    Profile("profile", "Profile", BGGlyph.Profile),
    ;

    companion object {
        fun barFor(hosting: Boolean): List<Tab> = entries.filter { hosting || it != Hosting }
    }
}

private const val SLIDE_MS = 260
private const val GLASS_TINT_ALPHA = 0.55f

@Composable
private fun TabPhoto(url: String, ring: Color) {
    Box(
        Modifier.size(33.dp).border(1.5.dp, ring, CircleShape).padding(3.5.dp),
    ) {
        RemotePhoto(url, Modifier.fillMaxSize().clip(CircleShape))
    }
}

@Composable
fun BottomBar(
    tabs: List<Tab>,
    selected: Tab,
    onSelect: (Tab) -> Unit,
    backdrop: HazeState,
    modifier: Modifier = Modifier,
    photoUrl: String? = null,
) {
    val outer = RoundedCornerShape(28.dp)
    val inner = RoundedCornerShape(26.dp)

    val tint = BG.colors.card.copy(alpha = GLASS_TINT_ALPHA)
    val glass = GlassStyle {
        tint(tint)
        shape(outer)
    }

    Box(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .shadow(12.dp, outer)
                .clip(outer)
                .hazeGlass(input = HazeInput.Sources(backdrop), style = glass)
                .border(1.dp, Brush.verticalGradient(listOf(BG.colors.glassEdge, BG.colors.hairline)), outer)
                .padding(2.dp),
        ) {
            val tabWidth = maxWidth / tabs.size
            val density = LocalDensity.current
            val tabWidthPx = with(density) { tabWidth.toPx() }
            var dragX by remember { mutableStateOf<Float?>(null) }
            val currentTabs by rememberUpdatedState(tabs)
            val select by rememberUpdatedState(onSelect)
            val hovered = dragX?.let { tabs[(it / tabWidthPx).toInt().coerceIn(0, tabs.lastIndex)] }
            val shown = hovered ?: selected
            val dragged = dragX?.let { x ->
                with(density) { x.toDp() - tabWidth / 2 }.coerceIn(0.dp, tabWidth * tabs.lastIndex)
            }
            val offset by animateDpAsState(
                dragged ?: (tabWidth * tabs.indexOf(selected).coerceAtLeast(0)),
                tween(if (dragged == null) SLIDE_MS else 0, easing = BGMotion.cardEasing),
                label = "tabPill",
            )
            Box(Modifier.offset(x = offset).width(tabWidth).height(52.dp).background(BG.colors.primary, inner))
            Row(
                Modifier.pointerInput(tabWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragX = it.x },
                        onDragEnd = {
                            dragX?.let { x ->
                                select(currentTabs[(x / tabWidthPx).toInt().coerceIn(0, currentTabs.lastIndex)])
                            }
                            dragX = null
                        },
                        onDragCancel = { dragX = null },
                        onHorizontalDrag = { change, _ -> dragX = change.position.x },
                    )
                },
            ) {
                tabs.forEach { tab ->
                    val active = tab == selected
                    val color = if (tab == shown) BG.colors.onPrimary else BG.colors.ink
                    Box(
                        Modifier
                            .width(tabWidth)
                            .height(52.dp)
                            .selectable(
                                selected = active,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(tab) },
                            )
                            .semantics { contentDescription = tab.label },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (tab == Tab.Profile && photoUrl != null) {
                            TabPhoto(photoUrl, ring = if (tab == shown) color else Color.Transparent)
                        } else {
                            BGIcon(tab.glyph, color = color)
                        }
                    }
                }
            }
        }
    }
}
