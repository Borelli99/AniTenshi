package tachiyomi.macrobenchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

/**
 * AniTenshi: records what runs when the app opens and in the screens used the most. How to run it and
 * where the result goes: README.md of this module. The device must be in English.
 */
class BaselineProfileGenerator {

    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    /** Opening the app, up to the Home: the release build also puts this code together in the APK. */
    @Test
    fun startup() = baselineProfileRule.collect(
        packageName = PACKAGE_NAME,
        includeInStartupProfile = true,
        profileBlock = {
            openHome()
        },
    )

    /** The Home with a title's panel, the libraries, Browse, "More" and its pages. */
    @Test
    fun screens() = baselineProfileRule.collect(
        packageName = PACKAGE_NAME,
        includeInStartupProfile = false,
        profileBlock = {
            openHome()
            // The seasonal titles come from the network: without it, the Home has no cards to open
            device.wait(Until.findObject(By.descStartsWith("Score")), SCREEN_TIMEOUT)?.let {
                it.click()
                settle()
                device.pressBack()
                settle()
            }
            scrollPage()

            open("Anime")
            open("Add from sources")
            backToHome()

            open("Manga")
            open("Updates")
            backToHome()

            open("More")
            scrollPage()
            open("History")
            device.pressBack()
            settle()
            open("Settings")
            scrollPage()
            open("Appearance")
            scrollPage()
        },
    )

    private fun MacrobenchmarkScope.openHome() {
        pressHome()
        startActivityAndWait()
        // The first time there is the welcome guide, to go through up to the end
        repeat(WELCOME_STEPS) {
            if (device.wait(Until.hasObject(HOME), WELCOME_TIMEOUT)) return@repeat
            val button = WELCOME_BUTTONS.firstNotNullOfOrNull { device.findObject(By.text(it)) }
            button?.click()
        }
        check(device.wait(Until.hasObject(HOME), HOME_TIMEOUT)) { "The Home did not open" }
        settle()
    }

    private fun MacrobenchmarkScope.open(name: String) {
        // The round buttons have only a description, the rows only a text
        val found = device.wait(Until.hasObject(By.text(name)), NAME_TIMEOUT)
        val target = device.wait(Until.findObject(if (found) By.text(name) else By.desc(name)), SCREEN_TIMEOUT)
        checkNotNull(target) { "\"$name\" is not on the screen" }.click()
        settle()
    }

    private fun MacrobenchmarkScope.backToHome() {
        repeat(BACK_STEPS) {
            if (device.hasObject(HOME)) return
            device.pressBack()
            settle()
        }
    }

    private fun MacrobenchmarkScope.scrollPage() {
        val x = device.displayWidth / 2
        val top = device.displayHeight / 4
        val bottom = device.displayHeight * 3 / 4
        repeat(2) { device.swipe(x, bottom, x, top, SWIPE_STEPS) }
        settle()
        repeat(3) { device.swipe(x, top, x, bottom, SWIPE_STEPS) }
        settle()
    }

    private fun MacrobenchmarkScope.settle() {
        device.waitForIdle()
        Thread.sleep(SETTLE)
    }

    private companion object {
        const val PACKAGE_NAME = "com.borelli99.anitenshi.benchmark"
        val HOME: BySelector = By.text("Search anime and manga")
        val WELCOME_BUTTONS = listOf("Skip for now", "Next", "Start")
        const val WELCOME_STEPS = 8
        const val BACK_STEPS = 5
        const val WELCOME_TIMEOUT = 2_500L
        const val HOME_TIMEOUT = 20_000L
        const val SCREEN_TIMEOUT = 8_000L
        const val NAME_TIMEOUT = 1_000L
        const val SETTLE = 700L
        const val SWIPE_STEPS = 12
    }
}
