package com.yanivmalka.nightlight.family

import kotlin.random.Random

/**
 * One thing floating in the dream world: big [text], a small [caption] (may be empty).
 * An exercise has [answer]: it first shows "1 + 2 = ?", and the answer appears when the
 * child touches it (or by itself after a few seconds).
 */
data class ChallengeItem(val text: String, val caption: String = "", val answer: String? = null)

/** Letters, numbers, words and exercises shown gently in the dream world — no tests. */
object ChallengeContent {
    val hebrewLetters = "אבגדהוזחטיכלמנסעפצקרשת".map { it.toString() }
    val englishLetters = ('A'..'Z').map { it.toString() }

    /** keeps a math line left-to-right inside the Hebrew screen: "1 + 1 = 2", result right of "=" */
    fun ltr(s: String) = "\u2066$s\u2069"
    private val words = listOf(
        "אמא", "אבא", "בית", "שמש", "ירח", "כוכב", "לילה", "טוב", "ים", "גן",
        "דג", "חלב", "כדור", "פרח", "עץ", "שלום",
    )

    /** Kinds that can be chosen (the old "objects" with emoji pictures were taken out). */
    val kinds = ChallengeKind.values().filter { it != ChallengeKind.OBJECTS }

    /** Default kinds for a new child, by age. */
    fun defaultsFor(ageMonths: Int): Set<ChallengeKind> =
        kinds.filter { ageMonths >= it.minAgeMonths }.toSet()

    /** The next item, or null when nothing fits this child. */
    fun next(child: ChildProfile, rnd: Random = Random): ChallengeItem? {
        val age = child.ageMonths()
        val chosen = child.challenges.filter { it != ChallengeKind.OBJECTS }
        val list = chosen.ifEmpty { defaultsFor(age).toList() }
        if (list.isEmpty()) return null
        return when (list.random(rnd)) {
            ChallengeKind.NUMBERS -> {
                val max = if (age < 36) 5 else if (age < 54) 10 else 20
                ChallengeItem(rnd.nextInt(1, max + 1).toString())
            }
            ChallengeKind.LETTERS_HE -> {
                val pick = hebrewLetters.filter { it in child.hebrewLetters }
                val pool = pick.ifEmpty { if (age < 42) hebrewLetters.take(6) else hebrewLetters }
                ChallengeItem(pool.random(rnd))
            }
            ChallengeKind.LETTERS_EN -> {
                val pick = englishLetters.filter { it in child.englishLetters }
                val pool = pick.ifEmpty { if (age < 48) englishLetters.take(6) else englishLetters }
                pool.random(rnd).let { ChallengeItem(it, it.lowercase()) }
            }
            ChallengeKind.MATH -> {
                val top = if (age < 54) 5 else 10
                val a = rnd.nextInt(1, top)
                val b = rnd.nextInt(1, top - a + 1)
                if (age >= 60 && rnd.nextBoolean()) ChallengeItem(ltr("${a + b} − $b = ?"), answer = ltr("${a + b} − $b = $a"))
                else ChallengeItem(ltr("$a + $b = ?"), answer = ltr("$a + $b = ${a + b}"))
            }
            ChallengeKind.WORDS -> ChallengeItem(words.random(rnd))
            ChallengeKind.OBJECTS -> null
        }
    }
}
