package eu.kanade.tachiyomi.ui.player.utils

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

/** AniTenshi: how big a video the device's video chip reads. What it refuses is left to the processor. */
internal object VideoChip {

    /** Whether the chip reads a [width] x [height] video in FFmpeg's [codec]. Null if it reads none in that codec. */
    fun reads(codec: String, width: Int, height: Int): Boolean? {
        val mimeType = mimeTypeOf(codec) ?: return null
        return try {
            val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                !info.isEncoder && info.isOnChip() && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
            }
            if (decoders.isEmpty()) return null
            decoders.any { info ->
                val video = info.getCapabilitiesForType(mimeType).videoCapabilities ?: return@any false
                video.isSizeSupported(width.alignedTo(video.widthAlignment), height.alignedTo(video.heightAlignment))
            }
        } catch (e: IllegalArgumentException) {
            logcat(LogPriority.WARN, e) { "Couldn't read what the video chip supports" }
            null
        }
    }

    internal fun mimeTypeOf(codec: String): String? = when (codec) {
        "h264" -> "video/avc"
        "hevc" -> "video/hevc"
        "vp8" -> "video/x-vnd.on2.vp8"
        "vp9" -> "video/x-vnd.on2.vp9"
        "av1" -> "video/av01"
        else -> null
    }

    // An odd size isn't too big: decoders round it up by themselves
    internal fun Int.alignedTo(alignment: Int): Int =
        if (alignment <= 1) this else (this + alignment - 1) / alignment * alignment

    private fun MediaCodecInfo.isOnChip(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) isHardwareAccelerated else !isAndroidSoftwareDecoder(name)

    internal fun isAndroidSoftwareDecoder(name: String): Boolean =
        name.startsWith("OMX.google.", ignoreCase = true) || name.startsWith("c2.android.", ignoreCase = true)
}
