package app.iptvplayer.core.model

import java.util.UUID

enum class SourceType { M3U, XTREAM }

/** Registry identity is independent of the connection, including passwords and request headers. */
data class SourceEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val label: String,
    val source: Source,
    /** Only the migrated account has aliases to its existing snapshots and user data. */
    val legacyCacheKey: String? = null,
    val legacyUserKey: String? = null,
) {
    init {
        require(SOURCE_ID.matches(id)) { "Invalid source ID" }
        require(name.isNotBlank() && label.isNotBlank()) { "Empty source name or label" }
        require(when (source) {
            is Source.M3u -> source.url.isNotBlank()
            is Source.Xtream -> source.server.isNotBlank() && source.user.isNotBlank()
        }) { "Incomplete source connection" }
    }

    val type: SourceType get() = when (source) {
        is Source.M3u -> SourceType.M3U
        is Source.Xtream -> SourceType.XTREAM
    }

    // Source's generated toString includes credentials; registry diagnostics must not inherit it.
    override fun toString(): String = "SourceEntry(id=$id, type=$type)"
}

sealed interface SourceScope {
    data object All : SourceScope
    data class One(val sourceId: String) : SourceScope {
        init { require(SOURCE_ID.matches(sourceId)) { "Invalid source ID" } }
    }
}

/** Null counts/timestamp mean that a catalogue has not been measured/imported yet. */
data class SourceSummary(
    val entry: SourceEntry,
    val channels: Int? = null,
    val movies: Int? = null,
    val series: Int? = null,
    val savedAt: Long? = null,
)

/** Empty entries mean Setup; otherwise there is exactly one primary and a valid All/One selection. */
data class SourceRegistryState(
    val entries: List<SourceEntry> = emptyList(),
    val primaryId: String? = null,
    val scope: SourceScope = SourceScope.All,
) {
    init {
        require(entries.map { it.id }.distinct().size == entries.size) { "Duplicate source ID" }
        require(if (entries.isEmpty()) primaryId == null else entries.any { it.id == primaryId }) { "Invalid primary source" }
        require(scope !is SourceScope.One || entries.any { it.id == scope.sourceId }) { "Unknown selected source" }
    }

    val primary: SourceEntry? get() = entries.find { it.id == primaryId }
}

private val SOURCE_ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
