package com.identixia.facesdk.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.data.EnrollOutcome
import com.identixia.facesdk.data.ImageUtils
import com.identixia.facesdk.data.ImportQueue
import com.identixia.facesdk.data.ImportSource
import com.identixia.facesdk.ui.rememberGallery
import com.identixia.facesdk.ui.rememberSettings
import com.identixia.facesdk.engine.formatScore
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.EmptyState
import com.identixia.facesdk.ui.components.MetricTile
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class ImportRow(
    val fileName: String,
    val thumbnail: Bitmap?,
    val enrolled: Boolean,
    val detail: String,
    val millis: Long,
    val report: com.identixia.facesdk.engine.CallReport?,
    val duplicate: Boolean,
)

/**
 * Bulk enrolment, one person per photo.
 *
 * It is a screen rather than a progress bar on the People page for one reason: a folder of
 * two hundred photos produces two hundred outcomes, and every one of them is something a
 * customer will want to look at — which ones were skipped, and why. That does not belong
 * squeezed between a search field and a list.
 *
 * Photos are decoded one at a time. Decoding a folder up front would be faster to write and
 * would run a device out of memory somewhere around the fiftieth photo.
 */
@Composable
fun ImportScreen(nav: NavHostController) {
    val context = LocalContext.current
    val gallery = rememberGallery()
    val settings by rememberSettings()
    val scope = rememberCoroutineScope()

    val batch = remember { ImportQueue.take() }
    val uris: List<Uri> = batch.first
    val source: ImportSource = batch.second

    val rows = remember { mutableStateListOf<ImportRow>() }
    var done by remember { mutableIntStateOf(0) }
    var enrolled by remember { mutableIntStateOf(0) }
    var skipped by remember { mutableIntStateOf(0) }
    var totalMillis by remember { mutableStateOf(0L) }
    var running by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(-1) }

    fun run() {
        if (running || uris.isEmpty()) return
        running = true
        scope.launch {
            for ((position, uri) in uris.withIndex()) {
                val name = ImageUtils.stripExtension(ImageUtils.displayName(context, uri))
                val started = System.currentTimeMillis()
                val photo = withContext(Dispatchers.IO) { ImageUtils.decodeUri(context, uri) }

                if (photo == null) {
                    rows.add(0, ImportRow(name, null, false, "Could not read this file", 0, null, false))
                    skipped++
                } else {
                    val outcome = gallery.enroll(
                        name = name,
                        note = "",
                        photo = photo,
                        policy = settings.verification,
                        livenessPolicy = settings.liveness,
                        requireLive = settings.requireLiveOnEnroll,
                        profile = settings.enrollment,
                    )
                    val took = System.currentTimeMillis() - started
                    totalMillis += took
                    val thumb = withContext(Dispatchers.Default) {
                        ImageUtils.scaleDown(photo, 160)
                    }
                    when (outcome) {
                        is EnrollOutcome.Enrolled -> {
                            enrolled++
                            val dupes = outcome.duplicates
                            rows.add(
                                0,
                                ImportRow(
                                    fileName = name,
                                    thumbnail = thumb,
                                    enrolled = true,
                                    detail = if (dupes.isEmpty()) {
                                        "${outcome.record.name} · ID ${outcome.record.id}"
                                    } else {
                                        "ID ${outcome.record.id} · also matches " +
                                            dupes.joinToString(", ") {
                                                "${it.name} ${it.similarity.formatScore()}"
                                            }
                                    },
                                    millis = took,
                                    report = outcome.report,
                                    duplicate = dupes.isNotEmpty(),
                                ),
                            )
                        }

                        is EnrollOutcome.Rejected -> {
                            skipped++
                            rows.add(
                                0,
                                ImportRow(name, thumb, false, outcome.reason, took, outcome.report, false),
                            )
                        }
                    }
                }
                done = position + 1
            }
            running = false
            finished = true
        }
    }

    // Nothing to decide and nothing to lose: a user who picked photos wants them imported,
    // and a confirm button in front of that is a tap that only ever says yes.
    LaunchedEffect(Unit) { run() }

    ScrollScreen(
        title = "Import",
        eyebrow = source.label,
        subtitle = "One person per photo, named after the file. A photo with no face, or with " +
            "more than one, is skipped.",
        nav = nav,
        showBack = true,
    ) {
        if (uris.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.ImageNotSupported,
                    title = "Nothing to import",
                    body = "No readable images came back from the picker. Pick again from the " +
                        "People page.",
                    action = { Button(onClick = { nav.popBackStack() }) { Text("Back to People") } },
                )
            }
            return@ScrollScreen
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (finished) "Imported ${uris.size} photos"
                        else "Importing $done of ${uris.size}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { if (uris.isEmpty()) 0f else done.toFloat() / uris.size },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("Enrolled", enrolled.toString(), Modifier.weight(1f))
                    MetricTile("Skipped", skipped.toString(), Modifier.weight(1f))
                    MetricTile(
                        "Avg / photo",
                        if (done == 0) "—" else "${totalMillis / done} ms",
                        Modifier.weight(1f),
                    )
                }
            }
        }

        if (finished) {
            item {
                Row(Modifier.gutter(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { nav.popBackStack() }, modifier = Modifier.weight(1f)) {
                        Text("Done")
                    }
                    OutlinedButton(onClick = { nav.popBackStack() }, modifier = Modifier.weight(1f)) {
                        Text("Import more")
                    }
                }
            }
        }

        if (rows.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Results",
                    eyebrow = "Newest first",
                    modifier = Modifier.gutter(),
                )
            }
        }

        itemsIndexed(rows) { index, row ->
            Column(Modifier.gutter()) {
                Surface(
                    onClick = { expanded = if (expanded == index) -1 else index },
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(MaterialTheme.shapes.medium),
                            contentAlignment = Alignment.Center,
                        ) {
                            val thumb = row.thumbnail
                            if (thumb != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).aspectRatio(1f),
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.ImageNotSupported,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                row.fileName,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                row.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        StatusPill(
                            text = if (row.enrolled) {
                                if (row.duplicate) "Duplicate" else "Enrolled"
                            } else "Skipped",
                            verdict = when {
                                row.enrolled && row.duplicate -> Verdict.Caution
                                row.enrolled -> Verdict.Pass
                                else -> Verdict.Fail
                            },
                        )
                    }
                }
                AnimatedVisibility(visible = expanded == index && row.report != null) {
                    Column {
                        Spacer(Modifier.height(8.dp))
                        row.report?.let { CallReportCard(it, initiallyExpanded = true) }
                    }
                }
            }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}
