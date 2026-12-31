package com.nafsblocker.data

const val SOURCE_CUSTOM = "Custom Rule"
const val SOURCE_BUILT_IN = "Built-in Adult Filter"

data class Hit(val type: String, val value: String, val source: String)

object AdultFilter {
    // Matched as substrings of the normalized host name only.
    val domainFragments: List<String> = listOf(
        // Major tube / video sites
        "porn", "xvideos", "xnxx", "xhamster", "redtube", "youjizz", "spankbang", "brazzers",
        "eporner", "tnaflix", "youporn", "tube8", "beeg", "pornhub", "pornone", "ixxx",
        "pornhat", "porn300", "letsporn", "fuq", "txxx", "hqporner", "drtuber", "4tube",
        "porndoe", "porndig", "xxxbunker", "sunporno", "alohatube", "gotporn", "anysex",
        // Cams / live
        "chaturbate", "stripchat", "bongacams", "livejasmin", "myfreecams", "camsoda",
        "xhamsterlive", "jerkmate", "flirt4free", "imlive",
        // Creator platforms
        "onlyfans", "fansly",
        // Hentai / anime
        "hentai", "nhentai", "hanime", "rule34",
        // Adult games
        "nutaku", "gamcore", "porngames", "porngameshub", "gamesofdesire", "mysexgames",
        "johren", "erogames", "hentaiheroes", "mopoga",
        // Sex story / erotic fiction (English)
        "literotica", "lushstories", "sexstories", "nifty.org", "storiesonline", "chyoa",
        "eroticastory", "extremesexstories", "eroticatale",
        // Bengali choti golpo domains
        "choti", "chotigolpo", "chotigolp", "banglachoti", "banglachotistory",
        "chotigolpox", "cotigolpo", "chotigolpoi", "golpoz", "chotibazar",
        "bengalichotigolpo", "chotigolpobd",
        // Hindi / Indian / regional story sites
        "desikahani", "indiansexstories", "garamkahani", "antarvasna", "desiadultstory",
        "marathisex", "telugusex", "hindisex", "sexkahani", "xahani", "freesexkahani",
        "fapstory", "audiosexstories",
        // Common adult TLDs / suffixes
        ".xxx", ".porn", ".sex", ".adult"
    ).distinct()

    val keywordList: List<String> = listOf(
        // General adult
        "porn", "porno", "pornography", "xxx", "hentai", "nsfw", "nudes", "camgirl",
        "sex video", "sex videos", "sex cam", "blowjob", "handjob", "deepthroat",
        "creampie", "anal", "threesome", "gangbang", "orgy", "bdsm", "fetish",
        // Cams / live
        "cam girl", "webcam sex", "live sex", "sex chat",
        // Adult games
        "porn game", "sex game", "hentai game", "eroge", "adult game",
        // Sex stories / erotica
        "sex story", "sex stories", "erotic story", "erotic stories", "erotica",
        "dirty story", "adult story", "adult fiction",
        // Bengali terms
        "choti golpo", "bangla choti", "banglachoti", "চটি গল্প", "চটিগল্প",
        "চোদা", "চোদার", "পানু",
        // Hindi / Desi terms
        "desi kahani", "sex kahani", "chudai", "bhabhi chudai",
        "maa beta", "behan chudai", "antarvasna", "garam kahani"
    ).distinct()

    private val keywords = KeywordMatcher(keywordList)

    fun findFragment(host: String): String? =
        domainFragments.firstOrNull { host.contains(it, ignoreCase = true) }

    fun findKeyword(text: CharSequence): String? = keywords.find(text)
}

/** Case-insensitive whole-word matching; spaces in a term also match URL separators. */
class KeywordMatcher(terms: Collection<String>) {
    private val regex: Regex? = terms
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .sortedByDescending { it.length }
        .takeIf { it.isNotEmpty() }
        ?.joinToString("|") { term ->
            term.split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .joinToString("[\\s+_.\\-]*") { Regex.escape(it) }
        }
        ?.takeIf { it.isNotBlank() }
        ?.let { pattern ->
            Regex(
                pattern = "(?<![\\p{L}\\p{M}\\p{N}])(?:$pattern)(?![\\p{L}\\p{M}\\p{N}])",
                option = RegexOption.IGNORE_CASE
            )
        }

    fun find(text: CharSequence): String? = regex?.find(text)?.value
}

/** Host of a URL-like string, or null for plain search text. */
fun hostOf(raw: String): String? {
    val s = raw.trim().lowercase()
    if (s.isEmpty() || s.any { it.isWhitespace() }) return null
    val host = s
        .substringAfter("://")
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .substringAfter('@')
        .substringBefore(':')
        .removePrefix("www.")
        .trimEnd('.')
    return host.takeIf { it.isNotEmpty() && '.' in it }
}
