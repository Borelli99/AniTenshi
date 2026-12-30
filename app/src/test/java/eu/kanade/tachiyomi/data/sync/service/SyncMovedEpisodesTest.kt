package eu.kanade.tachiyomi.data.sync.service

import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupAnimeHistory
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupEpisode
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

/** Syncs of two devices after a source changed the addresses of its episodes: one refreshed, the other not yet. */
class SyncMovedEpisodesTest {

    private val service = object : SyncService(
        context = mockk(),
        json = Json,
        syncPreferences = mockk { every { uniqueDeviceID() } returns "test" },
    ) {
        override suspend fun doSync(syncData: SyncData): Backup? = error("Network sync is unused in this test")

        fun merge(local: Backup, remote: Backup) = mergeSyncData(SyncData(backup = local), SyncData(backup = remote))
            .backup!!
    }

    private fun merge(local: BackupAnime, remote: BackupAnime) =
        service.merge(Backup(backupAnime = listOf(local)), Backup(backupAnime = listOf(remote))).backupAnime.single()

    private fun merge(local: BackupManga, remote: BackupManga) =
        service.merge(Backup(backupManga = listOf(local)), Backup(backupManga = listOf(remote))).backupManga.single()

    private fun anime(episodes: List<BackupEpisode>) = BackupAnime(source = 1, url = "/anime", episodes = episodes)

    private fun episodes(path: String, last: Int = 12) = (last downTo 1).map {
        BackupEpisode(url = "/$path/$it", name = "Episode $it", episodeNumber = it.toFloat(), version = 1)
    }

    @Test
    fun `each episode stays one, at this device's address`() {
        val old = anime(episodes("old"))
        val new = anime(episodes("new"))

        merge(new, old).episodes.map { it.url } shouldBe new.episodes.map { it.url }
        merge(old, new).episodes.map { it.url } shouldBe old.episodes.map { it.url }
    }

    @Test
    fun `the doubles an earlier sync saved go away`() {
        val new = anime(episodes("new"))
        val doubled = anime(episodes("old") + episodes("new"))

        merge(new, doubled).episodes shouldBe new.episodes
    }

    @Test
    fun `an episode only the other device has is added`() {
        val merged = merge(anime(episodes("new", last = 11)), anime(episodes("old", last = 12)))

        merged.episodes.map { it.url } shouldBe (11 downTo 1).map { "/new/$it" } + "/old/12"
    }

    @Test
    fun `what was seen on either device is kept`() {
        val new = episodes("new", last = 3).onEach { if (it.episodeNumber == 1f) it.seen = true }
        val old = episodes("old", last = 3).onEach {
            when (it.episodeNumber) {
                2f -> it.seen = true
                3f -> {
                    it.lastSecondSeen = 600
                    it.totalSeconds = 1500
                    it.bookmark = true
                }
            }
        }

        val (third, second, first) = merge(anime(new), anime(old)).episodes

        first shouldBe new.last()
        second.seen shouldBe true
        // Newer than both, or this device wouldn't take it
        second.version shouldBe 2
        third.seen shouldBe false
        third.lastSecondSeen shouldBe 600
        third.totalSeconds shouldBe 1500
        third.bookmark shouldBe true
        third.version shouldBe 2
    }

    @Test
    fun `an episode finished here isn't resumed from where the other device was`() {
        val new = episodes("new", last = 1).onEach { it.seen = true }
        val old = episodes("old", last = 1).onEach { it.lastSecondSeen = 600 }

        merge(anime(new), anime(old)).episodes shouldBe new
    }

    @Test
    fun `the history follows the episodes`() {
        val local = anime(episodes("new", last = 2))
        val remote = anime(episodes("old", last = 2))
            .copy(version = 5, history = listOf(BackupAnimeHistory("/old/2", 1000)))

        merge(local, remote).history shouldBe listOf(BackupAnimeHistory("/new/2", 1000))
    }

    @Test
    fun `chapters are treated the same way`() {
        fun chapters(path: String) = (3 downTo 1).map {
            BackupChapter(url = "/$path/$it", name = "Chapter $it", chapterNumber = it.toFloat())
        }
        val local = BackupManga(source = 1, url = "/manga", chapters = chapters("new"))
        val remote = local.copy(
            chapters = chapters("old").onEach {
                if (it.chapterNumber == 1f) it.read = true
                if (it.chapterNumber == 2f) it.lastPageRead = 7
            },
            history = listOf(BackupHistory("/old/2", 1000)),
            version = 5,
        )

        val merged = merge(local, remote)

        merged.chapters.map { Triple(it.url, it.read, it.lastPageRead) } shouldBe
            listOf(Triple("/new/3", false, 0L), Triple("/new/2", false, 7L), Triple("/new/1", true, 0L))
        merged.history shouldBe listOf(BackupHistory("/new/2", 1000))
    }
}
