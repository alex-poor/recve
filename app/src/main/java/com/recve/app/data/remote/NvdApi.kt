package com.recve.app.data.remote

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

/**
 * NVD 2.0 APIs — https://nvd.nist.gov/developers
 *  - cves/2.0 with cpeName returns CVEs whose applicability configurations match that CPE,
 *    including version-range rules (the hard part NVD solves for products).
 *  - cpes/2.0 is the CPE dictionary, used to turn a product name into a concrete CPE.
 *
 * apiKey is optional (raises the rate limit); a null header is omitted by Retrofit.
 */
interface NvdApi {
    @GET("rest/json/cves/2.0")
    suspend fun cves(
        @Header("apiKey") apiKey: String?,
        @Query("cpeName") cpeName: String,
        @Query("resultsPerPage") resultsPerPage: Int = 200,
    ): NvdCveResponse

    @GET("rest/json/cpes/2.0")
    suspend fun cpes(
        @Header("apiKey") apiKey: String?,
        @Query("keywordSearch") keyword: String,
        @Query("resultsPerPage") resultsPerPage: Int = 50,
    ): NvdCpeResponse
}

@Serializable
data class NvdCveResponse(
    val vulnerabilities: List<NvdVulnerability> = emptyList(),
    val totalResults: Int = 0,
)

@Serializable
data class NvdVulnerability(val cve: NvdCve)

@Serializable
data class NvdCve(
    val id: String,
    val published: String? = null,
    val lastModified: String? = null,
    val descriptions: List<NvdLangValue> = emptyList(),
    val metrics: NvdMetrics? = null,
    val references: List<NvdReference> = emptyList(),
)

@Serializable
data class NvdLangValue(val lang: String, val value: String)

@Serializable
data class NvdReference(val url: String)

@Serializable
data class NvdMetrics(
    val cvssMetricV31: List<NvdCvssMetric> = emptyList(),
    val cvssMetricV30: List<NvdCvssMetric> = emptyList(),
    val cvssMetricV2: List<NvdCvssMetric> = emptyList(),
)

@Serializable
data class NvdCvssMetric(
    val cvssData: NvdCvssData? = null,
    val baseSeverity: String? = null,
)

@Serializable
data class NvdCvssData(
    val baseScore: Double? = null,
    val vectorString: String? = null,
    val baseSeverity: String? = null,
)

@Serializable
data class NvdCpeResponse(
    val products: List<NvdCpeProduct> = emptyList(),
    val totalResults: Int = 0,
)

@Serializable
data class NvdCpeProduct(val cpe: NvdCpe)

@Serializable
data class NvdCpe(
    val cpeName: String,
    val cpeNameId: String? = null,
    val deprecated: Boolean = false,
    val titles: List<NvdCpeTitle> = emptyList(),
)

@Serializable
data class NvdCpeTitle(val title: String, val lang: String)
