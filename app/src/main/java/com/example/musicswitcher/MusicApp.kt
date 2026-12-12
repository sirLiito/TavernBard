package com.example.musicswitcher

import android.app.Application
import androidx.room.Room
import com.example.musicswitcher.data.AppDatabase
import com.example.musicswitcher.data.ImageStore
import com.example.musicswitcher.data.MIGRATION_1_2
import com.example.musicswitcher.spotify.SpotifyAuth
import com.example.musicswitcher.spotify.SpotifyPlayer

/** One instance per process; owns everything that must exist only once. */
class MusicApp : Application() {
    val database: AppDatabase by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, "musicswitcher.db")
            .addMigrations(MIGRATION_1_2)
            .build()
    }
    val images by lazy { ImageStore(this) }
    val spotifyAuth by lazy { SpotifyAuth(this) }
    val spotifyPlayer by lazy { SpotifyPlayer(spotifyAuth) }
}
