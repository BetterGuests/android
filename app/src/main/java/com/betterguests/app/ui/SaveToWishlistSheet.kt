package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.data.Wishlist
import com.betterguests.app.data.WishlistStore
import com.betterguests.app.data.wishlistCover
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon

const val VIEW_WISHLIST_LABEL = "View wishlist"
private const val SAVED_HERE = "Saved here, tap to remove"
private const val TAP_TO_SAVE = "Tap to save here"
private const val SHEET_BODY_MAX_DP = 520

fun savedCountLabel(count: Int): String = "$count saved"

@Composable
fun SaveToWishlistSheet(
    store: WishlistStore,
    target: SaveTarget,
    photos: Map<String, String?>,
    notices: NoticeState,
    onViewWishlists: () -> Unit,
    onClose: () -> Unit,
) {
    val state by store.state.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }

    fun finish(listName: String, dismiss: () -> Unit) {
        notices.show(
            Notice(
                "Saved to $listName",
                target.imageUrl,
                checked = true,
                actionLabel = VIEW_WISHLIST_LABEL,
                onAction = onViewWishlists,
            ),
        )
        dismiss()
    }

    WishlistSheet(
        title = if (creating) "Create wishlist" else "Save to wishlist",
        onClose = onClose,
        onBack = if (creating) ({ creating = false }) else null,
    ) { dismiss ->
        if (creating) {
            val submit = {
                val list = store.create(name)
                if (list != null && store.add(list.id, target.stayId)) finish(list.name, dismiss)
            }
            Column(
                Modifier.imePadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                WishlistNameField(name, { name = it }, submit, Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BGButton("Cancel", dismiss, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md)
                    BGButton("Create", submit, variant = BGButtonVariant.Dark, size = BGButtonSize.Md)
                }
            }
        } else {
            Column(
                Modifier
                    .heightIn(max = SHEET_BODY_MAX_DP.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (state.items.isEmpty()) {
                    Row(Modifier.fillMaxWidth()) {
                        ListChoice(
                            name = "Your first wishlist",
                            count = 0,
                            cover = null,
                            included = false,
                            modifier = Modifier.weight(1f),
                            onClick = { creating = true },
                        )
                        Spacer(Modifier.weight(1f))
                    }
                }
                state.items.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        pair.forEach { list ->
                            val included = list.holds(target.stayId)
                            ListChoice(
                                name = list.name,
                                count = list.stays.size,
                                cover = wishlistCover(list.stayIds, photos),
                                included = included,
                                modifier = Modifier.weight(1f),
                                onClick = { choose(store, list, included, target, notices, ::finish, dismiss) },
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                BGButton("Create wishlist", { creating = true }, fullWidth = true)
            }
        }
    }
}

private fun choose(
    store: WishlistStore,
    list: Wishlist,
    included: Boolean,
    target: SaveTarget,
    notices: NoticeState,
    finish: (String, () -> Unit) -> Unit,
    dismiss: () -> Unit,
) {
    if (included) {
        val undo = store.remove(list.id, target.stayId)
        notices.show(
            Notice("Removed from ${list.name}", target.imageUrl, actionLabel = UNDO_LABEL, onAction = undo),
        )
        return
    }
    if (store.add(list.id, target.stayId)) finish(list.name, dismiss)
}

@Composable
private fun ListChoice(
    name: String,
    count: Int,
    cover: String?,
    included: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = if (included) SAVED_HERE else TAP_TO_SAVE },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            WishlistCover(listOfNotNull(cover), Modifier.fillMaxWidth().aspectRatio(1f))
            if (included) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .size(32.dp)
                        .shadow(4.dp, CircleShape)
                        .background(BG.colors.card, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    BGIcon(BGGlyph.Check, size = 18.dp)
                }
            }
        }
        Text(
            name,
            style = type(16.sp, weight = FontWeight.SemiBold, lineHeight = 20.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(savedCountLabel(count), style = type(14.sp, BG.colors.ink2))
    }
}
