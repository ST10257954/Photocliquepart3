// app/src/main/java/com/example/photoclique/PendingUploadEntity.kt
package com.example.photoclique

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pending_uploads")
data class PendingUploadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val albumId: String,
    val uploaderEmail: String,
    val description: String,
    val base64: String,
    val createdAt: Long
)
