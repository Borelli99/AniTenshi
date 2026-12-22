package eu.kanade.tachiyomi.ui.home

import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreWrongList
import eu.kanade.tachiyomi.ui.more.ExtensionRepoAdder
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddRepoViewModelTest {

    private val repoAdder = mockk<ExtensionRepoAdder>()
    private val viewModel by lazy { AddRepoViewModel(repoAdder) }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun theRepoGoesToTheChosenKind() {
        coEvery { repoAdder.add(URL, true) } returns ExtensionRepoAdder.Result.Added

        viewModel.start("first", isManga = false)
        viewModel.selectKind(isManga = true)
        viewModel.add("  $URL\n")

        assertTrue(viewModel.state.value.added)
        assertTrue(viewModel.state.value.isManga)
    }

    @Test
    fun anEmptyAddressIsNotTried() {
        viewModel.start("first", isManga = false)
        viewModel.add("   ")

        assertEquals(AddRepoViewModel.State(), viewModel.state.value)
        coVerify(exactly = 0) { repoAdder.add(any(), any()) }
    }

    @Test
    fun aWrongAddressShowsTheErrorUntilTheNextTry() {
        val answer = CompletableDeferred<ExtensionRepoAdder.Result>()
        coEvery { repoAdder.add("wrong", false) } returns ExtensionRepoAdder.Result.Failed
        coEvery { repoAdder.add(URL, false) } coAnswers { answer.await() }

        viewModel.start("first", isManga = false)
        viewModel.add("wrong")
        assertTrue(viewModel.state.value.failed)
        assertFalse(viewModel.state.value.added)

        viewModel.add(URL)
        assertFalse(viewModel.state.value.failed)
        assertTrue(viewModel.state.value.processing)

        answer.complete(ExtensionRepoAdder.Result.Added)
        assertFalse(viewModel.state.value.processing)
        assertTrue(viewModel.state.value.added)
    }

    @Test
    fun aRepoOfTheOtherKindIsOfferedToTheOtherList() {
        val wrongList = ExtensionStoreWrongList(url = URL, isMangaRepo = true, alreadyAdded = false)
        coEvery { repoAdder.add(URL, false) } returns ExtensionRepoAdder.Result.WrongList(wrongList)
        coEvery { repoAdder.addUnchecked(URL, true) } returns ExtensionRepoAdder.Result.Added

        viewModel.start("first", isManga = false)
        viewModel.add(URL)
        assertEquals(wrongList, viewModel.state.value.wrongList)
        assertFalse(viewModel.state.value.added)

        viewModel.addToOtherList()
        assertNull(viewModel.state.value.wrongList)
        assertTrue(viewModel.state.value.isManga)
        assertTrue(viewModel.state.value.added)
    }

    @Test
    fun aNewPanelStartsCleanAndIgnoresTheOldAnswer() {
        val answer = CompletableDeferred<ExtensionRepoAdder.Result>()
        coEvery { repoAdder.add(URL, false) } coAnswers { answer.await() }

        viewModel.start("first", isManga = false)
        viewModel.add(URL)
        // The same panel, drawn again after the screen was turned: still adding
        viewModel.start("first", isManga = false)
        assertTrue(viewModel.state.value.processing)

        viewModel.start("second", isManga = true)
        answer.complete(ExtensionRepoAdder.Result.Added)
        assertEquals(AddRepoViewModel.State(isManga = true), viewModel.state.value)
    }

    private companion object {
        const val URL = "https://example.org/repo.json"
    }
}
