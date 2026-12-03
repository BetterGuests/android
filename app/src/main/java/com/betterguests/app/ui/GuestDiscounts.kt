package com.betterguests.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.betterguests.app.data.discountLabel

val LocalGuestDiscounts = compositionLocalOf<Map<String, Int>> { emptyMap() }

@Composable
fun guestDiscountLabel(listingId: String): String? = discountLabel(LocalGuestDiscounts.current[listingId])
