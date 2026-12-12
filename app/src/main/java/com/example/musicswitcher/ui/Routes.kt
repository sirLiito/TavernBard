package com.example.musicswitcher.ui

import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable data class GameRoute(val gameId: Long)
@Serializable data class EditGameRoute(val gameId: Long = 0)   // 0 = create new
