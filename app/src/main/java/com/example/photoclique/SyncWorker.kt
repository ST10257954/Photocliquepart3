// app/src/main/java/com/example/photoclique/SyncWorker.kt
package com.example.photoclique

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val db = AppDatabase.get(applicationContext)
        val repo = OfflineUploadRepository(
            db.pendingUploadDao(),
            FirebaseRestApi.service,
            applicationContext
        )
        return try {
            repo.drainQueue()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
