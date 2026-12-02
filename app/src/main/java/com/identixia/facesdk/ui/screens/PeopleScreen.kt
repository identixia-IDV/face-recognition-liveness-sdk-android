package com.identixia.facesdk.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.identixia.facesdk.data.FaceRecord
import com.identixia.facesdk.data.FaceStore
import com.identixia.facesdk.data.ImageUtils
import com.identixia.facesdk.data.ImportQueue
import com.identixia.facesdk.data.ImportSource
import com.identixia.facesdk.ui.Routes
import com.identixia.facesdk.ui.rememberFolderPicker
import com.identixia.facesdk.ui.rememberGallery
import com.identixia.facesdk.ui.rememberMultiPhotoPicker
import com.identixia.facesdk.ui.components.EmptyState
import com.identixia.facesdk.ui.components.Eyebrow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** How the gallery is laid out. Remembered for the session, not persisted. */
private enum class PeopleView { List, Card }

/**
 * Everyone enrolled on this device.
 *
 * The header is deliberately thin. This page's job is the list, and every control that lives
 * permanently above it is a row of people the user cannot see — so the bulk-import entry
 * points moved into the add menu, and progress moved to a screen of its own.
 *
 * Rows are read a page at a time from SQLite rather than held in memory: a gallery the size a
 * customer would actually deploy is the interesting case, and a demo that only works at ten
 * records teaches the wrong thing.
 */
@Composable
fun PeopleScreen(nav: NavHostController) {
    val gallery = rememberGallery()
    val revision by gallery.revision.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var view by remember { mutableStateOf(PeopleView.List) }
    var people by remember { mutableStateOf<List<FaceRecord>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var totalAll by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    val pickPhotos = rememberMultiPhotoPicker { uris ->
        ImportQueue.offer(uris, ImportSource.PHOTOS)
        nav.navigate(Routes.IMPORT)
    }
    val pickFolder = rememberFolderPicker { tree ->
        scope.launch {
            val uris = withContext(Dispatchers.IO) { ImageUtils.listImagesInTree(context, tree) }
            ImportQueue.offer(uris, ImportSource.FOLDER)
            nav.navigate(Routes.IMPORT)
        }
    }

    LaunchedEffect(revision, query) {
        val page: List<FaceRecord>
        val matching: Int
        val everyone: Int
        withContext(Dispatchers.IO) {
            page = gallery.page(query, PAGE_SIZE, 0)
            matching = gallery.count(query)
            everyone = gallery.count()
        }
        people = page
        total = matching
        totalAll = everyone
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            PeopleHeader(
                total = total,
                totalAll = totalAll,
                query = query,
                onQuery = { query = it },
                view = view,
                onView = { view = it },
                canClear = totalAll > 0,
                onClearAll = { confirmClear = true },
            )

            if (people.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Groups,
                    title = if (query.isBlank()) "Nobody enrolled yet" else "No match for \"$query\"",
                    body = if (query.isBlank())
                        "Enroll a face and it becomes searchable here, and in every 1:N identify."
                    else "Try a shorter search, or clear it to see everyone.",
                    action = if (query.isBlank()) ({
                        Button(onClick = { nav.navigate(Routes.ENROLL) }) { Text("Enroll a face") }
                    }) else ({
                        TextButton(onClick = { query = "" }) { Text("Clear search") }
                    }),
                )
            } else when (view) {
                PeopleView.List -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(people, key = { it.id }) { person ->
                        PersonRow(person) { nav.navigate(Routes.person(person.id)) }
                    }
                }

                PeopleView.Card -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    gridItems(people, key = { it.id }) { person ->
                        PersonTile(person) { nav.navigate(Routes.person(person.id)) }
                    }
                }
            }
        }

        // Tapping anywhere closes the menu. Without this a speed dial is a trap: the only
        // way out is the button you did not want to press.
        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(140)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    ) { menuOpen = false }
            )
        }

        AddPersonDial(
            open = menuOpen,
            onToggle = { menuOpen = !menuOpen },
            onCamera = { menuOpen = false; nav.navigate(Routes.ENROLL) },
            onPhotos = { menuOpen = false; pickPhotos() },
            onFolder = { menuOpen = false; pickFolder() },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete the whole gallery?") },
            text = {
                Text(
                    "All $totalAll enrolled people, their templates and their saved images are " +
                        "removed from this device. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { withContext(Dispatchers.IO) { gallery.deleteAll() } }
                        confirmClear = false
                    },
                ) { Text("Delete everyone") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Keep them") }
            },
        )
    }
}

