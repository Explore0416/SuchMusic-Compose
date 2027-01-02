package com.suchmusic.compose.recommend

import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.Song
import java.util.Locale

/**
 * 「猜你想听」里的纯函数：提示词、标签打分、候选过滤、理由生成。
 *
 * 全部不依赖 Android，可直接 JVM 单测；也保证同样的画像 + 同样的模型输出得到同样的结果。
 */
object RecommendPrompts {

    /** 与网易云分类歌单的类目对齐，也是 0.6B 分类器的封闭标签集（顺序即打分顺序）。 */
    val TAGS = listOf(
        "华语", "流行", "夜晚", "治愈", "伤感", "怀旧", "浪漫", "安静", "孤独", "思念",
        "轻音乐", "民谣", "摇滚", "电子", "粤语", "古风", "经典", "学习", "工作", "驾车",
        "运动", "旅行", "清晨", "快乐", "兴奋", "放松", "校园",
        "说唱", "舞曲", "民族", "R&B/Soul", "钢琴", "清新", "午休", "欧美", "日语", "韩语",
    )

    /** 模型不可用时的时段兜底标签（仍会走真实歌单取歌）。 */
    fun fallbackTags(profile: TasteProfile): List<String> = when (profile.timeSlot) {
        "清晨" -> listOf("清晨", "轻音乐", "放松")
        "上午" -> listOf("学习", "工作", "流行")
        "午后" -> listOf("放松", "华语", "轻音乐")
        "下午" -> listOf("放松", "流行", "华语")
        "傍晚" -> listOf("怀旧", "华语", "流行")
        "夜晚" -> listOf("夜晚", "华语", "治愈")
        else -> listOf("夜晚", "治愈", "华语")
    }

    /**
     * 标签分类提示词。
     *
     * 结束标记后直接评分候选标签的 log P(label | prompt)，不让模型自由生成，
     * 避免 0.6B 模型输出格式漂移；标签只会在 27 个合法类目里选。
     */
    fun tagPrompt(profile: TasteProfile, hintTags: List<String> = emptyList()): String = buildString {
        append("<|im_start|>system\n")
        append("你是音乐标签分类器。只输出一个标签，不要解释、不要标点。<|im_end|>\n")
        append("<|im_start|>user\n")
        append("可选标签：").append(TAGS.joinToString("、")).append("\n")
        append(profile.promptText).append("\n")
        if (hintTags.isNotEmpty()) {
            append("歌单标签显示的偏好：").append(hintTags.joinToString("、")).append("。\n")
        }
        append("此刻最合适的标签是<|im_end|>\n")
        append("<|im_start|>assistant\n")
        append(THINK_PREFIX)
    }

    /**
     * 标签融合：小模型输出 × 本地品味先验 × 在线反馈权重 × 当前时段。
     *
     * 模型不可用（llmScores 为 null）时退化为「先验 + 反馈 + 时段」，依然保持高质量个性标签。
     */
    fun combineTagScores(
        profile: TasteProfile,
        llmScores: FloatArray?,
        feedbackTagWeights: Map<String, Double> = emptyMap(),
    ): List<Pair<String, Float>> {
        val hasLlm = llmScores != null && llmScores.size == TAGS.size
        val llm = if (hasLlm) softmax(llmScores, temperature = 3.0f) else FloatArray(TAGS.size)
        val affinity = TasteHints.affinity(profile)
        val time = TasteHints.timePrior(profile.timeSlot)
        val affinitySum = affinity.values.sum().takeIf { it > 1e-6 } ?: 1.0
        val timeSum = time.values.sum().takeIf { it > 1e-6 } ?: 1.0
        val scored = TAGS.mapIndexed { index, tag ->
            val l = llm[index].toDouble()
            val a = (affinity[tag] ?: 0.0) / affinitySum
            val t = (time[tag] ?: 0.0) / timeSum
            val fb = ((feedbackTagWeights[tag] ?: 0.0) * 0.08).coerceIn(-0.18, 0.18)
            val base = when {
                profile.coldStart -> if (hasLlm) 0.25 * l + 0.75 * t else t
                affinity.isNotEmpty() -> if (hasLlm) 0.35 * l + 0.45 * a + 0.20 * t else 0.72 * a + 0.28 * t
                else -> if (hasLlm) 0.45 * l + 0.55 * t else t
            }
            tag to (base + fb).coerceAtLeast(0.001)
        }.sortedByDescending { it.second }

        val topScore = scored.first().second
        val picked = ArrayList<Pair<String, Float>>(4)
        for ((index, pair) in scored.withIndex()) {
            if (picked.size >= 4) break
            if (index >= 2 && pair.second < topScore * 0.22) continue
            picked.add(pair.first to pair.second.toFloat())
        }
        return picked
    }

