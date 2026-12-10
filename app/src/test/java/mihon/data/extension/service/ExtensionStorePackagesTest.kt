package mihon.data.extension.service

import io.kotest.matchers.shouldBe
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import mihon.data.extension.model.NetworkExtensionStore
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class ExtensionStorePackagesTest {

    @Test
    fun `anime index with torrent extensions is an anime repo`() {
        // Gzipped like the index.pb that repos publish; the manga model cannot decode this file.
        val bytes = javaClass.getResourceAsStream("/extension-store/yuzono-anime-index.pb.gz")!!.readBytes()

        val packages = ExtensionStorePackages.fromBytes(bytes, isList = false)

        packages.size shouldBe 247
        packages.contains("eu.kanade.tachiyomi.animeextension.it.animesaturn") shouldBe true
        ExtensionStorePackages.kindOf(packages) shouldBe ExtensionStoreKind.ANIME
    }

    @Test
    fun `manga index is a manga repo`() {
        val bytes = gzip(ProtoBuf.encodeToByteArray(mangaStore()))

        val packages = ExtensionStorePackages.fromBytes(bytes, isList = false)

        packages shouldBe listOf("eu.kanade.tachiyomi.extension.en.mangadex", "eu.kanade.tachiyomi.extension.all.komga")
        ExtensionStorePackages.kindOf(packages) shouldBe ExtensionStoreKind.MANGA
    }

    @Test
    fun `extension list in a file of its own is read`() {
        val bytes = ProtoBuf.encodeToByteArray(mangaStore().extensionList!!)

        val packages = ExtensionStorePackages.fromBytes(bytes, isList = true)

        ExtensionStorePackages.kindOf(packages) shouldBe ExtensionStoreKind.MANGA
    }

    @Test
    fun `old index min json is read, with a byte order mark too`() {
        val text = """[{"name":"Tachiyomi: MangaDex","pkg":"eu.kanade.tachiyomi.extension.all.mangadex"}]"""
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.encodeToByteArray()

        val packages = ExtensionStorePackages.fromBytes(bytes, isList = true)

        packages shouldBe listOf("eu.kanade.tachiyomi.extension.all.mangadex")
        ExtensionStorePackages.kindOf(packages) shouldBe ExtensionStoreKind.MANGA
    }

    @Test
    fun `json store is read`() {
        val text = """
            {"name":"Example","extensionList":{"extensions":[
              {"name":"AnimeSaturn","packageName":"eu.kanade.tachiyomi.animeextension.it.animesaturn"}
            ]}}
        """.trimIndent()

        val packages = ExtensionStorePackages.fromBytes(text.encodeToByteArray(), isList = false)

        ExtensionStorePackages.kindOf(packages) shouldBe ExtensionStoreKind.ANIME
    }

    @Test
    fun `both kinds or none`() {
        ExtensionStorePackages.kindOf(
            listOf("eu.kanade.tachiyomi.animeextension.it.animesaturn", "eu.kanade.tachiyomi.extension.en.mangadex"),
        ) shouldBe ExtensionStoreKind.MIXED
        ExtensionStorePackages.kindOf(emptyList()) shouldBe ExtensionStoreKind.UNKNOWN
    }

    private fun gzip(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(bytes) }
        return out.toByteArray()
    }

    private fun mangaStore() = NetworkExtensionStore(
        name = "Manga repo",
        badgeLabel = "MR",
        signingKey = "key",
        contact = NetworkExtensionStore.Contact(website = "https://example.org", discord = null),
        extensionList = NetworkExtensionStore.ExtensionList(
            extensions = listOf(
                mangaExtension("MangaDex", "eu.kanade.tachiyomi.extension.en.mangadex"),
                mangaExtension("Komga", "eu.kanade.tachiyomi.extension.all.komga"),
            ),
        ),
        extensionListUrl = null,
    )

    private fun mangaExtension(name: String, packageName: String) = NetworkExtensionStore.Extension(
        name = name,
        packageName = packageName,
        resources = NetworkExtensionStore.Resources(
            apkUrl = "https://example.org/$name.apk",
            iconUrl = "https://example.org/$name.png",
        ),
        extensionLib = "1.5",
        versionCode = 1,
        versionName = "1.5.1",
        contentWarning = NetworkExtensionStore.ContentWarning.SAFE,
        sources = listOf(
            NetworkExtensionStore.Source(id = 1, name = name, language = "en", homeUrl = "https://example.org"),
        ),
    )
}
