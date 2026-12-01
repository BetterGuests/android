package com.betterguests.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.betterguests.app.R
import com.betterguests.app.data.CashBackGroup
import com.betterguests.app.data.MoneyBackOffer
import com.betterguests.app.data.formatCents
import com.betterguests.app.data.formatMoney
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius

private const val BUNDLE_AMOUNT = 50.0
private const val TASKS_PER_ROW = 3

private val choreArt = mapOf(
    "Run the dishwasher" to R.drawable.task_dishwasher,
    "Empty the fridge" to R.drawable.task_fridge,
    "Wipe the counters" to R.drawable.task_wipe_counters,
    "Strip the beds" to R.drawable.task_strip_bed,
    "Towels in the hamper" to R.drawable.task_towel_hamper,
    "Take out the trash" to R.drawable.task_take_out_trash,
    "Lights off, thermostat 72°" to R.drawable.task_thermostat,
)

private data class RoomTask(val label: String, @param:DrawableRes val art: Int)

private data class Room(val key: String, val name: String, val amount: Double, val tasks: List<RoomTask>)

private val previewRooms = listOf(
    Room(
        "kitchen", "Kitchen", BUNDLE_AMOUNT,
        listOf(RoomTask("Dishwasher", R.drawable.task_dishwasher), RoomTask("Counters", R.drawable.task_wipe_counters)),
    ),
    Room(
        "beds_towels", "Beds and towels", BUNDLE_AMOUNT,
        listOf(RoomTask("Strip beds", R.drawable.task_strip_bed), RoomTask("Laundry", R.drawable.task_washing_machine)),
    ),
    Room(
        "lock_up", "Lock-up", BUNDLE_AMOUNT,
        listOf(
            RoomTask("Trash", R.drawable.task_take_out_trash),
            RoomTask("Lights off", R.drawable.task_light_switch),
            RoomTask("Unplug", R.drawable.task_unplug),
        ),
    ),
)

val previewOfferedCents: Long = previewRooms.sumOf { Math.round(it.amount * 100) }

private fun fallbackArt(key: String): Int = when (key) {
    "beds_towels" -> R.drawable.task_strip_bed
    "lock_up" -> R.drawable.task_take_out_trash
    else -> R.drawable.task_kitchen
}

private fun roomsFor(groups: List<CashBackGroup>?): List<Room> = groups?.map { group ->
    Room(
        group.key,
        group.label,
        group.amount,
        group.chores.map { RoomTask(it, choreArt[it] ?: fallbackArt(group.key)) },
    )
} ?: previewRooms

@Composable
fun MoneyBackCard(groups: List<CashBackGroup>?, offer: MoneyBackOffer, cleaningFee: Double) {
    var explains by remember { mutableStateOf(false) }
    val rooms = roomsFor(groups)
    val total = formatCents(offer.limitCents)
    val money = BG.colors.verifiedInk
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            buildAnnotatedString {
                append(if (cleaningFee > 0) "Get your " else "Earn up to ")
                withStyle(SpanStyle(color = money, fontWeight = FontWeight.SemiBold)) { append(total) }
                append(if (cleaningFee > 0) " cleaning fee back" else " back")
            },
            style = type(22.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.03).em),
        )
        ListingNote(
            if (cleaningFee > 0) {
                "Included in your price. Each chore photo refunds its share. " +
                    "Your host keeps the share for missing or rejected photos."
            } else {
                "Optional. Each finished bundle goes back to your card, up to 25% of what you pay."
            },
        )
        if (offer.capNote.isNotEmpty() && cleaningFee <= 0) ListingNote(offer.capNote)
        rooms.forEach { room ->
            RoomTitle(room, showsAmount = false)
            room.tasks.forEach { task ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(BG.colors.sunken, RoundedCornerShape(BGRadius.input))
                        .padding(16.dp)
                        .semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(painterResource(task.art), contentDescription = null, modifier = Modifier.size(56.dp))
                    Text(task.label, style = type(15.sp), modifier = Modifier.weight(1f))
                }
            }
        }
        BGButton(
            "Show more",
            { explains = true },
            variant = BGButtonVariant.Secondary,
            size = BGButtonSize.Md,
            fullWidth = true,
        )
    }
    if (explains) {
        ListingSheet("How money back works", { explains = false }) {
            ListingNote(
                if (cleaningFee > 0) {
                    "Each chore photo refunds its share of your cleaning fee. " +
                        "Your host has 72 hours after checkout to reject a photo."
                } else {
                    "Optional. Photograph every task in a bundle to get its amount back. " +
                        "Your host has 72 hours after checkout to reject a photo."
                },
            )
            rooms.forEach { room ->
                RoomTitle(room, showsAmount = true)
                room.tasks.chunked(TASKS_PER_ROW).forEach { row ->
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { TaskTile(it, Modifier.weight(1f).fillMaxHeight()) }
                        repeat(TASKS_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomTitle(room: Room, showsAmount: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoomIcon(room.key)
        Text(room.name, style = type(17.sp, weight = FontWeight.Medium), modifier = Modifier.weight(1f))
        if (showsAmount) {
            Text("+${formatMoney(room.amount)}", style = type(17.sp, BG.colors.verifiedInk, FontWeight.SemiBold))
        }
    }
}

@Composable
private fun RoomIcon(key: String) {
    when (key) {
        "beds_towels" -> BGIcon(BGGlyph.Bed)
        "lock_up" -> PathIcon(ListingPaths.KEY)
        else -> AmenityIcon("dishes", 20.dp)
    }
}

@Composable
private fun TaskTile(task: RoomTask, modifier: Modifier) {
    Column(
        modifier
            .background(BG.colors.sunken, RoundedCornerShape(BGRadius.input))
            .padding(horizontal = 8.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(painterResource(task.art), contentDescription = null, modifier = Modifier.size(72.dp))
        Text(task.label, style = type(13.sp, weight = FontWeight.Medium).copy(textAlign = TextAlign.Center))
    }
}
