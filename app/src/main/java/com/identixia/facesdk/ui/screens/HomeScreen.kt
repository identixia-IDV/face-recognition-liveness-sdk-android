package com.identixia.facesdk.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Image
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.identixia.facesdk.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.ui.Routes
import com.identixia.facesdk.ui.components.Eyebrow
import com.identixia.facesdk.ui.components.MetricTile
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Tag
import com.identixia.facesdk.ui.components.Verdict
import com.identixia.facesdk.ui.rememberApp
import com.identixia.facesdk.ui.rememberGallery
import com.identixia.facesdk.ui.rememberSettings
import java.util.Locale
import com.identixia.facesdk.engine.SdkStatus

@Composable
fun HomeScreen(nav: NavHostController) {
    val app = rememberApp()
    val gallery = rememberGallery()
    val settings by rememberSettings()
    val engineState by IdentixiaFaceSdk.status.collectAsStateWithLifecycle()
    val license by IdentixiaFaceSdk.license.collectAsStateWithLifecycle()
    val lastError by IdentixiaFaceSdk.lastError.collectAsStateWithLifecycle()
    val revision by gallery.revision.collectAsStateWithLifecycle()

    var enrolled by remember { mutableIntStateOf(0) }
    LaunchedEffect(revision) { enrolled = gallery.count() }

    ScrollScreen(
        title = "Face recognition and liveness",
        eyebrow = "Identixia · on-device",
        subtitle = "Every template, image and score in this app stays on the phone. " +
            "Nothing is sent to Identixia.",
    ) {
        item {
            Row(
                Modifier.gutter(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.identixia_logo),
                    contentDescription = "Identixia",
                    modifier = Modifier.height(28.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        item {
            EngineCard(
                state = engineState,
                licenseLabel = license.summary,
                recognition = license.recognition,
                liveness = license.liveness,
                lastError = lastError,
                onLicense = { nav.navigate(Routes.LICENSE) },
                modifier = Modifier.gutter(),
            )
        }

        item {
            SectionHeader(
                title = "Start here",
                eyebrow = "Actions",
                modifier = Modifier.gutter(),
            )
        }

        item {
            Column(Modifier.gutter(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionRow(
                    icon = Icons.Rounded.PersonAdd,
                    title = "Enroll a face",
                    body = "Detect, extract a template and check for duplicates before saving.",
                    onClick = { nav.navigate(Routes.ENROLL) },
                )
                ActionRow(
                    icon = Icons.Rounded.TravelExplore,
                    title = "Identify (1:N)",
                    body = "Search every enrolled face, live from the camera or from a photo.",
                    onClick = { nav.navigate(Routes.IDENTIFY) },
                )
                ActionRow(
                    icon = Icons.Rounded.Sensors,
                    title = "Passive liveness",
                    body = "Score a real face against a photo or a screen — with image quality.",
                    onClick = { nav.navigate(Routes.LIVENESS) },
                )
                ActionRow(
                    icon = Icons.Rounded.Gesture,
                    title = "Active liveness",
                    body = "Blink, smile, turn — challenge and response, with passive scoring underneath.",
                    onClick = { nav.navigate(Routes.ACTIVE_LIVENESS) },
                )
                ActionRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Analyze attributes",
                    body = "Pose, age, gender, expression, quality and landmarks in one call.",
                    onClick = { nav.navigate(Routes.ANALYZE) },
                )
                ActionRow(
                    icon = Icons.AutoMirrored.Rounded.CompareArrows,
                    title = "Compare two faces (1:1)",
                    body = "Two templates, one similarity score against your threshold.",
                    onClick = { nav.navigate(Routes.COMPARE) },
                )
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(
                    title = "This device",
                    eyebrow = "Current settings",
                    trailing = {
                        TextButton(onClick = { nav.navigate(Routes.SETTINGS) }) { Text("Change") }
                    },
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    MetricTile(
                        label = "Enrolled",
                        value = enrolled.toString(),
                        caption = if (enrolled == 1) "person" else "people",
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = "Match at",
                        value = settings.matchThreshold.twoDp(),
                        caption = "similarity",
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = "Live at",
                        value = settings.livenessThreshold.twoDp(),
                        caption = "threshold",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(
                    title = "SDK lab",
                    eyebrow = "Every entry point",
                    subtitle = "Tracker, frame operations, IP camera and the raw license calls.",
                )
                Spacer(Modifier.height(14.dp))
                Button(onClick = { nav.navigate(Routes.LAB) }) {
                    Text("Open the lab")
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun EngineCard(
    state: SdkStatus,
    licenseLabel: String,
    recognition: Boolean,
    liveness: Boolean,
    lastError: String,
    onLicense: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = state == SdkStatus.READY
    val starting = state == SdkStatus.INITIALIZING
    val verdict = when {
        ready -> Verdict.Pass
        starting -> Verdict.Unknown
        else -> Verdict.Fail
    }
    val pulse by animateFloatAsState(if (starting) 0.5f else 1f, tween(600), label = "pulse")

    SurfaceCard(
        modifier = modifier,
        color = if (ready) MaterialTheme.colorScheme.surfaceContainerLowest
        else MaterialTheme.colorScheme.errorContainer.copy(alpha = if (starting) 0f else 0.5f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(
                        color = when {
                            ready -> MaterialTheme.colorScheme.secondary
                            starting -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = pulse)
                            else -> MaterialTheme.colorScheme.error
                        },
                        shape = CircleShape,
                    )
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Eyebrow("Engine")
                Spacer(Modifier.height(4.dp))
                Text(IdentixiaFaceSdk.describe(state), style = MaterialTheme.typography.titleMedium)
            }
            if (starting) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(
                text = if (recognition) "Recognition" else "No recognition",
                verdict = if (recognition) Verdict.Pass else Verdict.Fail,
            )
            StatusPill(
                text = if (liveness) "Liveness" else "No liveness",
                verdict = if (liveness) Verdict.Pass else Verdict.Fail,
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(licenseLabel)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onLicense) { Text(if (ready) "License" else "Fix license") }
        }

        if (!ready && !starting && lastError.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                lastError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

/**
 * One entry in the overview list.
 *
 * Deliberately never disabled. These used to grey out until the engine was ready, and a
 * greyed row that does nothing reads as a missing feature rather than as a wait — which is
 * exactly backwards on the one screen whose job is to show what the SDK can do. The banner
 * above says whether the engine is up, and every destination handles a cold engine itself.
 */
@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    body: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val alpha = if (enabled) 1f else 0.45f
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        onClick = onClick,
        enabled = enabled,
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = alpha),
                shape = MaterialTheme.shapes.medium,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = alpha),
                    modifier = Modifier.padding(10.dp).size(20.dp),
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

internal fun Float.twoDp(): String = String.format(Locale.US, "%.2f", this)
