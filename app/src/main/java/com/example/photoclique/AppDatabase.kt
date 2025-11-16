package com.example.photoclique

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase   // <-- this is the missing import
import java.util.concurrent.Executors

@Database(
    entities = [PendingUploadEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun pendingUploadDao(): PendingUploadDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context).also { INSTANCE = it }
            }

        private fun build(context: Context): AppDatabase {
            val tag = "Room/Photoclique"
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "photoclique.db"
            )
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        Log.i(tag, "onCreate(): photoclique.db created")
                    }
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        Log.i(tag, "onOpen(): photoclique.db opened")
                    }
                })
                .setQueryCallback({ sql, args ->
                    Log.d(tag, "SQL: $sql | args=$args")
                }, Executors.newSingleThreadExecutor())
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
