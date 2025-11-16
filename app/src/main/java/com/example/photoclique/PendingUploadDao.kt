// app/src/main/java/com/example/photoclique/PendingUploadDao.kt
package com.example.photoclique

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PendingUploadDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PendingUploadEntity)

    @Delete
    suspend fun delete(entity: PendingUploadEntity)

    @Query("SELECT * FROM pending_uploads ORDER BY createdAt ASC")
    suspend fun getAll(): List<PendingUploadEntity>
}
