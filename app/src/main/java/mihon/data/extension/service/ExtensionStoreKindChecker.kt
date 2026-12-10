package mihon.data.extension.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import java.util.zip.GZIPInputStream
import kotlin.coroutines.cancellation.CancellationException

/** AniTenshi: what a repo holds, read from the package names of its extensions. */
enum class ExtensionStoreKind {
    ANIME,
    MANGA,

    /** Both kinds: it can stay where it was pasted. */
    MIXED,

    /** No extensions, or the list could not be read: added as before, with no warning. */
    UNKNOWN,
}

/**
 * AniTenshi: the kind of a repo and the address it is saved under, which is not always the pasted one
 * (an old `index.min.json` is saved as its `repo.json`, or as the new index that file points to).
 */
data class ExtensionStoreCheck(
    val kind: ExtensionStoreKind,
    val indexUrl: String,
)

/**
 * AniTenshi: tells whether a repo holds anime or manga extensions, so that a repo pasted in the wrong list
 * (a manga repo among the anime ones, or the opposite) is pointed out before it is added. There it would show
 * no extension at all, because each list keeps only the packages of its own kind.
 *
 * The store is found with [AnimeExtensionStoreService.fetch], which reads both store formats (the manga model
 * fails on anime indexes with torrent extensions); the extensions are then read with [ExtensionStorePackages],
 * which looks only at the package names and so does not depend on either model.
 */
@Inject
@SingleIn(AppScope::class)
class ExtensionStoreKindChecker(
    private val network: NetworkHelper,
    private val animeStoreService: AnimeExtensionStoreService,
) {

    /**
     * The check of [indexUrl] when it holds only extensions of the other kind than the list it is being added to
     * ([isManga]); null when it can go in that list (its kind, both kinds, or a list that could not be read).
     */
    suspend fun otherListFor(indexUrl: String, isManga: Boolean): ExtensionStoreCheck? {
        val otherKind = if (isManga) ExtensionStoreKind.ANIME else ExtensionStoreKind.MANGA
        return check(indexUrl).takeIf { it.kind == otherKind }
    }

    suspend fun check(indexUrl: String): ExtensionStoreCheck = withIOContext { read(indexUrl) }

    private suspend fun read(indexUrl: String): ExtensionStoreCheck {
        val store = animeStoreService.fetch(indexUrl).getOrNull()
            ?: return ExtensionStoreCheck(ExtensionStoreKind.UNKNOWN, indexUrl)
        return try {
            val packages = when {
                store.extensionListUrl != null -> {
                    ExtensionStorePackages.fromBytes(download(store.extensionListUrl!!), isList = true)
                }

                !store.isLegacy -> ExtensionStorePackages.fromBytes(download(store.indexUrl), isList = false)

                else -> {
                    val storeBaseUrl = store.indexUrl.removeSuffix("/repo.json")
                    ExtensionStorePackages.fromBytes(download("$storeBaseUrl/index.min.json"), isList = true)
                }
            }
            ExtensionStoreCheck(ExtensionStorePackages.kindOf(packages), store.indexUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Unable to read the extensions of store '${store.indexUrl}'" }
            ExtensionStoreCheck(ExtensionStoreKind.UNKNOWN, store.indexUrl)
        }
    }

    private suspend fun download(url: String): ByteArray {
        return network.client.newCall(GET(url)).awaitSuccess().body.bytes()
    }
}

/** AniTenshi: package names of a repo's extensions, whatever the format of its files. */
object ExtensionStorePackages {

    private val json = Json { ignoreUnknownKeys = true }

    /** The rule both extension lists use to keep their own packages (`isAnimePackage` / `isMangaPackage`). */
    fun isAnimePackage(packageName: String): Boolean {
        return packageName.contains("animeextension") || packageName.contains(".anime.")
    }

    fun kindOf(packages: List<String>): ExtensionStoreKind {
        val anime = packages.count(::isAnimePackage)
        val manga = packages.size - anime
        return when {
            anime > 0 && manga > 0 -> ExtensionStoreKind.MIXED
            anime > 0 -> ExtensionStoreKind.ANIME
            manga > 0 -> ExtensionStoreKind.MANGA
            else -> ExtensionStoreKind.UNKNOWN
        }
    }

    /**
     * @param bytes a store index (JSON or protobuf, gzipped or not), or with [isList] its extension list
     * (a protobuf list file, or the JSON array of an old `index.min.json`).
     */
    fun fromBytes(bytes: ByteArray, isList: Boolean): List<String> {
        val data = bytes.gunzipIfNeeded().withoutBom()
        return when (data.firstOrNull()) {
            '['.code.toByte(), '{'.code.toByte() -> fromJson(data)

            else -> if (isList) {
                ProtoBuf.decodeFromByteArray<PackageList>(data).packageNames()
            } else {
                ProtoBuf.decodeFromByteArray<PackageStore>(data).extensionList?.packageNames().orEmpty()
            }
        }
    }

    private fun fromJson(data: ByteArray): List<String> {
        val extensions = when (val root = json.parseToJsonElement(data.decodeToString())) {
            // Old index.min.json: [{"pkg": …}]
            is JsonArray -> return root.mapNotNull { it.stringField("pkg") }

            // New store, with the list inside it or in a file of its own: {"extensions": [{"packageName": …}]}
            is JsonObject -> ((root["extensionList"] as? JsonObject) ?: root)["extensions"] as? JsonArray

            else -> null
        }
        return extensions.orEmpty().mapNotNull { it.stringField("packageName") }
    }

    private fun JsonElement.stringField(name: String): String? {
        return ((this as? JsonObject)?.get(name) as? JsonPrimitive)?.contentOrNull
    }

    private fun ByteArray.gunzipIfNeeded(): ByteArray {
        val isGzip = size >= 2 && this[0] == 0x1f.toByte() && this[1] == 0x8b.toByte()
        return if (isGzip) GZIPInputStream(inputStream()).use { it.readBytes() } else this
    }

    private fun ByteArray.withoutBom(): ByteArray {
        val hasBom = size >= 3 && this[0] == 0xEF.toByte() && this[1] == 0xBB.toByte() && this[2] == 0xBF.toByte()
        return if (hasBom) copyOfRange(3, size) else this
    }

    // Only the fields needed here: the package name is field 2 of an extension in both the anime and the manga
    // store formats, and protobuf skips the fields it does not know.
    @Serializable
    private class PackageStore(
        @ProtoNumber(101) val extensionList: PackageList? = null,
    )

    @Serializable
    private class PackageList(
        @ProtoNumber(1) val extensions: List<Package> = emptyList(),
    ) {
        fun packageNames(): List<String> = extensions.map { it.packageName }.filter { it.isNotEmpty() }
    }

    @Serializable
    private class Package(
        @ProtoNumber(2) val packageName: String = "",
    )
}
