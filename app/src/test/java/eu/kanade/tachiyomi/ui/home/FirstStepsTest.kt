package eu.kanade.tachiyomi.ui.home

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FirstStepsTest {

    private fun card(
        libraryEmpty: Boolean? = true,
        animeExtension: Boolean? = false,
        mangaExtension: Boolean? = false,
        animeRepo: Boolean? = false,
        mangaRepo: Boolean? = false,
    ) = homeTopCard(
        isLibraryEmpty = libraryEmpty,
        hasAnimeExtension = animeExtension,
        hasMangaExtension = mangaExtension,
        hasAnimeRepo = animeRepo,
        hasMangaRepo = mangaRepo,
    )

    @Test
    fun aNewInstallStartsFromTheRepo() {
        assertEquals(HomeTopCard.AddRepo, card())
    }

    @Test
    fun aRepoOfAnyKindLightsUpTheSecondStep() {
        assertEquals(HomeTopCard.PickAnimeExtension, card(animeRepo = true))
        assertEquals(HomeTopCard.PickMangaExtension, card(mangaRepo = true))
        // With both kinds the button opens the anime
        assertEquals(HomeTopCard.PickAnimeExtension, card(animeRepo = true, mangaRepo = true))
    }

    @Test
    fun anExtensionEndsTheGuide() {
        assertEquals(HomeTopCard.FindAnime, card(animeExtension = true, animeRepo = true))
        assertEquals(HomeTopCard.FindAnime, card(animeExtension = true, mangaExtension = true))
        // Installed by hand, with no repo at all
        assertEquals(HomeTopCard.FindAnime, card(animeExtension = true))
    }

    @Test
    fun withMangaExtensionsOnlyTheWelcomeLooksForAManga() {
        assertEquals(HomeTopCard.FindManga, card(mangaExtension = true, mangaRepo = true))
        assertEquals(HomeTopCard.FindManga, card(mangaExtension = true, animeRepo = true))
    }

    @Test
    fun aLibraryWithTitlesHasNoCard() {
        assertEquals(HomeTopCard.None, card(libraryEmpty = false))
        assertEquals(HomeTopCard.None, card(libraryEmpty = false, animeRepo = true, animeExtension = true))
    }

    @Test
    fun nothingShowsBeforeEverythingIsRead() {
        assertEquals(HomeTopCard.None, card(libraryEmpty = null))
        assertEquals(HomeTopCard.Waiting, card(animeExtension = null))
        assertEquals(HomeTopCard.Waiting, card(mangaExtension = null))
        assertEquals(HomeTopCard.Waiting, card(animeRepo = null))
        assertEquals(HomeTopCard.Waiting, card(mangaRepo = null))
        // The anime extensions decide between "Find an anime" and "Find a manga"
        assertEquals(HomeTopCard.Waiting, card(animeExtension = null, mangaExtension = true))
    }

    @Test
    fun whatIsKnownIsEnoughWhenTheRestChangesNothing() {
        assertEquals(HomeTopCard.FindAnime, card(animeExtension = true, mangaExtension = null, animeRepo = null))
        assertEquals(HomeTopCard.PickAnimeExtension, card(animeRepo = true, mangaRepo = null))
    }

    @Test
    fun theLatestSectionsHideOnlyWithTheGuide() {
        val setup = HomeState(
            hasAnimeLibrary = false,
            hasMangaLibrary = false,
            hasAnimeSources = false,
            hasMangaSources = false,
            hasAnimeRepo = false,
            hasMangaRepo = false,
        )
        assertFalse(setup.showLatest)
        assertFalse(setup.copy(hasAnimeRepo = true).showLatest)
        assertTrue(setup.copy(hasAnimeSources = true).showLatest)
        assertTrue(setup.copy(hasMangaSources = true).showLatest)
        assertTrue(setup.copy(hasMangaLibrary = true).showLatest)
        // As before while the library is being read
        assertTrue(HomeState().showLatest)
    }

    @Test
    fun oneKindWithTitlesIsEnoughToKnowTheLibraryIsNotEmpty() {
        assertEquals(HomeTopCard.None, HomeState(hasAnimeLibrary = true).topCard)
        assertEquals(HomeTopCard.None, HomeState(hasAnimeLibrary = false).topCard)
        assertEquals(HomeTopCard.Waiting, HomeState(hasAnimeLibrary = false, hasMangaLibrary = false).topCard)
    }

    @Test
    fun aSearchWithoutSourcesTellsWhatIsMissing() {
        assertEquals(NoSourcesReason.NoRepo, noSourcesReason(hasExtension = false, hasRepo = false))
        assertEquals(NoSourcesReason.NoExtension, noSourcesReason(hasExtension = false, hasRepo = true))
    }

    @Test
    fun withExtensionsTurnedOffNoRepoIsAskedFor() {
        assertEquals(NoSourcesReason.TurnedOff, noSourcesReason(hasExtension = true, hasRepo = false))
        assertEquals(NoSourcesReason.TurnedOff, noSourcesReason(hasExtension = true, hasRepo = true))
        assertEquals(NoSourcesReason.TurnedOff, noSourcesReason(hasExtension = true, hasRepo = null))
    }

    @Test
    fun theReasonWaitsUntilItIsKnown() {
        assertNull(noSourcesReason(hasExtension = null, hasRepo = false))
        assertNull(noSourcesReason(hasExtension = false, hasRepo = null))
    }
}
