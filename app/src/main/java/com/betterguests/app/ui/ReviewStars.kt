package com.betterguests.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon

private const val STAR_COUNT = 5

@Composable
fun ReviewStars(rating: Int) {
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "$rating out of $STAR_COUNT stars" },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(STAR_COUNT) { position ->
            if (position < rating) {
                BGIcon(BGGlyph.Star, size = 14.dp)
            } else {
                PathIcon(ListingPaths.STAR, size = 14.dp, color = BG.colors.ink3)
            }
        }
    }
}
