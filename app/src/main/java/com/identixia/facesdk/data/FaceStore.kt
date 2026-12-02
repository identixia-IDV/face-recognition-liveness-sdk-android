package com.identixia.facesdk.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import com.identixia.facesdk.engine.CallReport
import com.identixia.facesdk.engine.CallStep
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.EnrollmentSession
import com.identixia.facesdk.engine.FaceDetector
import com.identixia.facesdk.engine.FaceGallery
import com.identixia.facesdk.engine.FaceImage
import com.identixia.facesdk.engine.FaceObservation
import com.identixia.facesdk.engine.FaceRecognizer
import com.identixia.facesdk.engine.FaceTemplate
import com.identixia.facesdk.engine.FaceTemplateCodec
import com.identixia.facesdk.engine.GallerySubject
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.engine.LivenessDecision
import com.identixia.facesdk.engine.LivenessPolicy
import com.identixia.facesdk.engine.PassiveLivenessEvaluator
import com.identixia.facesdk.engine.SampleOutcome
import com.identixia.facesdk.engine.QualityProfile
import com.identixia.facesdk.engine.VerificationPolicy
import com.identixia.facesdk.engine.formatScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// -------------------------------------------------------------------- models

data class Candidate(val id: Long, val name: String, val note: String, val similarity: Float)

data class ProbeFace(
    val index: Int,
    val bounds: Rect,
    val liveness: Float,
    val quality: Float,
    val ranked: List<Candidate>,
) {
    val best: Candidate? get() = ranked.firstOrNull()
    fun matches(threshold: Float) = ranked.filter { it.similarity >= threshold }
    fun matched(threshold: Float) = (best?.similarity ?: -1f) >= threshold
}

data class IdentifyResult(
    val probe: Bitmap,
    val faces: List<ProbeFace>,
    val threshold: Float,
    val gallerySize: Int,
    val report: CallReport,
) {
    val primary: ProbeFace? get() = faces.maxByOrNull { it.best?.similarity ?: -1f }
    val matched: Boolean get() = faces.any { it.matched(threshold) }
}

sealed interface IdentifyOutcome {
    data class Done(val result: IdentifyResult) : IdentifyOutcome
    data class Rejected(val reason: String, val report: CallReport?) : IdentifyOutcome
}

sealed interface EnrollOutcome {
    data class Enrolled(
        val record: FaceRecord,
        val report: CallReport,
        val duplicates: List<Candidate> = emptyList(),
    ) : EnrollOutcome

    data class Rejected(val reason: String, val report: CallReport?) : EnrollOutcome
}

data class BulkEnrollResult(
    val enrolled: Int,
    val failed: Int,
    val failureSamples: List<String>,
)

data class AnalyzedFace(
    val index: Int,
    val observation: FaceObservation,
    val templateBytes: Int,
    val closest: Candidate?,
) {
    val bounds: Rect get() = observation.bounds
    val landmarks: FloatArray get() = observation.landmarks
}

data class AnalyzeResult(
    val probe: Bitmap,
    val faces: List<AnalyzedFace>,
    val report: CallReport,
    val threshold: Float,
    val gallerySize: Int,
)

data class CompareResult(
    val left: Bitmap,
    val right: Bitmap,
    val similarity: Float,
    val leftFace: FaceObservation?,
    val rightFace: FaceObservation?,
    val threshold: Float,
    val report: CallReport,
) {
    val same: Boolean get() = similarity >= threshold
}

data class LivenessOutcome(
    val probe: Bitmap?,
    val bounds: Rect?,
    val score: Float,
    val quality: Float,
    val threshold: Float,
    val report: CallReport,
) {
    val live: Boolean get() = !score.isNaN() && score >= threshold
}

// --------------------------------------------------------------------- store

/**
 * The sample app's own gallery.
 *
 * The SDK deliberately persists nothing — where face templates live, how long they are kept
 * and who can delete them are decisions for the operator of a deployment, not for a library.
 * So the storage is here: SQLite for records and templates, JPEG files for the images, and a
 * [FaceGallery] held in memory for the actual 1:N search.
 *
 * Everything runs through the SDK's public API. If you are reading this to learn how to use
 * the SDK, this file is the one to copy.
 */
class FaceStore private constructor(context: Context) {

    private val app = context.applicationContext
    private val db = GalleryDb(app)
    private val imagesDir = File(app.filesDir, "gallery").apply { mkdirs() }
    private val index = FaceGallery()

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    @Volatile
    private var loaded = false

