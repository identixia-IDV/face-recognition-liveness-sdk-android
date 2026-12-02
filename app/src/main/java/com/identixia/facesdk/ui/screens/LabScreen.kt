package com.identixia.facesdk.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.ui.Routes
import com.identixia.facesdk.ui.components.Eyebrow
import com.identixia.facesdk.ui.components.Tag

private data class LabEntry(
    val route: String,
    val icon: ImageVector,
    val title: String,
    val body: String,
    val calls: List<String>,
)

private val entries = listOf(
    LabEntry(
        Routes.LIVENESS,
        Icons.Rounded.Sensors,
        "Passive liveness",
        "Score a live face against a printed photo or a screen replay, in either mode.",
        listOf("checkLiveness(Frame, FaceHit, mode)", "checkLiveness(Bitmap, mode)"),
    ),
    LabEntry(
        Routes.ACTIVE_LIVENESS,
        Icons.Rounded.Gesture,
        "Active liveness",
        "Challenge and response — blink, smile, turn — with passive scoring running underneath the whole time.",
        listOf("ActiveLivenessSession.start", "submit(FaceImage)", "result()"),
    ),
    LabEntry(
        Routes.ANALYZE,
        Icons.Rounded.AutoAwesome,
        "Detect and attributes",
        "Every DetectConfig flag on one photo: pose, age, gender, expression, quality, landmarks.",
        listOf("detect(Frame, DetectConfig)", "landmarks(Frame, FaceHit)"),
    ),
    LabEntry(
        Routes.COMPARE,
        Icons.AutoMirrored.Rounded.CompareArrows,
        "Compare two faces",
        "A 1:1 check — an ID photo against a selfie, scored against your match threshold.",
        listOf("extractTemplate", "compareTemplates", "matchFaces"),
    ),
    LabEntry(
        Routes.TRACKER,
        Icons.Rounded.Grain,
        "Tracker",
        "Stable ids across frames, naming, locking, and the tracker's own memory on disk.",
        listOf("Tracker.create", "feed", "setName", "lock", "match", "save / load"),
    ),
    LabEntry(
        Routes.FRAME,
        Icons.Rounded.Crop,
        "Frame operations",
        "Build a Frame from a bitmap, JPEG, PNG or file, then rotate, mirror, crop and encode it.",
        listOf("Frame.fromBitmap / fromJpeg / fromPng / fromFile", "rotate90", "mirror", "crop", "toJpeg"),
    ),
    LabEntry(
        Routes.IP_CAMERA,
        Icons.Rounded.Videocam,
        "IP camera",
        "Open an MJPEG stream on the local network and run detection on grabbed frames.",
        listOf("openIpCamera(url, user, pass)", "camera.grab()"),
    ),
    LabEntry(
        Routes.LICENSE,
        Icons.Rounded.VerifiedUser,
        "License and engine",
        "Engine state, licence capabilities, thread count and the last SDK error.",
        listOf("status", "license", "capabilities", "versionInfo"),
    ),
)

/** An index of the SDK's surface, one screen per group of entry points. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LabScreen(nav: NavHostController) {
    ScrollScreen(
        title = "SDK lab",
        eyebrow = "Every entry point",
        subtitle = "Each page below exercises a group of FaceFullSDK calls and shows what came back.",
    ) {
        items(entries.size) { index ->
            val entry = entries[index]
            Surface(
                onClick = { nav.navigate(entry.route) },
                modifier = Modifier.gutter().fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(
                                entry.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(9.dp).size(19.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(entry.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        entry.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Eyebrow("Calls")
                    Spacer(Modifier.height(7.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        entry.calls.forEach { Tag(it) }
                    }
                }
            }
        }
        item { Box(Modifier.height(8.dp)) }
    }
}
