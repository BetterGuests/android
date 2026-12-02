package com.betterguests.app.data

import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

const val WISHLIST_NAME_MAX = 50
const val WISHLISTS_MAX = 100
const val WISHLIST_STAYS_MAX = 500
const val COVER_COLLAGE_MIN_PHOTOS = 4

private const val WISHLISTS_ROOT = "/api/v1/wishlists"
private const val CODE_INVALID_NAME = "invalid_wishlist_name"
private const val CODE_WISHLIST_LIMIT = "wishlist_limit"
private const val CODE_WISHLIST_FULL = "wishlist_full"
private const val CODE_WISHLIST_NOT_FOUND = "wishlist_not_found"
private const val CODE_LISTING_NOT_FOUND = "listing_not_found"

const val WISHLIST_LIMIT_MESSAGE = "You can keep up to 100 wishlists."
const val WISHLIST_FULL_MESSAGE = "A wishlist can hold up to 500 stays."
const val WISHLIST_MISSING_MESSAGE = "That wishlist was deleted."
const val WISHLIST_STAY_MISSING_MESSAGE = "That stay can no longer be saved."
const val WISHLIST_NAME_MESSAGE = "Give your wishlist a name."

data class SavedStay(val listingId: String, val savedAt: String, val available: Boolean = true)

data class Wishlist(val id: String, val name: String, val createdAt: String, val stays: List<SavedStay>) {
    val stayIds: List<String> get() = stays.map(SavedStay::listingId)

    fun holds(stayId: String): Boolean = stays.any { it.listingId == stayId }
}

private val controlCharacters = Regex("""[\p{Cc}&&[^\s]]""")
private val whitespaceRun = Regex("""\s+""")

fun cleanWishlistName(name: String): String =
    name.replace(controlCharacters, "")
        .trim()
        .replace(whitespaceRun, " ")
        .take(WISHLIST_NAME_MAX)
        .trim()

fun wishlistCover(stayIds: List<String>, photosByStay: Map<String, String?>): String? =
    stayIds.firstNotNullOfOrNull { photosByStay[it] }

fun wishlistCollage(stayIds: List<String>, photosByStay: Map<String, String?>): List<String> {
    val photos = stayIds.mapNotNull { photosByStay[it] }
    return if (photos.size >= COVER_COLLAGE_MIN_PHOTOS) photos.take(COVER_COLLAGE_MIN_PHOTOS) else photos.take(1)
}

fun parseWishlist(json: JSONObject): Wishlist = Wishlist(
    id = json.text("id"),
    name = json.text("name"),
    createdAt = json.text("created_at"),
    stays = json.optJSONArray("stays").objects().map {
        SavedStay(it.text("listing_id"), it.text("saved_at"), it.optBoolean("available", true))
    },
)

fun parseWishlistReply(json: JSONObject): Wishlist {
    val wishlist = json.optJSONObject("wishlist") ?: throw IOException("The wishlist reply was not understood.")
    return parseWishlist(wishlist)
}

fun parseWishlists(json: JSONObject): List<Wishlist> {
    val lists = json.optJSONArray("wishlists") ?: throw IOException("The wishlists reply was not understood.")
    return lists.objects().map(::parseWishlist)
}

fun wishlistProblem(failure: IOException): String {
    val code = (failure as? ApiException)?.code.orEmpty()
    return when (code) {
        CODE_INVALID_NAME -> WISHLIST_NAME_MESSAGE
        CODE_WISHLIST_LIMIT -> WISHLIST_LIMIT_MESSAGE
        CODE_WISHLIST_FULL -> WISHLIST_FULL_MESSAGE
        CODE_WISHLIST_NOT_FOUND -> WISHLIST_MISSING_MESSAGE
        CODE_LISTING_NOT_FOUND -> WISHLIST_STAY_MISSING_MESSAGE
        else -> toastMessage(failure)
    }
}

interface WishlistGateway {
    suspend fun wishlists(): List<Wishlist>

    suspend fun saveWishlist(list: Wishlist): Wishlist

    suspend fun renameWishlist(listId: String, name: String): Wishlist

    suspend fun deleteWishlist(listId: String)

    suspend fun addStay(listId: String, stayId: String, savedAt: String? = null): Wishlist

    suspend fun removeStay(listId: String, stayId: String)

    suspend fun removeEverywhere(stayId: String)
}

object NoWishlists : WishlistGateway {
    private fun unavailable(): Nothing = throw IOException("Wishlists aren't available.")

    override suspend fun wishlists(): List<Wishlist> = unavailable()

    override suspend fun saveWishlist(list: Wishlist): Wishlist = unavailable()

    override suspend fun renameWishlist(listId: String, name: String): Wishlist = unavailable()

    override suspend fun deleteWishlist(listId: String) = unavailable()

    override suspend fun addStay(listId: String, stayId: String, savedAt: String?): Wishlist = unavailable()

    override suspend fun removeStay(listId: String, stayId: String) = unavailable()

    override suspend fun removeEverywhere(stayId: String) = unavailable()
}

class HttpWishlistGateway(private val api: ApiClient) : WishlistGateway {
    override suspend fun wishlists(): List<Wishlist> = parseWishlists(api.get(WISHLISTS_ROOT))

    override suspend fun saveWishlist(list: Wishlist): Wishlist {
        val stays = JSONArray()
        list.stays.forEach { stays.put(JSONObject().put("listing_id", it.listingId).put("saved_at", it.savedAt)) }
        val body = JSONObject().put("name", list.name).put("stays", stays)
        if (list.createdAt.isNotEmpty()) body.put("created_at", list.createdAt)
        return parseWishlistReply(api.put(listPath(list.id), body))
    }

    override suspend fun renameWishlist(listId: String, name: String): Wishlist =
        parseWishlistReply(api.patch(listPath(listId), JSONObject().put("name", name)))

    override suspend fun deleteWishlist(listId: String) = api.delete(listPath(listId))

    override suspend fun addStay(listId: String, stayId: String, savedAt: String?): Wishlist {
        val body = savedAt?.let { JSONObject().put("saved_at", it) }
        return parseWishlistReply(api.put(stayPath(listId, stayId), body))
    }

    override suspend fun removeStay(listId: String, stayId: String) = api.delete(stayPath(listId, stayId))

    override suspend fun removeEverywhere(stayId: String) =
        api.delete("$WISHLISTS_ROOT/listings/${encodeSegment(stayId)}")

    private fun listPath(listId: String): String = "$WISHLISTS_ROOT/${encodeSegment(listId)}"

    private fun stayPath(listId: String, stayId: String): String =
        "${listPath(listId)}/listings/${encodeSegment(stayId)}"
}
