package com.yanivmalka.nightlight.family

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yanivmalka.nightlight.Mode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

private val Gold = Color(0xFFFFC46B)
private val Dim = Color(0x99FFFFFF)

// ------------------------------------------------------------------ parent code pad

/** Full-screen code pad. The child sees only round dots; the parent types 4 digits. */
@Composable
fun PinPad(title: String, check: (String) -> Boolean, onSuccess: () -> Unit, onCancel: () -> Unit) {
    // its own window: takes all touches and focus, so nothing behind it reacts
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // a keypad is always 1-2-3 from left to right, also in Hebrew
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            PinPadContent(title, check, onSuccess, onCancel)
        }
    }
}

@Composable
private fun PinPadContent(title: String, check: (String) -> Boolean, onSuccess: () -> Unit, onCancel: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    LaunchedEffect(wrong) {
        if (wrong) {
            delay(700)
            wrong = false
            code = ""
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF20A0A12))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (wrong) Color(0xFFFF6B6B) else if (i < code.length) Gold else Color(0x33FFFFFF))
                    )
                }
            }
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("✕", "0", "⌫"))
            rows.forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                    r.forEach { k ->
                        Box(
                            Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color(0x22FFFFFF))
                                .clickable {
                                    when (k) {
                                        "✕" -> onCancel()
                                        "⌫" -> code = code.dropLast(1)
                                        else -> if (code.length < 4) {
                                            code += k
                                            if (code.length == 4) {
                                                if (check(code)) onSuccess() else wrong = true
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) { Text(k, color = Color.White, fontSize = 26.sp) }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ parent panel

/**
 * The parent's control panel: family, children, what each child sees and for how long,
 * features, photos, melodies, feedback, exit lock and plans.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParentPanel(onClose: () -> Unit, setExitLock: (Boolean) -> Unit) {
    val fam = FamilyStore.family
    var selectedId by remember { mutableStateOf(fam.activeChildId.ifEmpty { fam.children.firstOrNull()?.id ?: "" }) }
    val selected = fam.children.firstOrNull { it.id == selectedId }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E16))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("👨‍👩‍👧 אזור הורים", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Pill("סגור", true) { onClose() }
        }
        Note(FamilyStore.sync.status)

        if (Monetization.showAds(fam)) AdSlot()

        if (!fam.isSetUp) {
            SetupFamily()
            return@Column
        }

        // -------- children
        Title("ילדים")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fam.children.forEach { c ->
                Pill("${c.avatar} ${c.name.ifEmpty { "ללא שם" }}" + if (c.id == fam.activeChildId) " ●" else "", c.id == selectedId) {
                    selectedId = c.id
                }
            }
            Pill("+ ילד/ה", false) {
                val age = 4
                val child = ChildProfile(ageYears = age, challenges = ChallengeContent.defaultsFor(age * 12 + 6))
                FamilyStore.update { f ->
                    f.copy(children = f.children + child, activeChildId = f.activeChildId.ifEmpty { child.id })
                }
                selectedId = child.id
            }
        }
        Note("● = הילד שמשתמש עכשיו במכשיר הזה")

        if (selected != null) ChildEditor(selected, isActive = selected.id == fam.activeChildId) {
            if (fam.activeChildId == selected.id) {
                FamilyStore.update { f -> f.copy(activeChildId = "") }
            }
        }

        // -------- lock
        Title("נעילת יציאה")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(if (fam.exitLock) "🔒 נעילה: פועלת" else "🔓 נעילה: כבויה", fam.exitLock) {
                val on = !fam.exitLock
                FamilyStore.update { it.copy(exitLock = on) }
                setExitLock(on)
            }
        }
        Note("כשהנעילה פועלת הילד לא יכול לצאת מהאפליקציה (למשל לוואטסאפ). אנדרואיד יבקש אישור בפעם הראשונה. שחרור: קוד הורים בתפריט ☰, ובהמשך גם מרחוק מהטלפון של ההורה.")

        // -------- parents
        Title("הורים בחשבון המשפחתי")
        ParentsEditor(fam)

        // -------- code
        Title("קוד הורים")
        var changing by remember { mutableStateOf(false) }
        Pill("שינוי קוד", false) { changing = true }
        if (changing) {
            NewPin { pin ->
                FamilyStore.setPin(pin)
                changing = false
            }
        }

        // -------- plans
        Title("תוכניות")
        Monetization.plans.forEach { p ->
            Column(
                Modifier
                    .padding(bottom = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x14FFFFFF))
                    .padding(12.dp)
            ) {
                Text(p.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(p.description, color = Dim, fontSize = 12.sp)
            }
        }
        Note("הרכישה עוד לא מחוברת לחנות. כל רכישה תהיה תמיד כאן, אצל ההורה — אף פעם לא במסך של הילד.")
        Pill(if (fam.premium) "🧪 בדיקה: פרימיום פעיל" else "🧪 בדיקה: הדמיית פרימיום", fam.premium) {
            FamilyStore.update { it.copy(premium = !it.premium) }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun SetupFamily() {
    var email by remember { mutableStateOf(FamilyStore.family.ownerEmail) }
    Title("הקמת חשבון משפחתי")
    Note("החשבון המשפחתי מחובר לחשבון הגוגל של ההורה הבעלים. אפשר להוסיף אחר כך הורים נוספים. לילד לא צריך חשבון גוגל.")
    Field("כתובת הגוגל של ההורה הבעלים", email, KeyboardType.Email) { email = it }
    Note("התחברות אמיתית עם גוגל תופעל יחד עם השליטה מרחוק. בינתיים הכתובת נשמרת כזיהוי.")
    Title("בחרו קוד הורים (4 ספרות)")
    NewPin { pin ->
        FamilyStore.update { it.copy(ownerEmail = email.trim()) }
        FamilyStore.setPin(pin)
        FamilyStore.parentUnlocked = true
    }
}

/** two fields: code + repeat */
@Composable
private fun NewPin(onSet: (String) -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    Field("קוד חדש", a, KeyboardType.NumberPassword) { a = it.filter(Char::isDigit).take(4) }
    Field("שוב, לאימות", b, KeyboardType.NumberPassword) { b = it.filter(Char::isDigit).take(4) }
    val ok = a.length == 4 && a == b
    if (b.length == 4 && a != b) Note("הקודים לא זהים")
    Pill("שמירת קוד", ok) { if (ok) onSet(a) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParentsEditor(fam: Family) {
    Text("👑 ${fam.ownerEmail.ifEmpty { "בעלים" }} — ${ParentRole.OWNER.label}", color = Color.White, fontSize = 14.sp)
    fam.parents.forEach { p ->
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${p.email} — ${p.role.label}", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Pill("✕", false) { FamilyStore.update { f -> f.copy(parents = f.parents.filter { it.email != p.email }) } }
        }
    }
    var email by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(ParentRole.PARENT) }
    Field("הוספת הורה (כתובת גוגל)", email, KeyboardType.Email) { email = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        Pill(ParentRole.PARENT.label, role == ParentRole.PARENT) { role = ParentRole.PARENT }
        Pill(ParentRole.VIEWER.label, role == ParentRole.VIEWER) { role = ParentRole.VIEWER }
    }
    Row(Modifier.padding(top = 6.dp)) {
        Pill("+ הוסף הורה", email.contains('@')) {
            val e = email.trim()
            if (e.contains('@')) {
                FamilyStore.update { f -> f.copy(parents = f.parents.filter { it.email != e } + ParentAccount(e, role = role)) }
                email = ""
            }
        }
    }
    Note("כך אמא יכולה לנהל מהטלפון שלה גם את המכשיר שאבא נתן לילד. ההרשאה תיכנס לתוקף כשהשליטה מרחוק תחובר.")
}

private val avatars = listOf("🦁", "🐻", "🐰", "🦄", "🐼", "🐯", "🐸", "🐳", "🦊", "🐧", "🚀", "🚒", "🌈", "⭐", "🧸", "🦋")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChildEditor(c: ChildProfile, isActive: Boolean, onDeleteActive: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun edit(change: (ChildProfile) -> ChildProfile) = FamilyStore.updateChild(c.id, change)

    Column(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x10FFFFFF))
            .border(1.dp, Color(0x22FFC46B), RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.avatar, fontSize = 40.sp)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(c.name.ifEmpty { "ילד/ה חדש/ה" }, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(c.ageLabel() + " · ⭐ ${c.starsCaught} כוכבים", color = Dim, fontSize = 13.sp)
            }
        }
        if (!isActive) {
            Row(Modifier.padding(top = 8.dp)) {
                Pill("▶ הפעל במכשיר הזה", false) { FamilyStore.update { it.copy(activeChildId = c.id) } }
            }
        }

        Field("שם", c.name, KeyboardType.Text) { v -> edit { it.copy(name = v.take(20)) } }
        Title("תמונה / דמות")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            avatars.forEach { a ->
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (a == c.avatar) Gold else Color(0x22FFFFFF))
                        .clickable { edit { it.copy(avatar = a) } },
                    contentAlignment = Alignment.Center,
                ) { Text(a, fontSize = 24.sp) }
            }
        }

        // -------- age
        Title("גיל")
        val year = Calendar.getInstance().get(Calendar.YEAR)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("לפי גיל בלבד", c.birthYear == 0) { edit { it.copy(birthYear = 0, birthMonth = 0) } }
            for (y in year - 7..year - 2) Pill("$y", c.birthYear == y) { edit { it.copy(birthYear = y) } }
        }
        if (c.birthYear == 0) {
            Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (a in 2..7) Pill("בן/בת $a", c.ageYears == a) { edit { it.copy(ageYears = a) } }
            }
        } else {
            Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("חודש?", c.birthMonth == 0) { edit { it.copy(birthMonth = 0) } }
                for (m in 1..12) Pill("$m", c.birthMonth == m) { edit { it.copy(birthMonth = m) } }
            }
        }
        Field("חשבון גוגל של הילד (לא חובה)", c.googleEmail, KeyboardType.Email) { v -> edit { it.copy(googleEmail = v.trim()) } }

        // -------- what and how long
        Title("מה הילד רואה")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Mode.values().forEach { m -> Pill(m.label, c.mode == m) { edit { it.copy(mode = m) } } }
        }
        Title("זמן ביום")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 10, 15, 20, 30, 45, 60).forEach { m ->
                Pill(if (m == 0) "ללא הגבלה" else "$m דק׳", c.dailyMinutes == m) { edit { it.copy(dailyMinutes = m) } }
            }
        }
        Note("כשהזמן נגמר המנורה מתעמעמת בעדינות ונכבית.")

        Title("מילים בשמיים")
        Tags(c.words, "+ מילים") { v -> edit { it.copy(words = v) } }
        Note("שם הילד והמילים נכתבים בעננים. ריק = המילים הרגילות.")

        // -------- features
        Title("פיצ'רים")
        Features.all.forEach { f ->
            Row(Modifier.padding(top = 6.dp)) {
                Pill(f.title + if (c.featureOn(f)) " ✓" else "", c.featureOn(f)) {
                    val on = !c.featureOn(f)
                    edit { it.copy(features = it.features + (f.id to on)) }
                }
            }
            Note(f.description)
        }

        if (c.featureOn(ChallengesFeature)) {
            Title("מה מוצג (לפי גיל)")
            val active = c.challenges.ifEmpty { ChallengeContent.defaultsFor(c.ageMonths()) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ChallengeKind.values().forEach { k ->
                    Pill(k.label, k in active) {
                        val next = if (k in active) active - k else active + k
                        edit { it.copy(challenges = next) }
                    }
                }
            }
            Note("הכול מוצג יחד עם התשובה — למשל \u20661 + 1 = 2\u2069 — כדי לחזק ביטחון, לא כדי לבחון.")
            if (ChallengeKind.LETTERS_HE in active) {
                Title("אילו אותיות להציג")
                LetterPicker(ChallengeContent.hebrewLetters, c.hebrewLetters) { v -> edit { it.copy(hebrewLetters = v) } }
            }
            if (ChallengeKind.LETTERS_EN in active) {
                Title("אילו אותיות ABC להציג")
                LetterPicker(ChallengeContent.englishLetters, c.englishLetters) { v -> edit { it.copy(englishLetters = v) } }
            }
        }

        if (c.featureOn(StarsFeature)) {
            Title("כוכבים")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 2, 3, 5, 8).forEach { n -> Pill("$n בערב", c.starsPerNight == n) { edit { it.copy(starsPerNight = n) } } }
            }
            Title("פרסים — דברים שהוא/היא אוהב/ת")
            Tags(c.favorites, "+ פרס") { v -> edit { it.copy(favorites = v) } }
            Note("אימוג'י או מילה. כוכבים מופיעים רק לפני השינה, לא בזמן הטיימר.")
        }

        if (c.featureOn(ProjectionFeature)) {
            Title("תמונות משפחתיות")
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris: List<Uri> ->
                if (uris.isNotEmpty()) scope.launch {
                    val names = withContext(Dispatchers.IO) { uris.mapNotNull { Photos.importPhoto(context, it) } }
                    edit { it.copy(photos = it.photos + names) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("+ הוספה מהגלריה", false) {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
            c.photos.forEachIndexed { i, name ->
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val img = remember(name) { Photos.load(context, name) }
                    if (img != null) {
                        Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.size(54.dp).clip(CircleShape))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("${i + 1}", color = Dim, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Pill("▲", false) {
                        if (i > 0) edit { it.copy(photos = it.photos.toMutableList().apply { add(i - 1, removeAt(i)) }) }
                    }
                    Spacer(Modifier.width(4.dp))
                    Pill("▼", false) {
                        if (i < c.photos.size - 1) edit { it.copy(photos = it.photos.toMutableList().apply { add(i + 1, removeAt(i)) }) }
                    }
                    Spacer(Modifier.width(4.dp))
                    Pill("✕", false) {
                        Photos.delete(context, name)
                        edit { it.copy(photos = it.photos - name) }
                    }
                }
            }
            Title("סגנון הקרנה")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ProjectionStyle.values().forEach { s -> Pill(s.label, c.projection == s) { edit { it.copy(projection = s) } } }
            }
            Note("התמונות לא ממלאות את המסך — הן מופיעות בעדינות בתוך עולם הדמיון, לפי הסדר שקבעתם. סרטונים יתווספו בהמשך.")
        }

        if (c.featureOn(MelodyFeature)) {
            Title("מנגינה")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("🎲 אלתור רגוע", c.melody.isEmpty()) { edit { it.copy(melody = "") } }
                Melodies.all.forEach { m -> Pill(m.title, c.melody == m.id) { edit { it.copy(melody = m.id) } } }
            }
            Note("המנגינות נשמרות כתווים ומתנגנות בצלילים עדינים. המוזיקה מופעלת בתפריט ☰ ← צלילים.")
        }

        if (c.featureOn(ActivityFeature)) ActivityReport(c)

        Spacer(Modifier.height(12.dp))
        var confirm by remember(c.id) { mutableStateOf(false) }
        Pill(if (confirm) "לחצו שוב למחיקה סופית" else "🗑 מחיקת הפרופיל", confirm) {
            if (!confirm) confirm = true else {
                c.photos.forEach { Photos.delete(context, it) }
                onDeleteActive()
                FamilyStore.update { f -> f.copy(children = f.children.filter { it.id != c.id }) }
            }
        }
    }
}

