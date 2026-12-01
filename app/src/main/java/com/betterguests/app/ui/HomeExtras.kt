package com.betterguests.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.R
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGRadius

private const val TRUST_CARD_SHARE = 0.86f

private data class TrustCard(
    @param:DrawableRes val art: Int,
    val title: String,
    val guide: Guide,
    val action: String,
)

private val trustCards = listOf(
    TrustCard(R.drawable.trust_verified_shield, "One ID check, good for a year", Guide.Verification, "ID verification"),
    TrustCard(R.drawable.trust_cash_stack, "Cash back at checkout", Guide.Cashback, "How cashback works"),
    TrustCard(R.drawable.trust_scales, "Photo review", Guide.Disputes, "How photo review works"),
)

@Composable
fun TrustRow(onGuide: (Guide) -> Unit) {
    val cardWidth = (LocalConfiguration.current.screenWidthDp * TRUST_CARD_SHARE).dp.coerceAtMost(420.dp)
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .height(IntrinsicSize.Max)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        trustCards.forEach { card ->
            Row(
                Modifier
                    .width(cardWidth)
                    .fillMaxHeight()
                    .liftedCard(RoundedCornerShape(BGRadius.card))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        card.title,
                        style = type(17.sp, weight = FontWeight.SemiBold, lineHeight = 22.sp),
                        modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
                    )
                    BGButton(
                        card.action,
                        { onGuide(card.guide) },
                        variant = BGButtonVariant.Secondary,
                        size = BGButtonSize.Sm,
                    )
                }
                Image(painterResource(card.art), contentDescription = null, modifier = Modifier.size(64.dp))
            }
        }
    }
}
