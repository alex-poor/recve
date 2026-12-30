package com.recve.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.recve.app.di.ServiceLocator
import com.recve.app.domain.model.Tier
import java.util.concurrent.TimeUnit

/**
 * Periodically re-queries the watchlist and raises a notification for newly-seen CRITICAL
 * items (KEV-listed or high importance). "Seen" ids are stored in SharedPreferences so the
 * same alert is not repeated.
 */
class RefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = ServiceLocator.repository
        val items = runCatching { repo.watchSnapshot() }.getOrDefault(emptyList())
        if (items.isEmpty()) return Result.success()

        val feed = runCatching { repo.feed(items) }.getOrElse { return Result.retry() }
        val critical = feed.filter { it.tier == Tier.CRITICAL }

        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN, emptySet()) ?: emptySet()
        val fresh = critical.filter { it.id !in seen }

        if (fresh.isNotEmpty()) {
            val top = fresh.first()
            val title = "${fresh.size} important new CVE${if (fresh.size > 1) "s" else ""}"
            val body = buildString {
                append(top.cveId ?: top.id)
                if (top.inKev) append(" · actively exploited (CISA KEV)")
                top.cvssScore?.let { append(" · CVSS ") ; append(it) }
                append("\n")
                append(top.summary)
            }
            Notifier.notifyImportant(applicationContext, title, body)
        }

        prefs.edit()
            .putStringSet(KEY_SEEN, (seen + critical.map { it.id }).toSet())
            .apply()

        return Result.success()
    }

    companion object {
        private const val PREFS = "recve_worker"
        private const val KEY_SEEN = "seen_critical_ids"
        private const val WORK_NAME = "recve_periodic_refresh"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
