package com.betterguests.app.data

import java.net.URI

val webPages: Set<String> = setOf(
    "help",
    "privacy",
    "terms",
    "task-policy",
    "cookies",
    "dmca",
    "accessibility",
    "identity-verification",
    "email-preferences",
    "trust",
    "host",
)

sealed interface WebLink {
    data object Page : WebLink

    data class Screen(val route: String) : WebLink

    data object Outside : WebLink

    data object Blocked : WebLink
}

private val outsideSchemes = setOf("http", "https", "mailto", "tel", "sms")

private val nativeRoutes = mapOf(
    "" to "explore",
    "map" to "map",
    "trips" to "trips",
    "messages" to "messages",
    "account" to "profile",
    "hosting" to "hosting",
    "hosting/listings" to "hosting/listings",
)

private val identifier = Regex("[A-Za-z0-9-]+")

fun webPageUrl(base: String, slug: String): String = "${base.trimEnd('/')}/$slug"

fun webLink(url: String, base: String): WebLink {
    val target = runCatching { URI(url) }.getOrNull() ?: return WebLink.Blocked
    val home = runCatching { URI(base) }.getOrNull() ?: return WebLink.Blocked
    val scheme = target.scheme?.lowercase() ?: return WebLink.Blocked
    if (scheme !in outsideSchemes) return WebLink.Blocked
    val sameSite = scheme == home.scheme?.lowercase() &&
        target.host.equals(home.host, ignoreCase = true) &&
        target.port == home.port
    if (!sameSite) return WebLink.Outside
    val path = target.path.orEmpty().trim('/')
    if (path in webPages) return WebLink.Page
    nativeRoutes[path]?.let { return WebLink.Screen(it) }
    val parts = path.split('/')
    return if (parts.size == 2 && parts[0] in setOf("stays", "map") && identifier.matches(parts[1])) {
        WebLink.Screen("${if (parts[0] == "stays") "stay" else "map"}/${parts[1]}")
    } else {
        WebLink.Outside
    }
}
