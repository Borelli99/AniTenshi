package eu.kanade.tachiyomi.data.download.anime

/**
 * AniTenshi: how the network is holding up the anime downloads, for the queue and its notification.
 *
 * @param interruptedEpisodeIds the episodes that were downloading when the downloader stopped for the
 * network. They start over when it starts again.
 */
data class AnimeDownloadNetworkStatus(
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
