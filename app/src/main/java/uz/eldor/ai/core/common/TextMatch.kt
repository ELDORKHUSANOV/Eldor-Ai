package uz.eldor.ai.core.common

/** Ism va nomlarni noaniq (fuzzy) moslashtirish: o'zbek qo'shimchalari va apostrof variantlarini hisobga oladi. */
object TextMatch {
    private val APOSTROPHES = Regex("[\\u2018\\u2019\\u02BB\\u02BC`'´]")
    private val SUFFIXES = listOf("larni", "lardan", "larga", "ning", "dagi", "ni", "ga", "ka", "qa", "da", "dan", "ni")

    fun normalize(value: String): String =
        value.lowercase()
            .replace(APOSTROPHES, "")
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** O'zbekcha kelishik qo'shimchasini olib tashlaydi ("telegramni" -> "telegram"). */
    fun stripSuffix(word: String): String {
        val w = normalize(word)
        for (s in SUFFIXES) {
            if (w.length > s.length + 2 && w.endsWith(s)) return w.dropLast(s.length)
        }
        return w
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    fun similarity(a: String, b: String): Double {
        val max = maxOf(a.length, b.length)
        return if (max == 0) 1.0 else 1.0 - levenshtein(a, b).toDouble() / max
    }

    /** 0..100 ball: to'liq moslik eng yuqori. */
    fun score(query: String, candidate: String): Int {
        val q = normalize(query)
        val q2 = stripSuffix(query)
        val c = normalize(candidate)
        if (q.isEmpty() || c.isEmpty()) return 0
        return when {
            c == q || c == q2 -> 100
            c.startsWith(q2) || (c.length >= 3 && q2.startsWith(c)) -> 85
            c.split(' ').any { it == q2 } -> 80
            c.contains(q2) -> 70
            else -> {
                val sim = maxOf(similarity(q2, c), c.split(' ').maxOf { similarity(q2, it) })
                if (sim >= 0.75) (sim * 65).toInt() else 0
            }
        }
    }

    fun <T> best(query: String, items: List<T>, label: (T) -> String): T? =
        items.map { it to score(query, label(it)) }
            .filter { it.second >= 48 }
            .maxByOrNull { it.second }?.first
}
