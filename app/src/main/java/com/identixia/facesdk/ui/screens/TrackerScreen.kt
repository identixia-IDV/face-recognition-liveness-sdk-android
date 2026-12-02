package com.identixia.facesdk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.camera.CameraLens
import com.identixia.facesdk.engine.FaceTrackingSession
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.engine.TrackedFace
import com.identixia.facesdk.engine.formatScore
import com.identixia.facesdk.data.RosterAssignment
import com.identixia.facesdk.data.RosterOrigin
import com.identixia.facesdk.data.TrackedPerson
import com.identixia.facesdk.data.TrackerRoster
import com.identixia.facesdk.ui.components.CameraDock
import com.identixia.facesdk.ui.components.CameraPrompt
import com.identixia.facesdk.ui.components.CameraSurface
import com.identixia.facesdk.ui.components.HairLine
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.LiveBadge
import com.identixia.facesdk.ui.components.MetricTile
import com.identixia.facesdk.ui.components.PreviewBox
import com.identixia.facesdk.ui.components.ReticleStyle
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Tag
import com.identixia.facesdk.ui.components.Verdict
import com.identixia.facesdk.ui.components.rememberFaceCamera
import com.identixia.facesdk.ui.rememberCameraPermission
import com.identixia.facesdk.ui.rememberSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Frame-to-frame tracking with automatic Person 1, 2, 3… numbers.
 *
 * A track id is not a person — leaving the frame and coming back creates a new id. This
 * screen resolves each new id to a stable Person number (tracker memory, then template
 * match, then a new number) and writes it with `setName` so the box label and every later
 * frame carry it. No rename dialog: numbers are assigned automatically.
 */
