package com.identixia.facesdk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.SdkStatus
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.ui.Routes
import com.identixia.facesdk.ui.components.Eyebrow
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.rememberApp
import com.identixia.facesdk.data.Settings
import com.identixia.facesdk.ui.rememberSettings
import com.identixia.facesdk.ui.theme.NumericStyle
import kotlinx.coroutines.launch
import com.identixia.facesdk.engine.LivenessPolicy
import com.identixia.facesdk.engine.VerificationPolicy

/**
 * Thresholds and modes.
 *
 * Every value here is passed to the kit as a `FaceLimits`; the SDK's own defaults are shown
 * beside each slider so a reader can tell how far they have moved from the engine's published
 * operating point, which is the number Identixia's accuracy figures are quoted at.
 */
@Composable
fun SettingsScreen(nav: NavHostController) {
    val app = rememberApp()
    val settings by rememberSettings()
    val scope = rememberCoroutineScope()
    val store = app.settings

    var threads by remember { mutableIntStateOf(-1) }
    LaunchedEffect(IdentixiaFaceSdk.isReady) {
        if (IdentixiaFaceSdk.isReady) threads = IdentixiaFaceSdk.threadCount()
    }

    ScrollScreen(
        title = "Settings",
        eyebrow = "Thresholds and modes",
        subtitle = "These apply to every screen in the app, right away.",
    ) {
        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "Recognition", eyebrow = "1:1 and 1:N")
                Spacer(Modifier.height(16.dp))
                ThresholdSlider(
                    label = "Match threshold",
                    value = settings.matchThreshold,
                    default = VerificationPolicy.DEFAULT.matchThreshold,
                    range = 0.3f..0.99f,
                    onChange = { scope.launch { store.setMatchThreshold(it) } },
                    note = "Lower accepts more matches and more false ones. Raise it where a " +
                        "wrong identification costs more than a retry.",
                )
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "Liveness", eyebrow = "Presentation attack detection")
                Spacer(Modifier.height(16.dp))
                ThresholdSlider(
                    label = "Liveness threshold",
                    value = settings.livenessThreshold,
                    default = LivenessPolicy.DEFAULT.liveThreshold,
                    range = 0.1f..0.95f,
                    onChange = { scope.launch { store.setLivenessThreshold(it) } },
                    note = "The score a face must reach to count as live.",
                )

                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = "Require a live face to enroll",
                    body = "Rejects a photo of a photo at enrollment time.",
                    checked = settings.requireLiveOnEnroll,
                    onChange = { scope.launch { store.setRequireLiveOnEnroll(it) } },
                )
                SwitchRow(
                    title = "Require a live face to identify",
                    body = "A probe that fails liveness stops the search instead of matching.",
                    checked = settings.requireLiveOnIdentify,
                    onChange = { scope.launch { store.setRequireLiveOnIdentify(it) } },
                )
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "Camera", eyebrow = "Capture")
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    title = "Start on the front camera",
                    body = "The lens each capture screen opens with.",
                    checked = settings.frontCamera,
                    onChange = { scope.launch { store.setFrontCamera(it) } },
                )
                SwitchRow(
                    title = "Identify automatically",
                    body = "Run a 1:N search whenever a single steady face is in frame.",
                    checked = settings.autoIdentify,
                    onChange = { scope.launch { store.setAutoIdentify(it) } },
                )
                SwitchRow(
                    title = "Capture automatically",
                    body = "On the enrolment screen, take the shot once a well-framed face " +
                        "has been held still. The shutter still works.",
                    checked = settings.autoCapture,
                    onChange = { scope.launch { store.setAutoCapture(it) } },
                )
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(
                    title = "Enrolment pose limits",
                    eyebrow = "QualityProfile",
                    subtitle = "How far from square to the camera an enrolment photo may be.",
                )
                Spacer(Modifier.height(14.dp))
                DegreeSlider(
                    label = "Yaw",
                    value = settings.maxYawDegrees,
                    onChange = { scope.launch { store.setMaxYaw(it) } },
                    note = "Turned left or right.",
                )
                Spacer(Modifier.height(16.dp))
                DegreeSlider(
                    label = "Pitch",
                    value = settings.maxPitchDegrees,
                    onChange = { scope.launch { store.setMaxPitch(it) } },
                    note = "Tilted up or down.",
                )
                Spacer(Modifier.height(16.dp))
                DegreeSlider(
                    label = "Roll",
                    value = settings.maxRollDegrees,
                    onChange = { scope.launch { store.setMaxRoll(it) } },
                    note = "Head leaning towards a shoulder.",
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "A template carries the angle it was enrolled at, so a lenient limit here " +
                        "quietly costs accuracy at every later match — and nothing on the " +
                        "identify screen will tell you that is why. Widen it only for a source " +
                        "of photos you cannot control, such as a bulk import of ID scans.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(
                    title = "Engine threads",
                    eyebrow = "setThreadCount",
                    subtitle = "How many cores the native engine may use. 0 lets it decide.",
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (settings.threadCount == 0) "automatic" else "${settings.threadCount}",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (threads >= 0) "engine reports $threads" else "engine not started",
                        style = NumericStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 1, 2, 4, 8).forEach { n ->
                        FilterChip(
                            selected = settings.threadCount == n,
                            onClick = {
                                scope.launch {
                                    store.setThreadCount(n)
                                    if (n > 0) IdentixiaFaceSdk.setThreadCount(n)
                                    threads = IdentixiaFaceSdk.threadCount()
                                }
                            },
                            label = { Text(if (n == 0) "auto" else "$n") },
                        )
                    }
                }
            }
        }

        item {
            Surface(
                onClick = { nav.navigate(Routes.LICENSE) },
                modifier = Modifier.gutter().fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("License and engine", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Engine state, licence capabilities",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                }
            }
        }

        item {
            Surface(
                onClick = { nav.navigate(Routes.ABOUT) },
                modifier = Modifier.gutter().fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("About this sample", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "What it does, what it stores, where the docs are",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { scope.launch { store.resetToDefaults() } },
                modifier = Modifier.gutter().fillMaxWidth(),
            ) { Text("Reset to the SDK defaults") }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ThresholdSlider(
    label: String,
    value: Float,
    default: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    note: String,
) {
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Eyebrow(label)
            Spacer(Modifier.weight(1f))
            Text(value.twoDp(), style = NumericStyle)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "SDK default ${default.twoDp()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (value != default) {
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.TextButton(
                    onClick = { onChange(default) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                ) { Text("Reset", style = MaterialTheme.typography.labelMedium) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A pose limit in degrees. Whole numbers, because tenths of a degree mean nothing here. */
@Composable
private fun DegreeSlider(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    note: String,
) {
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Eyebrow(label)
            Spacer(Modifier.weight(1f))
            Text("±${value.toInt()}°", style = NumericStyle)
        }
        Slider(
            value = value,
            onValueChange = { onChange(it.toInt().toFloat()) },
            valueRange = Settings.MIN_POSE_LIMIT..Settings.MAX_POSE_LIMIT,
            steps = (Settings.MAX_POSE_LIMIT - Settings.MIN_POSE_LIMIT).toInt() - 1,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Default ±${Settings.DEFAULT_POSE_LIMIT.toInt()}°",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (value != Settings.DEFAULT_POSE_LIMIT) {
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.TextButton(
                    onClick = { onChange(Settings.DEFAULT_POSE_LIMIT) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                ) { Text("Reset", style = MaterialTheme.typography.labelMedium) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
