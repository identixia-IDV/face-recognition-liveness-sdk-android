package com.identixia.facesdk.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.identixia.facesdk.engine.CallReport
import com.identixia.facesdk.engine.CallStep
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.FaceDetector
import com.identixia.facesdk.engine.FaceImage
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.engine.IpCameraSource
import com.identixia.facesdk.engine.cropped
import com.identixia.facesdk.engine.mirror
import com.identixia.facesdk.engine.rotated
import com.identixia.facesdk.engine.toJpeg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The two lab screens that exercise parts of the SDK no ordinary flow reaches: the image
 * pipeline itself, and a camera on the network.
 *
 * These live in the sample rather than in the SDK because they answer a question an
 * integrator has once — "which factory should I use, and what do the geometry calls cost" —
 * rather than something an app does in production.
 */

// --------------------------------------------------------------- frame lab

/** One way of building a [FaceImage], and what it cost on this picture. */
data class FactoryFact(val call: String, val detail: String, val ok: Boolean)

data class FrameLabResult(
    val report: CallReport,
    /** The image after rotate / mirror / crop, decoded back from `toJpeg`. */
    val output: Bitmap?,
    /** The four factories, measured on the same picture so the costs are comparable. */
    val factories: List<FactoryFact>,
    val sourceSize: String,
    val resultSize: String,
    val outputBytes: Int,
    /** The geometry calls that actually ran, in order, as a readable chain. */
    val pipeline: List<String>,
)

object FrameLab {

    /**
     * Builds a [FaceImage] each supported way on the same picture so the costs are
     * comparable, then runs the geometry calls on a single handle — which is how production
     * code should use it. Decoding the same picture once per call is the cheapest mistake to
     * make with this API and the easiest to miss.
     */
    suspend fun run(
        context: Context,
        source: Bitmap,
        quarters: Int,
        mirrorVertical: Boolean?,
        cropToCentre: Boolean,
        jpegQuality: Int,
    ): FrameLabResult = withContext(Dispatchers.Default) {
        if (!IdentixiaFaceSdk.isReady) {
            return@withContext FrameLabResult(
                CallReport("Frame", emptyList(), IdentixiaFaceSdk.describe(), success = false),
                null, emptyList(), "—", "—", 0, emptyList(),
            )
        }

        val steps = ArrayList<CallStep>()
        val factories = ArrayList<FactoryFact>()
        val pipeline = ArrayList<String>()
        var sourceSize = "—"
        var resultSize = "—"
        val jpegBytes = ImageUtils.jpeg(source, jpegQuality)
        val pngBytes = ImageUtils.png(source)
        val file = File(context.cacheDir, "framelab-source.jpg").apply { writeBytes(jpegBytes) }

        fun <T> timed(name: String, detail: (T) -> String, ok: (T) -> Boolean = { true }, block: () -> T): T {
            val started = System.nanoTime()
            val value = block()
            steps += CallStep(name, (System.nanoTime() - started) / 1e6, detail(value), ok(value))
            return value
        }

        // --- the four factories, each measured on the same picture ---
        timed("FaceImage.fromBitmap", { it?.let { i -> "${i.width} × ${i.height}" } ?: "null" }, { it != null }) {
            runCatching { FaceImage.fromBitmap(source) }.getOrNull()
        }?.use { factories += FactoryFact("fromBitmap", "${it.width} × ${it.height}", true) }

        timed("FaceImage.fromJpeg", { it?.let { i -> "${i.width} × ${i.height}" } ?: "null" }, { it != null }) {
            runCatching { FaceImage.fromJpeg(jpegBytes) }.getOrNull()
        }?.use { factories += FactoryFact("fromJpeg", "${jpegBytes.size} bytes at q$jpegQuality", true) }

        timed("FaceImage.fromPng", { it?.let { i -> "${i.width} × ${i.height}" } ?: "null" }, { it != null }) {
            runCatching { FaceImage.fromPng(pngBytes) }.getOrNull()
        }?.use { factories += FactoryFact("fromPng", "${pngBytes.size} bytes", true) }

        timed("FaceImage.fromFile", { it?.let { i -> "${i.width} × ${i.height}" } ?: "null" }, { it != null }) {
            runCatching { FaceImage.fromFile(file.absolutePath) }.getOrNull()
        }?.use { factories += FactoryFact("fromFile", file.name, true) }

        // --- geometry, on one handle ---
        var current = runCatching { FaceImage.fromBitmap(source) }.getOrNull()
            ?: return@withContext FrameLabResult(
                CallReport("Frame", steps, "FaceImage.fromBitmap returned null", success = false),
                null, factories, sourceSize, resultSize, 0, pipeline,
            )
        sourceSize = "${current.width} × ${current.height}"

        if (quarters != 0) {
            val rotated = timed(
                "rotated($quarters)",
                { it?.let { i -> "${i.width} × ${i.height}" } ?: "null" },
                { it != null },
            ) { current.rotated(quarters) }
            if (rotated != null) {
                current.close()
                current = rotated
                pipeline += "rotated(${quarters * 90}°)"
            }
        }

        if (mirrorVertical != null) {
            timed(
                if (mirrorVertical) "mirror(vertical)" else "mirror(horizontal)",
                { "in place" },
            ) { current.mirror(mirrorVertical) }
            pipeline += if (mirrorVertical) "mirror(vertical)" else "mirror(horizontal)"
        }

        if (cropToCentre) {
            val side = minOf(current.width, current.height) / 2
            val rect = Rect(
                (current.width - side) / 2,
                (current.height - side) / 2,
                (current.width - side) / 2 + side,
                (current.height - side) / 2 + side,
            )
            val cropped = timed(
                "cropped($side × $side)",
                { it?.let { i -> "${i.width} × ${i.height}" } ?: "null" },
                { it != null },
            ) { current.cropped(rect) }
            if (cropped != null) {
                current.close()
                current = cropped
                pipeline += "cropped($side × $side)"
            }
        }

        val encoded = timed(
            "toJpeg($jpegQuality)",
            { bytes -> bytes?.let { "${it.size} bytes" } ?: "null" },
            { it != null && it.isNotEmpty() },
        ) { current.toJpeg(jpegQuality) }

        resultSize = "${current.width} × ${current.height}"
        pipeline += "toJpeg($jpegQuality)"
        current.close()

        val output = encoded?.let { ImageUtils.decodeBytes(it) }
        FrameLabResult(
            report = CallReport(
                function = "Frame",
                steps = steps,
                headline = if (output == null) "toJpeg produced nothing"
                else "${output.width} × ${output.height} · ${encoded.size} bytes",
                success = output != null,
            ),
            output = output,
            factories = factories,
            sourceSize = sourceSize,
            resultSize = resultSize,
            outputBytes = encoded?.size ?: 0,
            pipeline = pipeline,
        )
    }
}

