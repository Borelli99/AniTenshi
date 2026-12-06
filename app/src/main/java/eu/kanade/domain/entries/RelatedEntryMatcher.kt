package eu.kanade.domain.entries

/**
 * AniTenshi: recognizes the open entry among the suggestions of its own source.
 *
 * Suggestions come from the source again (its own list or a search by title), so their links are
 * the ones the site uses today. The link saved with the entry can be older: AnimeSaturn's 2026
 * redesign turned "/anime/Overlord-Ple-Ple-Pleiades-2" into "/anime/overlord-ple-ple-pleiades-2-BY9my"
 * and still redirects the old one, so the entry keeps working while a plain `url ==` check misses
 * it. It then showed up as its own first suggestion, saved as a separate entry without the watched
 * episodes. Links are compared without domain, case, trailing slashes or fragment, and a suggestion
 * with exactly the same title (ignoring case and spaces) counts as the open entry too. Suggestions
 * always come from the same source, so an equal title is the same entry; a different one, such as
 * "Overlord 4 Dub ITA" next to "Overlord 4", is kept.
 */
class RelatedEntryMatcher(url: String, titles: Collection<String>) {

    private val entryUrl = normalizeRelatedUrl(url)
    private val entryTitles = titles.map(::normalizeRelatedTitle).filter { it.isNotEmpty() }.toSet()

    fun matches(url: String, title: String): Boolean {
        val normalizedUrl = normalizeRelatedUrl(url)
        if (normalizedUrl.isNotEmpty() && normalizedUrl == entryUrl) return true
        val normalizedTitle = normalizeRelatedTitle(title)
        return normalizedTitle.isNotEmpty() && normalizedTitle in entryTitles
    }
}

private val SCHEME_AND_HOST = Regex("^(?:[a-zA-Z][a-zA-Z0-9+.-]*:)?//[^/?#]*")
private val WHITESPACE = Regex("\\s+")

/**
 * AniTenshi: the part of a source link that identifies an entry, in one form: path and query
 * without scheme, domain, fragment, repeated or trailing slashes, in lower case.
 * "https://www.site.net/Anime/X/" and "/anime/x" both become "/anime/x". Empty for a blank link.
 */
fun normalizeRelatedUrl(url: String): String {
    val withoutHost = url.trim()
        .substringBefore('#')
        .replaceFirst(SCHEME_AND_HOST, "")
    val path = withoutHost.substringBefore('?')
        .split('/')
        .filter { it.isNotEmpty() }
        .joinToString(separator = "/", prefix = "/")
    val query = withoutHost.substringAfter('?', missingDelimiterValue = "")
    if (path == "/" && query.isEmpty()) return ""
    return (if (query.isEmpty()) path else "$path?$query").lowercase()
}

/** AniTenshi: a title without case, spaces at the ends or repeated spaces, for [RelatedEntryMatcher]. */
fun normalizeRelatedTitle(title: String): String {
    return title.trim().replace(WHITESPACE, " ").lowercase()
}
