package com.recve.app.domain.format

/**
 * Turns raw advisory fields into human-readable text for the UI, so cards don't show
 * machine strings like "introduced 0 · fixed 1.5.1" or a bare CVSS vector.
 */
object VulnFormat {

    /**
     * Upgrade targets — the "fixed" versions from OSV affected ranges (events are strings like
     * "introduced 8.3.0" / "fixed 8.3.7"), de-duplicated in order.
     */
    fun patchedVersions(ranges: List<String>): List<String> =
        ranges.mapNotNull { entry ->
            val t = entry.trim()
            if (t.startsWith("fixed ")) t.removePrefix("fixed ").trim().ifBlank { null } else null
        }.distinct()

    /**
     * A short plain-language summary of how a vuln is reached, from a CVSS v3/v4 vector:
     * attack vector · privileges required · user interaction. Null if unparseable.
     */
    fun humanizeVector(vector: String?): String? {
        if (vector == null) return null
        val m = HashMap<String, String>()
        for (part in vector.split("/")) {
            val kv = part.split(":")
            if (kv.size == 2) m[kv[0]] = kv[1]
        }
        val av = when (m["AV"]) {
            "N" -> "Network"
            "A" -> "Adjacent network"
            "L" -> "Local"
            "P" -> "Physical"
            else -> null
        }
        val pr = when (m["PR"]) {
            "N" -> "no privileges"
            "L" -> "low privileges"
            "H" -> "high privileges"
            else -> null
        }
        val ui = when (m["UI"]) {
            "N" -> "no user interaction"
            "R", "P" -> "user interaction"
            "A" -> "active user interaction"
            else -> null
        }
        val parts = listOfNotNull(av, pr, ui)
        return if (parts.isEmpty()) null else parts.joinToString(" · ")
    }
}