// -------------------------------------------------------------- ip camera

data class IpCameraResult(
    val report: CallReport,
    val preview: Bitmap?,
    val faces: List<Rect>,
    val framesGrabbed: Int,
)

object IpCameraProbe {

    /**
     * Opens an MJPEG camera, grabs a few frames and detects on the last one. The session is
     * opened, used and closed in one call: a camera session left open across a screen
     * rotation is a socket nobody owns.
     */
    suspend fun run(
        url: String,
        user: String,
        password: String,
        frames: Int = 3,
    ): IpCameraResult = withContext(Dispatchers.IO) {
        val steps = ArrayList<CallStep>()

        fun <T> timed(name: String, detail: (T) -> String, ok: (T) -> Boolean = { true }, block: () -> T): T {
            val started = System.nanoTime()
            val value = block()
            steps += CallStep(name, (System.nanoTime() - started) / 1e6, detail(value), ok(value))
            return value
        }

        if (!IdentixiaFaceSdk.isReady) {
            return@withContext IpCameraResult(
                CallReport("openIpCamera", steps, IdentixiaFaceSdk.describe(), success = false),
                null, emptyList(), 0,
            )
        }

        val session = timed(
            "openIpCamera",
            { if (it == null) "could not open $url" else "connected" },
            { it != null },
        ) { IpCameraSource.open(url, user, password) }
            ?: return@withContext IpCameraResult(
                CallReport(
                    "openIpCamera", steps,
                    "No stream at that address. Check the URL, the credentials, and that this " +
                        "device is on the same network.",
                    success = false,
                ),
                null, emptyList(), 0,
            )

        var grabbed = 0
        var lastJpeg: ByteArray? = null
        var faces: List<Rect> = emptyList()

        try {
            repeat(frames) { index ->
                val frame = timed(
                    "grab #${index + 1}",
                    { it?.let { i -> "${i.width} × ${i.height}" } ?: "no frame" },
                    { it != null },
                ) { session.grab() }

                if (frame != null) {
                    grabbed++
                    frame.use { image ->
                        if (index == frames - 1) {
                            faces = timed(
                                "detect",
                                { "${it.size} face" + if (it.size == 1) "" else "s" },
                                { it.isNotEmpty() },
                            ) {
                                FaceDetector.detectBlocking(image, DetectOptions.BOXES_ONLY)
                                    .map { hit -> Rect(hit.bounds) }
                            }
                            lastJpeg = timed(
                                "toJpeg",
                                { b -> b?.let { "${it.size} bytes" } ?: "null" },
                                { it != null },
                            ) { image.toJpeg(88) }
                        }
                    }
                }
            }
        } finally {
            timed("camera.close", { "released" }) { session.close() }
        }

        IpCameraResult(
            report = CallReport(
                function = "openIpCamera",
                steps = steps,
                headline = if (grabbed == 0) "Connected, but no frame arrived"
                else "$grabbed frame" + (if (grabbed == 1) "" else "s") +
                    " · ${faces.size} face" + (if (faces.size == 1) "" else "s") + " on the last one",
                success = grabbed > 0,
            ),
            preview = lastJpeg?.let { ImageUtils.decodeBytes(it) },
            faces = faces,
            framesGrabbed = grabbed,
        )
    }
}
