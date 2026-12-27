package com.suchmusic.compose.kugou

/** 跨源歌曲匹配：按「歌名 + 歌手」从候选中挑出最匹配的一首（移植自旧版 Flutter `song_matcher.dart`）。 */
object SongMatcher {

    const val MATCH_THRESHOLD = 90

    fun pickBestMatch(targetName: String, targetArtist: String, candidates: List<com.suchmusic.compose.model.Song>): com.suchmusic.compose.model.Song? {
        val normTarget = normalizeName(targetName)
        if (normTarget.isEmpty()) return null
        val targetArtists = artistTokens(targetArtist)

        var best: com.suchmusic.compose.model.Song? = null
        var bestScore = 0
        for (candidate in candidates) {
            val candName = normalizeName(candidate.name)
            if (candName.isEmpty()) continue
            val nameScore = when {
                candName == normTarget -> 100
                candName.contains(normTarget) || normTarget.contains(candName) -> 40
                else -> continue
            }
            val candArtists = artistTokens(candidate.artist)
            val artistOverlap = targetArtists.isNotEmpty() && candArtists.isNotEmpty() &&
                targetArtists.intersect(candArtists).isNotEmpty()
            val score = nameScore + if (artistOverlap) 50 else 0
            if (score >= MATCH_THRESHOLD && score > bestScore) {
                bestScore = score
                best = candidate
            }
        }
        return best
    }

    private fun normalizeName(raw: String): String =
        raw.lowercase().replace(Regex("[\\s\\-_·、,，.。!！?？()（）\\[\\]【】\"“”’]"), "")

    private fun artistTokens(raw: String): Set<String> {
        val parts = raw.lowercase().split(Regex("[/&,，、]|feat\\.?|ft\\.?|\\s+"))
        return parts.map { normalizeName(it) }.filter { it.isNotEmpty() }.toSet()
    }
}
