package com.identixia.facesdk.data

/** One ranked list, handed from an identify result to the full-list screen. */
data class RankedList(
    val candidates: List<Candidate>,
    val threshold: Float,
    val gallerySize: Int,
    /** Which probe face this ranking belongs to, when the photo had more than one. */
    val faceLabel: String = "",
)

/**
 * The ranking waiting to be shown in full.
 *
 * A holder rather than a navigation argument, for the same reason as [ImportQueue]: a gallery
 * of a thousand people produces a thousand rows, and a route string is not the place for
 * that. Unlike the import queue this one is *not* cleared on read — the screen is read-only
 * and a rotation would otherwise leave it blank.
 */
object MatchHandoff {

    @Volatile
    var ranking: RankedList? = null
        private set

    fun offer(list: RankedList) {
        ranking = list
    }

    fun clear() {
        ranking = null
    }
}
