package com.identixia.facesdk.data

import android.util.Base64
import com.identixia.facesdk.engine.FaceRecognizer
import com.identixia.facesdk.engine.FaceTemplate
import com.identixia.facesdk.engine.FaceTemplateCodec
import com.identixia.facesdk.engine.FaceTrackingSession
import com.identixia.facesdk.engine.VerificationPolicy
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One person the tracker has met, and what is known about them. */
data class TrackedPerson(
    val number: Int,
    val template: FaceTemplate,
    val firstSeen: Long,
    var lastSeen: Long,
    var appearances: Int,
) {
    val label: String get() = "Person $number"
}

/** Why a track got the number it got. Shown on screen, because the answer is the demo. */
enum class RosterOrigin(val label: String) {
    NEW("new person"),
    TRACKER_MEMORY("tracker memory"),
    TEMPLATE_MATCH("template match"),
    RESTORED("restored from disk"),
}

data class RosterAssignment(
    val number: Int,
    val origin: RosterOrigin,
    val similarity: Float,
)

/**
 * Stable person numbers on top of the tracker's track ids.
 *
 * A **track id is not a person**. Re-identification must be strict: false merges (calling a
 * stranger "Person 1") are worse than handing out an extra number. Every reuse is confirmed
 * with a full [FaceRecognizer.compare] against the stored template, not tracker memory alone.
 */
class TrackerRoster(private val directory: File) {

    private val people = LinkedHashMap<Int, TrackedPerson>()
    private val byTrack = HashMap<Long, Int>()
    private var nextNumber = 1

    val known: List<TrackedPerson> get() = people.values.sortedBy { it.number }
    val size: Int get() = people.size

    fun numberFor(trackId: Long): Int? = byTrack[trackId]

    fun person(number: Int): TrackedPerson? = people[number]

    /**
     * Works out who this track is, and tells the tracker.
     *
     * Returns null when the tracker cannot produce a template yet — which happens for the
     * first frame or two of a new face, and is not an error. Call again next frame.
     */
    suspend fun assign(
        session: FaceTrackingSession,
        trackId: Long,
        policy: VerificationPolicy,
    ): RosterAssignment? {
        byTrack[trackId]?.let { existing ->
            touch(existing)
            return RosterAssignment(existing, RosterOrigin.TRACKER_MEMORY, 1f)
        }

        val template = session.templateFor(trackId) ?: return null
        val threshold = policy.matchThreshold.coerceAtLeast(MIN_REID_THRESHOLD)

        // 1. Tracker memory suggests a prior track — then prove it with a real template
        // compare. TrackerMatchFaces alone was the false-merge source (native floor was 0.5).
        val remembered = session.match(template, MATCH_CANDIDATES, threshold)
            .filter { it.trackId != trackId && byTrack.containsKey(it.trackId) }
            .maxByOrNull { it.similarity }
        if (remembered != null) {
            val number = byTrack.getValue(remembered.trackId)
            val stored = people[number]?.template
            val confirmed = if (stored != null) {
                runCatching { FaceRecognizer.compare(template, stored) }.getOrDefault(-1f)
            } else {
                -1f
            }
            if (confirmed >= threshold) {
                bind(session, trackId, number)
                touch(number)
                return RosterAssignment(number, RosterOrigin.TRACKER_MEMORY, confirmed)
            }
        }

        // 2. Full compare against every known person. Require a clear winner — if two people
        // score close together, treat as unknown rather than guessing.
        var best: TrackedPerson? = null
        var bestScore = -1f
        var secondScore = -1f
        for (candidate in people.values) {
            val score = runCatching { FaceRecognizer.compare(template, candidate.template) }
                .getOrDefault(-1f)
            when {
                score > bestScore -> {
                    secondScore = bestScore
                    bestScore = score
                    best = candidate
                }
                score > secondScore -> secondScore = score
            }
        }
        val clearWinner = best != null &&
            bestScore >= threshold &&
            (bestScore - secondScore) >= MIN_MARGIN
        if (clearWinner) {
            bind(session, trackId, best!!.number)
            touch(best.number)
            return RosterAssignment(best.number, RosterOrigin.TEMPLATE_MATCH, bestScore)
        }

        // Ambiguous: close to someone known but under the re-id bar. Wait for a better
        // frame instead of minting Person N+1 and losing the name on return.
        if (bestScore >= policy.matchThreshold) return null

        // 3. Somebody new — clearly not a known person.
        val number = nextNumber++
        people[number] = TrackedPerson(
            number = number,
            template = template,
            firstSeen = System.currentTimeMillis(),
            lastSeen = System.currentTimeMillis(),
            appearances = 1,
        )
        bind(session, trackId, number)
        return RosterAssignment(number, RosterOrigin.NEW, bestScore.coerceAtLeast(0f))
    }

