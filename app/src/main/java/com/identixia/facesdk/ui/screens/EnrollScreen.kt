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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.camera.CameraLens
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.SdkStatus
import com.identixia.facesdk.data.EnrollOutcome
import com.identixia.facesdk.data.ImageUtils
import com.identixia.facesdk.engine.formatScore
import com.identixia.facesdk.ui.Routes
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.AnnotatedImage
import com.identixia.facesdk.ui.components.CameraDock
import com.identixia.facesdk.ui.components.CameraPrompt
import com.identixia.facesdk.ui.components.CameraSurface
import com.identixia.facesdk.ui.components.CaptureHint
import com.identixia.facesdk.ui.components.CapturePolicy
import com.identixia.facesdk.ui.components.rememberCaptureCoach
import com.identixia.facesdk.ui.components.LiveBadge
import com.identixia.facesdk.ui.components.ReticleStyle
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Verdict
import com.identixia.facesdk.ui.components.rememberFaceCamera
import com.identixia.facesdk.ui.rememberApp
import com.identixia.facesdk.ui.rememberCameraPermission
import com.identixia.facesdk.ui.rememberPhotoPicker
import com.identixia.facesdk.ui.rememberSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.identixia.facesdk.engine.FaceDetector
import com.identixia.facesdk.engine.IdentixiaFaceSdk

/**
 * Capture or pick one face, name it, save it.
 *
 * The photo is kept on screen beside the result, because the most common reason an enrollment
 * is rejected is the photo itself — two faces in frame, or a face too small to template — and
 * a reason without the picture it refers to is not much of a reason.
 */
