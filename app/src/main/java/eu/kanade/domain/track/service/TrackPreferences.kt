package eu.kanade.domain.track.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.track.model.AutoTrackState
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.kitsu.Kitsu
import eu.kanade.tachiyomi.data.track.mangabaka.MangaBaka
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum

@Inject
@SingleIn(AppScope::class)
class TrackPreferences(
    private val preferenceStore: PreferenceStore,
) {

    fun trackUsername(tracker: Tracker) = preferenceStore.getString(
        Preference.privateKey("pref_mangasync_username_${tracker.id}"),
        "",
    )

    fun trackDisplayUsername(tracker: Tracker) = preferenceStore.getString(
        Preference.privateKey("pref_mangasync_displayname_${tracker.id}"),
        "",
    )

    fun trackPassword(tracker: Tracker) = preferenceStore.getString(
        Preference.privateKey("pref_mangasync_password_${tracker.id}"),
        "",
    )

    fun trackAuthExpired(tracker: Tracker) = preferenceStore.getBoolean(
        Preference.privateKey("pref_tracker_auth_expired_${tracker.id}"),
        false,
    )

    fun setCredentials(tracker: Tracker, username: String, password: String) {
        trackUsername(tracker).set(username)
        trackPassword(tracker).set(password)
        trackAuthExpired(tracker).set(false)
    }

    fun trackToken(tracker: Tracker) = preferenceStore.getString(Preference.privateKey("track_token_${tracker.id}"), "")

    fun trackApiKey(tracker: Tracker) = preferenceStore.getString(
        Preference.privateKey("track_api_key_${tracker.id}"),
        "",
    )

    fun setApiKey(tracker: Tracker, apiKey: String) {
        trackApiKey(tracker).set(apiKey)
    }

    val anilistScoreType: Preference<String> = preferenceStore.getString("anilist_score_type", Anilist.POINT_10)

    val kitsuScoreType: Preference<String> = preferenceStore.getString("kitsu_score_type", Kitsu.RATING_ADVANCED)

    val mangabakaScoreType: Preference<String> = preferenceStore.getString("mangabaka_score_type", MangaBaka.STEP_1)

    val autoUpdateTrack: Preference<Boolean> = preferenceStore.getBoolean("pref_auto_update_manga_sync_key", true)

    val trackOnAddingToLibrary: Preference<Boolean> = preferenceStore.getBoolean("track_on_adding_to_library", true)

    val showNextEpisodeAiringTime: Preference<Boolean> = preferenceStore.getBoolean(
        "show_next_episode_airing_time",
        true,
    )

    // AniTenshi: Japanese air dates (AniList / MyAnimeList) for episodes whose extension gives no date
    val anitenshiEpisodeAirDates: Preference<Boolean> = preferenceStore.getBoolean("anitenshi_episode_air_dates", true)

    // AniTenshi: look anime that aren't linked in Tracking up on AniList by title (dates, next episode, auto links)
    val anitenshiTitleSearch: Preference<Boolean> = preferenceStore.getBoolean("anitenshi_title_search", true)

    // AniTenshi: after an episode's air time (AniList), its source is checked for it for a few hours, and the
    // usual "new episodes" notification comes as soon as it's there (see AnimeReleaseCheckJob)
    val anitenshiReleaseCheck: Preference<Boolean> = preferenceStore.getBoolean("anitenshi_release_check", true)
    val anitenshiReleaseCheckHours: Preference<Int> = preferenceStore.getInt("anitenshi_release_check_hours", 12)

    // AniTenshi: the day guessed for the next episode of an anime without an AniList date ("about"): in "Upcoming", in
    // "This week" of Home and on the anime's page. Off, only AniList's dates are shown. The library updates that wait
    // for the expected day don't change.
    val anitenshiEstimatedDates: Preference<Boolean> = preferenceStore.getBoolean("anitenshi_estimated_dates", true)

    // AniTenshi: the day (epoch day) "Upcoming" was last opened: the number on its icon in Home goes until then
    val anitenshiCalendarSeenDay: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("anitenshi_calendar_seen_day"),
        -1L,
    )

    // AniTenshi: the episodes that aired lately (still looked for on their source) and when the next-episode dates
    // of the library were last refreshed. App state: not backed up nor synced.
    val anitenshiRecentAirings: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("anitenshi_recent_airings"),
        "",
    )
    val anitenshiAiringRefreshedAt: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("anitenshi_airing_refreshed_at"),
        0L,
    )

    // AniTenshi: the library anime with nothing more coming, says AniList (see AnimeAiringRefreshJob): "Upcoming"
    // doesn't guess a day for them. App state.
    val anitenshiOverAnime: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("anitenshi_over_anime"),
        "",
    )

    // AniTenshi: the AniList anime found by title for the library anime not linked in Tracking (see
    // AnimeAiringRefreshJob), so "Upcoming" doesn't show them twice among the seasonal anime. App state.
    val anitenshiTitleLinks: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("anitenshi_title_links"),
        "",
    )

    // AM -->
    fun syncEnhancedTrackers() = preferenceStore.getBoolean("sync_enhanced_trackers", true)

    fun smartTrackerSync() = preferenceStore.getBoolean("smart_sync_trackers", true)
    // <-- AM

    val autoUpdateTrackOnMarkRead: Preference<AutoTrackState> = preferenceStore.getEnum(
        "pref_auto_update_manga_on_mark_read",
        AutoTrackState.ALWAYS,
    )
}
