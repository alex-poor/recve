package com.recve.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** github.com OAuth device-flow endpoints (no client secret required). */
interface GithubAuthApi {
    @Headers("Accept: application/json")
    @FormUrlEncoded
    @POST("login/device/code")
    suspend fun deviceCode(
        @Field("client_id") clientId: String,
        @Field("scope") scope: String,
    ): DeviceCodeResponse

    @Headers("Accept: application/json")
    @FormUrlEncoded
    @POST("login/oauth/access_token")
    suspend fun accessToken(
        @Field("client_id") clientId: String,
        @Field("device_code") deviceCode: String,
        @Field("grant_type") grantType: String = "urn:ietf:params:oauth:grant-type:device_code",
    ): AccessTokenResponse
}

/** api.github.com REST endpoints we use for the import. */
interface GithubApi {
    @Headers("Accept: application/vnd.github+json", "X-GitHub-Api-Version: 2022-11-28")
    @GET("user/repos")
    suspend fun repos(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
        @Query("sort") sort: String = "pushed",
        @Query("affiliation") affiliation: String = "owner,collaborator,organization_member",
    ): List<GithubRepo>

    @Headers("Accept: application/vnd.github+json", "X-GitHub-Api-Version: 2022-11-28")
    @GET("repos/{owner}/{repo}/dependency-graph/sbom")
    suspend fun sbom(
        @Header("Authorization") authorization: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
    ): SbomResponse
}

@Serializable
data class DeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    @SerialName("expires_in") val expiresIn: Int = 900,
    val interval: Int = 5,
)

@Serializable
data class AccessTokenResponse(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("token_type") val tokenType: String? = null,
    val scope: String? = null,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
    val interval: Int? = null,
)

@Serializable
data class GithubRepo(
    @SerialName("full_name") val fullName: String,
    @SerialName("private") val isPrivate: Boolean = false,
    val archived: Boolean = false,
    val fork: Boolean = false,
)

@Serializable
data class SbomResponse(val sbom: Sbom)

@Serializable
data class Sbom(val packages: List<SbomPackage> = emptyList())

@Serializable
data class SbomPackage(
    val name: String? = null,
    @SerialName("versionInfo") val versionInfo: String? = null,
    @SerialName("externalRefs") val externalRefs: List<SbomExternalRef> = emptyList(),
)

@Serializable
data class SbomExternalRef(
    @SerialName("referenceCategory") val referenceCategory: String? = null,
    @SerialName("referenceType") val referenceType: String? = null,
    @SerialName("referenceLocator") val referenceLocator: String? = null,
)
