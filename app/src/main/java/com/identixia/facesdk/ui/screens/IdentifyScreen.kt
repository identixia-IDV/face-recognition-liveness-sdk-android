package com.identixia.facesdk.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.camera.CameraLens
import coil.compose.AsyncImage
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.SdkStatus
import com.identixia.facesdk.data.Candidate
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.data.IdentifyOutcome
import com.identixia.facesdk.data.MatchHandoff
import com.identixia.facesdk.data.RankedList
import com.identixia.facesdk.data.IdentifyResult
import com.identixia.facesdk.data.ImageUtils
import com.identixia.facesdk.engine.formatScore
import com.identixia.facesdk.ui.Routes
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.CameraDock
import com.identixia.facesdk.ui.components.CameraPrompt
import com.identixia.facesdk.ui.components.FaceCameraSurface
import com.identixia.facesdk.ui.components.LiveBadge
import com.identixia.facesdk.ui.components.ReticleStyle
import com.identixia.facesdk.ui.components.Eyebrow
import com.identixia.facesdk.ui.components.AnnotatedImage
import com.identixia.facesdk.ui.components.FaceAnnotation
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.ScoreMeter
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Tag
import com.identixia.facesdk.ui.components.Verdict
import com.identixia.facesdk.ui.components.rememberFaceCamera
import com.identixia.facesdk.ui.components.rememberFaceScannerState
import com.identixia.facesdk.ui.rememberApp
import com.identixia.facesdk.ui.rememberCameraPermission
import com.identixia.facesdk.ui.rememberPhotoPicker
import com.identixia.facesdk.ui.rememberSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 1:N identification, live or from a photo.
 *
 * In live mode the screen identifies on its own whenever it sees a single steady face, with a
 * short cool-down between attempts. That matches how an access-control deployment behaves —
 * nobody presses a shutter at a door — and the shutter stays available for a deliberate try.
 */