@Composable
fun EnrollScreen(nav: NavHostController) {
    val app = rememberApp()
    val gallery = app.gallery
    val settings by rememberSettings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val permission = rememberCameraPermission()

    var lens by remember {
        mutableStateOf(if (settings.frontCamera) CameraLens.FRONT else CameraLens.BACK)
    }
    val camera = rememberFaceCamera(lens)
    var captured by remember { mutableStateOf<Bitmap?>(null) }
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<EnrollOutcome?>(null) }

    // The coach needs pose and quality on every frame — that is what it judges. Liveness
    // only when the enrolment policy actually requires it, because it is the expensive flag
    // and paying for it here would slow the very hold it is timing.
    val detectOptions = remember(settings.requireLiveOnEnroll) {
        DetectOptions(
            wantPose = true,
            wantQuality = true,
            wantLiveness = settings.requireLiveOnEnroll,
        )
    }
    val autoCapture = settings.autoCapture
    val coach = rememberCaptureCoach(
        remember(settings.enrollment, settings.requireLiveOnEnroll, settings.livenessThreshold) {
            CapturePolicy(
                profile = settings.enrollment,
                requireLive = settings.requireLiveOnEnroll,
                liveThreshold = settings.livenessThreshold,
                // Raw camera — no oval reticle, so do not judge against the oval region.
                fitOval = false,
            )
        }
    )

    fun take() {
        camera.captureNextFrame { bitmap ->
            if (bitmap != null) {
                captured = bitmap
                outcome = null
            } else {
                coach.arm()
            }
        }
    }

    // Re-arm whenever the still is thrown away, so "take another" works without a restart.
    LaunchedEffect(captured, settings.autoCapture) {
        if (captured == null) coach.arm() else coach.disarm()
    }

    val pickPhoto = rememberPhotoPicker { uri ->
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { ImageUtils.decodeUri(context, uri) }
            if (bitmap != null) {
                captured = bitmap
                outcome = null
                if (name.isBlank()) {
                    name = ImageUtils.stripExtension(ImageUtils.displayName(context, uri))
                }
            }
        }
    }

    fun reset() {
        captured = null
        outcome = null
    }

    fun save() {
        val photo = captured ?: return
        busy = true
        scope.launch {
            outcome = gallery.enroll(
                name = name,
                note = note,
                photo = photo,
                policy = settings.verification,
                livenessPolicy = settings.liveness,
                requireLive = settings.requireLiveOnEnroll,
                profile = settings.enrollment,
            )
            busy = false
        }
    }

    val enrolled = outcome as? EnrollOutcome.Enrolled
    val rejected = outcome as? EnrollOutcome.Rejected

    CameraScreen(
        title = "Enroll a face",
        nav = nav,
        topBarTrailing = {
            if (captured == null) LiveBadge(active = permission.granted && IdentixiaFaceSdk.isReady)
        },
        resultLabel = when (outcome) {
            is EnrollOutcome.Enrolled -> "Enrolled"
            is EnrollOutcome.Rejected -> "Not enrolled"
            else -> if (captured != null) "Name and save" else null
        },
        optionsLabel = "Capture",
        options = {
            Text(
                "Auto-capture takes the shot once a well-framed face has been held still. The " +
                    "shutter still works, and it stays disabled until the coach would accept the " +
                    "frame — so a photo with nobody in it, or with two people, cannot be taken.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            KeyValueRow("Auto-capture", if (autoCapture) "on" else "off", monospace = true)
            KeyValueRow("Pose limit", "±${settings.maxYawDegrees.toInt()}°", monospace = true)
            KeyValueRow("Liveness on enrol", if (settings.requireLiveOnEnroll) "on" else "off", monospace = true)
        },
        camera = {
            val still = captured
            if (still != null) {
                AnnotatedImage(
                    bitmap = still,
                    annotations = emptyList(),
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                CameraSurface(
                    controller = camera,
                    lens = lens,
                    modifier = Modifier.fillMaxSize(),
                    cameraGranted = permission.granted,
                    onRequestCamera = permission.request,
                    reticle = ReticleStyle.None,
                    analyzer = { frame ->
                        if (IdentixiaFaceSdk.isReady) {
                            val started = System.nanoTime()
                            val faces = runCatching {
                                FaceDetector.detectBlocking(frame.image, detectOptions)
                            }.getOrDefault(emptyList())
                            coach.recordDetect(((System.nanoTime() - started) / 1e6).toFloat())
                            val due = coach.onFrame(faces, frame.uprightWidth, frame.uprightHeight)
                            if (due) {
                                if (autoCapture) take()
                            }
                        }
                    },
                )
            }
        },
        prompt = {
            if (captured == null && permission.granted) {
                CameraPrompt(
                    text = when {
                        !IdentixiaFaceSdk.isReady -> IdentixiaFaceSdk.describe()
                        // "Hold it" is a promise that something is about to happen. With
                        // auto-capture off nothing is, so it would be a lie.
                        coach.hint == CaptureHint.HOLD_STILL && !autoCapture -> "Ready — tap the shutter"
                        else -> coach.hint.message.ifBlank { "Looks good" }
                    },
                    detail = when {
                        !IdentixiaFaceSdk.isReady -> ""
                        coach.hint == CaptureHint.HOLD_STILL && autoCapture ->
                            "Capturing in a moment"
                        coach.facesInFrame == 1 -> buildString {
                            append("${coach.detectMillis.toInt()} ms")
                            if (!coach.lastQuality.isNaN()) {
                                append(" · q ${coach.lastQuality.formatScore()}")
                            }
                            if (!coach.lastYaw.isNaN()) {
                                append(
                                    " · pose ${coach.lastYaw.toInt()}°/" +
                                        "${coach.lastPitch.toInt()}°/${coach.lastRoll.toInt()}°",
                                )
                            }
                            if (settings.requireLiveOnEnroll && !coach.lastLiveness.isNaN()) {
                                append(" · live ${coach.lastLiveness.formatScore()}")
                            }
                        }
                        else -> ""
                    },
                    tone = when {
                        coach.hint == CaptureHint.HOLD_STILL ->
                            com.identixia.facesdk.ui.theme.Brand.Green.copy(alpha = 0.9f)
                        coach.hint.isBlocking ->
                            com.identixia.facesdk.ui.theme.Brand.Amber.copy(alpha = 0.92f)
                        else -> androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)
                    },
                )
            }
        },
        dock = {
            CameraDock(
                onCapture = { take() },
                // The shutter waits for a face the coach would accept, so the commonest
                // enrolment mistake — a photo with nobody in it, or with two people, or
                // taken at an angle — cannot be made at all.
                captureEnabled = permission.granted && !busy && !coach.hint.isBlocking,
                busy = busy,
                onPick = pickPhoto,
                onSwitchCamera = {
                    lens = if (lens == CameraLens.FRONT) CameraLens.BACK else CameraLens.FRONT
                },
                onRetake = { reset() },
                retaking = captured != null,
            )
        },
    ) {

        if (enrolled == null) {
            item {
                SurfaceCard(Modifier.gutter()) {
                    SectionHeader(title = "Who is this?", eyebrow = "Details")
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        placeholder = { Text("Leave blank to use the record id") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            imeAction = ImeAction.Next,
                        ),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note") },
                        placeholder = { Text("Team, badge number, anything searchable") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { save() },
                        enabled = captured != null && !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Running the SDK")
                        } else {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (captured == null) "Capture a face first" else "Enroll this face")
                        }
                    }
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill("Not enrolled", verdict = Verdict.Fail)
                    }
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

        enrolled?.let { good ->
            item {
                SurfaceCard(Modifier.gutter()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill("Enrolled", verdict = Verdict.Pass)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "ID ${good.record.id}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(good.record.name, style = MaterialTheme.typography.headlineSmall)
                    if (good.record.note.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            good.record.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    KeyValueRow("Template size", "${IdentixiaFaceSdk.versionInfo().templateSizeBytes} bytes", monospace = true)
                    KeyValueRow("Enrolled at", good.record.createdAt, monospace = true)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                name = ""
                                note = ""
                                reset()
                            },
                        ) { Text("Enroll another") }
                        TextButton(onClick = { nav.navigate(Routes.person(good.record.id)) }) {
                            Text("Open record")
                        }
                    }
                }
            }

            if (good.duplicates.isNotEmpty()) {
                item {
                    SurfaceCard(
                        Modifier.gutter(),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = null,
                    ) {
                        StatusPill("Possible duplicate", verdict = Verdict.Caution)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "This face also matches " +
                                "${good.duplicates.size} ${if (good.duplicates.size == 1) "record" else "records"} " +
                                "already in the gallery.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Spacer(Modifier.height(8.dp))
                        good.duplicates.forEach { dup ->
                            KeyValueRow(
                                "${dup.name} · ID ${dup.id}",
                                dup.similarity.formatScore(),
                                monospace = true,
                            )
                        }
                    }
                }
            }

            item { CallReportCard(good.report, Modifier.gutter()) }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}
