package eu.kanade.tachiyomi.ui.player.cache

import okhttp3.HttpUrl

/** AniTenshi: an audio track that a video keeps in a playlist of its own. */
data class HlsAudio(val url: String, val name: String, val language: String?)

/** Rewrites the URIs of HLS playlists so their segments, keys and variants go through the proxy. */
object HlsPlaylist {

    private const val HEADER = "#EXTM3U"
    private val URI_ATTRIBUTE = Regex("""URI="([^"]+)"""")
    private val BANDWIDTH = Regex("""[:,]BANDWIDTH=(\d+)""")

    fun isPlaylist(contentType: String?, url: HttpUrl): Boolean {
        val type = contentType?.lowercase().orEmpty()
        val path = url.encodedPath.lowercase()
        return "mpegurl" in type || path.endsWith(".m3u8") || path.endsWith(".m3u")
    }

    /**
     * Whether [playlist] won't change: a finished media playlist or a master playlist. Live
     * playlists are always fetched again.
     */
    fun isStatic(playlist: String): Boolean =
        "#EXT-X-ENDLIST" in playlist || "#EXT-X-STREAM-INF" in playlist

    /** Variant with the highest bandwidth of a master playlist, null for media playlists. */
    fun highestVariant(playlist: String, baseUrl: HttpUrl): HttpUrl? {
        var bestBandwidth = -1L
        var best: HttpUrl? = null
        var pendingBandwidth: Long? = null
        playlist.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.startsWith("#EXT-X-STREAM-INF") ->
                    pendingBandwidth = BANDWIDTH.find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0

                line.isEmpty() || line.startsWith("#") -> Unit

                else -> {
                    val bandwidth = pendingBandwidth ?: return@forEach
                    pendingBandwidth = null
                    if (bandwidth > bestBandwidth) {
                        baseUrl.resolve(line)?.let {
                            best = it
                            bestBandwidth = bandwidth
                        }
                    }
                }
            }
        }
        return best
    }

    /** Segment URLs of a media playlist in playback order; empty for master playlists. */
    fun mediaSegments(playlist: String, baseUrl: HttpUrl): List<HttpUrl> {
        if ("#EXT-X-STREAM-INF" in playlist) return emptyList()
        return playlist.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { baseUrl.resolve(it) }
            .toList()
    }

    /**
     * AniTenshi: what a player needs to start the media [playlist]: its first segment, with the key and the
     * initialization section that come before it. Empty when the segments are pieces of a larger file.
     */
    fun start(playlist: String, baseUrl: HttpUrl): List<HttpUrl> {
        if ("#EXT-X-STREAM-INF" in playlist || "BYTERANGE" in playlist) return emptyList()
        val lines = playlist.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val first = lines.indexOfFirst { !it.startsWith("#") }
        if (first == -1) return emptyList()
        val before = lines.take(first)
            .filter { it.startsWith(MAP_TAG) || it.startsWith(KEY_TAG) }
            .mapNotNull { URI_ATTRIBUTE.find(it)?.groupValues?.get(1) }
        return (before + lines[first]).mapNotNull { baseUrl.resolve(it) }.distinct()
    }

    /** AniTenshi: whether the master [playlist] already lists the audio tracks of its video. */
    fun listsAudio(playlist: String): Boolean =
        playlist.lineSequence().any { it.startsWith(MEDIA_TAG) && "TYPE=AUDIO" in it }

    /**
     * AniTenshi: a master playlist with the video of [videoUrl] and [audios]. The first one is the default: some
     * players, such as the one of Samsung phones, start from it whatever the playlist says.
     */
    fun withAudio(videoUrl: String, audios: List<HlsAudio>): String = buildString {
        appendLine(HEADER)
        val names = mutableSetOf<String>()
        audios.forEachIndexed { index, audio ->
            val name = audio.name.replace(NOT_IN_QUOTES, " ").trim().ifEmpty { "Audio ${index + 1}" }
            // Two tracks of a group can't have the same name
            val uniqueName = generateSequence(1) { it + 1 }
                .map { if (it == 1) name else "$name $it" }
                .first(names::add)
            append("$MEDIA_TAG:TYPE=AUDIO,GROUP-ID=\"$AUDIO_GROUP\",NAME=\"$uniqueName\"")
            audio.language?.let { append(",LANGUAGE=\"$it\"") }
            appendLine(",DEFAULT=${if (index == 0) "YES" else "NO"},AUTOSELECT=YES,URI=\"${audio.url}\"")
        }
        appendLine("#EXT-X-STREAM-INF:BANDWIDTH=$UNKNOWN_BANDWIDTH,AUDIO=\"$AUDIO_GROUP\"")
        appendLine(videoUrl)
    }

    // Some hosts serve playlists as text/plain or under misleading extensions.
    fun startsLikePlaylist(start: String): Boolean = start.trimStart('\uFEFF').startsWith(HEADER)

    /**
     * The name to serve a segment of the media [playlist] under. Some hosts disguise segments as
     * web pages, images or fonts (`000.html`, `seg-1.woff2`), and FFmpeg's HLS demuxer picks their format from the
     * extension: it reads such fMP4 parts as raw AV1 or refuses them. They get the extension of
     * what they are, `.mp4` with an init section and `.ts` without; other names are kept.
     */
    fun segmentFileName(fileName: String, playlist: String): String {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        if (extension !in DISGUISED_SEGMENT_EXTENSIONS || "#EXTINF" !in playlist) return fileName
        val realExtension = if (MAP_TAG in playlist) "mp4" else "ts"
        return "${fileName.substringBeforeLast('.')}.$realExtension"
    }

    /**
     * Resolves every URI of [playlist] against [baseUrl] and maps it with [proxyUrl], which is told
     * whether the URI is media: a segment, a variant playlist or an `EXT-X-MAP` initialization
     * section, as opposed to keys and other resources. URIs with schemes other than http(s), such as
     * `data:` or DRM key schemes, are left untouched.
     */
    fun rewrite(playlist: String, baseUrl: HttpUrl, proxyUrl: (url: HttpUrl, isMedia: Boolean) -> String): String {
        fun map(uri: String, isMedia: Boolean): String =
            baseUrl.resolve(uri)?.let { proxyUrl(it, isMedia) } ?: uri

        return playlist.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> line

                trimmed.startsWith("#") -> {
                    val isMap = trimmed.startsWith(MAP_TAG)
                    URI_ATTRIBUTE.replace(line) { "URI=\"${map(it.groupValues[1], isMap)}\"" }
                }

                else -> map(trimmed, isMedia = true)
            }
        }
    }

    private val DISGUISED_SEGMENT_EXTENSIONS = setOf(
        "html", "htm", "php", "asp", "aspx", "js", "css", "txt", "jpg", "jpeg", "png", "gif", "webp", "ico",
        "woff", "woff2", "ttf", "otf", "svg",
    )

    private const val MAP_TAG = "#EXT-X-MAP"
    private const val KEY_TAG = "#EXT-X-KEY"
    private const val MEDIA_TAG = "#EXT-X-MEDIA"
    private const val AUDIO_GROUP = "audio"

    // Required by the format; with a single video there's nothing to choose by it
    private const val UNKNOWN_BANDWIDTH = 5_000_000
    private val NOT_IN_QUOTES = Regex("""["\r\n]+""")
}
