package com.betterguests.app.data

import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val WISHLISTS_STALE_MS = 60_000L
private const val PROBLEM_BUFFER = 8

sealed interface WishlistChange {
    data class Create(val list: Wishlist) : WishlistChange

    data class Rename(val listId: String, val name: String) : WishlistChange

    data class Delete(val listId: String) : WishlistChange

    data class RestoreList(val list: Wishlist, val index: Int) : WishlistChange

    data class Add(val listId: String, val stay: SavedStay) : WishlistChange

    data class Remove(val listId: String, val stayId: String) : WishlistChange

    data class RestoreStay(val listId: String, val stay: SavedStay, val index: Int) : WishlistChange

    data class RemoveEverywhere(val stayId: String) : WishlistChange
}

private fun <T> List<T>.insertedAt(index: Int, item: T): List<T> =
    toMutableList().also { it.add(index.coerceIn(0, it.size), item) }

private fun List<Wishlist>.changeOne(listId: String, change: (Wishlist) -> Wishlist): List<Wishlist> =
    map { if (it.id == listId) change(it) else it }

private fun Wishlist.withoutStay(stayId: String): Wishlist = copy(stays = stays.filter { it.listingId != stayId })

private fun Wishlist.withStay(stay: SavedStay, index: Int = stays.size): Wishlist =
    if (holds(stay.listingId)) this else copy(stays = stays.insertedAt(index, stay))

fun List<Wishlist>.placed(list: Wishlist, index: Int = 0): List<Wishlist> =
    if (any { it.id == list.id }) map { if (it.id == list.id) list else it } else insertedAt(index, list)

fun applyChange(lists: List<Wishlist>, change: WishlistChange): List<Wishlist> = when (change) {
    is WishlistChange.Create -> if (lists.any { it.id == change.list.id }) lists else listOf(change.list) + lists
    is WishlistChange.RestoreList ->
        if (lists.any { it.id == change.list.id }) lists else lists.insertedAt(change.index, change.list)
    is WishlistChange.Rename -> lists.changeOne(change.listId) { it.copy(name = change.name) }
    is WishlistChange.Delete -> lists.filter { it.id != change.listId }
    is WishlistChange.Add -> lists.changeOne(change.listId) { it.withStay(change.stay) }
    is WishlistChange.Remove -> lists.changeOne(change.listId) { it.withoutStay(change.stayId) }
    is WishlistChange.RestoreStay -> lists.changeOne(change.listId) { it.withStay(change.stay, change.index) }
    is WishlistChange.RemoveEverywhere -> lists.map { it.withoutStay(change.stayId) }
}

data class WishlistState(
    val confirmed: List<Wishlist> = emptyList(),
    val pending: List<WishlistChange> = emptyList(),
    val loaded: Boolean = false,
    val failed: Boolean = false,
) {
    val items: List<Wishlist> = pending.fold(confirmed, ::applyChange)

    fun list(listId: String): Wishlist? = items.firstOrNull { it.id == listId }

    fun isSaved(stayId: String): Boolean = items.any { it.holds(stayId) }

    fun isInWishlist(listId: String, stayId: String): Boolean = list(listId)?.holds(stayId) == true
}

