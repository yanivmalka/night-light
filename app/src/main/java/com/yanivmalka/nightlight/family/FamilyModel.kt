package com.yanivmalka.nightlight.family

import com.yanivmalka.nightlight.Mode
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

/**
 * The family layer: one family with an owner, more parents with permissions,
 * and children. Every child has their own control panel (what they see, for how long,
 * words, features). Stored locally as JSON; [RemoteSync] can mirror it to a server.
 */

enum class ParentRole(val label: String) {
    OWNER("בעלים"),
    PARENT("הורה — שליטה מלאה"),
    VIEWER("צפייה במשוב בלבד"),
}

data class ParentAccount(
    val email: String,
    val name: String = "",
    val role: ParentRole = ParentRole.PARENT,
)

/** How family photos are projected into the child's dream world. */
enum class ProjectionStyle(val label: String) {
    BUBBLE("בתוך בועה"),
    CLOUD("על ענן"),
    MOON("בתוך הירח"),
}

/** Kinds of gentle "challenges" — they are SHOWN with the answer, never asked. */
enum class ChallengeKind(val label: String, val minAgeMonths: Int) {
    OBJECTS("חפצים מוכרים", 0),
    NUMBERS("מספרים", 24),
    LETTERS_HE("אותיות א-ב", 30),
    LETTERS_EN("ABC", 40),
    MATH("תרגילים עם התשובה", 44),
    WORDS("מילים לקריאה", 54),
}

data class ChildProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    /** an emoji the child identifies with */
    val avatar: String = "🦁",
    /** 0 = unknown */
    val birthYear: Int = 0,
    /** 1..12, 0 = only year / unknown */
    val birthMonth: Int = 0,
    /** used when there is no birth year */
    val ageYears: Int = 4,
    /** optional: a child that already has a Google account (e.g. Family Link) */
    val googleEmail: String = "",
    val mode: Mode = Mode.LAVA,
    val words: List<String> = emptyList(),
    /** 0 = no limit */
    val dailyMinutes: Int = 0,
    val features: Map<String, Boolean> = emptyMap(),
    val challenges: Set<ChallengeKind> = emptySet(),
    /** letters the parent chose to show; empty = by age */
    val hebrewLetters: Set<String> = emptySet(),
    val englishLetters: Set<String> = emptySet(),
    /** things the child loves — they become the rewards for catching a star */
    val favorites: List<String> = listOf("🦄", "🚒", "🧸"),
    /** how many stars can appear tonight (parent's bonus) */
    val starsPerNight: Int = 3,
    val starsCaught: Int = 0,
    /** photo file names inside filesDir/photos, in the parent's order */
    val photos: List<String> = emptyList(),
    val projection: ProjectionStyle = ProjectionStyle.BUBBLE,
    /** melody id, "" = improvised */
    val melody: String = "",
) {
    fun ageMonths(now: Calendar = Calendar.getInstance()): Int {
        if (birthYear <= 0) return ageYears * 12 + 6
        val m = if (birthMonth in 1..12) birthMonth else 7
        val months = (now.get(Calendar.YEAR) - birthYear) * 12 + (now.get(Calendar.MONTH) + 1 - m)
        return months.coerceIn(0, 12 * 12)
    }

    fun ageLabel(): String {
        val m = ageMonths()
        val y = m / 12
        val r = m % 12
        return if (r >= 6) "בן/בת $y וחצי" else "בן/בת $y"
    }

    fun featureOn(f: KidFeature): Boolean = features[f.id] ?: f.defaultOn
}

data class Family(
    val ownerEmail: String = "",
    val parents: List<ParentAccount> = emptyList(),
    val children: List<ChildProfile> = emptyList(),
    val activeChildId: String = "",
    /** salted hash of the 4-digit parent code, "" = no code yet */
    val pinHash: String = "",
    /** lock the child inside the app (Android screen pinning) */
    val exitLock: Boolean = false,
    /** paid plan: no ads on the parent screens + premium features */
    val premium: Boolean = false,
) {
    val isSetUp get() = pinHash.isNotEmpty()
    val activeChild get() = children.firstOrNull { it.id == activeChildId }
}

