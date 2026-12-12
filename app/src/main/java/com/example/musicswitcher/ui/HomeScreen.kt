package com.example.musicswitcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.example.musicswitcher.data.Game
import com.example.musicswitcher.data.GameDao
import com.example.musicswitcher.data.GameWithOptions
import com.example.musicswitcher.spotify.SpotifyAuth
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.io.File

class HomeViewModel(dao: GameDao, private val auth: SpotifyAuth) : ViewModel() {
    /** null while loading. */
    val games: StateFlow<List<GameWithOptions>?> = dao.observeGames()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val loggedIn: StateFlow<Boolean> = auth.loggedIn

    fun connect() = auth.startLogin()
    fun disconnect() = auth.logout()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpen: (Long) -> Unit,
    onNewGame: () -> Unit,
    vm: HomeViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val gamesState by vm.games.collectAsStateWithLifecycle()
    val loggedIn by vm.loggedIn.collectAsStateWithLifecycle()
    val games = gamesState

    Scaffold(
        topBar = {
            TopAppBar(
                title = { },
                actions = {
                    TextButton(onClick = { if (loggedIn) vm.disconnect() else vm.connect() }) {
                        Text(if (loggedIn) "Disconnect Spotify" else "Connect Spotify")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewGame,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New game") },
            )
        },
    ) { padding ->
        when {
            games == null -> Unit
            games.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("No games yet. Tap New game to add one.", textAlign = TextAlign.Center)
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                // Extra bottom space so the button never covers the last row.
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(games, key = { it.game.id }) { item ->
                    GameRow(item.game, onClick = { onOpen(item.game.id) })
                }
            }
        }
    }
}

/** A tall row with the game's picture as background (if it has one). */
@Composable
private fun GameRow(game: Game, onClick: () -> Unit) {
    val path = game.imagePath
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (path == null) MaterialTheme.colorScheme.secondaryContainer else Color.Black,
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
    ) {
        Box {
            if (path != null) {
                AsyncImage(
                    model = File(path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                // Dark fade at the bottom so the white text stays readable on any picture.
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))
                    )
                )
            }
            Text(
                game.name,
                style = MaterialTheme.typography.headlineSmall,
                color = if (path != null) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            )
        }
    }
}