@Composable
fun IdentifyScreen(nav: NavHostController) {
    val app = rememberApp()
    val gallery = app.gallery
    val settings by rememberSettings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val permission = rememberCameraPermission()
    val scanner = rememberFaceScannerState()

    var lens by remember {
        mutableStateOf(if (settings.frontCamera) CameraLens.FRONT else CameraLens.BACK)
    }
    val camera = rememberFaceCamera(lens)
    var captured by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<IdentifyOutcome?>(null) }
    var lastAttempt by remember { mutableLongStateOf(0L) }
    var galleryEmpty by remember { mutableStateOf(false) }
    var galleryCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        galleryCount = gallery.count()
        galleryEmpty = galleryCount == 0
    }

    // Live preview only asks for what the overlay uses. Quality is judged on the captured
    // still inside identify(), not on every preview frame.
    val detectOptions = remember(settings.requireLiveOnIdentify) {
        if (settings.requireLiveOnIdentify) DetectOptions(wantLiveness = true)
        else DetectOptions.BOXES_ONLY
    }

    fun run(probe: Bitmap) {
        if (busy) return
        busy = true
        captured = probe
        scope.launch {
            try {
                outcome = gallery.identify(
                    probe = probe,
                    policy = settings.verification,
                    livenessPolicy = settings.liveness,
                    requireLive = settings.requireLiveOnIdentify,
                )
                galleryCount = gallery.count()
                galleryEmpty = galleryCount == 0
            } finally {
                busy = false
            }
        }
    }

    val pickPhoto = rememberPhotoPicker { uri ->
        scope.launch {
            withContext(Dispatchers.IO) { ImageUtils.decodeUri(context, uri) }?.let(::run)
        }
    }

    // Auto-identify: one steady face, nothing in flight, and past the cool-down.
    // Keyed on the face *count*, not the list: the list is a new instance on every camera
    // frame, which would restart this effect thirty times a second for nothing.
    LaunchedEffect(scanner.faces.size, busy, captured, settings.autoIdentify) {
        if (!settings.autoIdentify || busy || captured != null) return@LaunchedEffect
        if (!IdentixiaFaceSdk.isReady || scanner.faces.size != 1) return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (now - lastAttempt < AUTO_COOLDOWN_MS) return@LaunchedEffect
        lastAttempt = now
        camera.captureNextFrame { bitmap -> if (bitmap != null) run(bitmap) }
    }

    val result = (outcome as? IdentifyOutcome.Done)?.result
    val rejected = outcome as? IdentifyOutcome.Rejected

    CameraScreen(
        title = "Identify",
        nav = nav,
        showBack = false,
        topBarTrailing = {
            if (captured == null) {
                LiveBadge(
                    active = permission.granted && IdentixiaFaceSdk.isReady,
                    label = if (settings.autoIdentify) "AUTO" else "LIVE",
                )
            }
        },
        resultLabel = when {
            result != null -> if (result.matched) "Match found" else "No match"
            rejected != null -> "No result"
            else -> null
        },
        optionsLabel = "Matching",
        options = {
            Text(
                "Both numbers come from Settings and apply everywhere in the app. Auto-identify " +
                    "fires on its own whenever a single steady face is in frame, which is how an " +
                    "access-control deployment behaves — nobody presses a shutter at a door.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            KeyValueRow("Match threshold", settings.matchThreshold.formatScore(), monospace = true)
            KeyValueRow("Liveness gate", if (settings.requireLiveOnIdentify) "on" else "off", monospace = true)
            KeyValueRow("Auto-identify", if (settings.autoIdentify) "on" else "off", monospace = true)
            KeyValueRow("Enrolled", galleryCount.toString(), monospace = true)
        },
        info = {
            Text(
                "A 1:N search compares this face against every enrolled template and ranks them. " +
                    "The interesting number is rarely rank 1 — it is how far behind rank 2 sits, " +
                    "which is why the full ranking is one tap away.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        camera = {
            val still = captured
            if (still != null) {
                // The captured frame keeps its labelled boxes: the whole point of a 1:N
                // result is which box the name belongs to.
                AnnotatedImage(
                    bitmap = still,
                    annotations = result?.faces?.map { face ->
                        FaceAnnotation(
                            bounds = face.bounds,
                            label = face.best?.let { best ->
                                if (best.similarity >= result.threshold) {
                                    "${best.name} ${best.similarity.formatScore()}"
                                } else "No match ${best.similarity.formatScore()}"
                            } ?: "No gallery",
                            verdict = if (face.matched(result.threshold)) Verdict.Pass else Verdict.Fail,
                        )
                    }.orEmpty(),
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                FaceCameraSurface(
                    controller = camera,
                    scanner = scanner,
                    lens = lens,
                    modifier = Modifier.fillMaxSize(),
                    options = detectOptions,
                    cameraGranted = permission.granted,
                    onRequestCamera = permission.request,
                    reticle = ReticleStyle.Frame,
                    verdictFor = { face ->
                        when {
                            !settings.requireLiveOnIdentify -> Verdict.Pass
                            face.livenessScore >= settings.livenessThreshold -> Verdict.Pass
                            face.livenessScore.isNaN() -> Verdict.Unknown
                            else -> Verdict.Fail
                        }
                    },
                )
            }
            if (busy) {
                Box(Modifier.align(Alignment.Center)) {
                    CircularProgressIndicator(Modifier.size(38.dp), strokeWidth = 3.dp)
                }
            }
        },
        prompt = {
            if (captured == null && permission.granted) {
                CameraPrompt(
                    text = when {
                        !IdentixiaFaceSdk.isReady -> IdentixiaFaceSdk.describe()
                        scanner.faces.isEmpty() -> "Point at a face"
                        scanner.faces.size > 1 -> "One person at a time"
                        settings.autoIdentify -> "Hold still"
                        else -> "Ready to check"
                    },
                    detail = when {
                        scanner.faces.size != 1 -> ""
                        // Nothing is going to happen on its own here, so the prompt has
                        // to say what will make it happen. A screen that says "Ready" and
                        // then does nothing is one people wait at.
                        !settings.autoIdentify -> "Tap the shutter to identify"
                        else -> "${scanner.detectMillis.toInt()} ms per frame"
                    },
                )
            }
        },
        dock = {
            CameraDock(
                onCapture = {
                    if (!busy) camera.captureNextFrame { bitmap -> if (bitmap != null) run(bitmap) }
                },
                captureEnabled = permission.granted && IdentixiaFaceSdk.isReady,
                busy = busy,
                onPick = pickPhoto,
                onSwitchCamera = {
                    lens = if (lens == CameraLens.FRONT) CameraLens.BACK else CameraLens.FRONT
                },
                onRetake = {
                    captured = null
                    outcome = null
                    scanner.reset()
                    lastAttempt = System.currentTimeMillis()
                },
                retaking = captured != null,
            )
        },
    ) {

        if (galleryEmpty && captured == null) {
            item {
                SurfaceCard(
                    Modifier.gutter(),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    border = null,
                ) {
                    Text("The gallery is empty", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "A 1:N search needs something to search. Enroll a face and come back.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { nav.navigate(Routes.ENROLL) }) { Text("Enroll a face") }
                }
            }
        }

        rejected?.let { bad ->
            item {
                SurfaceCard(
                    Modifier.gutter(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = null,
                ) {
                    StatusPill("No result", verdict = Verdict.Fail)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        bad.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            bad.report?.let { item { CallReportCard(it, Modifier.gutter(), initiallyExpanded = true) } }
        }

        result?.let { res ->
            item { HeadlineCard(res, settings.livenessThreshold, Modifier.gutter()) }

            val primary = res.primary
            if (primary != null && primary.ranked.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Ranked candidates",
                        eyebrow = "Top ${minOf(primary.ranked.size, RANK_SHOWN)} of ${res.gallerySize}",
                        subtitle = "Similarity for the probe face with the strongest match.",
                        modifier = Modifier.gutter(),
                    )
                }
                items(primary.ranked.take(RANK_SHOWN).size) { index ->
                    val candidate = primary.ranked[index]
                    CandidateRow(
                        rank = index + 1,
                        candidate = candidate,
                        threshold = res.threshold,
                        cropPath = remember(candidate.id) { gallery.get(candidate.id)?.cropPath.orEmpty() },
                        onClick = { nav.navigate(Routes.person(candidate.id)) },
                        modifier = Modifier.gutter(),
                    )
                }
                if (primary.ranked.size > RANK_SHOWN) {
                    item {
                        OutlinedButton(
                            onClick = {
                                MatchHandoff.offer(
                                    RankedList(
                                        candidates = primary.ranked,
                                        threshold = res.threshold,
                                        gallerySize = res.gallerySize,
                                        faceLabel = if (res.faces.size > 1) {
                                            "Face ${primary.index + 1} of ${res.faces.size}"
                                        } else "",
                                    )
                                )
                                nav.navigate(Routes.MATCHES)
                            },
                            modifier = Modifier.gutter().fillMaxWidth(),
                        ) {
                            Text("${primary.ranked.size - RANK_SHOWN} more candidates")
                        }
                    }
                }
            }

            if (res.faces.size > 1) {
                item {
                    SurfaceCard(Modifier.gutter()) {
                        SectionHeader(title = "Other faces in this photo", eyebrow = "${res.faces.size} probes")
                        Spacer(Modifier.height(10.dp))
                        res.faces.forEach { face ->
                            val best = face.best
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Tag("Face ${face.index + 1}")
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    best?.name ?: "no candidate",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                StatusPill(
                                    text = best?.similarity?.formatScore() ?: "—",
                                    verdict = if (face.matched(res.threshold)) Verdict.Pass else Verdict.Fail,
                                )
                            }
                        }
                    }
                }
            }

            item { CallReportCard(res.report, Modifier.gutter()) }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}

@Composable
private fun HeadlineCard(
    result: IdentifyResult,
    livenessThreshold: Float,
    modifier: Modifier = Modifier,
) {
    val best = result.primary?.best
    val matched = result.matched
    SurfaceCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(
                text = if (matched) "Match" else "No match",
                verdict = if (matched) Verdict.Pass else Verdict.Fail,
            )
            Spacer(Modifier.weight(1f))
            Tag("${result.gallerySize} enrolled")
        }
        Spacer(Modifier.height(14.dp))
        Text(
            when {
                best == null -> "Nothing to compare against"
                matched -> best.name
                else -> "Closest was ${best.name}"
            },
            style = MaterialTheme.typography.headlineMedium,
        )
        if (best != null && best.note.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                best.note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(18.dp))
        ScoreMeter(
            value = best?.similarity ?: Float.NaN,
            threshold = result.threshold,
            label = "Similarity",
        )
        result.primary?.let { probe ->
            if (!probe.liveness.isNaN()) {
                Spacer(Modifier.height(18.dp))
                ScoreMeter(
                    value = probe.liveness,
                    threshold = livenessThreshold,
                    label = "Liveness of the probe",
                )
            }
        }
    }
}

@Composable
internal fun CandidateRow(
    rank: Int,
    candidate: Candidate,
    threshold: Float,
    cropPath: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingNote: String = "",
) {
    val passed = candidate.similarity >= threshold
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (passed) MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(54.dp)
                    .clip(MaterialTheme.shapes.medium),
            ) {
                if (cropPath.isNotBlank()) {
                    AsyncImage(
                        model = File(cropPath),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(54.dp),
                    )
                } else {
                    Icon(
                        Icons.Rounded.PersonSearch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(54.dp).padding(14.dp),
                    )
                }
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("Rank $rank")
                    if (rank == 1 && passed) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    candidate.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "ID ${candidate.id}" + if (candidate.note.isBlank()) "" else " · ${candidate.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                StatusPill(
                    text = candidate.similarity.formatScore(),
                    verdict = if (passed) Verdict.Pass else Verdict.Fail,
                )
                if (trailingNote.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        trailingNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private const val AUTO_COOLDOWN_MS = 1400L
private const val RANK_SHOWN = 8
