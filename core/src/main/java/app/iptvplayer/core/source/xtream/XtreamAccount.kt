package app.iptvplayer.core.source.xtream

/** SRC-015: provider-reported subscription details; null means absent or unreadable, not an authentication failure. */
data class XtreamAccountInfo(
    val status: String?,
    /** Unix epoch seconds, as supplied by exp_date (not milliseconds). */
    val expiresAtEpochSeconds: Long?,
    val isTrial: Boolean?,
    val activeConnections: Int?,
    val maxConnections: Int?,
) {
    /** A successful login alone does not mean the subscription is active. */
    val isActive: Boolean? get() = status?.equals("Active", ignoreCase = true)
}
