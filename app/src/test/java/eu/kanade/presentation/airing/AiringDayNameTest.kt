package eu.kanade.presentation.airing

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.Locale

/** The days of "Upcoming": the month is written when it isn't this one. */
class AiringDayNameTest {

    private val today = LocalDate.of(2027, 1, 1)

    private fun name(day: LocalDate, from: LocalDate = today, locale: Locale = Locale.ITALIAN) =
        airingDayName(day, from, locale)

    @Test
    fun `no month for the days of this one`() {
        name(today) shouldBe "venerdì 1"
        name(LocalDate.of(2027, 1, 5)) shouldBe "martedì 5"
        name(LocalDate.of(2027, 1, 31)) shouldBe "domenica 31"
    }

    @Test
    fun `the month for the days of another one`() {
        name(LocalDate.of(2027, 2, 1)) shouldBe "lunedì 1 febbraio"
        name(LocalDate.of(2027, 4, 4)) shouldBe "domenica 4 aprile"
        name(LocalDate.of(2027, 4, 4), locale = Locale.ENGLISH) shouldBe "Sunday 4 April"
    }

    @Test
    fun `the year too when it changes`() {
        name(LocalDate.of(2028, 1, 4)) shouldBe "martedì 4 gennaio 2028"
        name(LocalDate.of(2027, 1, 3), from = LocalDate.of(2026, 12, 30)) shouldBe "domenica 3 gennaio 2027"
    }

    @Test
    fun `yesterday and tomorrow never need it`() {
        name(LocalDate.of(2026, 12, 31)) shouldBe "giovedì 31"
        name(LocalDate.of(2027, 2, 1), from = LocalDate.of(2027, 1, 31)) shouldBe "lunedì 1"
    }
}
