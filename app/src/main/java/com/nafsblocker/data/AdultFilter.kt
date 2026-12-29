package com.nafsblocker.data

object AdultFilter {
    // Matched as substrings of the host name only.
    private val domainFragments = listOf(
        "porn", "xvideos", "xnxx", "xhamster", "redtube", "youjizz", "spankbang", "brazzers",
        "chaturbate", "stripchat", "bongacams", "livejasmin", "onlyfans", "eporner", "tnaflix", "hentai"
    )
    private val keywords = Matcher(listOf(
        "porn", "porno", "pornography", "xxx", "hentai", "nsfw", "nudes", "camgirl",
        "sex video", "sex videos", "sex cam", "blowjob"
    ))

    fun matchesHost(host: String) = domainFragments.any { host.contains(it, ignoreCase = true) }
    fun matchesText(text: CharSequence) = keywords.matches(text)
}

/** Case-insensitive whole-word matching; spaces in a term also match URL separators. */
class Matcher(terms: Collection<String>) {
    private val regex = terms.filter { it.isNotBlank() }
        .joinToString("|") { t -> t.trim().split(Regex("\\s+")).joinToString("[\\s+_.\\-]*") { Regex.escape(it) } }
        .takeIf { it.isNotEmpty() }
        ?.let { Regex("(?<![\\p{L}\\p{M}\\p{N}])(?:$it)(?![\\p{L}\\p{M}\\p{N}])", RegexOption.IGNORE_CASE) }

    fun matches(text: CharSequence) = regex?.containsMatchIn(text) == true
}

/** Host of a URL-like string, or null for plain search text. */
fun hostOf(raw: String): String? {
    val s = raw.trim().lowercase()
    if (s.isEmpty() || s.any { it.isWhitespace() }) return null
    val host = s.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        .substringAfter('@').substringBefore(':').removePrefix("www.").trimEnd('.')
    return host.takeIf { '.' in it }
}