@Composable
fun TrackerScreen(nav: NavHostController) {
    val context = LocalContext.current
    val settings by rememberSettings()
    val permission = rememberCameraPermission()
    val scope = rememberCoroutineScope()

    var lens by remember {
        mutableStateOf(if (settings.frontCamera) CameraLens.FRONT else CameraLens.BACK)
    }
    val camera = rememberFaceCamera(lens)

    val roster = remember { TrackerRoster(File(context.filesDir, "tracker")) }
    var session by remember { mutableStateOf<FaceTrackingSession?>(null) }

    var tracked by remember { mutableStateOf<List<TrackedFace>>(emptyList()) }
    var frameWidth by remember { mutableIntStateOf(0) }
    var frameHeight by remember { mutableIntStateOf(0) }
    var feedMs by remember { mutableStateOf(0f) }

    val log = remember { mutableStateListOf<String>() }
    var people by remember { mutableStateOf<List<TrackedPerson>>(emptyList()) }
    var confirmClear by remember { mutableStateOf(false) }
    var restored by remember { mutableIntStateOf(-1) }

    fun note(line: String) {
        log.add(0, line)
        if (log.size > LOG_LINES) log.removeAt(log.lastIndex)
    }

    DisposableEffect(IdentixiaFaceSdk.isReady) {
        if (!IdentixiaFaceSdk.isReady) return@DisposableEffect onDispose { }
        val created = FaceTrackingSession.create()
        session = created
        if (created != null) {
            restored = roster.load(created)
            people = roster.known
            if (restored > 0) note("load() restored $restored people")
        }
        onDispose {
            created?.let {
                roster.save(it)
                it.close()
            }
            session = null
        }
    }

    LaunchedEffect(tracked.map { it.trackId }, session) {
        val current = session ?: return@LaunchedEffect
        for (face in tracked) {
            if (face.name.isNotBlank()) continue
            val assignment: RosterAssignment = withContext(Dispatchers.Default) {
                roster.assign(
                    session = current,
                    trackId = face.trackId,
                    policy = settings.verification,
                )
            } ?: continue
            people = roster.known
            note(assignment.describe(face.trackId))
        }
    }

    CameraScreen(
        title = "Tracker",
        nav = nav,
        topBarTrailing = { LiveBadge(active = permission.granted && IdentixiaFaceSdk.isReady) },
        resultLabel = if (people.isEmpty()) null else "${people.size} known",
        info = {
            Text(
                "Each new face gets the next Person number automatically. Leave and come " +
                    "back: if it is the same person, their number returns; if it is someone " +
                    "new, they get the next free number. The number is drawn on the box.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        camera = {
            CameraSurface(
                controller = camera,
                lens = lens,
                modifier = Modifier.fillMaxSize(),
                cameraGranted = permission.granted,
                onRequestCamera = permission.request,
                reticle = ReticleStyle.Frame,
                boxes = tracked.map { face ->
                    PreviewBox(
                        bounds = face.bounds,
                        verdict = if (face.locked) Verdict.Pass else Verdict.Unknown,
                        label = face.name.ifBlank { null },
                    )
                },
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                analyzer = { frame ->
                    val tracker = session
                    if (tracker != null && IdentixiaFaceSdk.isReady) {
                        val faces = tracker.feed(frame.image)
                        val ms = tracker.lastFeedMillis.toFloat()
                        scope.launch(Dispatchers.Main) {
                            frameWidth = frame.uprightWidth
                            frameHeight = frame.uprightHeight
                            tracked = faces
                            feedMs = ms
                        }
                    }
                },
            )
        },
        prompt = {
            CameraPrompt(
                text = when {
                    !IdentixiaFaceSdk.isReady -> IdentixiaFaceSdk.describe()
                    tracked.isEmpty() -> "Point at a face"
                    else -> tracked.joinToString(", ") { it.name.ifBlank { "…" } }
                },
                detail = if (tracked.isEmpty()) {
                    if (people.isEmpty()) "" else "${people.size} people known"
                } else {
                    "feed ${feedMs.toInt()} ms · ${people.size} known"
                },
            )
        },
        dock = {
            CameraDock(
                onSwitchCamera = {
                    lens = if (lens == CameraLens.FRONT) CameraLens.BACK else CameraLens.FRONT
                },
            )
        },
    ) {
        item {
            SurfaceCard(Modifier.gutter()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("Known", people.size.toString(), Modifier.weight(1f))
                    MetricTile("In frame", tracked.size.toString(), Modifier.weight(1f))
                    MetricTile("feed()", "${feedMs.toInt()} ms", Modifier.weight(1f))
                }
                if (restored > 0) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "$restored of them came back from disk when this screen opened.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(
                    title = "In frame",
                    eyebrow = "feed()",
                    subtitle = "Person numbers are assigned automatically — no rename needed.",
                )
                Spacer(Modifier.height(12.dp))
                if (tracked.isEmpty()) {
                    Text(
                        "Nobody in frame.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    tracked.forEachIndexed { index, face ->
                        TrackedRow(
                            face = face,
                            onToggleLock = {
                                val tracker = session ?: return@TrackedRow
                                if (face.locked) {
                                    tracker.unlock(face.trackId)
                                    note("unlock(${face.trackId})")
                                } else {
                                    tracker.lock(face.trackId)
                                    note("lock(${face.trackId})")
                                }
                            },
                            onForget = {
                                val tracker = session ?: return@TrackedRow
                                roster.numberFor(face.trackId)?.let { number ->
                                    roster.forget(tracker, number)
                                    people = roster.known
                                    note("purge(${face.trackId}) · forgot Person $number")
                                }
                            },
                        )
                        if (index != tracked.lastIndex) {
                            Spacer(Modifier.height(8.dp))
                            HairLine()
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        if (people.isNotEmpty()) {
            item {
                SurfaceCard(Modifier.gutter()) {
                    SectionHeader(
                        title = "People met",
                        eyebrow = "match · compareTemplates",
                        subtitle = "Numbers survive leaving the frame, and leaving the screen.",
                    )
                    Spacer(Modifier.height(12.dp))
                    people.forEachIndexed { index, person ->
                        PersonRow(person, inFrame = tracked.any { it.name == person.label })
                        if (index != people.lastIndex) {
                            Spacer(Modifier.height(8.dp))
                            HairLine()
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        if (log.isNotEmpty()) {
            item {
                SurfaceCard(Modifier.gutter()) {
                    SectionHeader(title = "What the tracker did", eyebrow = "Newest first")
                    Spacer(Modifier.height(10.dp))
                    log.forEach { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(
                    title = "Memory",
                    eyebrow = "save · load · purge",
                    subtitle = "The tracker's memory and the Person numbers are two files.",
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val tracker = session ?: return@OutlinedButton
                            val ok = roster.save(tracker)
                            note("save() ${if (ok) "wrote" else "failed"} · ${people.size} people")
                        },
                        enabled = session != null,
                    ) { Text("Save now") }
                    OutlinedButton(
                        onClick = {
                            val tracker = session ?: return@OutlinedButton
                            val count = roster.load(tracker)
                            people = roster.known
                            restored = count
                            note("load() restored $count people")
                        },
                        enabled = session != null && roster.hasSavedState,
                    ) { Text("Reload") }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { confirmClear = true },
                        enabled = people.isNotEmpty(),
                    ) { Text("Forget all") }
                }
                Spacer(Modifier.height(10.dp))
                KeyValueRow("Saved state", if (roster.hasSavedState) "on disk" else "none", monospace = true)
            }
        }

        item { Box(Modifier.height(8.dp)) }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Forget everyone?") },
            text = {
                Text(
                    "Every track is purged and both saved files are deleted. The next person " +
                        "in frame becomes Person 1 again."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        session?.let { roster.clear(it) }
                        people = emptyList()
                        restored = -1
                        note("purge() · forgot everyone")
                        confirmClear = false
                    },
                ) { Text("Forget all") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Keep") }
            },
        )
    }
}

@Composable
private fun TrackedRow(
    face: TrackedFace,
    onToggleLock: () -> Unit,
    onForget: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                face.name.ifBlank { "Identifying…" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "track ${face.trackId} · ${face.detectionConfidence.formatScore()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onToggleLock) {
            Icon(
                if (face.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = if (face.locked) "Unlock this track" else "Lock this track",
                modifier = Modifier.size(18.dp),
                tint = if (face.locked) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        IconButton(onClick = onForget) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Forget this person",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun PersonRow(person: TrackedPerson, inFrame: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    person.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (inFrame) {
                    Spacer(Modifier.width(8.dp))
                    Tag("in frame")
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "seen ${person.appearances}× · last ${clockTime(person.lastSeen)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StatusPill(
            text = "${person.template.size} B",
            verdict = if (inFrame) Verdict.Pass else Verdict.Unknown,
        )
    }
}

private fun RosterAssignment.describe(trackId: Long): String = when (origin) {
    RosterOrigin.NEW -> "track $trackId → Person $number (new, best was ${similarity.formatScore()})"
    RosterOrigin.TRACKER_MEMORY ->
        "track $trackId → Person $number (tracker memory, ${similarity.formatScore()})"
    RosterOrigin.TEMPLATE_MATCH ->
        "track $trackId → Person $number (template match, ${similarity.formatScore()})"
    RosterOrigin.RESTORED -> "track $trackId → Person $number (restored)"
}

private fun clockTime(millis: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis))

private const val LOG_LINES = 10
