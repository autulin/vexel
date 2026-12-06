package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedTopicSummaryEntity::class,
        CachedTopicDetailEntity::class,
        CachedReplyEntity::class,
        BrowseHistoryEntity::class,
        SearchHistoryEntity::class,
        FavoriteNodeEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun topicCacheDao(): TopicCacheDao
    abstract fun historyDao(): HistoryDao
    abstract fun favoriteNodeDao(): FavoriteNodeDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "v2reader_cache.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
