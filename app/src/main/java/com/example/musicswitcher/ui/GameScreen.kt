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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import coil3.compose.AsyncImage
import com.example.musicswitcher.data.GameDao
import com.example.musicswitcher.data.GameWithOptions
import com.example.musicswitcher.data.PlaylistOption
import com.example.musicswitcher.spotify.PlayResult
import com.example.musicswitcher.spotify.SpotifyPlayer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class GameViewModel(
    savedStateHandle: SavedStateHandle,
    dao: GameDao,
    private val player: SpotifyPlayer,
) : ViewModel() {
    private val gameId = savedStateHandle.toRoute<GameRoute>().gameId

    val game: StateFlow<GameWithOptions?> = dao.observeGame(gameId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val nowPlaying: StateFlow<String?> = player.nowPlaying

    /** One-off messages for the snackbar. */
    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    fun play(option: PlaylistOption) {
        viewModelScope.launch {
            val message = when (val result = player.play(option.contextUri, option.shuffle)) {
                PlayResult.Ok -> "Playing ${option.label}"
                is PlayResult.OkShuffleFailed ->
                    "Playing ${option.label}, but Spotify refused to change shuffle (${result.detail})"
                PlayResult.NotLoggedIn -> "Connect Spotify first (button on the Games screen)"
                PlayResult.NoDevice -> "No active Spotify device. Open Spotify and start any song once, then try again."
                PlayResult.PremiumRequired -> "Spotify Premium is required to control playback"
                is PlayResult.Error -> result.message
            }
            _events.send(message)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    vm: GameViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val gameState by vm.game.collectAsStateWithLifecycle()
    val nowPlaying by vm.nowPlaying.collectAsStateWithLifecycle()
    val data = gameState
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.events.collect { message ->
            snackbar.currentSnackbarData?.dismiss()
            launch { snackbar.showSnackbar(message) }   // separate coroutine so quick taps are not delayed
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(data?.game?.name ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (data != null) TextButton(onClick = { onEdit(data.game.id) }) { Text("Edit") }
                },
            )
        },
    ) { padding ->
        if (data != null) {
            if (data.options.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No playlist options yet. Tap Edit to add some.", textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(data.options.sortedBy { it.id }, key = { it.id }) { option ->
                        OptionRow(
                            option,
                            isPlaying = option.contextUri == nowPlaying,
                            onClick = { vm.play(option) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(option: PlaylistOption, isPlaying: Boolean, onClick: () -> Unit) {
    val path = option.imagePath
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (path == null) MaterialTheme.colorScheme.primaryContainer else Color.Black,
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp),
    ) {
        Box(contentAlignment = Alignment.CenterStart) {
            if (path != null) {
                AsyncImage(
                    model = File(path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                // Dark fade so the white text stays readable on any picture.
                Box(
                    Modifier.matchParentSize().background(
                        Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.9f), Color.Transparent))
                    )
                )
            }
            Text(
                option.label,
                style = MaterialTheme.typography.titleLarge,
                color = if (path != null) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            if (isPlaying) {
                EqualizerIcon(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                )
            }
        }
    }
}
