package eu.kanade.presentation.entries.components

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.jupiter.api.Test

/** Which commands for the selected elements are in the bar, and which behind «More». */
class SelectionCommandsTest {

    private val main = listOf("seen", "download", "bookmark")

    @Test
    fun `the others are in the panel`() {
        val commands = SelectionCommands.of("Episode 7", main, listOf("play", "date"))

        commands.inBar shouldContainExactly main
        commands.inPanel shouldContainExactly listOf("play", "date")
    }

    @Test
    fun `there is no panel for one command alone`() {
        val commands = SelectionCommands.of("Chapter 7", main, listOf("unread"))

        commands.inBar shouldContainExactly main + "unread"
        commands.inPanel.shouldBeEmpty()
    }

    @Test
    fun `there is no panel for nothing`() {
        val commands = SelectionCommands.of("Chapter 7", main, emptyList())

        commands.inBar shouldContainExactly main
        commands.inPanel.shouldBeEmpty()
    }
}
