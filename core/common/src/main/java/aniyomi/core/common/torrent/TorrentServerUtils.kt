package aniyomi.core.common.torrent

import aniyomi.core.common.torrent.model.Torrent
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import xyz.secozzi.torrserver.TorrServer
import java.io.File
import java.net.URLEncoder
import kotlin.text.split

@Inject
@SingleIn(AppScope::class)
class TorrentServerUtils(
    private val preferences: TorrentPreferences,
    private val api: TorrentServerApi,
) {
    // AniTenshi: the trackers are read each time they are sent; they were read once when the app started, so edited
    // trackers only applied after closing and reopening the app
    fun setTrackersList() {
        val animeTrackers = preferences.torrServerTrackers().get()
            .split("\n")
            .joinToString(",\n")
        TorrServer.addTrackers(animeTrackers)
    }

    fun getTorrentPlayLink(torr: Torrent, index: Int): String {
        val file = torr.fileStats?.firstOrNull {
            it.id == index
        }
        val name = file?.let { File(it.path).name } ?: torr.title
        return "http://127.0.0.1:${api.getPort()}/stream/${name.urlEncode()}?link=${torr.hash}&index=$index&play"
    }

    private fun String.urlEncode(): String = URLEncoder.encode(this, "utf8")
}
