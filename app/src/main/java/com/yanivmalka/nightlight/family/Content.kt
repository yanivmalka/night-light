package com.yanivmalka.nightlight.family

import kotlin.random.Random

/** Things shown gently in the dream world, always with the answer — no questions, no tests. */
object ChallengeContent {
    private val objects = listOf(
        "👕" to "חולצה", "👖" to "מכנסיים", "👟" to "נעל", "🧦" to "גרב", "🧢" to "כובע",
        "🍎" to "תפוח", "🍌" to "בננה", "🐶" to "כלב", "🐱" to "חתול", "🐟" to "דג",
        "🚗" to "מכונית", "⚽" to "כדור", "🌙" to "ירח", "⭐" to "כוכב", "🏠" to "בית",
        "🧸" to "דובי", "🥛" to "כוס חלב", "🛏" to "מיטה",
    )
    val hebrewLetters = "אבגדהוזחטיכלמנסעפצקרשת".map { it.toString() }
    val englishLetters = ('A'..'Z').map { it.toString() }

    /** keeps a math line left-to-right inside the Hebrew screen: "1 + 1 = 2", result right of "=" */
    private fun ltr(s: String) = "\u2066$s\u2069"
    private val words = listOf(
        "אמא", "אבא", "בית", "שמש", "ירח", "כוכב", "לילה", "טוב", "ים", "גן",
        "דג", "חלב", "כדור", "פרח", "עץ", "שלום",
    )

    /** Default kinds for a new child, by age. */
    fun defaultsFor(ageMonths: Int): Set<ChallengeKind> =
        ChallengeKind.values().filter { ageMonths >= it.minAgeMonths }.toSet()

    /** One item: big text + a small caption (may be empty). */
    fun next(child: ChildProfile, rnd: Random = Random): Pair<String, String> {
        val age = child.ageMonths()
        val kinds = child.challenges.ifEmpty { defaultsFor(age) }.toList()
        if (kinds.isEmpty()) return objects.random(rnd).let { it.first to it.second }
        return when (kinds.random(rnd)) {
            ChallengeKind.OBJECTS -> objects.random(rnd).let { it.first to it.second }
            ChallengeKind.NUMBERS -> {
                val max = if (age < 36) 5 else if (age < 54) 10 else 20
                val n = rnd.nextInt(1, max + 1)
                n.toString() to "⭐".repeat(minOf(n, 10))
            }
            ChallengeKind.LETTERS_HE -> {
                val chosen = hebrewLetters.filter { it in child.hebrewLetters }
                val pool = chosen.ifEmpty { if (age < 42) hebrewLetters.take(6) else hebrewLetters }
                pool.random(rnd) to ""
            }
            ChallengeKind.LETTERS_EN -> {
                val chosen = englishLetters.filter { it in child.englishLetters }
                val pool = chosen.ifEmpty { if (age < 48) englishLetters.take(6) else englishLetters }
                pool.random(rnd).let { it to it.lowercase() }
            }
            ChallengeKind.MATH -> {
                val top = if (age < 54) 5 else 10
                val a = rnd.nextInt(1, top)
                val b = rnd.nextInt(1, top - a + 1)
                if (age >= 60 && rnd.nextBoolean()) ltr("${a + b} − $b = $a") to ""
                else ltr("$a + $b = ${a + b}") to ""
            }
            ChallengeKind.WORDS -> words.random(rnd) to ""
        }
    }
}

/**
 * Melodies stored as notes (not recordings) and played by the app's own synthesizer —
 * so there are no copyright issues with performances. Only traditional / public-domain tunes.
 * Format: pairs of (MIDI note, length in eighth notes); note 0 = rest.
 */
object Melodies {
    data class Melody(val id: String, val title: String, val notes: IntArray)

    private const val C = 60; private const val D = 62; private const val E = 64; private const val F = 65
    private const val G = 67; private const val A = 69; private const val G3 = 55

    val all = listOf(
        Melody(
            "twinkle", "כוכב קטן (Twinkle)", intArrayOf(
                C, 2, C, 2, G, 2, G, 2, A, 2, A, 2, G, 4,
                F, 2, F, 2, E, 2, E, 2, D, 2, D, 2, C, 4,
                G, 2, G, 2, F, 2, F, 2, E, 2, E, 2, D, 4,
                G, 2, G, 2, F, 2, F, 2, E, 2, E, 2, D, 4,
                C, 2, C, 2, G, 2, G, 2, A, 2, A, 2, G, 4,
                F, 2, F, 2, E, 2, E, 2, D, 2, D, 2, C, 4, 0, 4,
            )
        ),
        Melody(
            "yonatan", "יונתן הקטן", intArrayOf(
                G, 2, E, 2, E, 4, F, 2, D, 2, D, 4, C, 2, D, 2, E, 2, F, 2, G, 2, G, 2, G, 4,
                G, 2, E, 2, E, 4, F, 2, D, 2, D, 4, C, 2, E, 2, G, 2, G, 2, C, 8,
                D, 2, D, 2, D, 2, D, 2, D, 2, E, 2, F, 4, E, 2, E, 2, E, 2, E, 2, E, 2, F, 2, G, 4,
                G, 2, E, 2, E, 4, F, 2, D, 2, D, 4, C, 2, E, 2, G, 2, G, 2, C, 8, 0, 4,
            )
        ),
        Melody(
            "jacques", "אחינו יעקב (Frère Jacques)", intArrayOf(
                C, 2, D, 2, E, 2, C, 2, C, 2, D, 2, E, 2, C, 2,
                E, 2, F, 2, G, 4, E, 2, F, 2, G, 4,
                G, 1, A, 1, G, 1, F, 1, E, 2, C, 2, G, 1, A, 1, G, 1, F, 1, E, 2, C, 2,
                C, 2, G3, 2, C, 4, C, 2, G3, 2, C, 4, 0, 4,
            )
        ),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
}
