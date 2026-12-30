package tachiyomi.domain.items

import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.episode.model.Episode

/** AniTenshi: what an episode or chapter is known by, besides its address on the source. */
data class ReleaseAddress(
    val url: String,
    val name: String,
    val number: Float,
    val scanlator: String?,
)

/**
 * AniTenshi: the ones of [saved] (another device, a backup, an earlier refresh) that [current] has under another
 * address: from the old address to the one in [current].
 *
 * A site redone changes the address of all its episodes. Known only by that, the old and the new ones were kept side
 * by side: every episode twice, again after each sync with a device not refreshed yet.
 *
 * It's the same one with the same number, scanlator and name. With another name, only when there's no other of that
 * number on either side, so that two versions of an episode (subtitled and dubbed) are never taken for one.
 */
fun movedAddresses(saved: List<ReleaseAddress>, current: List<ReleaseAddress>): Map<String, String> {
    val currentUrls = current.mapTo(HashSet()) { it.url }
    val missing = saved.filter { it.url !in currentUrls }.distinctBy { it.url }
    if (missing.isEmpty() || current.isEmpty()) return emptyMap()

    val savedUrls = saved.mapTo(HashSet()) { it.url }
    val missingByKey = missing.groupBy { it.key }
    val currentByKey = current.groupBy { it.key }
    val moved = mutableMapOf<String, String>()
    for (old in missing) {
        val sameNumber = currentByKey[old.key] ?: continue
        val match = sameNumber.firstOrNull { it.name.trim().equals(old.name.trim(), ignoreCase = true) }
            ?: sameNumber.singleOrNull()?.takeIf {
                old.number >= 0 && it.url !in savedUrls && missingByKey.getValue(old.key).size == 1
            }
            ?: continue
        moved[old.url] = match.url
    }
    return moved
}

fun Episode.toAddress() = ReleaseAddress(url, name, episodeNumber.toFloat(), scanlator)

fun Chapter.toAddress() = ReleaseAddress(url, name, chapterNumber.toFloat(), scanlator)

private val ReleaseAddress.key: Pair<Float, String>
    get() = number to scanlator.orEmpty().trim()
