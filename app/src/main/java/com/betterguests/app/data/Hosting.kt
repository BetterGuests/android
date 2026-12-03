package com.betterguests.app.data

import java.time.LocalDate
import org.json.JSONObject

data class HostListing(val id: String, val title: String, val city: String, val published: Boolean)

fun parseHostListings(json: JSONObject): List<HostListing> = json.optJSONArray("listings").objects().map {
    HostListing(it.text("id"), it.text("title"), it.text("city"), it.text("status") == "published")
}

private val hostedStatuses = setOf(BookingStatus.Confirmed, BookingStatus.Completed)

data class HostDay(val arriving: List<Booking>, val leaving: List<Booking>, val staying: List<Booking>) {
    val isEmpty: Boolean = arriving.isEmpty() && leaving.isEmpty() && staying.isEmpty()
}

data class HostOverview(val listings: List<HostListing>, val bookings: List<Booking>) {
    val requests: List<Booking> =
        bookings.filter { it.status == BookingStatus.Requested }.sortedBy(Booking::startsOn)

    val stays: List<Booking> = bookings.filter { it.status in hostedStatuses }

    fun on(day: LocalDate): HostDay {
        val iso = day.toString()
        return HostDay(
            arriving = stays.filter { it.startsOn == iso },
            leaving = stays.filter { it.endsOn == iso },
            staying = stays.filter { it.startsOn < iso && iso < it.endsOn },
        )
    }

    fun isBusy(day: LocalDate): Boolean {
        val iso = day.toString()
        return stays.any { it.startsOn == iso || it.endsOn == iso }
    }
}
