package eu.kanade.tachiyomi.data.download.anime

/**
 * AniTenshi: whether a new link from the same server may get past [this], the reason a video couldn't be downloaded.
 * Not when the storage is at fault, when the server limits this device (429, or MEGA's 509 transfer quota), which
 * another request only makes worse, or when it stopped sending anything: each attempt then waits for minutes.
 */
internal fun Throwable.freshLinkMayHelp(): Boolean {
    if (this is DownloadStalledException) return false
    val text = message.orEmpty()
    return !CLIENT_LIMITED.containsMatchIn(text) && LOCAL_ERRORS.none { text.contains(it, ignoreCase = true) }
}

// "HTTP error 429" from OkHttp, "HTTP 429" from the download relay
private val CLIENT_LIMITED = Regex("""\bHTTP (error )?(429|509)\b""")

// FFmpeg's errors about writing the video rather than reading it
private val LOCAL_ERRORS = listOf(
    "No space left on device",
    "Error opening output",
    "Read-only file system",
    "Permission denied",
)
