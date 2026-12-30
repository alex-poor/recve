package com.recve.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * OSV.dev query API — https://google.github.io/osv.dev/post-v1-query/
 * One POST returns every vulnerability affecting a package (optionally a specific version).
 */
interface OsvApi {
    @POST("v1/query")
    suspend fun query(@Body body: OsvQueryRequest): OsvQueryResponse
}

@Serializable
data class OsvQueryRequest(
    val version: String? = null,
    @SerialName("package") val pkg: OsvPackage,
)

@Serializable
data class OsvPackage(
    val name: String,
    val ecosystem: String,
)

@Serializable
data class OsvQueryResponse(
    val vulns: List<OsvVuln> = emptyList(),
)

@Serializable
data class OsvVuln(
    val id: String,
    val summary: String? = null,
    val details: String? = null,
    val aliases: List<String> = emptyList(),
    val modified: String? = null,
    val published: String? = null,
    val severity: List<OsvSeverity> = emptyList(),
    val affected: List<OsvAffected> = emptyList(),
    val references: List<OsvReference> = emptyList(),
    @SerialName("database_specific") val databaseSpecific: JsonObject? = null,
)

@Serializable
data class OsvSeverity(
    val type: String,
    val score: String,
)

@Serializable
data class OsvAffected(
    val ranges: List<OsvRange> = emptyList(),
)

@Serializable
data class OsvRange(
    val type: String? = null,
    val events: List<Map<String, String>> = emptyList(),
)

@Serializable
data class OsvReference(
    val type: String? = null,
    val url: String,
)
