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
data class AlbumMember(val email: String? = null, val role: String? = null, val joinedAt: Long? = null)
data class UserMembership(val albumId: String = "", val role: String = "", val joinedAt: Long = 0L)

