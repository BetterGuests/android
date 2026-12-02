package com.betterguests.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.Stay
import com.betterguests.app.data.WishlistGateway
import com.betterguests.app.data.WishlistStore
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.rememberBGErrorToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

const val REMOVED_EVERYWHERE_MESSAGE = "Removed from your wishlists"

class WishlistsViewModel(gateway: WishlistGateway) : ViewModel() {
    val store = WishlistStore(gateway, viewModelScope)
}

data class SaveTarget(val stayId: String, val imageUrl: String?)

fun List<Stay>.coverPhotos(): Map<String, String?> = associate { it.id to it.cardPhotos.firstOrNull() }

@Stable
class WishlistSaving(
    private val store: WishlistStore?,
    private val scope: CoroutineScope,
    val notices: NoticeState,
    private val signIn: () -> Unit,
) {
    var target by mutableStateOf<SaveTarget?>(null)
        private set

    fun toggle(stayId: String, imageUrl: String?) {
        val shelf = store
        if (shelf == null) {
            signIn()
            return
        }
        scope.launch {
            if (!shelf.ready()) return@launch
            if (shelf.state.value.isSaved(stayId)) {
                val undo = shelf.removeEverywhere(stayId)
                notices.show(
                    Notice(REMOVED_EVERYWHERE_MESSAGE, imageUrl, actionLabel = UNDO_LABEL, onAction = undo),
                )
            } else {
                target = SaveTarget(stayId, imageUrl)
            }
        }
    }

    fun close() {
        target = null
    }
}

const val UNDO_LABEL = "Undo"

@Composable
fun WishlistLayer(
    saving: WishlistSaving,
    store: WishlistStore?,
    photos: Map<String, String?>,
    onViewWishlists: () -> Unit,
) {
    val toast = rememberBGErrorToast()
    LaunchedEffect(store) { store?.problems?.collect { toast.show(it) } }
    val target = saving.target
    if (store != null && target != null) {
        SaveToWishlistSheet(store, target, photos, saving.notices, onViewWishlists, onClose = saving::close)
    }
    BGErrorToast(toast)
    NoticeToast(saving.notices)
}
