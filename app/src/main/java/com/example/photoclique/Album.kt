package com.example.photoclique

data class Album(
    val albumId: String = "",
    val ownerUserEmail: String = "",
    val albumName: String = "",
    val albumDescription: String = "",
    val coverImageBase64: String = "",
    val joinCode: String = "",
    val createdAt: Long = 0L,
    val imgCover: String = ""
)
