package com.recve.app.data.repository

import com.recve.app.domain.model.Ecosystem
import java.net.URLDecoder

/** A package-url resolved to one of our supported ecosystems. */
data class WatchCandidate(
    val ecosystem: Ecosystem,
    val name: String,
    val version: String?,
)

/**
 * Parses a Package URL (purl) — e.g. `pkg:npm/%40angular/core@17.0.0` — into a
 * [WatchCandidate] in the ecosystem OSV expects, or null if the type is unsupported.
 */
object Purl {

    private fun ecoFor(type: String): Ecosystem? = when (type.lowercase()) {
        "npm" -> Ecosystem.NPM
        "pypi" -> Ecosystem.PYPI
        "maven" -> Ecosystem.MAVEN
        "golang", "go" -> Ecosystem.GO
        "cargo" -> Ecosystem.CARGO
        "gem" -> Ecosystem.RUBYGEMS
        "nuget" -> Ecosystem.NUGET
        "composer" -> Ecosystem.PACKAGIST
        "pub" -> Ecosystem.PUB
        "hex" -> Ecosystem.HEX
        else -> null
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    fun parse(locator: String?): WatchCandidate? {
        if (locator == null || !locator.startsWith("pkg:")) return null

        // Drop scheme, then qualifiers (?...) and subpath (#...).
        var body = locator.substring(4).substringBefore('#').substringBefore('?')

        // Version is after the last '@' (namespace '@' is percent-encoded in a purl).
        val at = body.lastIndexOf('@')
        val version = if (at > 0) decode(body.substring(at + 1)).ifBlank { null } else null
        if (at > 0) body = body.substring(0, at)

        val firstSlash = body.indexOf('/')
        if (firstSlash <= 0) return null
        val type = body.substring(0, firstSlash)
        val eco = ecoFor(type) ?: return null

        val segments = body.substring(firstSlash + 1).split('/').filter { it.isNotEmpty() }.map { decode(it) }
        if (segments.isEmpty()) return null

        val name = segments.last()
        val namespace = segments.dropLast(1).joinToString("/")
        val fullName = when {
            namespace.isEmpty() -> name
            eco == Ecosystem.MAVEN -> "$namespace:$name"
            else -> "$namespace/$name"
        }
        return WatchCandidate(eco, fullName, version)
    }
}
