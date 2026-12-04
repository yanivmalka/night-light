package com.yanivmalka.nightlight.family

/**
 * Remote control between the parent's phone and the child's device.
 *
 * Design: the family document (settings of every child) lives on a server, keyed by the
 * family owner's Google account. Every parent with permission edits it from their phone;
 * the child's device listens and applies changes immediately. Commands that are not
 * settings (unlock the exit lock, cast a photo now) go through a small command queue.
 *
 * The planned backend is Firebase (Google sign-in + Firestore). It needs a Firebase
 * project and a google-services.json from the owner's Google account, so until that is
 * connected the app runs with [LocalOnlySync]: everything works on the device itself.
 */
interface RemoteSync {
    /** human-readable status for the parent panel */
    val status: String
    val connected: Boolean

    fun start(onRemoteFamily: (Family) -> Unit)
    fun push(family: Family)
    fun sendCommand(command: RemoteCommand)
}

sealed class RemoteCommand {
    object UnlockExit : RemoteCommand()
    object LockExit : RemoteCommand()
    data class SwitchChild(val childId: String) : RemoteCommand()
    data class ShowPhoto(val childId: String, val photo: String) : RemoteCommand()
}

object LocalOnlySync : RemoteSync {
    override val status = "שליטה מרחוק עדיין לא מחוברת — כרגע ההגדרות נשמרות במכשיר הזה בלבד"
    override val connected = false
    override fun start(onRemoteFamily: (Family) -> Unit) {}
    override fun push(family: Family) {}
    override fun sendCommand(command: RemoteCommand) {}
}

/**
 * Money: no ads ever on the child's screen. The parent screens have a reserved ad slot,
 * and a paid plan removes it. Placeholders until a real ad network / Google Play Billing
 * is connected.
 */
object Monetization {
    data class Plan(val id: String, val title: String, val description: String)

    val plans = listOf(
        Plan("free", "חינם", "מנורה מלאה, ילד אחד, פרסומות במסך ההורים בלבד"),
        Plan("premium", "פרימיום — מנוי", "בלי פרסומות, ילדים והורים ללא הגבלה, משוב מפורט, הקרנת תמונות"),
        Plan("packs", "חבילות תוכן", "חבילות נושא חד-פעמיות: חיות, צבעים, ניגונים נוספים"),
        Plan("lifetime", "רכישה חד-פעמית", "כל הפרימיום לתמיד, בלי מנוי"),
    )

    fun showAds(family: Family) = !family.premium
}
