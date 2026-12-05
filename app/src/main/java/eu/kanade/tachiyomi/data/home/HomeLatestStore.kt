package eu.kanade.tachiyomi.data.home

import android.content.Context
import androidx.compose.runtime.Immutable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.interceptor.CloudflareBypassException
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.networkStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** AniTenshi: a title of a saved row: only what a card of "Latest anime" / "Latest manga" shows and opens. */
@Immutable
@Serializable
data class SavedTitle(
    val url: String,
    val title: String,
    val cover: String? = null,
)

/** AniTenshi: the last row loaded from a source, and when it came (ms since the epoch). */
@Immutable
@Serializable
data class SavedRow(
    val fetchedAt: Long,
    val titles: List<SavedTitle>,
)

/** The saved rows of the pinned sources, by source id. */
@Serializable
private data class SavedRows(
    val anime: Map<Long, SavedRow> = emptyMap(),
    val manga: Map<Long, SavedRow> = emptyMap(),
)

/** AniTenshi: why a row of "Latest anime" / "Latest manga" didn't load (Angelo, 5 December 2026: choice 35 A). */
enum class LatestProblem {
    /** The phone is offline: the saved row is shown, if there is one (choice 34 A). */
    NO_NETWORK,

    /** The site is down, too slow or answers with a server error. */
    NOT_ANSWERING,

    /** The site asks for the anti-bot check (Cloudflare): it is done in the WebView of the source. */
    VERIFY,

    /** Anything else; the technical text only goes to the log. */
    OTHER,
}

/**
 * AniTenshi: the last row of each pinned source of "Latest anime" / "Latest manga", saved on the phone, so that
 * offline Home still shows its covers with the time they came (Angelo, 5 December 2026: choices 34–37 A). Only what
 * the cards need is kept (address, title, cover, at most [MAX_TITLES] per source), in one small file of the app's
 * data; nothing leaves the phone. The rows of the sources no longer pinned are dropped ([keepOnly]).
 */
@Inject
@SingleIn(AppScope::class)
class HomeLatestStore(
    private val context: Context,
    private val json: Json,
) {

    private val mutex = Mutex()
    private var rows: SavedRows? = null

    private val file: File
        get() = File(context.filesDir, FILE)

    /** The saved row of [sourceId], or null. */
    suspend fun saved(isAnime: Boolean, sourceId: Long): SavedRow? = withIOContext {
        mutex.withLock { read().of(isAnime)[sourceId] }
    }

    /** Saves the titles just loaded from [sourceId], in place of the ones saved before. */
    suspend fun save(isAnime: Boolean, sourceId: Long, titles: List<SavedTitle>) = withIOContext {
        mutex.withLock {
            val row = SavedRow(fetchedAt = System.currentTimeMillis(), titles = titles.take(MAX_TITLES))
            write(read().with(isAnime) { it + (sourceId to row) })
        }
    }

    /** Drops the rows of the sources that aren't in [sourceIds] (the pinned ones of that kind). */
    suspend fun keepOnly(isAnime: Boolean, sourceIds: Set<Long>) = withIOContext {
        mutex.withLock {
            val current = read()
            val kept = current.of(isAnime).filterKeys { it in sourceIds }
            if (kept.size != current.of(isAnime).size) write(current.with(isAnime) { kept })
        }
    }

    /** Why a load failed: offline, the site not answering, the anti-bot check, or something else. */
    fun problemOf(e: Throwable): LatestProblem {
        if (!context.isOnline()) return LatestProblem.NO_NETWORK
        val bypassFailed = context.stringResource(MR.strings.information_cloudflare_bypass_failure)
        return when {
            e is CloudflareBypassException || e.cause is CloudflareBypassException -> LatestProblem.VERIFY

            e is IOException && e.message == bypassFailed -> LatestProblem.VERIFY

            e is HttpException && e.code in VERIFY_CODES -> LatestProblem.VERIFY

            e is HttpException && e.code >= SERVER_ERROR -> LatestProblem.NOT_ANSWERING

            e is SocketTimeoutException || e is ConnectException || e is NoRouteToHostException ||
                e is UnknownHostException -> LatestProblem.NOT_ANSWERING

            else -> LatestProblem.OTHER
        }
    }

    /** Emits each time the phone comes back online (and once at the start, if it is online). */
    fun backOnline(): Flow<Unit> = context.networkStateFlow()
        .map { it.isOnline }
        .distinctUntilChanged()
        .filter { it }
        .map { }

    private fun SavedRows.of(isAnime: Boolean): Map<Long, SavedRow> = if (isAnime) anime else manga

    private fun SavedRows.with(isAnime: Boolean, change: (Map<Long, SavedRow>) -> Map<Long, SavedRow>): SavedRows =
        if (isAnime) copy(anime = change(anime)) else copy(manga = change(manga))

    private fun read(): SavedRows {
        rows?.let { return it }
        val saved = try {
            file.takeIf { it.exists() }?.readText()?.let { json.decodeFromString<SavedRows>(it) }
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Home: saved latest rows unreadable" }
            null
        } ?: SavedRows()
        rows = saved
        return saved
    }

    private fun write(new: SavedRows) {
        rows = new
        try {
            file.writeText(json.encodeToString(SavedRows.serializer(), new))
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Home: latest rows not saved" }
        }
    }

    companion object {
        private const val FILE = "anitenshi_home_latest.json"
        private const val MAX_TITLES = 30
        private const val SERVER_ERROR = 500

        // The codes of the Cloudflare check, when the source's client doesn't solve it by itself
        private val VERIFY_CODES = setOf(403, 503)
    }
}
