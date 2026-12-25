package com.suchmusic.compose.recommend

/**
 * 本地品味先验（轻量知识图谱）。
 *
 * 0.6B 模型知道风格词的含义，但对「歌手名 → 风格」这层世界知识很薄；
 * 这里用一份精简的本地乐迷常识把「常听歌手」翻译成风格标签，再与模型输出、
 * 当前时段先验做加权融合。数据内置在 APK 里，不联网、不上传。
 *
 * 只收录华语及常见外语文娱里辨识度高的名字；未命中的小众歌手不硬猜，
 * 交给模型与时段策略处理。
 */
object TasteHints {

    private data class Rule(val keywords: List<String>, val tags: List<String>)

    private val RULES = listOf(
        Weights(
            keywords = listOf("凤凰传奇", "筷子兄弟", "乌兰图雅", "玖月奇迹", "正月十五", "门丽", "龙梅子", "高安", "云朵", "降央卓玛"),
            tags = listOf("民族", "舞曲", "流行", "快乐", "兴奋"),
        ),
        Weights(
            keywords = listOf("大张伟", "花儿乐队", "王蓉", "斯琴格日乐", "阿宝", "王二妮"),
            tags = listOf("快乐", "兴奋", "舞曲", "流行", "摇滚"),
        ),
        Weights(
            keywords = listOf("周杰伦", "方大同", "陶喆", "王力宏", "林俊杰", "王菲"),
            tags = listOf("华语", "流行", "R&B/Soul", "浪漫"),
        ),
        Weights(
            keywords = listOf(
                "邓紫棋", "许嵩", "汪苏泷", "徐良", "薛之谦", "毛不易", "李荣浩", "张杰", "周深",
                "单依纯", "蔡依林", "孙燕姿", "梁静茹", "张韶涵", "杨丞琳", "莫文蔚", "萧敬腾",
                "林宥嘉", "李圣杰", "张信哲", "庾澄庆", "那英", "张惠妹", "田馥甄", "s.h.e", "she",
                "飞儿乐团", "南拳妈妈", "潘玮柏", "徐佳莹", "告五人", "王靖雯", "黄霄雲", "张碧晨",
                "刘若英", "梁咏琪", "陈绮贞", "戴佩妮", "金莎", "张含韵", "周笔畅", "李宇春", "郁可唯",
            ),
            tags = listOf("华语", "流行"),
        ),
        Weights(
            keywords = listOf(
                "陈奕迅", "张学友", "谭咏麟", "张国荣", "李克勤", "杨千嬅", "容祖儿", "twins", "卫兰",
                "古巨基", "张敬轩", "谢安琪", "郑秀文", "梅艳芳", "林子祥", "许冠杰", "beyond", "陈慧娴",
                "叶倩文", "王杰", "草蜢", "达明一派", "谢霆锋", "陈小春", "郑伊健", "薛凯琪", "泳儿",
                "张智霖", "许志安", "苏永康", "侧田", "方力申", "邓丽欣", "周柏豪", "吴雨霏", "王菀之",
            ),
            tags = listOf("粤语", "流行", "经典", "怀旧"),
        ),
        Weights(
            keywords = listOf("罗大佑", "李宗盛", "伍佰", "蔡琴", "邓丽君", "费玉清", "齐秦", "童安格", "张雨生", "赵传", "姜育恒", "潘越云", "陈淑桦", "苏芮", "甄妮", "徐小凤", "汪明荃", "凤飞飞", "龙飘飘", "韩宝仪", "高胜美", "孟庭苇", "周华健", "任贤齐", "黄品源", "小虎队", "郑智化"),
            tags = listOf("怀旧", "经典", "华语", "民谣"),
        ),
        Weights(
            keywords = listOf("赵雷", "朴树", "李健", "宋冬野", "马頔", "房东的猫", "陈粒", "花粥", "尧十三", "好妹妹", "鹿先森", "麻油叶", "老狼", "叶蓓", "水木年华", "大冰", "谢春花", "邵帅", "隔壁老樊", "沈以诚"),
            tags = listOf("民谣", "安静", "怀旧", "华语"),
        ),
        Weights(
            keywords = listOf("万能青年旅店", "草东没有派对", "痛仰", "新裤子", "刺猬", "后海大鲨鱼", "寸铁", "声音玩具", "回春丹", "五条人", "重塑雕像的权利", "盘尼西林", "木马", "海龟先生", "逃跑计划", "黑豹", "唐朝", "许巍", "汪峰", "五月天", "苏打绿", "linkin park", "林肯公园", "green day", "oasis", "radiohead", "queen", "皇后乐队", "ac/dc", "nirvana", "aerosmith", "guns n' roses", "bon jovi", "u2", "coldplay"),
            tags = listOf("摇滚", "怀旧", "经典"),
        ),
        Weights(
            keywords = listOf("gai", "周延", "宝石gem", "马思唯", "艾热", "派克特", "蛋堡", "热狗", "mc hotdog", "顽童", "法老", "幼稚园杀手", "满舒克", "tizzy t", "姜云升", "弹壳", "乃万", "万妮达", "vava", "capper", "asen", "沙一汀", "higher brothers", "eminem", "drake", "kanye", "kendrick", "travis scott", "cardi b", "nicki minaj", "21 savage", "future", "lil"),
            tags = listOf("说唱", "兴奋", "流行"),
        ),
        Weights(
            keywords = listOf("alan walker", "martin garrix", "avicii", "the chainsmokers", "marshmello", "david guetta", "zedd", "deadmau5", "illenium", "steve aoki", "calvin harris", "skrillex", "kygo", "diplo", "tiësto", "tiesto", "armin van buuren", "hardwell", "afrojack", "don diablo", "棉花糖", "烟鬼", "徐梦圆", "panta.q", "calvin", "zedd"),
            tags = listOf("电子", "舞曲", "兴奋"),
        ),
        Weights(
            keywords = listOf("银临", "河图", "音频怪物", "等什么君", "李玉刚", "hita", "双笙", "排骨教主", "慕寒", "不才", "少司命", "董真", "finale", "小曲儿", "奇然", "萧忆情", "伦桑", "王珮瑜", "霍尊", "张晓棠"),
            tags = listOf("古风", "华语", "安静"),
        ),
        Weights(
            keywords = listOf("久石让", "坂本龙一", "班得瑞", "雅尼", "神秘园", "恩雅", "林海", "石进", "李闰珉", "yiruma", "ludovico einaudi", "乔瓦尼", "理查德克莱德曼", "richard clayderman", "纯音乐", "钢琴"),
            tags = listOf("轻音乐", "钢琴", "安静", "放松"),
        ),
        Weights(
            keywords = listOf("taylor swift", "ed sheeran", "adele", "billie eilish", "maroon 5", "justin bieber", "ariana grande", "rihanna", "bruno mars", "the weeknd", "katy perry", "lady gaga", "one direction", "lana del rey", "imagine dragons", "selena gomez", "dua lipa", "charlie puth", "shawn mendes", "camila cabello", "avril lavigne", "britney spears", "beyoncé", "beyonce", "sia", "passenger", "owl city", "westlife", "backstreet boys", "blue", "the beatles", "michael jackson", "madonna", "elton john"),
            tags = listOf("欧美", "流行"),
        ),
        Weights(
            keywords = listOf("米津玄师", "yoasobi", "宇多田光", "椎名林檎", "あいみょん", "aimyon", "king gnu", "official髭男dism", "lisa", "fripside", "福山雅治", "仓木麻衣", "滨崎步", "安室奈美惠", "中岛美嘉", "绚香", "生物股长", "柚子", "radwimps", "spitz", "米仓千寻", "和田光司", "宫崎步", "kotoko", "川田麻美"),
            tags = listOf("日语", "流行"),
        ),
        Weights(
            keywords = listOf("blackpink", "bts", "twice", "seventeen", "newjeans", "ive", "aespa", "exo", "red velvet", "itzy", "le sserafim", "iu", "泰妍", "少女时代", "super junior", "stray kids", "txt", "tomboy", "g-idle", "gidle", "mamamoo", "bigbang", "shinee", "got7", "nct", "enhypen", "gfriend", "apink", "psy", "鸟叔"),
            tags = listOf("韩语", "流行", "舞曲"),
        ),
    )

