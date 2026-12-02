package `in`.melo.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/** One continuous stretch of listening: when it began on the wall clock, how long it ran, what was playing. */
data class ListeningSegment(val startedAt: Long, val playedMs: Long, val trackId: String)

/**
 * How long was actually listened, whatever the source.
 *
 * The player already measures every stretch of listening it closes — pausing, an error, a track
 * change and a heartbeat each minute all end one. This store keeps only what that measure returns,
 * one JSON line per closed segment, so a recap can add up minutes without the player having to
 * measure anything a second time. Written on the device and read from nowhere else.
 */
class ListeningSegments private constructor(context: Context) {
    private val directory = context.applicationContext.filesDir
    private val file = File(directory, FILE_NAME)
    private val mutable = MutableStateFlow<List<ListeningSegment>>(emptyList())
    val segments: StateFlow<List<ListeningSegment>> = mutable.asStateFlow()
    private var loaded = false
    private var lines = 0

    /** Reads the file once. Call it off the main thread; every other method calls it first. */
    @Synchronized fun load() {
        if (loaded) return
        loaded = true
        val read = runCatching { file.readLines() }.getOrDefault(emptyList()).filter(String::isNotBlank)
        lines = read.size
        mutable.value = read.asReversed().asSequence().mapNotNull(::decodeSegment).take(LIMIT).toList()
        if (lines > LIMIT + COMPACT_SLACK) compact()
    }

    @Synchronized fun record(segment: ListeningSegment) {
        // A pause a moment after play is not a stretch of listening, and it would fill the file.
        if (segment.playedMs < MIN_SEGMENT_MS) return
        load()
        mutable.value = (listOf(segment) + mutable.value).take(LIMIT)
        runCatching { java.io.FileOutputStream(file, true).use { it.write((encodeSegment(segment) + "\n").toByteArray()) } }
        if (++lines > LIMIT + COMPACT_SLACK) compact()
    }

    @Synchronized fun clear() {
        loaded = true; lines = 0
        mutable.value = emptyList()
        file.delete()
    }

    /** Keeps the newest [LIMIT] lines; runs once every [COMPACT_SLACK] segments at most. */
    private fun compact() {
        val kept = mutable.value.asReversed()
        val temporary = File(directory, "$FILE_NAME.tmp")
        runCatching {
            temporary.writeText(kept.joinToString("") { encodeSegment(it) + "\n" })
            if (temporary.renameTo(file)) lines = kept.size
        }
    }

    private fun encodeSegment(segment: ListeningSegment): String = JSONObject()
        .put("startedAt", segment.startedAt).put("playedMs", segment.playedMs).put("trackId", segment.trackId)
        .toString()

    private fun decodeSegment(line: String): ListeningSegment? = runCatching {
        val json = JSONObject(line)
        ListeningSegment(json.optLong("startedAt"), json.optLong("playedMs"), json.optString("trackId"))
    }.getOrNull()?.takeIf { it.playedMs >= MIN_SEGMENT_MS && it.startedAt > 0 }

    companion object {
        private const val FILE_NAME = "listening-segments.jsonl"

        /** Shorter than this and a segment is a stutter, not listening. */
        private const val MIN_SEGMENT_MS = 1_000L

        /** A minute of listening closes one segment, so 20000 of them is weeks of heavy listening. */
        private const val LIMIT = 20_000
        private const val COMPACT_SLACK = 5_000

        @Volatile private var instance: ListeningSegments? = null

        /** Shared with the playback service, which runs in the same process and closes the segments. */
        fun get(context: Context): ListeningSegments = instance ?: synchronized(this) {
            instance ?: ListeningSegments(context).also { instance = it }
        }
    }
}
