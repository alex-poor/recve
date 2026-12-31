package com.recve.app.di

import android.content.Context
import androidx.room.Room
import com.recve.app.data.local.AppDatabase
import com.recve.app.data.local.MIGRATION_3_4
import com.recve.app.data.local.MIGRATION_4_5
import com.recve.app.data.remote.EpssApi
import com.recve.app.data.remote.KevApi
import com.recve.app.data.remote.OsvApi
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.recve.app.BuildConfig
import com.recve.app.data.remote.GithubApi
import com.recve.app.data.remote.GithubAuthApi
import com.recve.app.data.remote.NvdApi
import com.recve.app.data.remote.VulnCheckApi
import com.recve.app.data.repository.GithubRepository
import com.recve.app.data.repository.GithubTokenStore
import com.recve.app.data.repository.VulnRepository
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit

/**
 * Minimal manual dependency container. Deliberately framework-free (no Hilt/Dagger) to keep
 * the build simple and the dependency graph obvious for an F-Droid-friendly, auditable app.
 */
object ServiceLocator {

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val jsonMediaType = "application/json".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            // Feed refresh hydrates many OSV vuln records in parallel; the default per-host
            // cap of 5 would serialise them, so raise it to match OSV_HYDRATE_CONCURRENCY.
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 32 })
            .addInterceptor { chain ->
                // Generic UA — identifies the app without leaking anything user-specific.
                val request = chain.request().newBuilder()
                    .header("User-Agent", "recve/${BuildConfig.VERSION_NAME} (Android)")
                    .build()
                chain.proceed(request)
            }
            .addInterceptor(
                HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC },
            )
            .build()
    }

    private fun retrofit(baseUrl: String): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory(jsonMediaType))
            .build()

    private val osvApi: OsvApi by lazy {
        retrofit("https://api.osv.dev/").create(OsvApi::class.java)
    }
    private val epssApi: EpssApi by lazy {
        retrofit("https://api.first.org/").create(EpssApi::class.java)
    }
    private val kevApi: KevApi by lazy {
        retrofit("https://www.cisa.gov/").create(KevApi::class.java)
    }
    private val nvdApi: NvdApi by lazy {
        retrofit("https://services.nvd.nist.gov/").create(NvdApi::class.java)
    }
    private val vulnCheckApi: VulnCheckApi by lazy {
        retrofit("https://api.vulncheck.com/").create(VulnCheckApi::class.java)
    }
    private val githubAuthApi: GithubAuthApi by lazy {
        retrofit("https://github.com/").create(GithubAuthApi::class.java)
    }
    private val githubApi: GithubApi by lazy {
        retrofit("https://api.github.com/").create(GithubApi::class.java)
    }

    private val database: AppDatabase by lazy {
        Room.databaseBuilder(appContext, AppDatabase::class.java, "recve.db")
            // The watchlist (GitHub-imported) is expensive to rebuild, so schema changes must
            // migrate, never wipe. Register a migration for every version bump; the destructive
            // fallback stays only as a guard for unexpected/older paths with no migration.
            .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
            .fallbackToDestructiveMigration()
            .build()
    }

    val repository: VulnRepository by lazy {
        VulnRepository(
            osv = osvApi,
            nvd = nvdApi,
            epssApi = epssApi,
            kevApi = kevApi,
            vulnCheckApi = vulnCheckApi,
            watchDao = database.watchDao(),
            feedCacheDao = database.feedCacheDao(),
            dismissedDao = database.dismissedVulnDao(),
            json = json,
            nvdApiKey = BuildConfig.NVD_API_KEY,
            vulnCheckToken = BuildConfig.VULNCHECK_API_TOKEN,
        )
    }

    private val githubTokenStore: GithubTokenStore by lazy { GithubTokenStore(appContext) }

    val githubRepository: GithubRepository by lazy {
        GithubRepository(githubAuthApi, githubApi, githubTokenStore, database.watchDao())
    }
}
