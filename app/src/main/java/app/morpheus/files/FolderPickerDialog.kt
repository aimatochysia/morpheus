package app.morpheus.files

import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The folder shared between Morpheus and the user: unzip programs here to run them. */
object SharedFolder {
    @JvmStatic
    fun path(): File = File(Environment.getExternalStorageDirectory(), "Morpheus")
}

private data class Place(val label: String, val path: String, val icon: ImageVector)

private fun devicePlaces(context: Context): List<Place> {
    val places = mutableListOf<Place>()
    val primary = Environment.getExternalStorageDirectory()
    places += Place("Internal storage", primary.path, Icons.Filled.PhoneAndroid)
    places += Place("Morpheus shared folder", SharedFolder.path().path, Icons.Filled.FolderShared)
    places += Place("Download", File(primary, Environment.DIRECTORY_DOWNLOADS).path, Icons.Filled.Download)
    places += Place("Documents", File(primary, Environment.DIRECTORY_DOCUMENTS).path, Icons.Filled.Description)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val sm = context.getSystemService(android.os.storage.StorageManager::class.java)
        sm?.storageVolumes?.filter { !it.isPrimary }?.forEach { volume ->
            val dir = volume.directory ?: return@forEach
            val label = volume.getDescription(context) ?: dir.name
            val icon = if (volume.isRemovable && label.contains("USB", ignoreCase = true)) Icons.Filled.Usb else Icons.Filled.SdStorage
            places += Place(label, dir.path, icon)
        }
    }
    return places
}

private data class Entry(val name: String, val path: String, val isDirectory: Boolean)

private fun list(path: String, showHidden: Boolean): List<Entry>? {
    val dir = File(path)
    val children = dir.listFiles() ?: return null
    return children
        .filter { showHidden || !it.name.startsWith(".") }
        .map { Entry(it.name, it.path, it.isDirectory) }
        .sortedWith(compareBy<Entry>({ !it.isDirectory }, { it.name.lowercase() }))
}

private fun parentOf(path: String): String? = File(path).parentFile?.path

