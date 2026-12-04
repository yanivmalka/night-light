package com.yanivmalka.nightlight.family

/**
 * Modular features ("skills"). Each feature is self-contained: an id, a title, its own
 * default, and it reads its own settings from the child profile. A feature can be added
 * to this list, switched on or off per child, and the rest of the app does not change.
 *
 * To add a feature: add an object here, add it to [Features.all], and check
 * `child.featureOn(MyFeature)` where it runs.
 */
sealed class KidFeature(
    val id: String,
    val title: String,
    val description: String,
    val defaultOn: Boolean,
    /** shown in the parent panel as part of the paid plan (placeholder for now) */
    val premium: Boolean = false,
)

object ChallengesFeature : KidFeature(
    "challenges", "✨ אותיות, מספרים וחפצים",
    "מוצגים בעדינות בתוך העולם, תמיד עם התשובה — לחזק את מה שהילד כבר יודע.",
    defaultOn = true,
)

object ProjectionFeature : KidFeature(
    "projection", "🖼 תמונות משפחתיות בעולם הדמיון",
    "תמונות שבחרתם מוקרנות בעדינות בתוך בועה, ענן או ירח.",
    defaultOn = true,
)

object StarsFeature : KidFeature(
    "stars", "⭐ כוכבים לתפוס",
    "לפני השינה בלבד: כוכב עובר מדי פעם, ומי שתופס אותו מקבל משהו שהוא אוהב.",
    defaultOn = true,
)

object MelodyFeature : KidFeature(
    "melody", "🎼 ניגונים ושירי ילדים",
    "מנגינות מוכרות שהאפליקציה מנגנת בעצמה מתווים, בצלילים עדינים.",
    defaultOn = true,
)

object ActivityFeature : KidFeature(
    "activity", "📊 משוב להורים",
    "כמה זמן ובמה הילד משחק: בועות, הדלקה וכיבוי, ציור, חיות.",
    defaultOn = true,
)

object Features {
    val all: List<KidFeature> = listOf(ChallengesFeature, ProjectionFeature, StarsFeature, MelodyFeature, ActivityFeature)
}
