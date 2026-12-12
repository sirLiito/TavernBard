package com.example.musicswitcher.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `PlaylistOption` ADD COLUMN `shuffle` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `PlaylistOption` ADD COLUMN `imagePath` TEXT DEFAULT NULL")
    }
}

@Database(entities = [Game::class, PlaylistOption::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
}