    /**
     * Records in SQLite that the engine currently loaded cannot read — normally because a
     * model update changed the template format. They stay on disk; the owner has to
     * re-enrol those people, which is a decision for the operator, not for this app.
     */
    @Volatile
    var incompatibleRecords: Int = 0
        private set

    private fun changed() {
        _revision.value = _revision.value + 1
    }

    /** Fills the in-memory search index from SQLite. Safe to call repeatedly. */
    private suspend fun ensureIndex() {
        if (loaded) return
        withContext(Dispatchers.IO) {
            index.clear()
            var unreadable = 0
            db.allTemplates().forEach { row ->
                // A row whose bytes this model cannot read is skipped, not coerced. Treating
                // unknown bytes as a template of the current model would produce similarity
                // scores that mean nothing, and a 1:N search is not the place to guess.
                val template = runCatching { FaceTemplateCodec.decode(row.feature) }.getOrNull()
                if (template == null || !FaceRecognizer.checkCompatibility(template)) {
                    unreadable++
                    return@forEach
                }
                index.add(
                    GallerySubject(
                        subjectId = row.id.toString(),
                        templates = listOf(template),
                        tag = row.name,
                    )
                )
            }
            incompatibleRecords = unreadable
            loaded = true
        }
    }

    // ---------------------------------------------------------------- read

    fun count(query: String = ""): Int = db.count(query)
    fun get(id: Long): FaceRecord? = db.get(id)
    fun page(query: String, limit: Int, offset: Int): List<FaceRecord> = db.page(query, limit, offset)

    // -------------------------------------------------------------- enroll

    /**
     * Quality + template extraction run in [EnrollmentSession] (AAR). This store only persists
     * the accepted template and images — no SDK logic is reimplemented here.
     */
    suspend fun enroll(
        name: String,
        note: String,
        photo: Bitmap,
        policy: VerificationPolicy,
        livenessPolicy: LivenessPolicy,
        requireLive: Boolean,
        profile: QualityProfile = QualityProfile.ENROLLMENT,
    ): EnrollOutcome {
        if (!IdentixiaFaceSdk.isReady) {
            return EnrollOutcome.Rejected(IdentixiaFaceSdk.describe(), null)
        }
        ensureIndex()

        return try {
            FaceImage.fromBitmap(photo).use { image ->
                if (requireLive) {
                    val liveness = PassiveLivenessEvaluator.evaluate(image, livenessPolicy)
                    if (liveness.decision != LivenessDecision.LIVE) {
                        return@use EnrollOutcome.Rejected(LIVENESS_FAILED, liveness.report)
                    }
                }

                val session = EnrollmentSession(profile = profile, policy = policy, gallery = index)
                when (val sample = session.addSample(image)) {
                    is SampleOutcome.Rejected ->
                        return@use EnrollOutcome.Rejected(sample.reason, null)
                    is SampleOutcome.Accepted -> Unit
                }
                val finished = session.finish()
                val template = finished.templates.first()
                val duplicates = finished.duplicates.map {
                    Candidate(it.subjectId.toLongOrNull() ?: -1L, it.tag, "", it.similarity)
                }

                val face = FaceDetector.detect(image, DetectOptions.BOXES_ONLY).firstOrNull()
                val crop = face?.let { ImageUtils.cropFace(photo, it.bounds) } ?: photo
                persistEnrollment(name, note, photo, crop, template, finished.report, duplicates)
            }
        } catch (ex: Exception) {
            EnrollOutcome.Rejected(ex.message ?: "Enrollment failed", null)
        }
    }

    /** Bulk enroll: one person per photo. Names come from file names when [nameFor] is null. */
    suspend fun enrollMany(
        photos: List<Pair<String, Bitmap>>,
        policy: VerificationPolicy,
        livenessPolicy: LivenessPolicy,
        requireLive: Boolean,
        profile: QualityProfile = QualityProfile.ENROLLMENT,
    ): BulkEnrollResult {
        var ok = 0
        var failed = 0
        val failures = ArrayList<String>()
        for ((label, photo) in photos) {
            when (val outcome = enroll(label, "", photo, policy, livenessPolicy, requireLive, profile)) {
                is EnrollOutcome.Enrolled -> ok++
                is EnrollOutcome.Rejected -> {
                    failed++
                    failures += "$label: ${outcome.reason}"
                }
            }
        }
        return BulkEnrollResult(ok, failed, failures.take(12))
    }

