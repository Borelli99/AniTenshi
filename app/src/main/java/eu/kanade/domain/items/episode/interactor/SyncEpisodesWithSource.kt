package eu.kanade.domain.items.episode.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.anime.model.toSAnime
import eu.kanade.domain.items.dateSentForAll
import eu.kanade.domain.items.ownStoredDate
import eu.kanade.domain.items.sanitizedSourceDate
import eu.kanade.domain.items.episode.model.copyFromSEpisode
import eu.kanade.domain.items.episode.model.toSEpisode
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadProvider
import tachiyomi.data.items.episode.EpisodeSanitizer
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.history.anime.model.AnimeHistoryUpdate
import tachiyomi.domain.history.anime.repository.AnimeHistoryRepository
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.ShouldUpdateDbEpisode
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.model.NoEpisodesException
import tachiyomi.domain.items.episode.model.toEpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.items.episode.service.EpisodeRecognition
import tachiyomi.domain.items.movedAddresses
import tachiyomi.domain.items.toAddress
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.source.local.entries.anime.isLocal
import java.lang.Long.max
import java.time.ZonedDateTime
import java.util.Date
import java.util.TreeSet

@Inject
class SyncEpisodesWithSource(
    private val downloadManager: AnimeDownloadManager,
    private val downloadProvider: AnimeDownloadProvider,
    private val episodeRepository: EpisodeRepository,
    private val shouldUpdateDbEpisode: ShouldUpdateDbEpisode,
    private val updateAnime: UpdateAnime,
    private val updateEpisode: UpdateEpisode,
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId,
    private val libraryPreferences: LibraryPreferences,
    private val historyRepository: AnimeHistoryRepository,
) {

    /**
     * Method to synchronize db episodes with source ones
     *
     * @param rawSourceEpisodes the episodes from the source.
     * @param anime the anime the episodes belong to.
     * @param source the source the anime belongs to.
     * @return Newly added episodes
     */
    suspend fun await(
        rawSourceEpisodes: List<SEpisode>,
        anime: Anime,
        source: AnimeSource,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
    ): List<Episode> {
        if (rawSourceEpisodes.isEmpty() && !source.isLocal()) {
            throw NoEpisodesException()
        }

        val now = ZonedDateTime.now()
        val nowMillis = now.toInstant().toEpochMilli()

        val sourceEpisodes = rawSourceEpisodes
            .distinctBy { it.url }
            .mapIndexed { i, sEpisode ->
                Episode.create()
                    .copyFromSEpisode(sEpisode)
                    .copy(name = with(EpisodeSanitizer) { sEpisode.name.sanitize(anime.title) })
                    .copy(animeId = anime.id, sourceOrder = i.toLong())
            }

        val preparedEpisodes = sourceEpisodes.map { sourceEpisode ->
            var episode = sourceEpisode

            // Update metadata from source if necessary.
            if (source is AnimeHttpSource) {
                val sEpisode = episode.toSEpisode()
                source.prepareNewEpisode(sEpisode, anime.toSAnime())
                episode = episode.copyFromSEpisode(sEpisode)
            }

            // Recognize episode number for the episode.
            val episodeNumber = EpisodeRecognition.parseEpisodeNumber(
                anime.title,
                episode.name,
                episode.episodeNumber,
            )
            episode.copy(episodeNumber = episodeNumber)
        }

        val dbEpisodes = followMoved(getEpisodesByAnimeId.await(anime.id), preparedEpisodes, anime, source)

        val newEpisodes = mutableListOf<Episode>()
        val updatedEpisodes = mutableListOf<Episode>()
        val removedEpisodes = dbEpisodes.filterNot { dbEpisode ->
            sourceEpisodes.any { sourceEpisode ->
                dbEpisode.url == sourceEpisode.url
            }
        }

        // Used to not set upload date of older episodes
        // to a higher value than newer episodes
        var maxSeenUploadDate = 0L

        // AniTenshi: the last episode's date, when the source gives it to all of them
        val sentForAll = dateSentForAll(sourceEpisodes.map { it.dateUpload }, nowMillis)

        for ((index, sourceEpisode) in sourceEpisodes.withIndex()) {
            var episode = preparedEpisodes[index]

            val dbEpisode = dbEpisodes.find { it.url == episode.url }

            if (dbEpisode == null) {
                val toAddEpisode = if (sentForAll != 0L) {
                    // AniTenshi: no date (AniList may have it) rather than another episode's
                    if (index == 0) episode else episode.copy(dateUpload = 0L)
                } else if (episode.dateUpload == 0L) {
                    val altDateUpload = if (maxSeenUploadDate == 0L) nowMillis else maxSeenUploadDate
                    episode.copy(dateUpload = altDateUpload)
                } else {
                    maxSeenUploadDate = max(maxSeenUploadDate, sourceEpisode.dateUpload)
                    episode
                }
                newEpisodes.add(toAddEpisode)
            } else {
                // AniTenshi: a source that sends the current time instead of the release date
                // must not move an episode the app already had to "Now"
                val date = if (sentForAll != 0L) {
                    ownStoredDate(dbEpisode.dateUpload, dbEpisode.dateFetch, sentForAll, isNewest = index == 0)
                } else {
                    sanitizedSourceDate(
                        sourceDate = episode.dateUpload,
                        storedDate = dbEpisode.dateUpload,
                        storedFetch = dbEpisode.dateFetch,
                        nowMillis = nowMillis,
                    ).takeIf { it != 0L } ?: dbEpisode.dateUpload
                }
                episode = episode.copy(dateUpload = date)
                if (shouldUpdateDbEpisode.await(dbEpisode, episode)) {
                    val shouldRenameEpisode = downloadProvider.isEpisodeDirNameChanged(
                        dbEpisode,
                        episode,
                    ) &&
                        downloadManager.isEpisodeDownloaded(
                            dbEpisode.name,
                            dbEpisode.scanlator,
                            dbEpisode.url,
                            anime.title,
                            anime.source,
                        )

                    if (shouldRenameEpisode) {
                        downloadManager.renameEpisode(source, anime, dbEpisode, episode)
                    }
                    var toChangeEpisode = dbEpisode.copy(
                        name = episode.name,
                        episodeNumber = episode.episodeNumber,
                        scanlator = episode.scanlator,
                        summary = episode.summary,
                        sourceOrder = episode.sourceOrder,
                        dateUpload = episode.dateUpload,
                        memo = episode.memo,
                    )
                    if (!toChangeEpisode.fillermark) {
                        toChangeEpisode = toChangeEpisode.copy(
                            fillermark = sourceEpisode.fillermark,
                        )
                    }
                    if (toChangeEpisode.previewUrl.isNullOrBlank()) {
                        toChangeEpisode = toChangeEpisode.copy(
                            previewUrl = sourceEpisode.previewUrl,
                        )
                    }
                    // AniTenshi: a change that changes nothing (e.g. a filler mark set by hand) made the series look
                    // updated at every refresh, and its next episode was guessed from that day
                    if (toChangeEpisode != dbEpisode) updatedEpisodes.add(toChangeEpisode)
                }
            }
        }

        // Return if there's nothing to add, delete, or update to avoid unnecessary db transactions.
        if (newEpisodes.isEmpty() && removedEpisodes.isEmpty() && updatedEpisodes.isEmpty()) {
            if (manualFetch || anime.fetchInterval == 0 || anime.nextUpdate < fetchWindow.first) {
                updateAnime.awaitUpdateFetchInterval(
                    anime,
                    now,
                    fetchWindow,
                )
            }
            return emptyList()
        }

        val changedOrDuplicateReadUrls = mutableSetOf<String>()

        val deletedEpisodeNumbers = TreeSet<Double>()
        val deletedSeenEpisodeNumbers = TreeSet<Double>()
        val deletedBookmarkedEpisodeNumbers = TreeSet<Double>()

        val readEpisodeNumbers = dbEpisodes
            .asSequence()
            .filter { it.seen && it.isRecognizedNumber }
            .map { it.episodeNumber }
            .toSet()

        removedEpisodes.forEach { episode ->
            if (episode.seen) deletedSeenEpisodeNumbers.add(episode.episodeNumber)
            if (episode.bookmark) deletedBookmarkedEpisodeNumbers.add(episode.episodeNumber)
            deletedEpisodeNumbers.add(episode.episodeNumber)
        }

        val deletedEpisodeNumberDateFetchMap = removedEpisodes.sortedByDescending { it.dateFetch }
            .associate { it.episodeNumber to it.dateFetch }

        val markDuplicateAsRead = libraryPreferences.markDuplicateSeenEpisodeAsSeen.get()
            .contains(LibraryPreferences.MARK_DUPLICATE_EPISODE_SEEN_NEW)

        // Date fetch is set in such a way that the upper ones will have bigger value than the lower ones
        // Sources MUST return the episodes from most to less recent, which is common.
        var itemCount = newEpisodes.size
        var updatedToAdd = newEpisodes.map { toAddItem ->
            var episode = toAddItem.copy(dateFetch = nowMillis + itemCount--)

            if (episode.episodeNumber in readEpisodeNumbers && markDuplicateAsRead) {
                changedOrDuplicateReadUrls.add(episode.url)
                episode = episode.copy(seen = true)
            }

            if (!episode.isRecognizedNumber || episode.episodeNumber !in deletedEpisodeNumbers) return@map episode

            episode = episode.copy(
                seen = episode.episodeNumber in deletedSeenEpisodeNumbers,
                bookmark = episode.episodeNumber in deletedBookmarkedEpisodeNumbers,
            )

            // Try to to use the fetch date of the original entry to not pollute 'Updates' tab
            deletedEpisodeNumberDateFetchMap[episode.episodeNumber]?.let {
                episode = episode.copy(dateFetch = it)
            }

            changedOrDuplicateReadUrls.add(episode.url)

            episode
        }

        val doubles = doublesOf(removedEpisodes, dbEpisodes - removedEpisodes.toSet())
        // (removed with its episode)
        val seenTimes = if (doubles.isEmpty()) {
            emptyMap()
        } else {
            historyRepository.getHistoryByAnimeId(anime.id).associate { it.episodeId to (it.seenAt?.time ?: 0L) }
        }

        if (removedEpisodes.isNotEmpty()) {
            val toDeleteIds = removedEpisodes.map { it.id }
            episodeRepository.removeEpisodesWithIds(toDeleteIds)
        }

        if (updatedToAdd.isNotEmpty()) {
            updatedToAdd = episodeRepository.addAllEpisodes(updatedToAdd)
        }

        if (updatedEpisodes.isNotEmpty()) {
            val episodeUpdates = updatedEpisodes.map { it.toEpisodeUpdate() }
            updateEpisode.awaitAll(episodeUpdates)
        }
        keepProgress(doubles, seenTimes, anime, source)
        updateAnime.awaitUpdateFetchInterval(anime, now, fetchWindow)

        // Set this anime as updated since episodes were changed
        // Note that last_update actually represents last time the episode list changed at all
        updateAnime.awaitUpdateLastUpdate(anime.id)

        return updatedToAdd.filterNot { it.url in changedOrDuplicateReadUrls }
    }

    /**
     * AniTenshi: when the source changed the address of the episodes, the ones of the library follow it. Removed and
     * added again, as if they were others, they lost their history ("Continue watching" too), where they were left and
     * their download.
     *
     * @return the library's episodes, with their addresses of now
     */
    private suspend fun followMoved(
        stored: List<Episode>,
        current: List<Episode>,
        anime: Anime,
        source: AnimeSource,
    ): List<Episode> {
        val storedUrls = stored.mapTo(HashSet()) { it.url }
        val newUrls = movedAddresses(stored.map { it.toAddress() }, current.map { it.toAddress() })
            .filterValues { it !in storedUrls }
        if (newUrls.isEmpty()) return stored
        // Of more than one that became the same, the one seen the furthest
        val moved = stored.filter { it.url in newUrls }
            .groupBy { newUrls.getValue(it.url) }
            .entries
            .associate { (url, copies) -> copies.maxWith(compareBy({ it.seen }, { it.lastSecondSeen })).id to url }
        updateEpisode.awaitAll(moved.map { (id, url) -> EpisodeUpdate(id = id, url = url) })
        return stored.map { episode ->
            val url = moved[episode.id] ?: return@map episode
            episode.copy(url = url).also { moveDownload(episode, it, anime, source) }
        }
    }

    /** AniTenshi: the episodes there twice, at the old address and at the new one: which are [removed] for each [kept]. */
    private fun doublesOf(removed: List<Episode>, kept: List<Episode>): Map<Episode, List<Episode>> {
        val moved = movedAddresses(removed.map { it.toAddress() }, kept.map { it.toAddress() })
        if (moved.isEmpty()) return emptyMap()
        val keptByUrl = kept.associateBy { it.url }
        return removed.filter { it.url in moved }.groupBy { keptByUrl.getValue(moved.getValue(it.url)) }
    }

    /** AniTenshi: what was seen of the copies that went away stays with the one that is kept. */
    private suspend fun keepProgress(
        doubles: Map<Episode, List<Episode>>,
        seenTimes: Map<Long, Long>,
        anime: Anime,
        source: AnimeSource,
    ) {
        val updates = doubles.mapNotNull { (episode, copies) ->
            val all = copies + episode
            val isSeen = all.any { it.seen }
            val isBookmarked = all.any { it.bookmark }
            val furthest = all.filter { it.seen == isSeen }.maxBy { it.lastSecondSeen }
            EpisodeUpdate(
                id = episode.id,
                seen = isSeen,
                bookmark = isBookmarked,
                lastSecondSeen = furthest.lastSecondSeen,
                totalSeconds = furthest.totalSeconds.takeIf { it > 0 } ?: episode.totalSeconds,
            ).takeIf {
                isSeen != episode.seen || isBookmarked != episode.bookmark ||
                    furthest.lastSecondSeen != episode.lastSecondSeen
            }
        }
        if (updates.isNotEmpty()) updateEpisode.awaitAll(updates)

        for ((episode, copies) in doubles) {
            val seenAt = copies.maxOf { seenTimes[it.id] ?: 0L }
            if (seenAt > (seenTimes[episode.id] ?: 0L)) {
                historyRepository.upsertAnimeHistory(AnimeHistoryUpdate(episode.id, Date(seenAt)))
            }
            copies.forEach { moveDownload(it, episode, anime, source) }
        }
    }

    /** AniTenshi: a download is looked for by the episode's address too, when that is in the name of its file. */
    private suspend fun moveDownload(old: Episode, new: Episode, anime: Anime, source: AnimeSource) {
        fun isDownloaded(episode: Episode) = downloadManager.isEpisodeDownloaded(
            episode.name,
            episode.scanlator,
            episode.url,
            anime.title,
            anime.source,
        )
        if (downloadProvider.isEpisodeDirNameChanged(old, new) && isDownloaded(old) && !isDownloaded(new)) {
            downloadManager.renameEpisode(source, anime, old, new)
        }
    }
}
