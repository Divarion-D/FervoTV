package app.iptvplayer.core.player

import android.content.Context
import android.os.Handler
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

// Unknown dimensions are not a safe basis for starting a potentially UHD software decoder.
internal fun videoDecoderAllowed(softwareOnly: Boolean, width: Int, height: Int): Boolean =
    !softwareOnly || (width > 0 && height > 0 && maxOf(width, height) <= 1920 && minOf(width, height) <= 1080)

internal fun requiresPcm(volume: Int, nightMode: Boolean, normalize: Boolean, offsetMs: Long): Boolean =
    volume > 100 || nightMode || normalize || offsetMs != 0L

internal fun shouldRetryStereo(errorCode: Int, alreadyTried: Boolean, stereoAvailable: Boolean, protectedContent: Boolean): Boolean =
    !alreadyTried && stereoAvailable && !protectedContent &&
        errorCode in setOf(PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED, PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED)

@androidx.annotation.OptIn(UnstableApi::class)
internal open class PolicyVideoRenderer(
    context: Context, codecAdapterFactory: MediaCodecAdapter.Factory, selector: MediaCodecSelector,
    allowedJoiningTimeMs: Long, enableDecoderFallback: Boolean,
    eventHandler: Handler?, eventListener: VideoRendererEventListener?,
) : MediaCodecVideoRenderer(
    context, codecAdapterFactory, selector, allowedJoiningTimeMs, enableDecoderFallback,
    eventHandler, eventListener, DefaultRenderersFactory.MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
) {
    override fun supportsFormat(selector: MediaCodecSelector, format: Format): Int =
        super.supportsFormat(policySelector(selector, format), format)

    override fun getDecoderInfos(selector: MediaCodecSelector, format: Format, requiresSecureDecoder: Boolean): List<MediaCodecInfo> =
        super.getDecoderInfos(policySelector(selector, format), format, requiresSecureDecoder)

    private fun policySelector(selector: MediaCodecSelector, format: Format): MediaCodecSelector =
        MediaCodecSelector { mimeType, secure, tunneling ->
            selector.getDecoderInfos(mimeType, secure, tunneling).filter {
                videoDecoderAllowed(it.softwareOnly, format.width, format.height)
            }
        }

    override fun canReuseCodec(codecInfo: MediaCodecInfo, oldFormat: Format, newFormat: Format): DecoderReuseEvaluation =
        if (videoDecoderAllowed(codecInfo.softwareOnly, newFormat.width, newFormat.height))
            super.canReuseCodec(codecInfo, oldFormat, newFormat)
        else DecoderReuseEvaluation(codecInfo.name, oldFormat, newFormat,
            DecoderReuseEvaluation.REUSE_RESULT_NO, DecoderReuseEvaluation.DISCARD_REASON_VIDEO_MAX_RESOLUTION_EXCEEDED)
}
