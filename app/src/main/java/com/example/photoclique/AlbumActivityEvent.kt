package com.example.photoclique

data class AlbumActivityEvent(
    val eventId: String = "",
    val albumId: String = "",
    val type: String = "",           // "join" | "upload"
    val actorEmail: String = "",
    val message: String = "",        // e.g. "ashiv@... joined your album"
    val createdAt: Long = 0L
)
