package com.yanivmalka.nightlight.family

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The single source of truth for the family layer. Observable from Compose. */
object FamilyStore {
    private var prefs: SharedPreferences? = null
    var family by mutableStateOf(Family())
        private set

    /** the parent unlocked the panel with the code (until the menu closes) */
    var parentUnlocked by mutableStateOf(false)

    var sync: RemoteSync = LocalOnlySync
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("family", Context.MODE_PRIVATE)
        prefs = p
        family = runCatching { familyFromJson(JSONObject(p.getString("family", "{}") ?: "{}")) }.getOrDefault(Family())
        KidActivity.init(context)
        sync.start(this::applyRemote)
    }

    fun update(change: (Family) -> Family) {
        val f = change(family)
        family = f
        prefs?.edit()?.putString("family", f.toJson().toString())?.apply()
        sync.push(f)
    }

    fun updateChild(id: String, change: (ChildProfile) -> ChildProfile) = update { f ->
        f.copy(children = f.children.map { if (it.id == id) change(it) else it })
    }

    /** a change that arrived from another parent's phone */
    private fun applyRemote(f: Family) {
        family = f
        prefs?.edit()?.putString("family", f.toJson().toString())?.apply()
    }

    fun setPin(pin: String) = update { it.copy(pinHash = hash(pin)) }
    fun checkPin(pin: String): Boolean = family.pinHash.isNotEmpty() && family.pinHash == hash(pin)

    private fun hash(pin: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(("night-light|$pin").toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }
}

/** What the child does, per child per day — the feedback the parent sees. */
object KidActivity {
    enum class Kind(val label: String, val emoji: String) {
        BUBBLES("בועות", "🫧"),
        LIGHTS("הדלקה וכיבוי", "💡"),
        DRAWING("ציור", "✏️"),
        CREATURES("חיות וצורות", "🐋"),
        MOVING("הזזה ודחיפה", "👆"),
        STARS("כוכבים", "⭐"),
    }

    private var prefs: SharedPreferences? = null
    private val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private var pendingSeconds = 0f
    private var pendingMode = ""

    fun init(context: Context) {
        prefs = context.getSharedPreferences("activity", Context.MODE_PRIVATE)
    }

    private fun key(childId: String, d: Date = Date()) = "$childId|${day.format(d)}"

    private fun load(childId: String, d: Date = Date()): JSONObject =
        runCatching { JSONObject(prefs?.getString(key(childId, d), "{}") ?: "{}") }.getOrDefault(JSONObject())

    private fun save(childId: String, o: JSONObject) {
        prefs?.edit()?.putString(key(childId), o.toString())?.apply()
    }

    fun count(kind: Kind) {
        val c = FamilyStore.family.activeChild ?: return
        if (!c.featureOn(ActivityFeature)) return
        val o = load(c.id)
        o.put(kind.name, o.optInt(kind.name) + 1)
        save(c.id, o)
    }

    /** called every frame; written to disk about every 10 seconds */
    fun tick(dt: Float, mode: String) {
        val c = FamilyStore.family.activeChild ?: return
        if (mode != pendingMode && pendingSeconds > 0f) flush(c.id)
        pendingMode = mode
        pendingSeconds += dt
        if (pendingSeconds >= 10f) flush(c.id)
    }

    private fun flush(childId: String) {
        if (pendingMode.isEmpty()) return
        val o = load(childId)
        val k = "sec_$pendingMode"
        o.put(k, o.optDouble(k, 0.0) + pendingSeconds)
        o.put("sec_total", o.optDouble("sec_total", 0.0) + pendingSeconds)
        save(childId, o)
        pendingSeconds = 0f
    }

    fun secondsToday(childId: String): Int = (load(childId).optDouble("sec_total", 0.0) + pendingSeconds).toInt()

    /** sums of the last [days] days: counts per kind and seconds per mode */
    fun summary(childId: String, days: Int): Pair<Map<Kind, Int>, Map<String, Int>> {
        val counts = HashMap<Kind, Int>()
        val secs = HashMap<String, Int>()
        val now = System.currentTimeMillis()
        for (i in 0 until days) {
            val o = load(childId, Date(now - i * 86_400_000L))
            Kind.values().forEach { k -> counts[k] = (counts[k] ?: 0) + o.optInt(k.name) }
            o.keys().forEach { k ->
                if (k.startsWith("sec_") && k != "sec_total") {
                    val m = k.removePrefix("sec_")
                    secs[m] = (secs[m] ?: 0) + o.optDouble(k, 0.0).toInt()
                }
            }
        }
        return counts to secs
    }
}
