package eu.kanade.tachiyomi.animesource.model

import io.kotest.matchers.collections.shouldContain
import org.junit.jupiter.api.Test
import java.io.File

/**
 * R8 only sees what the app itself calls: what extensions call must be named in the keep rules, or it's gone from the
 * release build and nothing says so until an extension runs.
 */
class HttpServerKeepRuleTest {

    @Test
    fun `the web server extensions build on stays whole in the release build`() {
        val library = checkNotNull(HttpServer::class.java.superclass).name.substringBeforeLast('.')

        File("consumer-proguard.pro").readLines().map { it.trim() } shouldContain
            "-keep class $library.** { public protected *; }"
    }
}