    /**
     * Writes the label into the tracker and keeps the id alive.
     *
     * `setName` matters more than it looks: after it, every frame carries the label on the
     * `TrackedFace` itself, so the screen draws a name without asking this class anything.
     */
    private fun bind(session: FaceTrackingSession, trackId: Long, number: Int) {
        byTrack[trackId] = number
        session.setName(trackId, "Person $number")
        session.lock(trackId)
    }

    private fun touch(number: Int) {
        people[number]?.let {
            it.lastSeen = System.currentTimeMillis()
            it.appearances += 1
        }
    }

    /** Forgets one person entirely, in the roster and in the tracker. */
    fun forget(session: FaceTrackingSession, number: Int) {
        people.remove(number)
        byTrack.entries.filter { it.value == number }.forEach { (trackId, _) ->
            session.purge(trackId)
            byTrack.remove(trackId)
        }
    }

    fun clear(session: FaceTrackingSession) {
        byTrack.keys.toList().forEach { session.purge(it) }
        byTrack.clear()
        people.clear()
        nextNumber = 1
        trackerFile.delete()
        rosterFile.delete()
    }

    // ------------------------------------------------------------------ persistence

    private val trackerFile: File get() = File(directory, "tracker.state")
    private val rosterFile: File get() = File(directory, "roster.json")

    fun save(session: FaceTrackingSession): Boolean {
        directory.mkdirs()
        val saved = session.save(trackerFile)

        val array = JSONArray()
        for (person in known) {
            array.put(
                JSONObject()
                    .put("number", person.number)
                    .put("firstSeen", person.firstSeen)
                    .put("lastSeen", person.lastSeen)
                    .put("appearances", person.appearances)
                    .put(
                        "template",
                        Base64.encodeToString(
                            FaceTemplateCodec.encode(person.template),
                            Base64.NO_WRAP,
                        ),
                    )
            )
        }
        rosterFile.writeText(JSONObject().put("next", nextNumber).put("people", array).toString())
        return saved
    }

    /** Restores both halves. Returns how many people came back. */
    fun load(session: FaceTrackingSession): Int {
        if (trackerFile.isFile) session.load(trackerFile)
        if (!rosterFile.isFile) return 0

        people.clear()
        byTrack.clear()
        val root = runCatching { JSONObject(rosterFile.readText()) }.getOrNull() ?: return 0
        nextNumber = root.optInt("next", 1)
        val array = root.optJSONArray("people") ?: return 0

        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            val bytes = runCatching {
                Base64.decode(entry.optString("template"), Base64.NO_WRAP)
            }.getOrNull() ?: continue
            val template = runCatching { FaceTemplateCodec.decode(bytes) }.getOrNull() ?: continue
            if (!FaceRecognizer.checkCompatibility(template)) continue

            val number = entry.optInt("number")
            people[number] = TrackedPerson(
                number = number,
                template = template,
                firstSeen = entry.optLong("firstSeen"),
                lastSeen = entry.optLong("lastSeen"),
                appearances = entry.optInt("appearances", 1),
            )
        }
        nextNumber = maxOf(nextNumber, (people.keys.maxOrNull() ?: 0) + 1)
        return people.size
    }

    val hasSavedState: Boolean get() = trackerFile.isFile || rosterFile.isFile

    private companion object {
        const val MATCH_CANDIDATES = 8

        /** Re-id floor at the door match default so leaving and returning keeps the number. */
        const val MIN_REID_THRESHOLD = 0.80f

        /** Best must beat second-best by this much, or we refuse to reuse a number. */
        const val MIN_MARGIN = 0.05f
    }
}
