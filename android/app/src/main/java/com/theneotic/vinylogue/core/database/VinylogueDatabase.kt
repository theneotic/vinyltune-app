package com.theneotic.vinylogue.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.theneotic.vinylogue.core.database.dao.*
import com.theneotic.vinylogue.core.database.entity.*

@Database(
    entities = [
        SongEntity::class,
        PlaybackEventEntity::class,
        PlaylistEntity::class,
        PlaylistSongCrossRef::class,
        TagEntity::class,
        SongTagCrossRef::class,
        ScrobbleQueueEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VinylogueDatabase : RoomDatabase() {

    abstract fun songDao(): SongDao
    abstract fun playbackEventDao(): PlaybackEventDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun scrobbleDao(): ScrobbleDao

    companion object {
        @Volatile
        private var INSTANCE: VinylogueDatabase? = null

        fun getInstance(context: Context): VinylogueDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VinylogueDatabase::class.java,
                    "vinylogue.db"
                )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