class WishlistStore(
    private val gateway: WishlistGateway,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val timestamp: () -> String = { Instant.now().toString() },
) {
    private val mutableState = MutableStateFlow(WishlistState())
    val state: StateFlow<WishlistState> = mutableState

    private val mutableProblems = MutableSharedFlow<String>(
        extraBufferCapacity = PROBLEM_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val problems: SharedFlow<String> = mutableProblems

    private var tail: Job = Job().apply { complete() }
    @Volatile private var syncing = false
    @Volatile private var syncedAt: Long? = null

    fun load() {
        val due = syncedAt?.let { clock() - it >= WISHLISTS_STALE_MS } ?: true
        if (due) queueSync()
    }

    fun refresh() {
        queueSync()
    }

    suspend fun ready(): Boolean {
        load()
        mutableState.first { it.loaded || it.failed }
        return mutableState.value.loaded
    }

    suspend fun settled() {
        var seen: Job? = null
        while (seen !== tail) {
            seen = tail
            seen.join()
        }
    }

    fun create(name: String): Wishlist? {
        val clean = cleanWishlistName(name)
        if (clean.isEmpty()) {
            mutableProblems.tryEmit(WISHLIST_NAME_MESSAGE)
            return null
        }
        if (mutableState.value.items.size >= WISHLISTS_MAX) {
            mutableProblems.tryEmit(WISHLIST_LIMIT_MESSAGE)
            return null
        }
        val list = Wishlist(newId(), clean, timestamp(), emptyList())
        enqueue(WishlistChange.Create(list))
        return list
    }

    fun add(listId: String, stayId: String): Boolean {
        val list = mutableState.value.list(listId) ?: return false
        if (list.holds(stayId)) return true
        if (list.stays.size >= WISHLIST_STAYS_MAX) {
            mutableProblems.tryEmit(WISHLIST_FULL_MESSAGE)
            return false
        }
        enqueue(WishlistChange.Add(listId, SavedStay(stayId, timestamp())))
        return true
    }

    fun remove(listId: String, stayId: String): () -> Unit {
        val list = mutableState.value.list(listId) ?: return {}
        val stay = list.stays.firstOrNull { it.listingId == stayId } ?: return {}
        val index = list.stays.indexOf(stay)
        enqueue(WishlistChange.Remove(listId, stayId))
        return { enqueue(WishlistChange.RestoreStay(listId, stay, index)) }
    }

    fun removeEverywhere(stayId: String): () -> Unit {
        val restores = mutableState.value.items.mapNotNull { list ->
            val stay = list.stays.firstOrNull { it.listingId == stayId } ?: return@mapNotNull null
            WishlistChange.RestoreStay(list.id, stay, list.stays.indexOf(stay))
        }
        enqueue(WishlistChange.RemoveEverywhere(stayId))
        return { restores.forEach(::enqueue) }
    }

    fun rename(listId: String, name: String): Boolean {
        val clean = cleanWishlistName(name)
        if (clean.isEmpty()) {
            mutableProblems.tryEmit(WISHLIST_NAME_MESSAGE)
            return false
        }
        enqueue(WishlistChange.Rename(listId, clean))
        return true
    }

    fun delete(listId: String): () -> Unit {
        val items = mutableState.value.items
        val index = items.indexOfFirst { it.id == listId }
        val list = items.getOrNull(index) ?: return {}
        enqueue(WishlistChange.Delete(listId))
        return { enqueue(WishlistChange.RestoreList(list, index)) }
    }

    private fun enqueue(change: WishlistChange) {
        mutableState.update { it.copy(pending = it.pending + change) }
        chain { run(change) }
    }

    private fun queueSync() {
        if (syncing) return
        syncing = true
        mutableState.update { it.copy(failed = false) }
        chain { sync() }
    }

    private fun chain(step: suspend () -> Unit) {
        val previous = tail
        tail = scope.launch {
            previous.join()
            step()
        }
    }

    private suspend fun sync() {
        try {
            val fresh = gateway.wishlists()
            mutableState.update { it.copy(confirmed = fresh, loaded = true, failed = false) }
            syncedAt = clock()
        } catch (failure: IOException) {
            syncedAt = null
            val neverLoaded = !mutableState.value.loaded
            if (neverLoaded) mutableState.update { it.copy(failed = true) }
            mutableProblems.tryEmit(wishlistProblem(failure))
        } finally {
            syncing = false
        }
    }

    private suspend fun run(change: WishlistChange) {
        try {
            val settled = perform(mutableState.value.confirmed, change)
            mutableState.update { it.copy(confirmed = settled, pending = it.pending - change) }
        } catch (failure: IOException) {
            mutableState.update { it.copy(pending = it.pending - change) }
            mutableProblems.tryEmit(wishlistProblem(failure))
            queueSync()
        }
    }

    private suspend fun perform(confirmed: List<Wishlist>, change: WishlistChange): List<Wishlist> {
        val target = when (change) {
            is WishlistChange.Create, is WishlistChange.RestoreList, is WishlistChange.RemoveEverywhere -> null
            is WishlistChange.Rename -> change.listId
            is WishlistChange.Delete -> change.listId
            is WishlistChange.Add -> change.listId
            is WishlistChange.Remove -> change.listId
            is WishlistChange.RestoreStay -> change.listId
        }
        if (target != null && confirmed.none { it.id == target }) return confirmed
        return when (change) {
            is WishlistChange.Create -> confirmed.placed(gateway.saveWishlist(change.list))
            is WishlistChange.RestoreList ->
                confirmed.placed(gateway.saveWishlist(change.list), change.index)
            is WishlistChange.Rename -> confirmed.placed(gateway.renameWishlist(change.listId, change.name))
            is WishlistChange.Add -> confirmed.placed(gateway.addStay(change.listId, change.stay.listingId))
            is WishlistChange.RestoreStay ->
                confirmed.placed(gateway.addStay(change.listId, change.stay.listingId, change.stay.savedAt))
            is WishlistChange.Remove -> {
                gateway.removeStay(change.listId, change.stayId)
                applyChange(confirmed, change)
            }
            is WishlistChange.Delete -> {
                gateway.deleteWishlist(change.listId)
                applyChange(confirmed, change)
            }
            is WishlistChange.RemoveEverywhere -> {
                if (confirmed.any { it.holds(change.stayId) }) gateway.removeEverywhere(change.stayId)
                applyChange(confirmed, change)
            }
        }
    }
}
