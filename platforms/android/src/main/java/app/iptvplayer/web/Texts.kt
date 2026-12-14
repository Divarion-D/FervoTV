package app.iptvplayer.web

import android.content.Context
import app.iptvplayer.R
import app.iptvplayer.core.CoreException
import app.iptvplayer.core.ErrorCode
import app.iptvplayer.core.net.HttpException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** A human reason instead of an exception's text. */
fun errorText(ctx: Context, e: Throwable): String = when (e) {
    is CoreException -> when (e.code) {
        ErrorCode.FILE_LOST -> ctx.getString(R.string.err_file_lost)
        ErrorCode.PLAYLIST_EMPTY -> ctx.getString(R.string.err_playlist_empty)
        ErrorCode.EPG_SOURCE_GONE -> ctx.getString(R.string.err_epg_source_gone)
        ErrorCode.BAD_REDIRECT -> ctx.getString(R.string.err_bad_redirect, e.detail.orEmpty())
        ErrorCode.TOO_MANY_REDIRECTS -> ctx.getString(R.string.err_too_many_redirects)
        ErrorCode.XTREAM_REJECTED -> ctx.getString(R.string.err_xtream_rejected)
        ErrorCode.XTREAM_NOT_XTREAM -> ctx.getString(R.string.err_xtream_not_xtream)
        ErrorCode.XTREAM_BAD_EPG -> ctx.getString(R.string.err_xtream_bad_epg)
        ErrorCode.XTREAM_BAD_CHANNELS -> ctx.getString(R.string.err_xtream_bad_channels)
        ErrorCode.XTREAM_BAD_LIBRARY -> ctx.getString(R.string.err_xtream_bad_library)
        ErrorCode.BACKUP_FOREIGN -> ctx.getString(R.string.err_backup_foreign)
        ErrorCode.BACKUP_CORRUPT -> ctx.getString(R.string.err_backup_corrupt)
        ErrorCode.BACKUP_NEWER -> ctx.getString(R.string.err_backup_newer, e.detail.orEmpty())
    }
    is HttpException -> ctx.getString(R.string.err_http, e.code)
    is UnknownHostException -> ctx.getString(R.string.err_no_internet)
    is SocketTimeoutException -> ctx.getString(R.string.err_timeout)
    is ConnectException -> ctx.getString(R.string.err_connect)
    else -> e.message ?: e.javaClass.simpleName
}