@Composable
private fun ActivityReport(c: ChildProfile) {
    Title("משוב — 7 ימים אחרונים")
    val (counts, secs) = remember(c.id) { KidActivity.summary(c.id, 7) }
    val today = remember(c.id) { KidActivity.secondsToday(c.id) / 60 }
    Text("היום: $today דק׳" + if (c.dailyMinutes > 0) " מתוך ${c.dailyMinutes}" else "", color = Color.White, fontSize = 14.sp)
    val max = (counts.values.maxOrNull() ?: 0).coerceAtLeast(1)
    KidActivity.Kind.values().sortedByDescending { counts[it] ?: 0 }.forEach { k ->
        val n = counts[k] ?: 0
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${k.emoji} ${k.label}", color = Color.White, fontSize = 13.sp, modifier = Modifier.width(130.dp))
            Box(
                Modifier
                    .height(10.dp)
                    .width((160f * n / max).coerceAtLeast(2f).dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Gold)
            )
            Text("  $n", color = Dim, fontSize = 12.sp)
        }
    }
    if (secs.isNotEmpty()) {
        val txt = secs.entries.sortedByDescending { it.value }.joinToString(" · ") { (m, s) ->
            val label = Mode.values().firstOrNull { it.name == m }?.label ?: m
            "$label ${s / 60} דק׳"
        }
        Note("זמן לפי תצוגה: $txt")
    }
}

