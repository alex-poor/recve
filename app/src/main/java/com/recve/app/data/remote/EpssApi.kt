package com.recve.app.data.remote

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * FIRST.org EPSS API — https://www.first.org/epss/api
 * EPSS = probability (0..1) a CVE will be exploited in the next 30 days. Updated daily.
 */
interface EpssApi {
    @GET("data/v1/epss")
    suspend fun epss(@Query("cve") cves: String): EpssResponse
}

@Serializable
data class EpssResponse(
    val data: List<EpssItem> = emptyList(),
)

@Serializable
data class EpssItem(
    val cve: String,
    val epss: String? = null,
    val percentile: String? = null,
)
