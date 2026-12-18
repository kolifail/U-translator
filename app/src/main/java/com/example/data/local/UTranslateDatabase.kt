package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TranslationHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class UTranslateDatabase : RoomDatabase() {
    abstract fun translationHistoryDao(): TranslationHistoryDao

    companion object {
        fun build(context: Context): UTranslateDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                UTranslateDatabase::class.java,
                "u_translate.db"
            ).build()
    }
}
