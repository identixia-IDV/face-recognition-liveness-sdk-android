package com.identixia.facesdk.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.camera.CameraLens
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.engine.formatMillis
import com.identixia.facesdk.data.FactoryFact
import com.identixia.facesdk.data.FrameLab
import com.identixia.facesdk.data.FrameLabResult
import com.identixia.facesdk.data.ImageUtils
import com.identixia.facesdk.ui.components.AnnotatedImage
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.CameraDock
import com.identixia.facesdk.ui.components.CameraPrompt
import com.identixia.facesdk.ui.components.CameraSurface
import com.identixia.facesdk.ui.components.Eyebrow
import com.identixia.facesdk.ui.components.LiveBadge
import com.identixia.facesdk.ui.components.MetricTile
import com.identixia.facesdk.ui.components.ReticleStyle
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Verdict
import com.identixia.facesdk.ui.components.rememberFaceCamera
import com.identixia.facesdk.ui.theme.NumericStyle
import com.identixia.facesdk.ui.rememberCameraPermission
import com.identixia.facesdk.ui.rememberPhotoPicker
import com.identixia.facesdk.ui.rememberSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The `FaceImage` API on its own: how a frame is built, and what the geometry calls do.
 *
 * Useful when you are feeding the SDK from somewhere unusual — a scanner, a video decoder,
 * an IP camera — and need to know which factory to reach for and what each one costs.
 *
 * The page is arranged around one comparison: the picture that went in, and the picture
 * that came back out of `toJpeg`. Everything else on it explains the distance between them.
 */