@Composable
private fun PeopleHeader(
    total: Int,
    totalAll: Int,
    query: String,
    onQuery: (String) -> Unit,
    view: PeopleView,
    onView: (PeopleView) -> Unit,
    canClear: Boolean,
    onClearAll: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Enrolled gallery")
                Spacer(Modifier.height(4.dp))
                Text(
                    if (query.isBlank()) "People · $totalAll" else "$total of $totalAll",
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            ViewToggle(view, onView)
            if (canClear) {
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onClearAll) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = "Delete everyone",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text("Search name or note") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
    }
}

/** List or card. Two icons in one pill, so it reads as a choice rather than two buttons. */
@Composable
private fun ViewToggle(view: PeopleView, onView: (PeopleView) -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.padding(3.dp)) {
            ToggleCell(
                icon = Icons.Rounded.ViewList,
                label = "List view",
                selected = view == PeopleView.List,
                onClick = { onView(PeopleView.List) },
            )
            ToggleCell(
                icon = Icons.Rounded.GridView,
                label = "Card view",
                selected = view == PeopleView.Card,
                onClick = { onView(PeopleView.Card) },
            )
        }
    }
}

@Composable
private fun ToggleCell(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else androidx.compose.ui.graphics.Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(36.dp),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * The add-a-person menu: camera, photos, folder.
 *
 * Icons only, because the three are a well-known set and a column of labelled buttons over
 * the list is more furniture than the choice deserves. Each still carries a content
 * description, so the labels exist for anyone using a screen reader.
 */
@Composable
private fun AddPersonDial(
    open: Boolean,
    onToggle: () -> Unit,
    onCamera: () -> Unit,
    onPhotos: () -> Unit,
    onFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rotation by animateFloatAsState(
        targetValue = if (open) 135f else 0f,
        animationSpec = tween(220),
        label = "dial",
    )
    Column(modifier, horizontalAlignment = Alignment.End) {
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.7f),
            exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.7f),
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DialAction(Icons.Rounded.FolderOpen, "Enroll from a folder", onFolder)
                DialAction(Icons.Rounded.PhotoLibrary, "Enroll from photos", onPhotos)
                DialAction(Icons.Rounded.PhotoCamera, "Enroll from the camera", onCamera)
                Spacer(Modifier.height(4.dp))
            }
        }
        FloatingActionButton(onClick = onToggle) {
            Icon(
                Icons.Rounded.PersonAdd,
                contentDescription = if (open) "Close the add menu" else "Add a person",
                modifier = Modifier.rotate(rotation),
            )
        }
    }
}

@Composable
private fun DialAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    SmallFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}

/** The dense row. Most galleries are read by name, and a name list fits three times as many. */
@Composable
private fun PersonRow(person: FaceRecord, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Thumbnail(person, Modifier.size(52.dp).clip(MaterialTheme.shapes.medium))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    person.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (person.note.isBlank()) "ID ${person.id}"
                    else "ID ${person.id} · ${person.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                FaceStore.parseIso(person.createdAt)?.let { shortDate(it) }.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PersonTile(person: FaceRecord, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
    ) {
        Column {
            Thumbnail(person, Modifier.fillMaxWidth().aspectRatio(1f))
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    person.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (person.note.isBlank()) "ID ${person.id}"
                    else "ID ${person.id} · ${person.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Thumbnail(person: FaceRecord, modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (person.cropPath.isNotBlank()) {
            AsyncImage(
                model = File(person.cropPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

private fun shortDate(date: java.util.Date): String =
    java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(date)

private const val PAGE_SIZE = 200