// ---------------------------------------------------------------- JSON

internal fun Family.toJson(): JSONObject = JSONObject().apply {
    put("v", 1)
    put("ownerEmail", ownerEmail)
    put("parents", JSONArray().also { a ->
        parents.forEach { p -> a.put(JSONObject().put("email", p.email).put("name", p.name).put("role", p.role.name)) }
    })
    put("children", JSONArray().also { a -> children.forEach { a.put(it.toJson()) } })
    put("activeChildId", activeChildId)
    put("pinHash", pinHash)
    put("exitLock", exitLock)
    put("premium", premium)
}

internal fun familyFromJson(o: JSONObject): Family {
    val parents = ArrayList<ParentAccount>()
    o.optJSONArray("parents")?.let { a ->
        for (i in 0 until a.length()) {
            val p = a.optJSONObject(i) ?: continue
            parents += ParentAccount(
                email = p.optString("email"),
                name = p.optString("name"),
                role = enumOr(p.optString("role"), ParentRole.PARENT),
            )
        }
    }
    val kids = ArrayList<ChildProfile>()
    o.optJSONArray("children")?.let { a ->
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { kids += childFromJson(it) }
    }
    return Family(
        ownerEmail = o.optString("ownerEmail"),
        parents = parents,
        children = kids,
        activeChildId = o.optString("activeChildId"),
        pinHash = o.optString("pinHash"),
        exitLock = o.optBoolean("exitLock", false),
        premium = o.optBoolean("premium", false),
    )
}

private fun ChildProfile.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("avatar", avatar)
    put("birthYear", birthYear)
    put("birthMonth", birthMonth)
    put("ageYears", ageYears)
    put("googleEmail", googleEmail)
    put("mode", mode.name)
    put("words", JSONArray(words))
    put("dailyMinutes", dailyMinutes)
    put("features", JSONObject().also { f -> features.forEach { (k, v) -> f.put(k, v) } })
    put("challenges", JSONArray(challenges.map { it.name }))
    put("hebrewLetters", JSONArray(hebrewLetters.toList()))
    put("englishLetters", JSONArray(englishLetters.toList()))
    put("favorites", JSONArray(favorites))
    put("starsPerNight", starsPerNight)
    put("starsCaught", starsCaught)
    put("photos", JSONArray(photos))
    put("projection", projection.name)
    put("melody", melody)
}

private fun childFromJson(o: JSONObject): ChildProfile {
    val feats = HashMap<String, Boolean>()
    o.optJSONObject("features")?.let { f -> f.keys().forEach { k -> feats[k] = f.optBoolean(k) } }
    val ch = strings(o.optJSONArray("challenges")).mapNotNull { n -> ChallengeKind.values().firstOrNull { it.name == n } }.toSet()
    return ChildProfile(
        id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
        name = o.optString("name"),
        avatar = o.optString("avatar", "🦁"),
        birthYear = o.optInt("birthYear", 0),
        birthMonth = o.optInt("birthMonth", 0),
        ageYears = o.optInt("ageYears", 4),
        googleEmail = o.optString("googleEmail"),
        mode = enumOr(o.optString("mode"), Mode.LAVA),
        words = strings(o.optJSONArray("words")),
        dailyMinutes = o.optInt("dailyMinutes", 0),
        features = feats,
        challenges = ch,
        hebrewLetters = strings(o.optJSONArray("hebrewLetters")).toSet(),
        englishLetters = strings(o.optJSONArray("englishLetters")).toSet(),
        favorites = strings(o.optJSONArray("favorites")),
        starsPerNight = o.optInt("starsPerNight", 3),
        starsCaught = o.optInt("starsCaught", 0),
        photos = strings(o.optJSONArray("photos")),
        projection = enumOr(o.optString("projection"), ProjectionStyle.BUBBLE),
        melody = o.optString("melody"),
    )
}

private fun strings(a: JSONArray?): List<String> {
    if (a == null) return emptyList()
    val out = ArrayList<String>()
    for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotEmpty() }?.let { out += it }
    return out
}

private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: fallback