    /** 候选歌曲偏好排序提示词：直接对「《歌名》- 歌手」算条件似然。 */
    fun rerankPrompt(profile: TasteProfile, tags: List<String>): String = buildString {
        append("<|im_start|>system\n")
        append("你是 SuchMusic 的口味预测器，非常了解华语流行音乐。根据用户画像和此刻氛围，判断用户最想听的一首歌。<|im_end|>\n")
        append("<|im_start|>user\n")
        append(profile.promptText).append("\n")
        if (tags.isNotEmpty()) {
            append("此刻适合的音乐标签：").append(tags.joinToString("、")).append("。\n")
        }
        append("用户此刻最想听的一首歌是<|im_end|>\n")
        append("<|im_start|>assistant\n")
        append(THINK_PREFIX)
    }

    const val THINK_PREFIX = " thinking\n\n</think>\n\n"

    /** 数值稳定的 softmax（摄氏度参数；分类 logits 用默认 1.0，实际分数来自模型）。 */
    fun softmax(logits: FloatArray, temperature: Float = 1f): FloatArray {
        if (logits.isEmpty()) return FloatArray(0)
        val temp = temperature.coerceAtLeast(1e-3f)
        var max = Float.NEGATIVE_INFINITY
        for (v in logits) if (v > max) max = v
        val exps = DoubleArray(logits.size)
        var sum = 0.0
        for (i in logits.indices) {
            val e = kotlin.math.exp(((logits[i] - max) / temp).toDouble())
            exps[i] = e
            sum += e
        }
        return FloatArray(logits.size) { i -> (exps[i] / sum).toFloat() }
    }

    /**
     * 标签打分 → 置信度最高的若干标签（保持概率顺序）。
     *
     * 阈值策略：
     * - 概率低于 0.015 或不足最高概率 10% 的丢弃
     * - 至少保留 2 个、最多 4 个（至少两个标签才有「换一批」的多样性）
     */
    fun rankTags(scores: FloatArray, max: Int = 4): List<Pair<String, Float>> {
        if (scores.size != TAGS.size) return emptyList()
        val probs = softmax(scores)
        val order = TAGS.indices.sortedByDescending { probs[it] }
        val topProb = probs[order[0]]
        val picked = ArrayList<Pair<String, Float>>()
        for (i in order) {
            val p = probs[i]
            if (picked.size >= 2 && (p < 0.015f || p < topProb * 0.10f)) continue
            picked.add(TAGS[i] to p)
            if (picked.size >= max) break
        }
        return picked
    }

    /** 把「偏好分数」转成 Z 分数，截断极端值，方便与确定性分数融合。 */
    fun zScores(scores: FloatArray): FloatArray {
        if (scores.isEmpty()) return FloatArray(0)
        val mean = scores.average()
        var variance = 0.0
        for (v in scores) {
            val d = v - mean
            variance += d * d
        }
        val std = kotlin.math.sqrt(variance / scores.size).toFloat().coerceAtLeast(1e-3f)
        return FloatArray(scores.size) { i -> ((scores[i] - mean) / std).coerceIn(-2.5, 2.5).toFloat() }
    }

    fun zScores(scores: List<Double>): FloatArray {
        if (scores.isEmpty()) return FloatArray(0)
        val mean = scores.average()
        var variance = 0.0
        for (v in scores) {
            val d = v - mean
            variance += d * d
        }
        val std = kotlin.math.sqrt(variance / scores.size).coerceAtLeast(0.05)
        return FloatArray(scores.size) { i -> ((scores[i] - mean) / std).coerceIn(-2.5, 2.5).toFloat() }
    }

    // ── 候选过滤与去重 ──

    private val NOISE_TITLE = Regex(
        """(伴奏|纯音乐|纯音|instrumental|karaoke|卡拉\s*ok|翻唱|cover\b|remix|\bdj\b|dj版|加速版|降速版|慢速版|0\.8x|1\.2x|铃声|片段|试听|demo\b|asmr|白噪音|雨声|助眠|冥想|钢琴版|吉他版|八音盒|口琴版|女声版|男声版|sped\s*up|slowed|reverb|live\s*版|\blive\b|现场版|演唱会|混剪|串烧|联唱|无损|高音质|3d环绕|环绕音)""",
        RegexOption.IGNORE_CASE,
    )

