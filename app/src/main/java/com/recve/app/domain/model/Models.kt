package com.recve.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Package ecosystems supported by the OSV.dev query API.
 * `osv` is the exact string OSV expects; `label`/`example` drive the UI.
 */
enum class Ecosystem(val osv: String, val label: String, val example: String) {
    NPM("npm", "npm · JavaScript", "express"),
    PYPI("PyPI", "PyPI · Python", "django"),
    MAVEN("Maven", "Maven · Java/Kotlin", "com.fasterxml.jackson.core:jackson-databind"),
    GO("Go", "Go modules", "github.com/gin-gonic/gin"),
    CARGO("crates.io", "crates.io · Rust", "tokio"),
    RUBYGEMS("RubyGems", "RubyGems · Ruby", "rails"),
    NUGET("NuGet", ".NET · NuGet", "Newtonsoft.Json"),
    PACKAGIST("Packagist", "PHP · Packagist", "symfony/http-kernel"),
    PUB("Pub", "Dart · Pub", "http"),
    HEX("Hex", "Elixir · Hex", "phoenix");

    companion object {
        fun fromName(name: String): Ecosystem = entries.firstOrNull { it.name == name } ?: NPM
    }
}

/** Importance tier shown as a coloured badge. */
@Serializable
enum class Tier { CRITICAL, HIGH, MEDIUM, LOW, UNKNOWN }

/**
 * A watched item that a vulnerability was matched against — the provenance behind a feed
 * card. One CVE can have several (e.g. the same package in multiple repos, or several of
 * your packages affected by one advisory). Drives the repo pill and the feed filters.
 */
@Serializable
data class VulnSource(
    val ecosystem: Ecosystem?,  // null for NVD/CPE products
    val name: String,           // package name, or product display name
    val version: String?,
    val repo: String?,          // GitHub "owner/name"; null if added manually or a product
)

/**
 * A normalised vulnerability record, merged from OSV (identity + affected ranges),
 * FIRST EPSS (exploit probability) and CISA KEV (confirmed exploitation).
 */
@Serializable
data class Vulnerability(
    val id: String,
    val cveId: String?,
    val summary: String,
    val details: String,
    val cvssScore: Double?,
    val cvssVector: String?,
    val severityLabel: String?,
    val epss: Double?,
    val inKev: Boolean,
    val published: String?,
    val modified: String?,
    val references: List<String>,
    val affectedRanges: List<String>,
    val importance: Double = 0.0,
    val tier: Tier = Tier.UNKNOWN,
    val sources: List<VulnSource> = emptyList(),
)
