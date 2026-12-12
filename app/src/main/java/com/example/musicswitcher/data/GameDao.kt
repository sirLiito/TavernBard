package com.example.musicswitcher.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Transaction
    @Query("SELECT * FROM Game ORDER BY name COLLATE NOCASE")
    fun observeGames(): Flow<List<GameWithOptions>>

    @Transaction
    @Query("SELECT * FROM Game WHERE id = :id")
    fun observeGame(id: Long): Flow<GameWithOptions?>

    @Transaction
    @Query("SELECT * FROM Game WHERE id = :id")
    suspend fun getGame(id: Long): GameWithOptions?

    @Insert suspend fun insertGame(game: Game): Long
    @Update suspend fun updateGame(game: Game)
    @Insert suspend fun insertOptions(options: List<PlaylistOption>)

    @Query("DELETE FROM PlaylistOption WHERE gameId = :gameId")
    suspend fun deleteOptionsFor(gameId: Long)

    @Query("DELETE FROM Game WHERE id = :id")
    suspend fun deleteGame(id: Long)

    /** Inserts a new game (id == 0) or updates an existing one, replacing its options. */
    @Transaction
    suspend fun saveGame(game: Game, options: List<PlaylistOption>) {
        val id = if (game.id == 0L) {
            insertGame(game)
        } else {
            updateGame(game)
            deleteOptionsFor(game.id)
            game.id
        }
        insertOptions(options.map { it.copy(id = 0, gameId = id) })
    }
}
