package com.recve.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET

/**
 * CISA Known Exploited Vulnerabilities catalogue — the authoritative list of CVEs
 * confirmed exploited in the wild. One JSON file, refreshed by CISA regularly.
 */
interface KevApi {
    @GET("sites/default/files/feeds/known_exploited_vulnerabilities.json")
    suspend fun catalog(): KevCatalog
}

@Serializable
data class KevCatalog(
    val vulnerabilities: List<KevItem> = emptyList(),
)

@Serializable
data class KevItem(
    @SerialName("cveID") val cveId: String,
)
