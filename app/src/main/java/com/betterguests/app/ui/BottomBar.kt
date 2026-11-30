package com.betterguests.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGMotion

enum class Tab(val route: String, val label: String, val glyph: BGGlyph) {
    Explore("explore", "Explore", BGGlyph.Search),
    Trips("trips", "Trips", BGGlyph.Calendar),
    Messages("messages", "Messages", BGGlyph.Chat),
    Hosting("hosting", "Hosting", BGGlyph.House),
    Profile("profile", "Profile", BGGlyph.Profile),
    ;

    companion object {
        fun barFor(hosting: Boolean): List<Tab> = entries.filter { hosting || it != Hosting }
    }
}

private const val SLIDE_MS = 260

@Composable
fun BottomBar(tabs: List<Tab>, selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val outer = RoundedCornerShape(18.dp)
    val inner = RoundedCornerShape(16.dp)

    Box(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .shadow(12.dp, outer)
                .background(BG.colors.card, outer)
                .border(1.dp, BG.colors.hairline, outer)
                .padding(2.dp),
        ) {
            val tabWidth = maxWidth / tabs.size
            val offset by animateDpAsState(
                tabWidth * tabs.indexOf(selected).coerceAtLeast(0),
                tween(SLIDE_MS, easing = BGMotion.cardEasing),
                label = "tabPill",
            )
            Box(Modifier.offset(x = offset).width(tabWidth).height(52.dp).background(BG.colors.primary, inner))
            Row {
                tabs.forEach { tab ->
                    val active = tab == selected
                    val color = if (active) BG.colors.onPrimary else BG.colors.ink
                    Column(
                        Modifier
                            .width(tabWidth)
                            .height(52.dp)
                            .selectable(
                                selected = active,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(tab) },
                            ),
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BGIcon(tab.glyph, color = color)
                        Text(
                            tab.label,
                            style = type(13.sp, color, FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
