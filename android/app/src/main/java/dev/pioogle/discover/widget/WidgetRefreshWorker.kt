package dev.pioogle.discover.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.glance.appwidget.updateAll

/**
 * Automatyczne odświeżanie widżetu (WorkManager, okres min. 15 min wg wymagań systemu).
 * Nie robi fetchu w tle – po prostu wymusza ponowne renderowanie z cache/pobraniem.
 */
class WidgetRefreshWorker(private val appContext: Context, workerParams: WorkerParameters) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        try {
            NewsWidget().updateAll(appContext)
        } catch (_: Exception) {
            // Widżet może nie istnieć (np. po reinstalacji) – ignorujemy.
        }
        return Result.success()
    }
}
