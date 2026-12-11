package eu.kanade.tachiyomi.core.common

object Constants {
    const val URL_HELP = "https://aniyomi.org/docs/guides/troubleshooting/"
    const val URL_HELP_UPCOMING = "https://aniyomi.org/docs/faq/updates/upcoming"
    const val URL_DONATE = "https://www.patreon.com/abydev/membership"
    const val URL_DONATE_PATREON = "https://patreon.com/abydev/membership"
    const val URL_DONATE_OPENCOLLECTIVE = "https://opencollective.com/animetail/contribute"
    const val URL_DISCORD = "https://discord.gg/wPRFW6ccDE"

    // AniTenshi
    const val GITHUB_REPO = "Borelli99/AniTenshi"
    const val URL_GITHUB = "https://github.com/$GITHUB_REPO"
    const val URL_RELEASES = "$URL_GITHUB/releases"
    const val URL_ISSUES = "$URL_GITHUB/issues"
    const val URL_PRIVACY = "$URL_GITHUB/blob/master/PRIVACY.md"
    const val URL_TRANSLATE = "$URL_GITHUB/blob/master/CONTRIBUTING.md#translations"

    const val MANGA_EXTRA = "manga"

    const val ANIME_EXTRA = "anime"

    const val MAIN_ACTIVITY = "eu.kanade.tachiyomi.ui.main.MainActivity"

    // Shortcut actions
    const val SHORTCUT_ANIMELIB = "eu.kanade.tachiyomi.SHOW_ANIMELIB"
    const val SHORTCUT_LIBRARY = "eu.kanade.tachiyomi.SHOW_LIBRARY"
    const val SHORTCUT_ANIME = "eu.kanade.tachiyomi.SHOW_ANIME"
    const val SHORTCUT_MANGA = "eu.kanade.tachiyomi.SHOW_MANGA"
    const val SHORTCUT_UPDATES = "eu.kanade.tachiyomi.SHOW_RECENTLY_UPDATED"

    /** Boolean extra of [SHORTCUT_UPDATES]: true for anime updates, false for manga updates. */
    const val UPDATES_ANIME_EXTRA = "updates_anime"
    const val SHORTCUT_HISTORY = "eu.kanade.tachiyomi.SHOW_RECENTLY_READ"
    const val SHORTCUT_SOURCES = "eu.kanade.tachiyomi.SHOW_CATALOGUES"
    const val SHORTCUT_ANIMEEXTENSIONS = "eu.kanade.tachiyomi.ANIMEEXTENSIONS"
    const val SHORTCUT_EXTENSIONS = "eu.kanade.tachiyomi.EXTENSIONS"
    const val SHORTCUT_ANIME_DOWNLOADS = "eu.kanade.tachiyomi.SHOW_ANIME_DOWNLOADS"
    const val SHORTCUT_DOWNLOADS = "eu.kanade.tachiyomi.SHOW_DOWNLOADS"

    // AniTenshi: from the «Continue watching/reading» widgets: play the next episode or read the next chapter
    const val SHORTCUT_CONTINUE_ANIME = "eu.kanade.tachiyomi.CONTINUE_ANIME"
    const val SHORTCUT_CONTINUE_MANGA = "eu.kanade.tachiyomi.CONTINUE_MANGA"
}
