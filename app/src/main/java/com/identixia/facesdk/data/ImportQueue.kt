package com.identixia.facesdk.data

import android.net.Uri

/** Where a batch of photos came from. Shown on the import screen so the user can tell. */
enum class ImportSource(val label: String) {
    PHOTOS("Selected photos"),
    FOLDER("Folder"),
}

/**
 * The photos waiting to be imported, handed from the picker to the import screen.
 *
 * A process-wide holder rather than a navigation argument: a folder can easily be two
 * hundred `content://` URIs, and a route string is not the place for that. It is read once
 * and cleared, so a back-and-forward through the import screen does not silently re-run the
 * same batch.
 */
object ImportQueue {

    private var pending: List<Uri> = emptyList()
    private var source: ImportSource = ImportSource.PHOTOS

    val size: Int get() = pending.size

    fun offer(uris: List<Uri>, from: ImportSource) {
        pending = uris
        source = from
    }

    /** Takes the batch and empties the queue. */
    fun take(): Pair<List<Uri>, ImportSource> {
        val batch = pending to source
        pending = emptyList()
        return batch
    }
}
