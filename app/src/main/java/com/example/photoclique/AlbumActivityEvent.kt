package com.example.photoclique

/**
 * Data class representing an activity event within an album.
 * Used to track and display user actions such as joining an album or uploading an image.
 */
data class AlbumActivityEvent(
    val eventId: String = "",       // Unique identifier for the activity event (Firebase key)
    val albumId: String = "",       // ID of the album this event is associated with
    val type: String = "",          // Type of activity (e.g., "join", "upload")
    val actorEmail: String = "",    // Email of the user who performed the action
    val message: String = "",       // Descriptive message displayed in the activity feed
    val createdAt: Long = 0L        // Timestamp when the event occurred
)
