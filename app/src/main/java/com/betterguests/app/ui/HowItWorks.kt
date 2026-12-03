package com.betterguests.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.betterguests.app.R
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGRadius
import com.betterguests.ui.bgNewsreader
import kotlinx.coroutines.launch

data class GuideStep(@param:DrawableRes val art: Int, val title: String, val body: String)

enum class Guide(val title: String, val steps: List<GuideStep>) {
    Verification(
        "ID verification",
        listOf(
            GuideStep(
                R.drawable.trust_verified_shield,
                "Photograph your ID.",
                "License, state ID or passport. New Hampshire and Rhode Island residents use a passport.",
            ),
            GuideStep(
                R.drawable.trust_verified_shield,
                "Our team reviews it.",
                "Photos are deleted after the decision.",
            ),
            GuideStep(
                R.drawable.trust_verified_shield,
                "Hosts never see your ID.",
                "Hosts see only that it was reviewed. We ask again after a year.",
            ),
        ),
    ),
}

@Composable
fun GuideSheet(guide: Guide, onClose: () -> Unit) {
    val pager = rememberPagerState { guide.steps.size }
    val scope = rememberCoroutineScope()
    ListingSheet(guide.title, onClose, scrolls = false) { dismiss ->
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), pageSpacing = 20.dp) { index ->
            val step = guide.steps[index]
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(BG.colors.sand, RoundedCornerShape(BGRadius.photo))
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(step.art), contentDescription = null, modifier = Modifier.size(160.dp))
                }
                Text(
                    "Step ${index + 1} of ${guide.steps.size}",
                    style = type(13.sp, BG.colors.ink2, FontWeight.Medium),
                )
                Text(
                    step.title,
                    style = type(30.sp, lineHeight = 33.sp)
                        .copy(fontFamily = bgNewsreader(30f), letterSpacing = (-0.03).em),
                )
                Text(step.body, style = type(16.sp, BG.colors.ink2, lineHeight = 24.sp))
            }
        }
        Row(
            Modifier.fillMaxWidth().semantics {
                contentDescription = "Step ${pager.currentPage + 1} of ${guide.steps.size}"
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            guide.steps.indices.forEach {
                val tone = if (it == pager.currentPage) BG.colors.ink else BG.colors.clear
                Box(Modifier.size(8.dp).background(tone, CircleShape))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (pager.currentPage > 0) {
                BGButton(
                    "Back",
                    { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                    variant = BGButtonVariant.Ghost,
                    size = BGButtonSize.Md,
                )
            }
            Spacer(Modifier.weight(1f))
            val last = pager.currentPage == guide.steps.lastIndex
            BGButton(
                if (last) "Got it" else "Next",
                { if (last) dismiss() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                variant = BGButtonVariant.Leather,
                size = BGButtonSize.Md,
            )
        }
    }
}
