package io.openjarvis.android.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ConversationEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class OpenJarvisDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var instance: OpenJarvisDatabase? = null

        fun getInstance(context: Context): OpenJarvisDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    OpenJarvisDatabase::class.java,
                    "openjarvis_chat.db",
                ).build().also { instance = it }
            }
    }
}
