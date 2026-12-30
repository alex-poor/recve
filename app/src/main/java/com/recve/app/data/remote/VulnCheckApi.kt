package com.recve.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

/**
 * VulnCheck Community KEV — a broader "known exploited" feed than CISA KEV, used to widen the
 * exploitation signal in ranking. Requires a free Bearer token; page-based pagination
 * (`_meta.total_pages`). https://docs.vulncheck.com/community/vulncheck-kev/schema
 */
interface VulnCheckApi {
    @GET("v3/index/vulncheck-kev")
    suspend fun kev(
        @Header("Authorization") authorization: String,
        @Query("page") page: Int,
        @Query("limit") limit: Int = 1000,
    ): VulnCheckKevResponse
}

@Serializable
data class VulnCheckKevResponse(
    @SerialName("_meta") val meta: VulnCheckMeta? = null,
    val data: List<VulnCheckKevItem> = emptyList(),
)

@Serializable
data class VulnCheckMeta(
    val page: Int = 1,
    @SerialName("total_pages") val totalPages: Int = 1,
)

@Serializable
data class VulnCheckKevItem(
    /** One record can cover several CVEs. */
    val cve: List<String> = emptyList(),
)
