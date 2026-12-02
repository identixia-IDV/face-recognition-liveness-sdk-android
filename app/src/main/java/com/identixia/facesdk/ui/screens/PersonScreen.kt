package com.identixia.facesdk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import coil.compose.AsyncImage
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.SdkStatus
import com.identixia.facesdk.engine.CallReport
import com.identixia.facesdk.data.FaceStore
import com.identixia.facesdk.data.FaceRecord
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.EmptyState
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.rememberGallery
import java.io.File
import com.identixia.facesdk.engine.IdentixiaFaceSdk

/** One enrolled person: both saved images, the editable fields, and the enrollment report. */
@Composable
fun PersonScreen(nav: NavHostController, id: Long) {
    val gallery = rememberGallery()
    var record by remember { mutableStateOf<FaceRecord?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(id) {
        val found = withContext(Dispatchers.IO) { gallery.get(id) }
        record = found
        name = found?.name.orEmpty()
        note = found?.note.orEmpty()
        loaded = true
    }

    val person = record
    if (loaded && person == null) {
        Box(Modifier.fillMaxSize()) {
            EmptyState(
                icon = Icons.Rounded.PersonOff,
                title = "This record is gone",
                body = "It was deleted, or the gallery was cleared.",
                action = { Button(onClick = { nav.popBackStack() }) { Text("Back to people") } },
            )
        }
        return
    }
    if (person == null) return

    val dirty = name.trim() != person.name || note.trim() != person.note
    val report = remember(person.enrollReport) { CallReport.fromJson(person.enrollReport) }

    ScrollScreen(
        title = person.name,
        eyebrow = "Record ${person.id}",
        nav = nav,
        showBack = true,
    ) {
        item {
            Row(
                Modifier.gutter(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ImagePane(
                    label = "Face crop",
                    path = person.cropPath,
                    modifier = Modifier.weight(1f),
                )
                ImagePane(
                    label = "Original",
                    path = person.originalPath,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "Details", eyebrow = "Editable")
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val finalName = name.trim().ifEmpty { FaceStore.autoName(person.id) }
                            scope.launch {
                                val updated = withContext(Dispatchers.IO) {
                                    gallery.update(person.id, finalName, note)
                                    gallery.get(person.id)
                                }
                                record = updated
                                name = updated?.name.orEmpty()
                            }
                        },
                        enabled = dirty,
                    ) { Text("Save changes") }
                    OutlinedButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Delete")
                    }
                }
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "Stored data", eyebrow = "On this device")
                Spacer(Modifier.height(10.dp))
                KeyValueRow("Record id", person.id.toString(), monospace = true)
                KeyValueRow("Template", "${IdentixiaFaceSdk.versionInfo().templateSizeBytes} bytes in SQLite", monospace = true)
                KeyValueRow("Enrolled", person.createdAt, monospace = true)
                KeyValueRow(
                    "Images",
                    listOf(person.cropPath, person.originalPath).count { it.isNotBlank() }.toString() +
                        " JPEG in app storage",
                )
            }
        }

        if (report != null) {
            item {
                SectionHeader(
                    title = "How this face was enrolled",
                    eyebrow = "Saved report",
                    modifier = Modifier.gutter(),
                )
            }
            item { CallReportCard(report, Modifier.gutter()) }
        }

        item { Box(Modifier.height(8.dp)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${person.name}?") },
            text = { Text("The template and both saved images are removed. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { withContext(Dispatchers.IO) { gallery.delete(person.id) } }
                        confirmDelete = false
                        nav.popBackStack()
                    },
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ImagePane(label: String, path: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        com.identixia.facesdk.ui.components.Eyebrow(label)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.large)
                .let { it },
        ) {
            if (path.isNotBlank()) {
                AsyncImage(
                    model = File(path),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