    private data class Weights(val keywords: List<String>, val tags: List<String>)

    /** 时段先验：不管什么口味，这个时段听这些氛围都合理。 */
    private val TIME_TAGS: Map<String, Map<String, Double>> = mapOf(
        "清晨" to mapOf("清晨" to 1.0, "轻音乐" to 0.5, "清新" to 0.5, "放松" to 0.4, "快乐" to 0.3),
        "上午" to mapOf("学习" to 0.8, "工作" to 0.7, "流行" to 0.5, "轻音乐" to 0.35, "安静" to 0.25),
        "午后" to mapOf("放松" to 0.7, "午休" to 0.5, "轻音乐" to 0.45, "治愈" to 0.35, "华语" to 0.3),
        "下午" to mapOf("放松" to 0.6, "流行" to 0.55, "快乐" to 0.4, "华语" to 0.35),
        "傍晚" to mapOf("怀旧" to 0.7, "经典" to 0.5, "流行" to 0.45, "放松" to 0.3),
        "夜晚" to mapOf("夜晚" to 0.9, "治愈" to 0.45, "浪漫" to 0.35, "安静" to 0.3, "华语" to 0.3),
        "深夜" to mapOf("夜晚" to 1.0, "安静" to 0.5, "治愈" to 0.45, "孤独" to 0.3, "轻音乐" to 0.25),
    )

