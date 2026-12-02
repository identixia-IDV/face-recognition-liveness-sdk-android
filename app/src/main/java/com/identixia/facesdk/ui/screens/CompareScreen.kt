package com.identixia.facesdk.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.camera.CameraLens
import com.identixia.facesdk.data.CompareResult
import com.identixia.facesdk.data.ImageUtils
import com.identixia.facesdk.engine.formatScore
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.CaptureStage
import com.identixia.facesdk.ui.components.Eyebrow
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.ScoreMeter
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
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

/**
 * 1:1 verification — the ID-photo-against-selfie check.
 *
 * Both slots can be filled from the camera or the photo library, because the real use of this
 * call is comparing a document photo the user already has against a face captured right now.
 */
@Composable
fun CompareScreen(nav: NavHostController) {
    val gallery = rememberGallery()
    val settings by rememberSettings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val permission = rememberCameraPermission()
    val scanner = rememberFaceScannerState()
    val lens = if (settings.frontCamera) CameraLens.FRONT else CameraLens.BACK
    val camera = rememberFaceCamera(lens)

    var left by remember { mutableStateOf<Bitmap?>(null) }
    var right by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<CompareResult?>(null) }

    /** 0 = nothing open, 1 = filling A, 2 = filling B. */
    var capturing by remember { mutableIntStateOf(0) }
    var pickingFor by remember { mutableIntStateOf(0) }

    fun accept(bitmap: Bitmap?) {
        if (bitmap == null) return
        when (capturing.takeIf { it != 0 } ?: pickingFor) {
            1 -> left = bitmap
            2 -> right = bitmap
        }
        capturing = 0
        pickingFor = 0
        result = null
    }

    val pickPhoto = rememberPhotoPicker { uri ->
        scope.launch {
            accept(withContext(Dispatchers.IO) { ImageUtils.decodeUri(context, uri) })
        }
    }

    fun run() {
        val a = left ?: return
        val b = right ?: return
        busy = true
        scope.launch {
            result = gallery.compare(a, b, settings.verification)
            busy = false
        }
    }

    ScrollScreen(
        title = "Compare two faces",
        eyebrow = "extractTemplate · compareTemplates",
        subtitle = "A 1:1 check. Two templates, one similarity, one threshold.",
        nav = nav,
        showBack = true,
    ) {
        if (capturing != 0) {
            item {
                Column(Modifier.gutter()) {
                    Text(
                        "Capturing image ${if (capturing == 1) "A" else "B"}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(10.dp))
                    CaptureStage(
                        controller = camera,
                        scanner = scanner,
                        lens = lens,
                        cameraGranted = permission.granted,
                        onRequestCamera = permission.request,
                        verdictFor = { Verdict.Pass },
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { camera.captureNextFrame { accept(it) } },
                            enabled = permission.granted,
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Capture")
                        }
                        TextButton(onClick = { capturing = 0 }) { Text("Cancel") }
                    }
                }
            }
        } else {
            item {
                Row(
                    Modifier.gutter(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Slot(
                        label = "Image A",
                        bitmap = left,
                        modifier = Modifier.weight(1f),
                        onCamera = { capturing = 1 },
                        onPick = { pickingFor = 1; pickPhoto() },
                        onClear = { left = null; result = null },
                    )
                    Slot(
                        label = "Image B",
                        bitmap = right,
                        modifier = Modifier.weight(1f),
                        onCamera = { capturing = 2 },
                        onPick = { pickingFor = 2; pickPhoto() },
                        onClear = { right = null; result = null },
                    )
                }
            }

            item {
                Button(
                    onClick = { run() },
                    enabled = left != null && right != null && !busy,
                    modifier = Modifier.gutter().fillMaxWidth(),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Comparing")
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                left == null && right == null -> "Add two faces"
                                left == null -> "Add image A"
                                right == null -> "Add image B"
                                else -> "Compare"
                            }
                        )
                    }
                }
            }
        }

        result?.let { res ->
            item {
                SurfaceCard(Modifier.gutter()) {
                    StatusPill(
                        text = when {
                            res.similarity < 0f -> "Could not compare"
                            res.same -> "Same person"
                            else -> "Different people"
                        },
                        verdict = when {
                            res.similarity < 0f -> Verdict.Unknown
                            res.same -> Verdict.Pass
                            else -> Verdict.Fail
                        },
                    )
                    Spacer(Modifier.height(18.dp))
                    ScoreMeter(
                        value = if (res.similarity < 0f) Float.NaN else res.similarity,
                        threshold = res.threshold,
                        label = "Similarity",
                    )
                    Spacer(Modifier.height(16.dp))
                    KeyValueRow(
                        "Face in A",
                        res.leftFace?.let { "${it.bounds.width()} × ${it.bounds.height()} px" } ?: "none found",
                        monospace = true,
                    )
                    KeyValueRow(
                        "Face in B",
                        res.rightFace?.let { "${it.bounds.width()} × ${it.bounds.height()} px" } ?: "none found",
                        monospace = true,
                    )
                    KeyValueRow("Decision threshold", res.threshold.formatScore(), monospace = true)
                }
            }
            item { CallReportCard(res.report, Modifier.gutter(), initiallyExpanded = true) }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}

@Composable
private fun Slot(
    label: String,
    bitmap: Bitmap?,
    onCamera: () -> Unit,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Eyebrow(label)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(MaterialTheme.shapes.large)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(12.dp),
                ) {
                    Icon(
                        Icons.Rounded.AddAPhoto,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Camera or library",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                onClick = onCamera,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(
                    Icons.Rounded.CameraAlt,
                    contentDescription = "Capture $label",
                    modifier = Modifier.padding(8.dp).size(17.dp),
                )
            }
            Surface(
                onClick = onPick,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(
                    Icons.Rounded.PhotoLibrary,
                    contentDescription = "Choose a photo for $label",
                    modifier = Modifier.padding(8.dp).size(17.dp),
                )
            }
            if (bitmap != null) {
                TextButton(onClick = onClear, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                    Text("Clear", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
