package app.iptvplayer.webapi

/** v1 operation names are shared with web-ui/api/contract.js; absent adapters return UNSUPPORTED. */
object WebApiContract {
    const val VERSION = 1
    const val MAX_REQUEST = 8192
    const val MAX_PAGE = 100
    val operations = setOf(
        "hello", "capabilities", "request.cancel",
        "source.list", "source.select", "source.add", "source.update", "source.remove", "source.refresh",
        "catalog.list", "catalog.categories", "catalog.episodes",
        "epg.window", "epg.refresh", "search.list",
        "favorite.list", "favorite.set", "history.list", "history.remove",
        "position.get", "position.set", "settings.get", "settings.set", "settings.action",
        "player.open", "player.close", "player.state", "player.present", "player.seek", "player.setPaused",
        "player.retry", "player.setMuted", "player.tracks", "player.selectTrack", "player.subscribe", "player.unsubscribe",
    )
}