    private suspend fun persistEnrollment(
        name: String,
        note: String,
        photo: Bitmap,
        crop: Bitmap,
        template: FaceTemplate,
        sdkReport: CallReport,
        duplicates: List<Candidate>,
    ): EnrollOutcome {
        val id = withContext(Dispatchers.IO) {
            val newId = db.insert(name.trim(), note.trim(), isoNow(), FaceTemplateCodec.encode(template))
            val cropFile = File(imagesDir, "${newId}_crop.jpg")
            val originalFile = File(imagesDir, "${newId}_original.jpg")
            cropFile.writeBytes(ImageUtils.jpeg(crop))
            originalFile.writeBytes(ImageUtils.jpeg(photo, 90))
            db.setPaths(newId, cropFile.absolutePath, originalFile.absolutePath)
            newId
        }
        val finalName = name.trim().ifEmpty { autoName(id) }
        if (finalName != name.trim()) db.update(id, finalName, note.trim())
        index.add(GallerySubject(id.toString(), listOf(template), finalName))
        val report = sdkReport.copy(
            headline = if (duplicates.isEmpty()) "Saved $finalName as ID $id"
            else "Saved $finalName as ID $id · also matches " +
                duplicates.joinToString(", ") { "${it.name} (${it.similarity.formatScore()})" },
        )
        db.setReport(id, report.toJson())
        changed()
        return EnrollOutcome.Enrolled(db.get(id)!!, report, duplicates)
    }

    // ------------------------------------------------------------ identify

    suspend fun identify(
        probe: Bitmap,
        policy: VerificationPolicy,
        livenessPolicy: LivenessPolicy,
        requireLive: Boolean,
    ): IdentifyOutcome {
        if (!IdentixiaFaceSdk.isReady) {
            return IdentifyOutcome.Rejected(IdentixiaFaceSdk.describe(), null)
        }
        ensureIndex()

        val options = DetectOptions(
            wantLiveness = requireLive,
            wantQuality = true,
        )

        return FaceImage.fromBitmap(probe).use { image ->
            val faces = FaceDetector.detect(image, options)
            if (faces.isEmpty()) return@use IdentifyOutcome.Rejected(NO_FACE, null)

            if (requireLive) {
                val lowest = faces.minOf { it.livenessScore }
                val allLive = faces.all {
                    !it.livenessScore.isNaN() && it.livenessScore >= livenessPolicy.liveThreshold
                }
                if (!allLive) {
                    return@use IdentifyOutcome.Rejected(
                        "$LIVENESS_FAILED Lowest score ${lowest.formatScore()}.", null,
                    )
                }
            }

            val probeFaces = ArrayList<ProbeFace>()
            var lastReport: CallReport? = null
            faces.forEachIndexed { i, face ->
                val template = runCatching { FaceRecognizer.extractTemplate(image, face) }.getOrNull()
                    ?: return@forEachIndexed
                val ranked = index.rankAll(template)
                    .map { Candidate(it.subjectId.toLong(), it.tag, noteFor(it.subjectId), it.similarity) }
                    .take(TOP_K)
                val search = index.identify(template, policy, TOP_K)
                lastReport = search.report
                probeFaces += ProbeFace(i, Rect(face.bounds), face.livenessScore, face.qualityScore, ranked)
            }

            if (probeFaces.isEmpty()) return@use IdentifyOutcome.Rejected(COULD_NOT_READ, lastReport)

            val best = probeFaces.mapNotNull { it.best?.similarity }.maxOrNull()
            IdentifyOutcome.Done(
                IdentifyResult(
                    probe = probe,
                    faces = probeFaces,
                    threshold = policy.matchThreshold,
                    gallerySize = index.size,
                    report = lastReport ?: CallReport(
                        "identify", emptyList(),
                        if (best == null) "Gallery is empty"
                        else "Best ${best.formatScore()} against ${policy.matchThreshold.formatScore()}",
                    ),
                )
            )
        }
    }

    // ------------------------------------------------------------- analyze