    private val FEAT_SPLIT = Regex("""\s*(?:/|、|&|,|，|\bfeat\b\.?|\bft\b\.?|\bx\b)\s*""", RegexOption.IGNORE_CASE)

    fun artistCount(artist: String): Int = artist.split(FEAT_SPLIT).count { it.isNotBlank() }

    fun isNoiseTitle(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > 48) return true
        if (NOISE_TITLE.containsMatchIn(trimmed)) return true
        // 纯括号标注（例如「(Live)」单独成句）无意义
        return trimmed.none { it.isLetterOrDigit() }
    }

    /** 统一标题归一化：去空白、标点、全角差异，便于跨 id 判定「同一首歌」。 */
    fun normalize(text: String): String = buildString {
        text.lowercase(Locale.ROOT).forEach { ch ->
            if (ch.isLetterOrDigit()) append(ch)
        }
    }

    fun songIdentity(song: Song): String =
        "${normalize(song.name)}|${normalize(TasteProfileBuilder.primaryArtist(song.artist))}"

    fun isValidCandidate(song: Song): Boolean {
        if (song.id.isBlank() && song.localUri.isNullOrBlank()) return false
        if (song.name.isBlank()) return false
        if (isNoiseTitle(song.name)) return false
        if (song.durationMs in 1..59_999L) return false
        if (song.durationMs > 480_000L) return false
        val count = artistCount(song.artist)
        if (count == 0 || count > 3) return false
        return true
    }

    // ── 展示文案 ──

    /**
     * 心情短语 = 排序最靠前的两个标签（优先去掉纯语种词，避免「华语 · 流行」这种没有情绪的画面）。
     */
    fun moodLabel(tags: List<String>, timeSlot: String): String {
        val specific = tags.filterNot { it in setOf("华语", "欧美", "日语", "韩语") }
        val picked = when {
            specific.size >= 2 -> specific.take(2)
            specific.size == 1 && tags.size >= 2 -> listOf(specific[0], tags.first { it != specific[0] })
            tags.size >= 2 -> tags.take(2)
            tags.size == 1 -> listOf(tags[0], timeSlot)
            else -> listOf(timeSlot, "放松")
        }
        return picked.distinct().take(2).joinToString(" · ")
    }

    fun summary(
        profile: TasteProfile,
        tags: List<String>,
        usedModel: Boolean,
    ): String {
        val tagPhrase = tags.take(3).joinToString("、").ifEmpty { "此刻" }
        val artists = profile.topArtists.take(2).map { it.name }
        return if (profile.coldStart || artists.isEmpty()) {
            "还没有太多播放记录，先按${tagPhrase}的氛围为你挑了几首。"
        } else {
            val who = artists.joinToString("、")
            val what = if (usedModel) "本机小模型判断" else "按你的口味判断"
            "你最近常听${who}，${what}此刻更适合${tagPhrase}的歌。"
        }
    }

    /** 从歌单详情里挑出与模型标签有交集的标签（命中越多，歌单主题越贴）。 */
    fun matchedTags(modelTags: List<String>, detailTags: List<String>): List<String> {
        if (modelTags.isEmpty() || detailTags.isEmpty()) return emptyList()
        return detailTags.filter { tag -> modelTags.any { it.equals(tag, ignoreCase = true) } }
    }

    fun firstNonBlank(vararg values: String?): String = values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    /** 让歌单名更像一个来源而不是一整句广告。 */
    fun compactPlaylistName(name: String): String {
        val clean = name.replace(Regex("""[|｜【】\[\]「」『』<>《》]"""), " ").trim()
        return if (clean.length > 8) clean.take(8) + "…" else clean.ifEmpty { "氛围歌单" }
    }

    fun playlistTrackScore(
        detail: PlaylistDetail,
        trackIndex: Int,
        subscribedCount: Long,
        matchedTagCount: Int,
    ): Double {
        val popularity = kotlin.math.ln((subscribedCount.coerceAtLeast(0L) + 10L).toDouble()) / 4.0
        val rankDecay = (1.0 - trackIndex.toDouble() / 35.0).coerceAtLeast(0.15)
        return 1.2 * matchedTagCount + popularity.coerceAtMost(3.2) + 1.1 * rankDecay
    }
}
