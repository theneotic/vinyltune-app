package com.theneotic.vinyltune.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.theneotic.vinyltune.core.database.dao.*
import com.theneotic.vinyltune.core.database.entity.*

@Database(
    entities = [
        SongEntity::class,
        PlaybackEventEntity::class,
        PlaylistEntity::class,
        PlaylistSongCrossRef::class,
        TagEntity::class,
        SongTagCrossRef::class,
        ScrobbleQueueEntity::class,
        DownloadEntity::class,
        YouTubeAccountEntity::class,
        MusicRecognitionEntity::class,
        AppearanceConfigEntity::class,
        DailyStatEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class VinyltuneDatabase : RoomDatabase() {

    abstract fun songDao(): SongDao
    abstract fun playbackEventDao(): PlaybackEventDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun scrobbleDao(): ScrobbleDao
    abstract fun downloadDao(): DownloadDao
    abstract fun youtubeAccountDao(): YouTubeAccountDao
    abstract fun musicRecognitionDao(): MusicRecognitionDao
    abstract fun appearanceConfigDao(): AppearanceConfigDao
    abstract fun statsDao(): StatsDao


    companion object {
        @Volatile
        private var INSTANCE: VinyltuneDatabase? = null

        fun getInstance(context: Context): VinyltuneDatabase {
            return INSTANCE ?: synchronized(this) {
                val oldDb = context.getDatabasePath("vinylogue.db")
                val newDb = context.getDatabasePath("vinyltune.db")
                if (oldDb.exists() && !newDb.exists()) {
                    try {
                        oldDb.copyTo(newDb, overwrite = true)
                        val oldWal = java.io.File(oldDb.parent, "vinylogue.db-wal")
                        val newWal = java.io.File(newDb.parent, "vinyltune.db-wal")
                        if (oldWal.exists()) oldWal.copyTo(newWal, overwrite = true)
                        val oldShm = java.io.File(oldDb.parent, "vinylogue.db-shm")
                        val newShm = java.io.File(newDb.parent, "vinyltune.db-shm")
                        if (oldShm.exists()) oldShm.copyTo(newShm, overwrite = true)
                    } catch (_: Exception) {}
                }
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VinyltuneDatabase::class.java,
                    "vinyltune.db"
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