    /**
     * 把常听歌手翻译成带权风格标签（0..1，已对最高权重归一）。
     * 多个常听歌手命中时权重按播放偏好加权叠加。
     */
    fun affinity(profile: TasteProfile): Map<String, Double> {
        if (profile.coldStart || profile.topArtists.isEmpty()) return emptyMap()
        val topWeight = profile.topArtists.maxOf { it.weight }.coerceAtLeast(0.001)
        val scores = LinkedHashMap<String, Double>()
        profile.topArtists.forEach { taste ->
            val name = taste.name.lowercase()
            val preference = (taste.weight / topWeight).coerceIn(0.15, 1.0) *
                (0.55 + 0.45 * taste.completionRate)
            RULES.forEach { rule ->
                if (rule.keywords.any { key -> name == key || name.contains(key) || key.contains(name) && name.length >= 2 }) {
                    rule.tags.forEachIndexed { index, tag ->
                        if (tag !in RecommendPrompts.TAGS) return@forEachIndexed
                        val importance = if (index == 0) 1.0 else if (index <= 2) 0.75 else 0.45
                        scores[tag] = (scores[tag] ?: 0.0) + preference * importance
                    }
                }
            }
        }
        if (scores.isEmpty()) return emptyMap()
        val max = scores.values.maxOrNull()?.coerceAtLeast(1e-6) ?: return emptyMap()
        return scores.entries
            .sortedByDescending { it.value }
            .associateTo(LinkedHashMap()) { it.key to (it.value / max).coerceIn(0.0, 1.0) }
    }

    /** 仅用于给提示词补充上下文：取最靠前的几个风格词。 */
    fun hintTags(profile: TasteProfile, limit: Int = 6): List<String> = affinity(profile).keys.take(limit).toList()

    fun timePrior(timeSlot: String): Map<String, Double> = TIME_TAGS[timeSlot].orEmpty()
        .filterKeys { it in RecommendPrompts.TAGS }
}
