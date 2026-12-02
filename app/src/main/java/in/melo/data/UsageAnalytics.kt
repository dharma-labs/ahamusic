package `in`.melo.data

import android.content.Context

/**
 * AHAM keeps no usage analytics at all.
 *
 * The signatures are kept so the player's telemetry call sites stay untouched, but every
 * method returns without reading, recording or sending anything. There is no SDK behind it.
 */
object UsageAnalytics {
    fun setEnabled(context: Context, enabled: Boolean) = Unit

    fun playbackStarted(context: Context, catalog: String) = Unit

    fun playerPlayingTime(context: Context, durationMs: Long, catalog: String) = Unit

    fun buffering(context: Context, durationMs: Long, catalog: String) = Unit

    fun playbackError(context: Context, catalog: String, category: String) = Unit
}
