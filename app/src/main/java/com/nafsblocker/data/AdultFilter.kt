package com.nafsblocker.data

const val SOURCE_CUSTOM = "Custom Rule"
const val SOURCE_BUILT_IN = "Built-in Adult Filter"

data class Hit(val type: String, val value: String, val source: String)

object AdultFilter {
    // Matched as substrings of the host name only.
    val domainFragments = listOf(
        "porn", "xvideos", "xnxx", "xhamster", "redtube", "youjizz", "spankbang", "brazzers",
        "chaturbate", "stripchat", "bongacams", "livejasmin", "onlyfans", "eporner", "tnaflix", "hentai"
    )
    val keywordList = listOf(
        "porn", "porno", "pornography", "xxx", "hentai", "nsfw", "nudes", "camgirl",
        "sex video", "sex videos", "sex cam", "blowjob"
    )
    private val keywords = Matcher(keywordList)

    fun findFragment(host: String) = domainFragments.firstOrNull { host.contains(it, ignoreCase = true) }
    fun findKeyword(text: CharSequence) = keywords.find(text)
}

/** Case-insensitive whole-word matching; spaces in a term also match URL separators. */
class Matcher(terms: Collection<String>) {
    private val regex = terms.filter { it.isNotBlank() }
        .joinToString("|") { t -> t.trim().split(Regex("\\s+")).joinToString("[\\s+_.\\-]*") { Regex.escape(it) } }
        .takeIf { it.isNotEmpty() }
        ?.let { Regex("(?<![\\p{L}\\p{M}\\p{N}])(?:$it)(?![\\p{L}\\p{M}\\p{N}])", RegexOption.IGNORE_CASE) }

    fun find(text: CharSequence): String? = regex?.find(text)?.value
}

/** Host of a URL-like string, or null for plain search text. */
fun hostOf(raw: String): String? {
    val s = raw.trim().lowercase()
    if (s.isEmpty() || s.any { it.isWhitespace() }) return null
    val host = s.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        .substringAfter('@').substringBefore(':').removePrefix("www.").trimEnd('.')
    return host.takeIf { '.' in it }
}