/**
 * A Windows-style folder picker: address bar, back/forward/up, a side pane with favorites,
 * recent folders and the device's storage, and the folder's contents. It opens in the folder
 * used last and remembers the chosen folder. Needs all-files access to list outside the app.
 *
 * Mouse and keyboard: click a folder to open it, Alt+Left/Right for back/forward, Alt+Up for
 * the parent folder, Enter in the address bar to go there, Esc to cancel.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderPickerDialog(
    title: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    initialPath: String? = null,
) {
    val context = LocalContext.current
    val places = remember { FolderPlaces.of(context) }
    val device = remember { devicePlaces(context) }
    val start = remember {
        listOfNotNull(initialPath, places.lastUsed(), Environment.getExternalStorageDirectory().path)
            .firstOrNull { File(it).isDirectory } ?: "/"
    }
    var current by remember { mutableStateOf(FolderPlaces.normalize(start)) }
    val back = remember { mutableStateListOf<String>() }
    val forward = remember { mutableStateListOf<String>() }
    var address by remember { mutableStateOf(current) }
    var showHidden by remember { mutableStateOf(false) }
    var favorites by remember { mutableStateOf(places.favorites()) }
    var recent by remember { mutableStateOf(places.recent()) }
    var refresh by remember { mutableIntStateOf(0) }
    var newFolderOpen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun go(path: String, record: Boolean = true) {
        val target = FolderPlaces.normalize(path)
        if (!File(target).isDirectory) {
            error = "Can't open $target"
            return
        }
        if (record && target != current) {
            back.add(current)
            forward.clear()
        }
        error = null
        current = target
        address = target
    }
    fun goBack() { back.removeLastOrNull()?.let { forward.add(current); go(it, record = false) } }
    fun goForward() { forward.removeLastOrNull()?.let { back.add(current); go(it, record = false) } }
    fun goUp() { parentOf(current)?.let { go(it) } }

    val entries by produceState<List<Entry>?>(initialValue = null, current, showHidden, refresh) {
        value = withContext(Dispatchers.IO) { list(current, showHidden) }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.9f)
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when {
                        e.isAltPressed && e.key == Key.DirectionLeft -> { goBack(); true }
                        e.isAltPressed && e.key == Key.DirectionRight -> { goForward(); true }
                        e.isAltPressed && e.key == Key.DirectionUp -> { goUp(); true }
                        e.key == Key.Escape -> { onDismiss(); true }
                        else -> false
                    }
                },
        ) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))

                // Toolbar and address bar
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = ::goBack, enabled = back.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    IconButton(onClick = ::goForward, enabled = forward.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Forward") }
                    IconButton(onClick = ::goUp, enabled = parentOf(current) != null) { Icon(Icons.Filled.ArrowUpward, "Up") }
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { go(address) }),
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { e ->
                                if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                                    go(address); true
                                } else false
                            },
                    )
                    val isFav = current in favorites
                    IconButton(onClick = {
                        places.toggleFavorite(current)
                        favorites = places.favorites()
                    }) {
                        Icon(if (isFav) Icons.Filled.Star else Icons.Filled.StarBorder, if (isFav) "Remove from favorites" else "Add to favorites")
                    }
                    IconButton(onClick = { newFolderOpen = true }) { Icon(Icons.Filled.CreateNewFolder, "New folder") }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                Row(Modifier.weight(1f)) {
                    // Side pane
                    LazyColumn(Modifier.width(230.dp).fillMaxHeight()) {
                        if (favorites.isNotEmpty()) {
                            item { PaneHeader("Favorites") }
                            items(favorites) { p -> PaneItem(File(p).name.ifEmpty { p }, p, Icons.Filled.Star, p == current) { go(p) } }
                        }
                        if (recent.isNotEmpty()) {
                            item { PaneHeader("Recent") }
                            items(recent) { p -> PaneItem(File(p).name.ifEmpty { p }, p, Icons.Filled.History, p == current) { go(p) } }
                        }
                        item { PaneHeader("This device") }
                        items(device) { place -> PaneItem(place.label, place.path, place.icon, place.path == current) { go(place.path) } }
                    }
                    VerticalDivider(Modifier.padding(horizontal = 8.dp))
                    // Folder contents
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        val list = entries
                        when {
                            list == null -> Text(
                                "This folder can't be read. Allow Morpheus to access all files in Android settings.",
                                modifier = Modifier.padding(16.dp),
                            )
                            list.isEmpty() -> Text("This folder is empty.", modifier = Modifier.padding(16.dp))
                            else -> LazyColumn(Modifier.fillMaxSize()) {
                                items(list, key = { it.path }) { entry ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(enabled = entry.isDirectory, onClick = { go(entry.path) })
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                    ) {
                                        Icon(
                                            if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                            null,
                                            tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            entry.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (entry.isDirectory) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showHidden = !showHidden }) { Text(if (showHidden) "Hide hidden folders" else "Show hidden folders") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(onClick = {
                        places.markUsed(current)
                        recent = places.recent()
                        onPick(current)
                    }) { Text("Select this folder") }
                }
            }
        }
    }

    if (newFolderOpen) {
        var name by remember { mutableStateOf("New folder") }
        AlertDialog(
            onDismissRequest = { newFolderOpen = false },
            title = { Text("New folder") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val dir = File(current, name.trim())
                    if (name.isNotBlank() && (dir.isDirectory || dir.mkdirs())) {
                        newFolderOpen = false
                        refresh++
                        go(dir.path)
                    } else {
                        error = "Can't create ${dir.path}"
                        newFolderOpen = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { newFolderOpen = false }) { Text("Cancel") } },
        )
    }

    LaunchedEffect(Unit) {
        // The shared folder should exist so it can be opened from the side pane.
        withContext(Dispatchers.IO) { runCatching { SharedFolder.path().mkdirs() } }
    }
}

@Composable
private fun PaneHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaneItem(label: String, path: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Icon(icon, null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(path, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}
