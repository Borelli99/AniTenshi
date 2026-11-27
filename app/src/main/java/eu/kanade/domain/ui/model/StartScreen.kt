package eu.kanade.domain.ui.model

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.ui.home.TopLevelRoute
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR

/**
 * The bottom bar entry the app opens on. AniTenshi's bottom bar is Home, Anime and Manga.
 * Values saved by older versions (updates, history, browse) fall back to Home.
 */
enum class StartScreen(val titleRes: StringResource, val tab: TopLevelRoute) {
    HOME(MR.strings.label_home, TopLevelRoute.Home),
    ANIME(AYMR.strings.label_anime, TopLevelRoute.AnimeLibrary),
    MANGA(AYMR.strings.manga, TopLevelRoute.MangaLibrary),
}