@Composable
fun FrameLabScreen(nav: NavHostController) {
    val settings by rememberSettings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permission = rememberCameraPermission()

    var lens by remember {
        mutableStateOf(if (settings.frontCamera) CameraLens.FRONT else CameraLens.BACK)
    }
    val camera = rememberFaceCamera(lens)

    var source by remember { mutableStateOf<Bitmap?>(null) }
    var quarters by remember { mutableIntStateOf(0) }
    var mirror by remember { mutableStateOf<Boolean?>(null) }
    var cropCentre by remember { mutableStateOf(false) }
    var quality by remember { mutableFloatStateOf(85f) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FrameLabResult?>(null) }

    val pickPhoto = rememberPhotoPicker { uri ->
        scope.launch {
            source = withContext(Dispatchers.IO) { ImageUtils.decodeUri(context, uri) }
            result = null
        }
    }

    // Re-run whenever the source or an operation changes so each option is visible without
    // a separate "Run" tap. Frame ops do not need live face detect.
    LaunchedEffect(source, quarters, mirror, cropCentre, quality) {
        val bitmap = source ?: return@LaunchedEffect
        busy = true
        result = FrameLab.run(
            context = context,
            source = bitmap,
            quarters = quarters,
            mirrorVertical = mirror,
            cropToCentre = cropCentre,
            jpegQuality = quality.toInt(),
        )
        busy = false
    }

    /** The operations, as the one line they amount to. */
    val recipe = buildList {
        if (quarters != 0) add("rotated(${quarters * 90}°)")
        when (mirror) {
            true -> add("mirror(vertical)")
            false -> add("mirror(horizontal)")
            null -> Unit
        }
        if (cropCentre) add("cropped(centre)")
        add("toJpeg(${quality.toInt()})")
    }.joinToString(" → ")

    CameraScreen(
        title = "Frame operations",
        nav = nav,
        topBarTrailing = {
            if (source == null) LiveBadge(active = permission.granted && IdentixiaFaceSdk.isReady)
        },
        resultLabel = result?.let { if (it.output == null) "Nothing came back" else "Frame result" },
        optionsLabel = "Operations",
        options = {
            Text(
                "Applied in this order, to one handle. Decoding the same picture once per " +
                    "call is the cheapest mistake to make with this API and the easiest to " +
                    "miss, which is why the geometry here runs on a single FaceImage.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))

            Eyebrow("rotated(quarters)")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 2, 3).forEach { q ->
                    FilterChip(
                        selected = quarters == q,
                        onClick = { quarters = q },
                        label = { Text("${q * 90}°") },
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Eyebrow("mirror(vertical)")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(mirror == null, { mirror = null }, { Text("none") })
                FilterChip(mirror == false, { mirror = false }, { Text("horizontal") })
                FilterChip(mirror == true, { mirror = true }, { Text("vertical") })
            }

            Spacer(Modifier.height(18.dp))
            Eyebrow("cropped(Rect)")
            Spacer(Modifier.height(8.dp))
            FilterChip(
                selected = cropCentre,
                onClick = { cropCentre = !cropCentre },
                label = { Text("centre square, half size") },
            )

            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Eyebrow("toJpeg(quality)")
                Spacer(Modifier.weight(1f))
                Text(quality.toInt().toString(), style = NumericStyle)
            }
            Slider(
                value = quality,
                onValueChange = { quality = it },
                valueRange = 30f..100f,
                steps = 13,
            )
            Text(
                "Quality is where the bytes are. Everything above it changes the shape of " +
                    "the picture; this changes what it weighs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        info = {
            Text(
                "Four factories build a FaceImage: from a Bitmap, from JPEG bytes, from PNG " +
                    "bytes, and from a file path. They are measured here on the same picture " +
                    "so the costs are comparable — and they are not equal. A decoder you feed " +
                    "bytes to is doing work a Bitmap has already done.\n\n" +
                    "The geometry calls then run on one handle, in order. Rotating and " +
                    "cropping return a new FaceImage and leave the old one open, which is why " +
                    "each step closes the handle it replaces.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        camera = {
            val preview = result?.output ?: source
            if (preview != null) {
                // Prefer the transformed result so each option change is visible here, not
                // only in the sheet below.
                AnnotatedImage(
                    bitmap = preview,
                    annotations = emptyList(),
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // No face detect — this page is about FrameImage geometry, not recognition.
                CameraSurface(
                    controller = camera,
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
            if (permission.granted) {
                CameraPrompt(
                    text = when {
                        !IdentixiaFaceSdk.isReady -> IdentixiaFaceSdk.describe()
                        source == null -> "Point at anything"
                        result?.output != null -> "Showing result"
                        else -> "Working…"
                    },
                    detail = if (source == null) {
                        "Tap the shutter · any picture will do, a face is not required"
                    } else {
                        recipe
                    },
                )
            }
        },
        dock = {
            CameraDock(
                onCapture = {
                    camera.captureNextFrame { bitmap ->
                        if (bitmap != null) {
                            source = bitmap
                            result = null
                        }
                    }
                },
                captureEnabled = permission.granted && !busy,
                busy = busy,
                onPick = pickPhoto,
                onSwitchCamera = {
                    lens = if (lens == CameraLens.FRONT) CameraLens.BACK else CameraLens.FRONT
                },
                onRetake = {
                    source = null
                    result = null
                },
                retaking = source != null,
            )
        },
    ) {
        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "The pipeline", eyebrow = "Runs when options change")
                Spacer(Modifier.height(10.dp))
                Text(
                    recipe,
                    style = NumericStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (source == null) "Capture or pick a picture first."
                    else if (busy) "Applying…"
                    else "Result is shown above. Open Operations to change rotate / mirror / crop / JPEG.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        result?.let { res ->
            item {
                SurfaceCard(Modifier.gutter()) {
                    SectionHeader(title = "Before and after", eyebrow = "One handle, in order")
                    Spacer(Modifier.height(14.dp))
                    // Side by side, because every number further down this page is a
                    // description of the difference between these two pictures.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ComparePane("Source", source, res.sourceSize, Modifier.weight(1f))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp).size(18.dp),
                        )
                        ComparePane("Result", res.output, res.resultSize, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile("JPEG", "${res.outputBytes / 1024} KB", Modifier.weight(1f))
                        MetricTile(
                            "Total",
                            res.report.totalMs.formatMillis(),
                            Modifier.weight(1f),
                        )
                        MetricTile("Steps", res.report.steps.size.toString(), Modifier.weight(1f))
                    }
                    if (res.pipeline.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Eyebrow("Ran")
                        Spacer(Modifier.height(6.dp))
                        res.pipeline.forEachIndexed { index, call ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StepDot(index + 1)
                                Spacer(Modifier.width(10.dp))
                                Text(call, style = NumericStyle)
                            }
                            if (index != res.pipeline.lastIndex) Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }

            if (res.factories.isNotEmpty()) {
                item {
                    SurfaceCard(Modifier.gutter()) {
                        SectionHeader(
                            title = "The four factories",
                            eyebrow = "FaceImage.from…",
                            subtitle = "Measured on the same picture, so the costs compare.",
                        )
                        Spacer(Modifier.height(12.dp))
                        res.factories.forEachIndexed { index, fact ->
                            FactoryRow(fact, res.report.steps.getOrNull(index)?.ms)
                            if (index != res.factories.lastIndex) Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }

            item { CallReportCard(res.report, Modifier.gutter(), initiallyExpanded = true) }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}

/** One side of the before-and-after, with its dimensions under it. */
@Composable
private fun ComparePane(
    label: String,
    bitmap: Bitmap?,
    size: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Eyebrow(label)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = label,
                    // Fit, not crop: a page about rotation and cropping must not crop.
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    "nothing",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            size,
            style = NumericStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FactoryRow(fact: FactoryFact, millis: Double?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                fact.call,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                fact.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (millis != null) {
            Text(
                millis.formatMillis(),
                style = NumericStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
        }
        StatusPill(
            text = if (fact.ok) "ok" else "failed",
            verdict = if (fact.ok) Verdict.Pass else Verdict.Fail,
        )
    }
}

@Composable
private fun StepDot(number: Int) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(22.dp),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
