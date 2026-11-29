package eu.kanade.tachiyomi.data.download

/**
 * AniTenshi: how the network is holding up the downloads, for the queue and its notification. Anime and manga
 * have one each.
 *
 * @param interruptedEpisodeIds the episodes that were downloading when the downloader stopped for the
 * network. They start over when it starts again. Always empty for manga: a chapter goes on from the pages
 * it had already saved.
 */
data class DownloadNetworkStatus(
    val state: State = State.NONE,
    val interruptedEpisodeIds: Set<Long> = emptySet(),
) {
    enum class State {
        NONE,

        /** The network went away while downloading: the downloads wait for it for a little while. */
        WAITING,

        /** Stopped with no network: the queue starts again when it's back. */
        OFFLINE,

        /** Stopped off Wi-Fi, with downloads set to Wi-Fi only: the queue starts again on Wi-Fi. */
        NO_WIFI,
    }
}
