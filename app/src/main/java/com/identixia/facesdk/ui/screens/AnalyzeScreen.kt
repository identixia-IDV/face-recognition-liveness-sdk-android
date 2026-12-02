package com.identixia.facesdk.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.camera.CameraLens
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.SdkStatus
import com.identixia.facesdk.data.AnalyzeResult
import com.identixia.facesdk.data.AnalyzedFace
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.data.ImageUtils
import com.identixia.facesdk.engine.formatScore
import com.identixia.facesdk.ui.Routes
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.Eyebrow
import com.identixia.facesdk.ui.components.FaceAnnotation
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.AnnotatedImage
import com.identixia.facesdk.ui.components.CameraDock
import com.identixia.facesdk.ui.components.CameraPrompt
import com.identixia.facesdk.ui.components.FaceCameraSurface
import com.identixia.facesdk.ui.components.LiveBadge
import com.identixia.facesdk.ui.components.ReticleStyle
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Tag
import com.identixia.facesdk.ui.components.Verdict
import com.identixia.facesdk.ui.components.rememberFaceCamera
import com.identixia.facesdk.ui.components.rememberFaceScannerState
import com.identixia.facesdk.ui.rememberCameraPermission
import com.identixia.facesdk.ui.rememberGallery
import com.identixia.facesdk.ui.rememberPhotoPicker
import com.identixia.facesdk.ui.rememberSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * One `detect` call with every attribute flag exposed.
 *
 * Attributes are not free — each flag adds work inside the same call — so the flags are
 * switches rather than all-on, and the report underneath shows what turning one on costs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalyzeScreen(nav: NavHostController) {
    val gallery = rememberGallery()
    val settings by rememberSettings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val permission = rememberCameraPermission()
    val scanner = rememberFaceScannerState()

    var wantLiveness by remember { mutableStateOf(true) }
    var wantQuality by remember { mutableStateOf(true) }
    var wantPose by remember { mutableStateOf(true) }
    var wantAgeGender by remember { mutableStateOf(true) }
    var wantExpression by remember { mutableStateOf(true) }
    var wantLandmarks by remember { mutableStateOf(true) }

    var lens by remember {
        mutableStateOf(if (settings.frontCamera) CameraLens.FRONT else CameraLens.BACK)
    }
    val camera = rememberFaceCamera(lens)
    var captured by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<AnalyzeResult?>(null) }
    var selected by remember { mutableIntStateOf(0) }

    fun config(): DetectOptions = DetectOptions(
        wantLiveness = wantLiveness,
        wantQuality = wantQuality,
        wantPose = wantPose,
        wantDemographics = wantAgeGender,
        wantExpression = wantExpression,
        wantLandmarks = wantLandmarks,
    )

    fun run(probe: Bitmap) {
        if (busy) return
        busy = true
        captured = probe
        selected = 0
        scope.launch {
            try {
                result = gallery.analyze(probe, config(), settings.verification)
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

    CameraScreen(
        title = "Detect and attributes",
        nav = nav,
        topBarTrailing = {
            if (captured == null) LiveBadge(active = permission.granted && IdentixiaFaceSdk.isReady)
        },
        resultLabel = result?.let {
            if (it.faces.isEmpty()) "No face found" else "${it.faces.size} analysed"
        },
        optionsLabel = "DetectOptions",
        options = {
            Text(
                "Each flag adds work inside the same call. Asking for everything on every frame " +
                    "is the most common cause of a slow live pipeline — watch the milliseconds " +
                    "in the call report move as you turn them on.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            FlagRow("liveness", wantLiveness) { wantLiveness = it }
            FlagRow("quality", wantQuality) { wantQuality = it }
            FlagRow("pose", wantPose) { wantPose = it }
            FlagRow("age / gender", wantAgeGender) { wantAgeGender = it }
            FlagRow("expression", wantExpression) { wantExpression = it }
            FlagRow("landmarks", wantLandmarks) { wantLandmarks = it }
        },
        camera = {
            val still = captured
            if (still != null) {
                AnnotatedImage(
                    bitmap = still,
                    showLandmarks = wantLandmarks,
                    annotations = result?.faces?.mapIndexed { index, face ->
                        FaceAnnotation(
                            bounds = face.bounds,
                            label = "Face ${index + 1}",
                            verdict = Verdict.Unknown,
                            landmarks = face.landmarks,
                            selected = index == selected,
                        )
                    }.orEmpty(),
                    onFaceTap = { selected = it },
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                FaceCameraSurface(
                    controller = camera,
                    scanner = scanner,
                    lens = lens,
                    modifier = Modifier.fillMaxSize(),
                    cameraGranted = permission.granted,
                    onRequestCamera = permission.request,
                    reticle = ReticleStyle.Frame,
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
                    text = if (IdentixiaFaceSdk.isReady) {
                        if (scanner.faces.isEmpty()) "Point at a face" else "Ready to check"
                    } else IdentixiaFaceSdk.describe(),
                    detail = when {
                        scanner.faces.isEmpty() -> ""
                        // This page has no auto mode, so the shutter is the whole story.
                        else -> "Tap the shutter · ${scanner.faces.size} face" +
                            (if (scanner.faces.size == 1) "" else "s") +
                            " · ${scanner.detectMillis.toInt()} ms per frame"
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
                    result = null
                    scanner.reset()
                },
                retaking = captured != null,
            )
        },
    ) {
        result?.let { res ->
            if (res.faces.isEmpty()) {
                item {
                    SurfaceCard(
                        Modifier.gutter(),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = null,
                    ) {
                        StatusPill("No face", verdict = Verdict.Fail)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "detect returned nothing for this image.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            } else {
                if (res.faces.size > 1) {
                    item {
                        Row(
                            Modifier.gutter(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            res.faces.forEachIndexed { index, _ ->
                                FilterChip(
                                    selected = selected == index,
                                    onClick = { selected = index },
                                    label = { Text("Face ${index + 1}") },
                                )
                            }
                        }
                    }
                }
                item {
                    FaceDetailCard(
                        face = res.faces.getOrElse(selected) { res.faces.first() },
                        result = res,
                        modifier = Modifier.gutter(),
                        onOpenPerson = { nav.navigate(Routes.person(it)) },
                    )
                }
            }
            item { CallReportCard(res.report, Modifier.gutter(), initiallyExpanded = true) }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}

@Composable
private fun FaceDetailCard(
    face: AnalyzedFace,
    result: AnalyzeResult,
    modifier: Modifier = Modifier,
    onOpenPerson: (Long) -> Unit,
) {
    val hit = face.observation
    SurfaceCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Face ${face.index + 1}")
                Spacer(Modifier.height(5.dp))
                Text(
                    "${hit.bounds.width()} × ${hit.bounds.height()} px",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Tag("score ${hit.detectionConfidence.formatScore()}")
        }

        Spacer(Modifier.height(16.dp))
        Eyebrow("Attributes")
        Spacer(Modifier.height(6.dp))
        KeyValueRow("Liveness", hit.livenessScore.formatScore(), monospace = true)
        KeyValueRow("Image quality", hit.qualityScore.formatScore(), monospace = true)
        KeyValueRow("Yaw / pitch / roll", degrees(hit.pose.yaw, hit.pose.pitch, hit.pose.roll), monospace = true)
        KeyValueRow("Age", if (hit.demographics.age < 0) "—" else "${hit.demographics.age}", monospace = true)
        KeyValueRow("Gender", hit.demographics.genderLabel.ifBlank { "—" })
        KeyValueRow("Eyes open", hit.expression.eyesOpen.formatScore(), monospace = true)
        KeyValueRow("Smile", hit.expression.smile.formatScore(), monospace = true)
        KeyValueRow("Mouth open", hit.expression.mouthOpen.formatScore(), monospace = true)
        KeyValueRow("Landmarks", if (hit.landmarks.isEmpty()) "not requested" else "${hit.landmarks.size / 2} points")
        KeyValueRow(
            "Template",
            if (face.templateBytes == 0) "not extracted" else "${face.templateBytes} bytes",
            monospace = true,
        )

        Spacer(Modifier.height(14.dp))
        Eyebrow("Closest in the gallery")
        Spacer(Modifier.height(8.dp))
        val closest = face.closest
        when {
            result.gallerySize == 0 -> Text(
                "The gallery is empty.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            closest == null -> Text(
                "No template, so no comparison was made.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(closest.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "ID ${closest.id}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(
                    text = closest.similarity.formatScore(),
                    verdict = if (closest.similarity >= result.threshold) Verdict.Pass else Verdict.Fail,
                )
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.TextButton(onClick = { onOpenPerson(closest.id) }) {
                    Text("Open")
                }
            }
        }
    }
}

private fun degrees(yaw: Float, pitch: Float, roll: Float): String {
    fun one(v: Float) = if (v.isNaN()) "—" else String.format(Locale.US, "%+.1f°", v)
    return "${one(yaw)} / ${one(pitch)} / ${one(roll)}"
}

/** One DetectOptions flag, as a switch with its name. */
@Composable
private fun FlagRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
