package com.example.musicswitcher.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity
data class Game(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Absolute path of a picture copied into the app's private storage, or null. */
    val imagePath: String? = null,
)

@Entity(
    foreignKeys = [ForeignKey(
        entity = Game::class,
        parentColumns = ["id"],
        childColumns = ["gameId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("gameId")],
)
data class PlaylistOption(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val label: String,
    /** e.g. "spotify:playlist:37i9dQZF1DX..." (also accepts album and artist). */
    val contextUri: String,
    val shuffle: Boolean = false,
    val imagePath: String? = null,
)

/** Not a table: a game bundled with its playlist options. */
data class GameWithOptions(
    @Embedded val game: Game,
    @Relation(parentColumn = "id", entityColumn = "gameId")
    val options: List<PlaylistOption>,
)
