package app.iptvplayer.core.player

import androidx.media3.common.PlaybackException

// Unknown dimensions are not a safe basis for starting a potentially UHD software decoder.
internal fun videoDecoderAllowed(softwareOnly: Boolean, width: Int, height: Int): Boolean =
    !softwareOnly || (width > 0 && height > 0 && maxOf(width, height) <= 1920 && minOf(width, height) <= 1080)

internal fun requiresPcm(volume: Int, nightMode: Boolean, normalize: Boolean, offsetMs: Long): Boolean =
    volume > 100 || nightMode || normalize || offsetMs != 0L

internal fun shouldRetryStereo(errorCode: Int, alreadyTried: Boolean, stereoAvailable: Boolean, protectedContent: Boolean): Boolean =
    !alreadyTried && stereoAvailable && !protectedContent &&
        errorCode in setOf(PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED, PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED)
