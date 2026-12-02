package com.betterguests.app.data

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val STAY_A = "stay-a"
private const val STAY_B = "stay-b"
private const val STAY_C = "stay-c"
private const val LIST = "list-1"
private const val OTHER_LIST = "list-2"

private fun stay(id: String, minute: Int) = SavedStay(id, "2026-12-01T10:%02d:00Z".format(minute))

private fun list(id: String, name: String, vararg stays: SavedStay) =
    Wishlist(id, name, "2026-11-01T00:00:00Z", stays.toList())

private class FakeShelf(var lists: List<Wishlist>) : WishlistGateway {
    val calls = mutableListOf<String>()
    var failWith: IOException? = null
    var gate: CompletableDeferred<Unit>? = null

    private suspend fun enter(call: String) {
        calls += call
        gate?.await()
        failWith?.let {
            failWith = null
            throw it
        }
    }

    private fun change(listId: String, update: (Wishlist) -> Wishlist): Wishlist {
        val found = lists.first { it.id == listId }
        return update(found).also { next -> lists = lists.placed(next) }
    }

    override suspend fun wishlists(): List<Wishlist> {
        enter("list")
        return lists
    }

    override suspend fun saveWishlist(list: Wishlist): Wishlist {
        enter("save ${list.id}")
        lists = lists.placed(list)
        return list
    }

    override suspend fun renameWishlist(listId: String, name: String): Wishlist {
        enter("rename $listId")
        return change(listId) { it.copy(name = name) }
    }

    override suspend fun deleteWishlist(listId: String) {
        enter("delete $listId")
        lists = lists.filter { it.id != listId }
    }

    override suspend fun addStay(listId: String, stayId: String, savedAt: String?): Wishlist {
        enter("add $listId $stayId ${savedAt.orEmpty()}".trim())
        return change(listId) {
            it.copy(stays = (it.stays + SavedStay(stayId, savedAt ?: "2026-12-02T00:00:00Z")).sortedBy(SavedStay::savedAt))
        }
    }

    override suspend fun removeStay(listId: String, stayId: String) {
        enter("remove $listId $stayId")
        change(listId) { it.copy(stays = it.stays.filter { saved -> saved.listingId != stayId }) }
    }

    override suspend fun removeEverywhere(stayId: String) {
        enter("everywhere $stayId")
        lists = lists.map { it.copy(stays = it.stays.filter { saved -> saved.listingId != stayId }) }
    }
}

private fun refusal(code: String, status: Int = 409) = ApiException(status, "refused", code)

class WishlistStoreTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var ids = 0
    private var clockMs = 0L

    @After
    fun stop() = scope.cancel()

    private fun storeOver(shelf: FakeShelf) = WishlistStore(
        shelf,
        scope,
        clock = { clockMs },
        newId = { "new-${++ids}" },
        timestamp = { "2026-12-02T09:00:00Z" },
    )

    private fun loaded(shelf: FakeShelf): WishlistStore = storeOver(shelf).also {
        runBlocking {
            assertTrue(it.ready())
            it.settled()
        }
    }

    private fun WishlistStore.names() = state.value.items.map(Wishlist::name)

    private fun WishlistStore.stayIdsOf(listId: String) = state.value.list(listId)?.stayIds

    private val twoLists
        get() = FakeShelf(
            listOf(
                list(LIST, "Cabins", stay(STAY_A, 1), stay(STAY_B, 2), stay(STAY_C, 3)),
                list(OTHER_LIST, "Someday"),
            ),
        )

    @Test
    fun loadingFillsTheStateFromTheServer() {
        val store = loaded(twoLists)

        assertTrue(store.state.value.loaded)
        assertEquals(listOf("Cabins", "Someday"), store.names())
    }

    @Test
    fun aFailedFirstLoadMarksFailedAndASecondTryRecovers() = runBlocking {
        val shelf = twoLists.apply { failWith = IOException("offline") }
        val store = storeOver(shelf)

        assertFalse(store.ready())
        assertTrue(store.state.value.failed)

        assertTrue(store.ready())
        assertFalse(store.state.value.failed)
    }

    @Test
    fun addingShowsTheStayAtOnceAndKeepsTheServerCopyAfterwards() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)
        shelf.gate = CompletableDeferred()

        assertTrue(store.add(OTHER_LIST, STAY_A))

        assertEquals(listOf(STAY_A), store.stayIdsOf(OTHER_LIST))
        assertEquals(1, store.state.value.pending.size)
        shelf.gate?.complete(Unit)
        store.settled()
        assertEquals(listOf(STAY_A), store.stayIdsOf(OTHER_LIST))
        assertTrue(store.state.value.pending.isEmpty())
        assertEquals("add $OTHER_LIST $STAY_A", shelf.calls.last())
    }

    @Test
    fun addingAStayTwiceSendsOneRequest() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)

        store.add(OTHER_LIST, STAY_A)
        store.add(OTHER_LIST, STAY_A)
        store.settled()

        assertEquals(1, shelf.calls.count { it.startsWith("add") })
    }

    @Test
    fun removingDropsTheStayAndUndoPutsItBackInTheSameSpot() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)

        val undo = store.remove(LIST, STAY_B)
        assertEquals(listOf(STAY_A, STAY_C), store.stayIdsOf(LIST))
        store.settled()
        undo()
        assertEquals(listOf(STAY_A, STAY_B, STAY_C), store.stayIdsOf(LIST))
        store.settled()

        assertEquals(listOf(STAY_A, STAY_B, STAY_C), store.stayIdsOf(LIST))
        assertEquals("add $LIST $STAY_B 2026-12-01T10:02:00Z", shelf.calls.last())
    }

    @Test
    fun removingFromEveryListUndoesEverywhere() = runBlocking {
        val shelf = FakeShelf(
            listOf(list(LIST, "Cabins", stay(STAY_A, 1), stay(STAY_B, 2)), list(OTHER_LIST, "Trips", stay(STAY_B, 5))),
        )
        val store = loaded(shelf)

        val undo = store.removeEverywhere(STAY_B)
        assertFalse(store.state.value.isSaved(STAY_B))
        store.settled()
        undo()
        store.settled()

        assertEquals(listOf(STAY_A, STAY_B), store.stayIdsOf(LIST))
        assertEquals(listOf(STAY_B), store.stayIdsOf(OTHER_LIST))
    }

    @Test
    fun removingEverywhereSkipsTheRequestWhenNothingIsSaved() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)

        store.removeEverywhere("unsaved")
        store.settled()

        assertTrue(shelf.calls.none { it.startsWith("everywhere") })
    }

    @Test
    fun aFailedAddRollsBackAndReportsTheProblem() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)
        val problems = listening(store)
        shelf.failWith = IOException("offline")

        store.add(OTHER_LIST, STAY_A)
        store.settled()
        store.settled()

        assertEquals(emptyList<String>(), store.stayIdsOf(OTHER_LIST))
        assertTrue(store.state.value.pending.isEmpty())
        assertEquals(1, problems.await(1).size)
    }

    @Test
    fun aFailedChangeResyncsFromTheServer() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)
        shelf.lists = shelf.lists.placed(list(OTHER_LIST, "Someday", stay(STAY_C, 9)))
        shelf.failWith = IOException("offline")

        store.remove(LIST, STAY_A)
        store.settled()
        store.settled()

        assertEquals(listOf(STAY_C), store.stayIdsOf(OTHER_LIST))
        assertEquals(listOf(STAY_A, STAY_B, STAY_C), store.stayIdsOf(LIST))
    }

    @Test
    fun aFailedRenameRestoresTheOldName() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)
        shelf.failWith = refusal("invalid_wishlist_name", 400)

        shelf.gate = CompletableDeferred()
        assertTrue(store.rename(LIST, "  New   name "))
        assertEquals("New name", store.state.value.list(LIST)?.name)
        shelf.gate?.complete(Unit)
        store.settled()
        store.settled()

        assertEquals("Cabins", store.state.value.list(LIST)?.name)
    }

    @Test
    fun renamingCleansTheNameAndRejectsEmptyOnes() = runBlocking {
        val store = loaded(twoLists)
        val problems = listening(store)

        assertFalse(store.rename(LIST, "   "))

        assertEquals(listOf(WISHLIST_NAME_MESSAGE), problems.await(1))
        assertEquals("Cabins", store.state.value.list(LIST)?.name)
    }

    @Test
    fun creatingPutsTheNewListFirstWithAClientId() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)

        val created = store.create("  Beach  ")

        assertEquals("new-1", created?.id)
        assertEquals(listOf("Beach", "Cabins", "Someday"), store.names())
        store.settled()
        assertEquals("save new-1", shelf.calls.last())
        assertEquals(listOf("Beach", "Cabins", "Someday"), store.names())
    }

    @Test
    fun creatingWithAnEmptyNameChangesNothing() = runBlocking {
        val store = loaded(twoLists)
        val problems = listening(store)

        assertNull(store.create("  "))

        assertEquals(2, store.state.value.items.size)
        assertEquals(listOf(WISHLIST_NAME_MESSAGE), problems.await(1))
    }

    @Test
    fun creatingStopsAtTheListLimit() = runBlocking {
        val full = FakeShelf(List(WISHLISTS_MAX) { list("l$it", "List $it") })
        val store = loaded(full)
        val problems = listening(store)

        assertNull(store.create("One more"))
        store.settled()

        assertEquals(WISHLISTS_MAX, store.state.value.items.size)
        assertEquals(listOf(WISHLIST_LIMIT_MESSAGE), problems.await(1))
        assertTrue(full.calls.none { it.startsWith("save") })
    }

    @Test
    fun addingStopsAtTheStayLimit() = runBlocking {
        val stays = Array(WISHLIST_STAYS_MAX) { stay("s$it", it % 60) }
        val store = loaded(FakeShelf(listOf(list(LIST, "Full", *stays))))
        val problems = listening(store)

        assertFalse(store.add(LIST, "one-more"))

        assertEquals(WISHLIST_STAYS_MAX, store.state.value.list(LIST)?.stays?.size)
        assertEquals(listOf(WISHLIST_FULL_MESSAGE), problems.await(1))
    }

    @Test
    fun theServerRefusingAnAddExplainsWhy() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)
        val problems = listening(store)
        shelf.failWith = refusal("listing_not_found", 404)

        store.add(OTHER_LIST, STAY_A)
        store.settled()
        store.settled()

        assertEquals(listOf(WISHLIST_STAY_MISSING_MESSAGE), problems.await(1))
    }

    @Test
    fun deletingRemovesTheListAndUndoRestoresItInPlace() = runBlocking {
        val shelf = FakeShelf(listOf(list("a", "First"), list("b", "Second", stay(STAY_A, 1)), list("c", "Third")))
        val store = loaded(shelf)

        val undo = store.delete("b")
        assertEquals(listOf("First", "Third"), store.names())
        store.settled()
        undo()
        assertEquals(listOf("First", "Second", "Third"), store.names())
        store.settled()

        assertEquals(listOf("First", "Second", "Third"), store.names())
        assertEquals(listOf(STAY_A), store.stayIdsOf("b"))
        assertEquals("save b", shelf.calls.last())
    }

    @Test
    fun aFailedDeleteBringsTheListBack() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)
        shelf.failWith = IOException("offline")
        shelf.gate = CompletableDeferred()

        store.delete(LIST)
        assertEquals(listOf("Someday"), store.names())
        shelf.gate?.complete(Unit)
        store.settled()
        store.settled()

        assertEquals(listOf("Cabins", "Someday"), store.names())
    }

    @Test
    fun changesToAListThatNeverReachedTheServerAreDroppedQuietly() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)
        val problems = listening(store)
        shelf.failWith = IOException("offline")

        val created = requireNotNull(store.create("Beach"))
        store.add(created.id, STAY_A)
        store.settled()
        store.settled()

        assertEquals(listOf("Cabins", "Someday"), store.names())
        assertEquals(1, problems.await(1).size)
        assertTrue(shelf.calls.none { it.startsWith("add") })
    }

    @Test
    fun staleDataIsFetchedAgainOnlyAfterTheStaleWindow() = runBlocking {
        val shelf = twoLists
        val store = loaded(shelf)

        store.load()
        store.settled()
        assertEquals(1, shelf.calls.count { it == "list" })

        clockMs += WISHLISTS_STALE_MS
        store.load()
        store.settled()
        assertEquals(2, shelf.calls.count { it == "list" })
    }

    @Test
    fun nameCleaningTrimsCollapsesAndCaps() {
        assertEquals("Beach house", cleanWishlistName("  Beach \n  house\u0000 "))
        assertEquals(WISHLIST_NAME_MAX, cleanWishlistName("x".repeat(80)).length)
        assertEquals("", cleanWishlistName(" \t "))
    }

    @Test
    fun theCoverIsTheFirstSavedStayWithAPhoto() {
        val photos = mapOf(STAY_A to null, STAY_B to "b.jpg", STAY_C to "c.jpg")

        assertEquals("b.jpg", wishlistCover(listOf(STAY_A, STAY_B, STAY_C), photos))
        assertNull(wishlistCover(listOf(STAY_A), photos))
        assertEquals(listOf("b.jpg"), wishlistCollage(listOf(STAY_A, STAY_B, STAY_C), photos))
    }

    @Test
    fun fourPhotosMakeACollage() {
        val photos = (1..5).associate { "s$it" to "p$it.jpg" }

        assertEquals(listOf("p1.jpg", "p2.jpg", "p3.jpg", "p4.jpg"), wishlistCollage(photos.keys.toList(), photos))
    }

    private fun listening(store: WishlistStore) = Problems(store, scope)
}

private class Problems(store: WishlistStore, scope: CoroutineScope) {
    private val heard = mutableListOf<String>()

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            store.problems.collect { synchronized(heard) { heard += it } }
        }
    }

    suspend fun await(count: Int): List<String> {
        withTimeout(WAIT_MS) {
            while (synchronized(heard) { heard.size } < count) kotlinx.coroutines.delay(POLL_MS)
        }
        return synchronized(heard) { heard.toList() }
    }

    private companion object {
        const val WAIT_MS = 5_000L
        const val POLL_MS = 10L
    }
}
