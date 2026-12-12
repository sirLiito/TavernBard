package com.example.musicswitcher.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import coil3.compose.AsyncImage
import com.example.musicswitcher.data.Game
import com.example.musicswitcher.data.GameDao
import com.example.musicswitcher.data.ImageStore
import com.example.musicswitcher.data.PlaylistOption
import com.example.musicswitcher.spotify.SpotifyLinks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.saveable.rememberSaveable

data class OptionDraft(
    val key: Long,
    val label: String = "",
    val link: String = "",
    val imagePath: String? = null,
    val shuffle: Boolean = false,
)

data class GameEditState(
    val name: String = "",
    val imagePath: String? = null,
    val options: List<OptionDraft> = emptyList(),
    val isExisting: Boolean = false,
) {
    /** A link is fine if it is empty (the row is ignored) or recognised as a Spotify link. */
    val canSave: Boolean
        get() = name.isNotBlank() && options.all { it.link.isBlank() || SpotifyLinks.toContextUri(it.link) != null }
}

class GameEditViewModel(
    savedStateHandle: SavedStateHandle,
    private val dao: GameDao,
    private val images: ImageStore,
) : ViewModel() {
    private val gameId = savedStateHandle.toRoute<EditGameRoute>().gameId
    private var nextKey = 1L
    private var finished = false

    /** Pictures that are in the database when the editor opens (game picture and option pictures). */
    private var savedImages: Set<String> = emptySet()

    /** Pictures copied during this editing session. They are not in the database until saved. */
    private val newImages = mutableSetOf<String>()

    private val _state = MutableStateFlow(
        GameEditState(isExisting = gameId != 0L, options = listOf(OptionDraft(0)))
    )
    val state: StateFlow<GameEditState> = _state.asStateFlow()

    init {
        if (gameId != 0L) {
            viewModelScope.launch {
                dao.getGame(gameId)?.let { g ->
                    savedImages = (listOfNotNull(g.game.imagePath) + g.options.mapNotNull { it.imagePath }).toSet()
                    _state.value = GameEditState(
                        name = g.game.name,
                        imagePath = g.game.imagePath,
                        options = g.options.sortedBy { it.id }.map {
                            OptionDraft(nextKey++, it.label, it.contextUri, it.imagePath, it.shuffle)
                        },
                        isExisting = true,
                    )
                }
            }
        }
    }

    fun setName(name: String) { _state.update { it.copy(name = name) } }
    fun addOption() { _state.update { it.copy(options = it.options + OptionDraft(nextKey++)) } }

    fun removeOption(key: Long) {
        release(_state.value.options.firstOrNull { it.key == key }?.imagePath)
        _state.update { s -> s.copy(options = s.options.filter { it.key != key }) }
    }

    fun updateOption(key: Long, change: (OptionDraft) -> OptionDraft) {
        _state.update { s -> s.copy(options = s.options.map { if (it.key == key) change(it) else it }) }
    }

    // ---- pictures ----

    /** Copies a picked picture into the app's storage and remembers that it is new. */
    private suspend fun import(uri: Uri): String? = images.import(uri)?.also { newImages += it }

    /**
     * Called when a picture is replaced or removed in the draft. A picture copied during this session
     * is deleted at once. A picture that is already saved stays until the game is saved.
     */
    private fun release(path: String?) {
        if (path != null && newImages.remove(path)) images.delete(path)
    }

    fun setImage(uri: Uri) {
        viewModelScope.launch {
            val path = import(uri) ?: return@launch
            release(_state.value.imagePath)
            _state.update { it.copy(imagePath = path) }
        }
    }

    fun clearImage() {
        release(_state.value.imagePath)
        _state.update { it.copy(imagePath = null) }
    }

    fun setOptionImage(key: Long, uri: Uri) {
        viewModelScope.launch {
            val path = import(uri) ?: return@launch
            release(_state.value.options.firstOrNull { it.key == key }?.imagePath)
            updateOption(key) { it.copy(imagePath = path) }
        }
    }

    fun clearOptionImage(key: Long) {
        release(_state.value.options.firstOrNull { it.key == key }?.imagePath)
        updateOption(key) { it.copy(imagePath = null) }
    }

    // ---- saving and deleting ----

    fun save(onDone: () -> Unit) {
        val s = _state.value
        if (!s.canSave) return
        val options = s.options.mapNotNull { o ->
            val uri = SpotifyLinks.toContextUri(o.link)
            if (o.label.isBlank() || uri == null) null
            else PlaylistOption(
                gameId = gameId,
                label = o.label.trim(),
                contextUri = uri,
                imagePath = o.imagePath,
                shuffle = o.shuffle,
            )
        }
        // Only pictures of the rows that are really saved count as used.
        val used = (listOfNotNull(s.imagePath) + options.mapNotNull { it.imagePath }).toSet()
        viewModelScope.launch {
            dao.saveGame(Game(id = gameId, name = s.name.trim(), imagePath = s.imagePath), options)
            // Old pictures that nothing uses any more, plus new ones that ended up unused.
            (savedImages + newImages).filter { it !in used }.forEach { images.delete(it) }
            finished = true
            onDone()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            dao.deleteGame(gameId)   // the options are deleted with it (cascade)
            (savedImages + newImages).forEach { images.delete(it) }
            finished = true
            onDeleted()
        }
    }

    override fun onCleared() {
        // Left the editor without saving: throw away pictures copied during this session.
        if (!finished) newImages.forEach { images.delete(it) }
    }

    /** Moves an option one step up (delta = -1) or down (delta = +1). */
    fun moveOption(key: Long, delta: Int) {
        _state.update { s ->
            val from = s.options.indexOfFirst { it.key == key }
            val to = from + delta
            if (from < 0 || to !in s.options.indices) s
            else s.copy(options = s.options.toMutableList().apply { add(to, removeAt(from)) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameEditScreen(
    onDone: () -> Unit,
    onDeleted: () -> Unit,
    vm: GameEditViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var optionToRemove by rememberSaveable { mutableStateOf<Long?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setImage(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isExisting) "Edit game" else "New game") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { vm.save(onDone) }, enabled = state.canSave) { Text("Save") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = vm::setName,
                    label = { Text("Game name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item { Text("Picture", style = MaterialTheme.typography.titleMedium) }
            item {
                val path = state.imagePath
                if (path != null) {
                    AsyncImage(
                        model = File(path),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp)),
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(if (state.imagePath == null) "Choose picture" else "Change picture") }
                    if (state.imagePath != null) TextButton(onClick = vm::clearImage) { Text("Remove") }
                }
            }
            item { Text("Playlist options", style = MaterialTheme.typography.titleMedium) }
            itemsIndexed(state.options, key = { _, option -> option.key }) { index, option ->
                // Each option has its own launcher, so the result goes to this option and not to the game.
                val optionPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    if (uri != null) vm.setOptionImage(option.key, uri)
                }
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = option.label,
                                onValueChange = { v -> vm.updateOption(option.key) { it.copy(label = v) } },
                                label = { Text("Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { vm.moveOption(option.key, -1) },
                                enabled = index > 0,
                            ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up") }
                            IconButton(
                                onClick = { vm.moveOption(option.key, 1) },
                                enabled = index < state.options.lastIndex,
                            ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down") }
                            IconButton(onClick = {
                                // A completely empty row needs no confirmation.
                                val untouched = option.label.isBlank() && option.link.isBlank() && option.imagePath == null
                                if (untouched) vm.removeOption(option.key) else optionToRemove = option.key
                            }) { Icon(Icons.Default.Close, contentDescription = "Remove") }
                        }
                        val invalid = option.link.isNotBlank() && SpotifyLinks.toContextUri(option.link) == null
                        OutlinedTextField(
                            value = option.link,
                            onValueChange = { v -> vm.updateOption(option.key) { it.copy(link = v) } },
                            label = { Text("Spotify link") },
                            singleLine = true,
                            isError = invalid,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { vm.updateOption(option.key) { it.copy(shuffle = !it.shuffle) } },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = option.shuffle,
                                onCheckedChange = { v -> vm.updateOption(option.key) { it.copy(shuffle = v) } },
                            )
                            Text("Shuffle")
                        }
                        val path = option.imagePath
                        if (path != null) {
                            AsyncImage(
                                model = File(path),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(20.dp)),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                optionPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) { Text(if (option.imagePath == null) "Choose picture" else "Change picture") }
                            if (option.imagePath != null) {
                                TextButton(onClick = { vm.clearOptionImage(option.key) }) { Text("Remove") }
                            }
                        }
                    }
                }
            }
            item { OutlinedButton(onClick = vm::addOption) { Text("Add playlist option") } }
            if (state.isExisting) {
                item {
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Delete game") }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete game?") },
            text = { Text("The game and its playlist options will be removed.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(onDeleted) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    optionToRemove?.let { key ->
        val option = state.options.firstOrNull { it.key == key }
        if (option != null) {
            AlertDialog(
                onDismissRequest = { optionToRemove = null },
                title = { Text("Remove playlist option?") },
                text = {
                    Text(
                        if (option.label.isBlank()) "This option will be removed."
                        else "\"${option.label}\" will be removed."
                    )
                },
                confirmButton = {
                    TextButton(onClick = { vm.removeOption(key); optionToRemove = null }) { Text("Remove") }
                },
                dismissButton = {
                    TextButton(onClick = { optionToRemove = null }) { Text("Cancel") }
                },
            )
        }
    }
}