// ------------------------------------------------------------------ small UI parts

@Composable
private fun Title(text: String) = Text(
    text, color = Color(0xCCFFFFFF), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
)

@Composable
private fun Note(text: String) = Text(text, color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Gold else Color(0x22FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            color = if (selected) Color.Black else Color.White,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = type),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Gold,
            focusedLabelColor = Gold,
            unfocusedLabelColor = Dim,
        ),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tags(tags: List<String>, addLabel: String, onChange: (List<String>) -> Unit) {
    var text by remember { mutableStateOf("") }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tags.forEachIndexed { i, t ->
            Pill("$t ✕", false) { onChange(tags.filterIndexed { j, _ -> j != i }) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Field(addLabel, text, KeyboardType.Text) { text = it.take(30) } }
        Spacer(Modifier.width(8.dp))
        Pill("הוסף", text.isNotBlank()) {
            if (text.isNotBlank()) {
                onChange(tags + text.trim())
                text = ""
            }
        }
    }
}

/** Tap letters to choose them. Nothing chosen = the app picks by age. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LetterPicker(all: List<String>, chosen: Set<String>, onChange: (Set<String>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        all.forEach { l ->
            val on = l in chosen
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (on) Gold else Color(0x22FFFFFF))
                    .clickable { onChange(if (on) chosen - l else chosen + l) },
                contentAlignment = Alignment.Center,
            ) { Text(l, color = if (on) Color.Black else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill("הכול", chosen.size == all.size) { onChange(all.toSet()) }
        Pill("לפי הגיל", chosen.isEmpty()) { onChange(emptySet()) }
    }
    Note(if (chosen.isEmpty()) "לא נבחרו אותיות — מוצגות אותיות לפי הגיל." else "יוצגו ${chosen.size} אותיות שבחרתם.")
}

/** Reserved ad space — parent screens only, hidden on the paid plan. */
@Composable
private fun AdSlot() {
    Box(
        Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) { Text("מקום שמור לפרסומת (רק אצל ההורה)", color = Color(0x66FFFFFF), fontSize = 12.sp) }
}
