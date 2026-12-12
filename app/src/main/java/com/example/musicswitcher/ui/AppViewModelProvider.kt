package com.example.musicswitcher.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.musicswitcher.MusicApp

/** Tells Android how to construct each ViewModel (manual dependency injection). */
object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer { HomeViewModel(app().database.gameDao(), app().spotifyAuth) }
        initializer { GameViewModel(createSavedStateHandle(), app().database.gameDao(), app().spotifyPlayer) }
        initializer { GameEditViewModel(createSavedStateHandle(), app().database.gameDao(), app().images) }
    }
}

private fun CreationExtras.app(): MusicApp =
    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MusicApp