    suspend fun analyze(
        probe: Bitmap,
        options: DetectOptions,
        policy: VerificationPolicy,
    ): AnalyzeResult {
        ensureIndex()
        if (!IdentixiaFaceSdk.isReady) {
            return AnalyzeResult(
                probe, emptyList(),
                CallReport("detect", emptyList(), IdentixiaFaceSdk.describe(), success = false),
                policy.matchThreshold, index.size,
            )
        }
        return FaceImage.fromBitmap(probe).use { image ->
            val steps = ArrayList<CallStep>()
            suspend fun <T> timed(
                name: String,
                ok: (T) -> Boolean = { true },
                detail: (T) -> String,
                block: suspend () -> T,
            ): T {
                val started = SystemClock.elapsedRealtimeNanos()
                val value = block()
                steps += CallStep(name, (SystemClock.elapsedRealtimeNanos() - started) / 1e6, detail(value), ok(value))
                return value
            }

            val found = timed(
                "detect",
                ok = { it.isNotEmpty() },
                detail = { if (it.isEmpty()) "no face" else "${it.size} face(s)" },
            ) { FaceDetector.detect(image, options).take(MAX_ANALYZE_FACES) }

            val faces = found.mapIndexed { i, face ->
                val template = timed(
                    "extractTemplate[$i]",
                    ok = { it != null },
                    detail = { t -> t?.let { "${it.size} bytes" } ?: "none" },
                ) { runCatching { FaceRecognizer.extractTemplate(image, face) }.getOrNull() }
                val closest = template
                    ?.let { tpl ->
                        timed(
                            "rank[$i]",
                            detail = { hit ->
                                hit?.let { "${it.tag} ${it.similarity.formatScore()}" } ?: "no gallery hit"
                            },
                        ) { index.rankAll(tpl).firstOrNull() }
                    }
                    ?.let { Candidate(it.subjectId.toLong(), it.tag, noteFor(it.subjectId), it.similarity) }
                AnalyzedFace(i, face, template?.size ?: 0, closest)
            }
            val bestHit = faces.mapNotNull { it.closest }.maxByOrNull { it.similarity }
            val headline = if (faces.isEmpty()) "No face found"
            else "${faces.size} face(s)" +
                    (bestHit?.let { " · closest ${it.name} ${it.similarity.formatScore()}" }.orEmpty())
            AnalyzeResult(
                probe = probe,
                faces = faces,
                report = CallReport("detect", steps.toList(), headline, success = faces.isNotEmpty()),
                threshold = policy.matchThreshold,
                gallerySize = index.size,
            )
        }
    }

    // ------------------------------------------------------------- compare

    suspend fun compare(left: Bitmap, right: Bitmap, policy: VerificationPolicy): CompareResult {
        val options = DetectOptions(wantQuality = true)
        val steps = ArrayList<CallStep>()
        suspend fun <T> timed(
            name: String,
            ok: (T) -> Boolean = { true },
            detail: (T) -> String,
            block: suspend () -> T,
        ): T {
            val started = SystemClock.elapsedRealtimeNanos()
            val value = block()
            steps += CallStep(name, (SystemClock.elapsedRealtimeNanos() - started) / 1e6, detail(value), ok(value))
            return value
        }

        suspend fun side(label: String, bitmap: Bitmap): Pair<FaceObservation?, FaceTemplate?> =
            FaceImage.fromBitmap(bitmap).use { image ->
                val face = timed(
                    "detect[$label]",
                    ok = { it != null },
                    detail = { f ->
                        f?.let { "${it.bounds.width()}×${it.bounds.height()}" } ?: "no face"
                    },
                ) { FaceDetector.detectLargest(image, options) }
                if (face == null) return@use null to null
                val template = timed(
                    "extractTemplate[$label]",
                    ok = { it != null },
                    detail = { t -> t?.let { "${it.size} bytes" } ?: "none" },
                ) { runCatching { FaceRecognizer.extractTemplate(image, face) }.getOrNull() }
                face to template
            }

        val (leftFace, leftTemplate) = side("A", left)
        val (rightFace, rightTemplate) = side("B", right)

        val similarity =
            if (leftTemplate == null || rightTemplate == null) {
                steps += CallStep("compareTemplates", 0.0, "skipped — missing template", ok = false)
                -1f
            } else {
                timed(
                    "compareTemplates",
                    ok = { it >= 0f },
                    detail = { if (it < 0f) "failed" else it.formatScore() },
                ) { runCatching { FaceRecognizer.compare(leftTemplate, rightTemplate) }.getOrDefault(-1f) }
            }

        val headline = when {
            leftFace == null -> "No face in image A"
            rightFace == null -> "No face in image B"
            similarity < 0f -> "Templates could not be compared"
            similarity >= policy.matchThreshold ->
                "Same person · ${similarity.formatScore()} ≥ ${policy.matchThreshold.formatScore()}"

            else ->
                "Different people · ${similarity.formatScore()} < ${policy.matchThreshold.formatScore()}"
        }

        return CompareResult(
            left = left,
            right = right,
            similarity = similarity,
            leftFace = leftFace,
            rightFace = rightFace,
            threshold = policy.matchThreshold,
            report = CallReport("compareTemplates", steps.toList(), headline, success = similarity >= 0f),
        )
    }

