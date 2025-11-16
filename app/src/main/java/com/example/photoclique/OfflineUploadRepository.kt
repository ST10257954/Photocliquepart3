// app/src/main/java/com/example/photoclique/OfflineUploadRepository.kt
package com.example.photoclique

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OfflineUploadRepository(
    private val dao: PendingUploadDao,
    private val api: FirebaseRestService,
    @Suppress("unused") private val appContext: Context
) {
    /** Queue one upload item locally. */
    suspend fun enqueue(entity: PendingUploadEntity) = withContext(Dispatchers.IO) {
        dao.insert(entity)
    }

    /** Push queued items to Firebase; delete each on success. Safe to call often. */
    suspend fun drainQueue() = withContext(Dispatchers.IO) {
        val items = dao.getAll()
        for (item in items) {
            try {
                // 1) upload image
                val now = System.currentTimeMillis()
                val imageId = now.toString()
                api.putImage(
                    albumId = item.albumId,
                    imageId = imageId,
                    image = AlbumImage(
                        albumImageId = imageId,
                        albumId = item.albumId,
                        uploaderUserEmail = item.uploaderEmail,
                        imageDescription = item.description,
                        imageBase64 = item.base64,
                        createdAt = item.createdAt
                    )
                )

                // 2) log activity
                api.putActivity(
                    albumId = item.albumId,
                    eventId = "ev_$now",
                    event = AlbumActivityEvent(
                        eventId = "ev_$now",
                        albumId = item.albumId,
                        type = "upload",
                        actorEmail = item.uploaderEmail,
                        message = "${item.uploaderEmail} added a memory to your album",
                        createdAt = now
                    )
                )

                // 3) remove from local queue
                dao.delete(item)
            } catch (_: Exception) {
                // leave it; WorkManager will retry later
            }
        }
    }
}
