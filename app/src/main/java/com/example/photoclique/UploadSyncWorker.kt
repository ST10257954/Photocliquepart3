// app/src/main/java/com/example/photoclique/UploadSyncWorker.kt
package com.example.photoclique

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Drains pending uploads from Room and sends them to Firebase via REST.
 * Uses OfflineUploadRepository so the same logic is shared with foreground flows.
 */
class UploadSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = AppDatabase.get(applicationContext)
        val repo = OfflineUploadRepository(
            dao = db.pendingUploadDao(),
            api = FirebaseRestApi.service,
            appContext = applicationContext
        )
        return try {
            repo.drainQueue()   // uploads each item and deletes it on success
            Result.success()
        } catch (e: Exception) {
            // If anything fails, ask WorkManager to retry later
            Result.retry()
        }
    }
}