    // ------------------------------------------------------------ liveness

    suspend fun liveness(probe: Bitmap, policy: LivenessPolicy): LivenessOutcome {
        if (!IdentixiaFaceSdk.isReady) {
            return LivenessOutcome(
                probe, null, Float.NaN, Float.NaN, policy.liveThreshold,
                CallReport("checkLiveness", emptyList(), IdentixiaFaceSdk.describe(), success = false),
            )
        }
        return runCatching {
            FaceImage.fromBitmap(probe).use { image ->
                // One detect + one checkLiveness (score + quality from the same Luxand pass).
                val detectStarted = SystemClock.elapsedRealtimeNanos()
                val face = FaceDetector.detectLargest(image, DetectOptions.BOXES_ONLY)
                val detectMs = (SystemClock.elapsedRealtimeNanos() - detectStarted) / 1e6
                if (face == null) {
                    return@use LivenessOutcome(
                        probe = probe,
                        bounds = null,
                        score = Float.NaN,
                        quality = Float.NaN,
                        threshold = policy.liveThreshold,
                        report = CallReport(
                            "checkLiveness",
                            listOf(CallStep("detect", detectMs, "no face", ok = false)),
                            "No face found",
                            success = false,
                        ),
                    )
                }
                val result = PassiveLivenessEvaluator.evaluate(image, face, policy)
                val report = CallReport(
                    function = "checkLiveness",
                    steps = listOf(CallStep("detect", detectMs, "1 face", ok = true)) + result.report.steps,
                    headline = result.report.headline,
                    success = result.report.success,
                )
                LivenessOutcome(
                    probe = probe,
                    bounds = Rect(face.bounds),
                    score = result.score,
                    quality = result.qualityScore,
                    threshold = result.appliedThreshold,
                    report = report,
                )
            }
        }.getOrElse {
            LivenessOutcome(
                probe, null, Float.NaN, Float.NaN, policy.liveThreshold,
                CallReport("checkLiveness", emptyList(), it.message ?: "Liveness failed", success = false),
            )
        }
    }

    // --------------------------------------------------------- edit/delete

    fun update(id: Long, name: String, note: String): Boolean =
        db.update(id, name.trim(), note.trim()).also {
            if (it) {
                index.get(id.toString())?.let { subject ->
                    index.add(subject.copy(tag = name.trim()))
                }
                changed()
            }
        }

    fun delete(id: Long): Boolean {
        val rec = db.get(id) ?: return false
        val ok = db.delete(id)
        if (ok) {
            listOf(rec.cropPath, rec.originalPath).filter { it.isNotEmpty() }.forEach { File(it).delete() }
            index.remove(id.toString())
            changed()
        }
        return ok
    }

    fun deleteAll(): Int {
        val n = db.deleteAll()
        imagesDir.listFiles()?.forEach { it.delete() }
        index.clear()
        changed()
        return n
    }

    private fun noteFor(subjectId: String): String =
        runCatching { db.get(subjectId.toLong())?.note.orEmpty() }.getOrDefault("")

    companion object {
        fun autoName(id: Long): String = "Person $id"

        const val TOP_K = 100
        const val MAX_ANALYZE_FACES = 10
        const val NO_FACE = "No face found. Use a clear, front-facing photo."
        const val COULD_NOT_READ = "Could not read this face. Use a clear, front-facing photo."
        const val LIVENESS_FAILED = "Liveness check failed. Use a live face, not a photo or a screen."

        @Volatile
        private var instance: FaceStore? = null

        fun get(context: Context): FaceStore =
            instance ?: synchronized(this) { instance ?: FaceStore(context).also { instance = it } }

        fun isoNow(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())

        fun parseIso(iso: String): Date? = runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(iso)
        }.getOrNull()
    }
}
