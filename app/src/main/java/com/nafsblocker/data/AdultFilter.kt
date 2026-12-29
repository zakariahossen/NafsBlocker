package com.nafsblocker.data

const val SOURCE_CUSTOM = "Custom Rule"
const val SOURCE_BUILT_IN = "Built-in Adult Filter"

data class Hit(val type: String, val value: String, val source: String)

object AdultFilter {
    // Matched as substrings of the host name only.
    val domainFragments = listOf(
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
        "literotica", "lushstories", "sexstories", "nifty", "storiesonline", "chyoa",
        "eroticastory", "extremesexstories", "eroticatale",
        // Bengali চটি গল্প / choti golpo
        "choti", "coti", "chotigolpo", "chotigolp", "banglachoti", "banglachotistory",
        "chotigolpox", "cotigolpo", "chotigolpoi", "golpoz", "chotigolpo", "chotibazar",
        "bengalichotigolpo", "banglachoti", "chotigolpobd",
        // Hindi / Indian / regional story sites
        "desikahani", "indiansexstories", "garamkahani", "antarvasna", "desiadultstory",
        "marathisex", "telugusex", "hindisex", "sexkahani", "xahani", "freesexkahani",
        "fapstory", "audiosexstories",
        // Common adult TLDs / patterns
        ".xxx", ".porn", ".sex", ".adult"
    )
    val keywordList = listOf(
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
        // Bengali চটি গল্প terms
        "choti golpo", "choti golpo", "bangla choti", "banglachoti", "চটি গল্প",
        "চটিগল্প", "চোদা", "চোদার", "পানু", "কাহিনী", "গল্প",
        "ma chele", "bhabhi", "boudi", "mami choti", "didi choti",
        // Hindi / Desi terms
        "desi kahani", "hindi kahani", "sex kahani", "chudai", "bhabhi chudai",
        "maa beta", "behan chudai", "antarvasna", "garam kahani"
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
