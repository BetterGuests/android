package com.betterguests.app

import com.betterguests.app.data.ApiException
import com.betterguests.app.data.SavedStay
import com.betterguests.app.data.Wishlist
import com.betterguests.app.data.WishlistGateway
import com.betterguests.app.data.placed
import kotlinx.coroutines.delay

private const val FIXTURE_DELAY_MS = 300L
private const val NOT_FOUND = 404

class FixtureWishlists : WishlistGateway {
    private var lists = listOf(
        Wishlist(
            "sample-list-1",
            "Desert weekends",
            "2026-11-01T12:00:00Z",
            listOf(
                SavedStay("fixture-1", "2026-11-01T12:01:00Z"),
                SavedStay("fixture-3", "2026-11-01T12:02:00Z"),
            ),
        ),
        Wishlist("sample-list-2", "Someday", "2026-10-01T12:00:00Z", emptyList()),
    )

    override suspend fun wishlists(): List<Wishlist> {
        delay(FIXTURE_DELAY_MS)
        return lists
    }

    override suspend fun saveWishlist(list: Wishlist): Wishlist {
        delay(FIXTURE_DELAY_MS)
        lists = lists.placed(list)
        return list
    }

    override suspend fun renameWishlist(listId: String, name: String): Wishlist {
        delay(FIXTURE_DELAY_MS)
        return change(listId) { it.copy(name = name) }
    }

    override suspend fun deleteWishlist(listId: String) {
        delay(FIXTURE_DELAY_MS)
        lists = lists.filter { it.id != listId }
    }

    override suspend fun addStay(listId: String, stayId: String, savedAt: String?): Wishlist {
        delay(FIXTURE_DELAY_MS)
        return change(listId) { list ->
            if (list.holds(stayId)) {
                list
            } else {
                val stay = SavedStay(stayId, savedAt ?: "2026-12-02T12:00:00Z")
                list.copy(stays = (list.stays + stay).sortedBy(SavedStay::savedAt))
            }
        }
    }

    override suspend fun removeStay(listId: String, stayId: String) {
        delay(FIXTURE_DELAY_MS)
        change(listId) { list -> list.copy(stays = list.stays.filter { it.listingId != stayId }) }
    }

    override suspend fun removeEverywhere(stayId: String) {
        delay(FIXTURE_DELAY_MS)
        lists = lists.map { list -> list.copy(stays = list.stays.filter { it.listingId != stayId }) }
    }

    private fun change(listId: String, update: (Wishlist) -> Wishlist): Wishlist {
        val found = lists.firstOrNull { it.id == listId }
            ?: throw ApiException(NOT_FOUND, "that wishlist was not found", "wishlist_not_found")
        val next = update(found)
        lists = lists.placed(next)
        return next
    }
}
