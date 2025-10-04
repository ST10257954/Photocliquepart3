package com.example.photoclique

data class AlbumImage(
    val albumImageId: String = "",
    val albumId: String = "",
    val uploaderUserEmail: String = "",
    val imageDescription: String = "",
    val imageBase64: String = "",
    val createdAt: Long = 0L
)
