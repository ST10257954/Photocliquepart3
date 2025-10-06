package com.example.photoclique

/**
 * Data class representing a single image (photo) uploaded to an album.
 * Each image is linked to a specific album and contains metadata
 * about the uploader, description, and creation time.
 */
data class AlbumImage(
    val albumImageId: String = "",       // Unique identifier for the image (Firebase key)
    val albumId: String = "",            // ID of the album this image belongs to
    val uploaderUserEmail: String = "",  // Email of the user who uploaded the image
    val imageDescription: String = "",   // Optional description or caption added by the user
    val imageBase64: String = "",        // Base64-encoded image data stored in Firebase
    val createdAt: Long = 0L             // Timestamp of when the image was uploaded
)
