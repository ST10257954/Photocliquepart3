package com.example.photoclique

import com.google.firebase.auth.FirebaseAuth

/**
 * Encapsulates the REST calls needed to upload an image + log activity.
 */
class UploadRepository {

    private val api = FirebaseRestApi.service

    /**
     * Uploads one image (already Base64) to REST and logs an activity entry.
     */
    suspend fun uploadImageToAlbum(
        albumId: String,
        uploaderEmail: String,
        description: String,
        imageBase64: String
    ) {
        val now = System.currentTimeMillis()
        val imageId = now.toString()

        // 1) Write image
        val image = AlbumImage(
            albumImageId = imageId,
            albumId = albumId,
            uploaderUserEmail = uploaderEmail,
            imageDescription = description,
            imageBase64 = imageBase64,
            createdAt = now
        )
        api.putImage(albumId, imageId, image)

        // 2) Log activity
        val eventId = (now + 1).toString()
        val ev = AlbumActivityEvent(
            eventId = eventId,
            albumId = albumId,
            type = "upload",
            actorEmail = uploaderEmail,
            message = "$uploaderEmail added a memory to your album",
            createdAt = now
        )
        api.putActivity(albumId, eventId, ev)
    }
}
