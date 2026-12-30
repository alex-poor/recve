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

    /**
     * True if [v] is a single concrete version (e.g. "1.54.1", "1.0.0-rc.1"), not a version
     * range / constraint (">= 1.0.0, < 2.0.0", "^1.0", "~1.2", "*") or blank. Version ranges
     * cannot be used as a point version in an OSV query.
     */
    fun isConcreteVersion(v: String?): Boolean {
        val s = v?.trim().orEmpty()
        return s.isNotEmpty() && s.any(Char::isDigit) && s.none { it.isWhitespace() || it in ",<>=^~*|" }
    }

    /**
     * The pinned version to track for an SBOM entry: the purl's own version if concrete, else a
     * concrete `versionInfo` (lockfile resolution), else null. Returning null means the entry is
     * only a manifest range — tracking it version-less would make OSV report every historical
     * CVE for the package (false positives), so the importer skips it.
     */
    fun resolveVersion(purlVersion: String?, versionInfo: String?): String? =
        purlVersion?.takeIf { isConcreteVersion(it) } ?: versionInfo?.takeIf { isConcreteVersion(it) }
}
