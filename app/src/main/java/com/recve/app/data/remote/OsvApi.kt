package com.recve.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * OSV.dev query API — https://google.github.io/osv.dev/post-v1-query/
 *
 *  - [query] returns every vulnerability (with full detail) affecting one package.
 *  - [queryBatch] takes many packages in one request but returns only id/modified *stubs*
 *    (https://google.github.io/osv.dev/post-v1-querybatch/); hydrate each unique id with [vuln].
 *  - [vuln] returns the full record for one vulnerability id.
 */
interface OsvApi {
    @POST("v1/query")
    suspend fun query(@Body body: OsvQueryRequest): OsvQueryResponse

    @POST("v1/querybatch")
    suspend fun queryBatch(@Body body: OsvBatchRequest): OsvBatchResponse

    @GET("v1/vulns/{id}")
    suspend fun vuln(@Path("id") id: String): OsvVuln
}

@Serializable
data class OsvBatchRequest(
    val queries: List<OsvQueryRequest>,
)

@Serializable
data class OsvBatchResponse(
    val results: List<OsvBatchResult> = emptyList(),
)

@Serializable
data class OsvBatchResult(
    val vulns: List<OsvVulnStub> = emptyList(),
    @SerialName("next_page_token") val nextPageToken: String? = null,
)

/** querybatch returns only the id (and modified timestamp); full detail comes from [OsvApi.vuln]. */
@Serializable
data class OsvVulnStub(
    val id: String,
    val modified: String? = null,
)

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
