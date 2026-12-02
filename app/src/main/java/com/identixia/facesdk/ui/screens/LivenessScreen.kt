package com.identixia.facesdk.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.camera.CameraLens
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.engine.formatMillis
import com.identixia.facesdk.engine.formatScore
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.CameraDock
import com.identixia.facesdk.ui.components.CameraPrompt
import com.identixia.facesdk.ui.components.FaceCameraSurface
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.LiveBadge
import com.identixia.facesdk.ui.components.PreviewBox
import com.identixia.facesdk.ui.components.ReticleStyle
import com.identixia.facesdk.ui.components.ScoreMeter
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Verdict
import com.identixia.facesdk.ui.components.rememberFaceCamera
import com.identixia.facesdk.ui.components.rememberFaceScannerState
import com.identixia.facesdk.ui.theme.Brand
import com.identixia.facesdk.data.ImageUtils
import com.identixia.facesdk.data.LivenessOutcome
import com.identixia.facesdk.ui.rememberCameraPermission
import com.identixia.facesdk.ui.rememberGallery
import com.identixia.facesdk.ui.rememberPhotoPicker
import com.identixia.facesdk.ui.rememberSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Passive liveness from the live camera — no shutter.
 *
 * Every preview frame runs liveness + quality. The prompt, box label, and meters update in
 * real time. A photo pick still runs the full check with a CallReport for offline probes.
 */
@Composable
fun LivenessScreen(nav: NavHostController) {
    val gallery = rememberGallery()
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
    var outcome by remember { mutableStateOf<LivenessOutcome?>(null) }

    val detectOptions = remember { DetectOptions(wantLiveness = true, wantQuality = true) }
    val threshold = settings.livenessThreshold

    fun run(probe: Bitmap) {
        if (busy) return
        busy = true
        captured = probe
        scope.launch {
            try {
                outcome = gallery.liveness(probe, settings.liveness)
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

    val liveNow = scanner.faces.firstOrNull()
    val liveScore = liveNow?.livenessScore ?: Float.NaN
    val liveQuality = liveNow?.qualityScore ?: Float.NaN
    val livePass = !liveScore.isNaN() && liveScore >= threshold

    fun verdictOf(score: Float): Verdict = when {
        score.isNaN() -> Verdict.Unknown
        score >= threshold -> Verdict.Pass
        else -> Verdict.Fail
    }

    val liveLabel = when {
        captured != null -> outcome?.let { if (it.live) "Live face" else "Not a live face" }
        liveScore.isNaN() -> null
        livePass -> "Live face"
        else -> "Not a live face"
    }

    CameraScreen(
        title = "Passive liveness",
        nav = nav,
        topBarTrailing = {
            if (captured == null) LiveBadge(active = permission.granted && IdentixiaFaceSdk.isReady)
        },
        resultLabel = liveLabel,
        optionsLabel = "Threshold",
        options = {
            Text(
                "The score a face must reach to count as live. It is read from Settings and " +
                    "applies to every check in the app.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            KeyValueRow("Liveness threshold", threshold.formatScore(), monospace = true)
        },
        info = {
            Text(
                "Hold a printed photo, a phone showing a face, or a laptop screen in front of the " +
                    "camera. A presentation attack should score below the threshold while a real " +
                    "face in the same lighting scores above it. Scores update every frame — " +
                    "there is no shutter.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        camera = {
            FaceCameraSurface(
                controller = camera,
                scanner = scanner,
                lens = lens,
                modifier = Modifier.fillMaxSize(),
                options = detectOptions,
                captured = captured,
                cameraGranted = permission.granted,
                onRequestCamera = permission.request,
                reticle = ReticleStyle.Frame,
                boxOf = { face ->
                    val score = face.livenessScore
                    val pass = !score.isNaN() && score >= threshold
                    PreviewBox(
                        bounds = face.bounds,
                        verdict = verdictOf(score),
                        label = if (score.isNaN()) {
                            null
                        } else {
                            "${if (pass) "Live" else "Spoof"} ${score.formatScore()}"
                        },
                    )
                },
            )
        },
        prompt = {
            if (captured == null && permission.granted) {
                CameraPrompt(
                    text = when {
                        !IdentixiaFaceSdk.isReady -> IdentixiaFaceSdk.describe()
                        liveNow == null -> "Point at a face"
                        liveScore.isNaN() -> "Scoring…"
                        livePass -> "Live face"
                        else -> "Not a live face"
                    },
                    detail = when {
                        liveNow == null -> ""
                        liveScore.isNaN() -> "${scanner.detectMillis.toInt()} ms"
                        else -> buildString {
                            append(liveScore.formatScore())
                            if (!liveQuality.isNaN()) {
                                append(" · q ${liveQuality.formatScore()}")
                            }
                            append(" · ${scanner.detectMillis.toInt()} ms")
                        }
                    },
                    tone = when {
                        liveScore.isNaN() -> androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)
                        livePass -> Brand.Green.copy(alpha = 0.9f)
                        else -> Brand.Rose.copy(alpha = 0.9f)
                    },
                )
            }
        },
        dock = {
            CameraDock(
                // No shutter — passive liveness is continuous from the preview.
                onPick = pickPhoto,
                onSwitchCamera = {
                    lens = if (lens == CameraLens.FRONT) CameraLens.BACK else CameraLens.FRONT
                },
                onRetake = {
                    captured = null
                    outcome = null
                    scanner.reset()
                },
                retaking = captured != null,
            )
        },
    ) {
        item {
            Text(
                if (outcome != null) {
                    "Photo check: liveness score and image quality with a full CallReport."
                } else {
                    "Scores update every camera frame. Open this sheet anytime for the meters."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.gutter(),
            )
        }

        // Live meters while the camera is running; photo outcome replaces them after a pick.
        val score = outcome?.score ?: liveScore
        val quality = outcome?.quality ?: liveQuality
        val bar = outcome?.threshold ?: threshold
        if (!score.isNaN() || outcome != null) {
            item {
                SurfaceCard(Modifier.gutter()) {
                    StatusPill(
                        text = when {
                            score.isNaN() -> "No score"
                            (outcome?.live ?: livePass) -> "Live face"
                            else -> "Not a live face"
                        },
                        verdict = verdictOf(score),
                    )
                    Spacer(Modifier.height(18.dp))
                    ScoreMeter(value = score, threshold = bar, label = "Liveness")
                    Spacer(Modifier.height(18.dp))
                    ScoreMeter(
                        value = quality,
                        threshold = 0.5f,
                        label = "Image quality",
                        verdict = when {
                            quality.isNaN() -> Verdict.Unknown
                            quality >= 0.5f -> Verdict.Pass
                            else -> Verdict.Fail
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                    KeyValueRow("Threshold", bar.formatScore(), monospace = true)
                    outcome?.let { res ->
                        KeyValueRow("Total SDK time", res.report.totalMs.formatMillis(), monospace = true)
                    }
                }
            }
            outcome?.let { res ->
                item { CallReportCard(res.report, Modifier.gutter(), initiallyExpanded = true) }
            }
        }
    }
}
