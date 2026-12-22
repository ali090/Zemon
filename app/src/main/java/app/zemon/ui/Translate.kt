package app.zemon.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

val LocalLang = compositionLocalOf { "en" }

/**
 * Drop-in replacement for material3 Text: when the app language is Arabic the English UI strings are
 * mapped through [Tr]. Anything not in the dictionary (anime titles, error messages...) is shown as is.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current,
) {
    val lang = LocalLang.current
    val shown = remember(text, lang) { if (lang == "ar") Tr.ar(text) else text }
    androidx.compose.material3.Text(
        text = shown, modifier = modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, letterSpacing = letterSpacing,
        textAlign = textAlign, overflow = overflow, maxLines = maxLines, style = style,
    )
}

object Tr {
    fun t(lang: String, s: String) = if (lang == "ar") ar(s) else s

    fun ar(s: String): String {
        words[s]?.let { return it }
        for ((re, out) in rules) {
            val m = re.matchEntire(s) ?: continue
            var r = out
            m.groupValues.forEachIndexed { i, g -> if (i > 0) r = r.replace("\$$i", words[g] ?: g) }
            return r
        }
        return s
    }

    private val rules: List<Pair<Regex, String>> = listOf(
        Regex("Night filter: (.*)") to "الفلتر الليلي: \$1",
        Regex("✓ (.*)") to "✓ \$1",
        Regex("Playing in (\\d+)") to "يبدأ بعد \$1",
        Regex("(\\d+) selected") to "\$1 محدد",
        Regex("(✓ )?Duplicates only \\((\\d+)\\)") to "\$1المكررة فقط (\$2)",
        Regex("Remove (\\d+) duplicate entries\\? The copy you favorited or watched most is kept.") to "إزالة \$1 عنصر مكرر؟ تبقى النسخة اللي فضّلتها أو شاهدت منها أكثر.",
        Regex("Working: (\\d+)   Failing: (\\d+)") to "تعمل: \$1   فاشلة: \$2",
        Regex("(\\d+) ms  ·  (\\d+) results") to "\$1 ms  ·  \$2 نتيجة",
        Regex("Download quality \\((\\d+) episodes\\)") to "جودة التنزيل (\$1 حلقة)",
        Regex("(.*) · paused") to "\$1 · متوقف مؤقتاً",
        Regex("(.*) · Waiting for Wi-Fi") to "\$1 · بانتظار Wi-Fi",
        Regex("(.*) · Storage limit reached \\((\\d+) GB\\)") to "\$1 · وصلت لحد التخزين (\$2 GB)",
        Regex("(\\d+) GB") to "\$1 GB",
        Regex("Available \\((\\d+)\\)") to "المتاحة (\$1)",
        Regex("Installed \\((\\d+)\\)") to "المثبتة (\$1)",
        Regex("Repositories \\((\\d+)\\)") to "المستودعات (\$1)",
        Regex("Updates available \\((\\d+)\\)") to "تحديثات متاحة (\$1)",
        Regex("(.*)  ·  v(.*)  ·  (\\d+) sources") to "\$1  ·  v\$2  ·  \$3 مصدر",
        Regex("Search: (.*)") to "بحث: \$1",
        Regex("Suspected: (.*)") to "المشتبه به: \$1",
        Regex("(.*) · Retrying \\((\\d)/3\\)") to "\$1 · إعادة المحاولة (\$2/3)",
        Regex("(\\d+) episodes") to "\$1 حلقة",
        Regex("Resume · (.*)") to "متابعة · \$1",
        Regex("Library (\\d+)") to "المكتبة \$1",
        Regex("Favorites (\\d+)") to "المفضلة \$1",
        Regex("Search in (favorites|library)") to "ابحث في \$1",
        Regex("Nothing matches “(.*)”\\.") to "لا نتائج لـ “\$1”.",
        Regex("(\\d+) downloaded · (.*)") to "\$1 تم تنزيلها · \$2",
        Regex("(.*) · queued") to "\$1 · في الانتظار",
        Regex("(.*) · downloading") to "\$1 · جارٍ التنزيل",
        Regex("Installed \\((\\d+)\\)") to "المثبتة (\$1)",
        Regex("Available \\((\\d+)\\)") to "المتاحة (\$1)",
        Regex("Installed extensions \\((\\d+)\\)") to "الإضافات المثبتة (\$1)",
        Regex("(.*) (?:•|·) v(.*) (?:•|·) (\\d+) sources") to "\$1 · v\$2 · \$3 مصدر",
        Regex("(\\d+) episodes · (.*)") to "\$1 حلقة · \$2",
        Regex("Searching… (\\d+)/(\\d+)") to "جارٍ البحث… \$1/\$2",
        Regex("Done · (\\d+) sources with results") to "تم · \$1 مصدر فيه نتائج",
        Regex("(\\d+) videos") to "\$1 فيديو",
        Regex("Volume (\\d+)%") to "الصوت \$1%",
        Regex("Updates available \\((\\d+)\\)") to "تحديثات متاحة (\$1)",
        Regex("Subtitle size (\\d+)%") to "حجم الترجمة \$1%",
        Regex("Brightness (\\d+)%") to "السطوع \$1%",
        Regex("Skip (.*)") to "تخطي \$1",
        Regex("Hoster (\\d+)") to "المضيف \$1",
        Regex("Track (\\d+)") to "المسار \$1",
        Regex("Error: (.*)") to "خطأ: \$1",
        Regex("Backup failed: (.*)") to "فشل النسخ: \$1",
        Regex("Cannot read file: (.*)") to "تعذّرت قراءة الملف: \$1",
        Regex("Invalid backup: (.*)") to "نسخة غير صالحة: \$1",
        Regex("Failed to load sources:\n(.*)") to "تعذّر تحميل المصادر:\n\$1",
        Regex("Could not start the player:\n(.*)") to "تعذّر تشغيل المشغّل:\n\$1",
        Regex("Playback error:\n(.*)\nOpen the sources menu to try another one\\.") to "خطأ في التشغيل:\n\$1\nافتح قائمة المصادر وجرّب مصدراً آخر.",
        Regex("(.*) · (.*) · (\\d+) sources") to "\$1 · \$2 · \$3 مصدر",
    )

    private val words: Map<String, String> = mapOf(
        // tabs / titles
        "Home" to "الرئيسية", "Browse" to "تصفح", "Library" to "المكتبة", "Extensions" to "الإضافات",
        "Settings" to "الإعدادات", "Downloads" to "التنزيلات", "Source" to "المصدر",
        // home
        "Continue watching" to "متابعة المشاهدة", "Favorites" to "المفضلة",
        "No sources yet. Open the Extensions tab and install one." to "لا توجد مصادر بعد. افتح تبويب الإضافات وثبّت واحدة.",
        "No extension selected for Home. Tap the extensions button above to choose." to "لم تختر أي إضافة للرئيسية. اضغط زر الإضافات في الأعلى للاختيار.",
        "Loading…" to "جارٍ التحميل…", "Extensions on Home" to "الإضافات في الرئيسية",
        "Show all extensions" to "عرض كل الإضافات", "No extensions installed." to "لا توجد إضافات مثبتة.",
        "Done" to "تم", "Manage" to "إدارة", "Close" to "إغلاق", "Switch profile" to "تبديل الحساب",
        // browse
        "Search all sources" to "ابحث في كل المصادر", "Search" to "بحث", "Popular" to "الأشهر", "Latest" to "الأحدث",
        "No sources yet. Install an extension from the Extensions tab." to "لا توجد مصادر بعد. ثبّت إضافة من تبويب الإضافات.",
        "Source not found" to "المصدر غير موجود",
        "Open site in browser" to "افتح الموقع في المتصفح", "Retry" to "إعادة المحاولة",
        // library
        "Remove from library" to "إزالة من المكتبة", "Remove from favorites" to "إزالة من المفضلة", "Add to favorites" to "إضافة للمفضلة",
        "No favorites yet. Tap the heart on an anime page." to "لا مفضلة بعد. اضغط القلب في صفحة الأنمي.",
        "Library is empty. Tap the bookmark on an anime page." to "المكتبة فارغة. اضغط العلامة في صفحة الأنمي.",
        // details
        "Start watching" to "ابدأ المشاهدة",
        // downloads
        "Delete all" to "حذف الكل", "No downloads yet. Tap the download icon next to an episode." to "لا تنزيلات بعد. اضغط أيقونة التنزيل بجانب الحلقة.",
        "Interrupted" to "تم إيقافه", "Failed" to "فشل",
        // extensions tab
        "Repository URL" to "رابط المستودع", "Load repo" to "تحميل المستودع", "Reload installed" to "إعادة تحميل المثبّتة",
        "Uninstall" to "إلغاء التثبيت", "Install" to "تثبيت", "Update" to "تحديث",
        "Filter (name or language code, e.g. ar)" to "فلترة (الاسم أو رمز اللغة مثل ar)",
        "Downloading…" to "جارٍ التنزيل…", "Installing…" to "جارٍ التثبيت…", "Preparing…" to "جارٍ التجهيز…",
        // player
        "Source or episodes not available" to "المصدر أو الحلقات غير متوفرة",
        "Playback speed" to "سرعة التشغيل", "Subtitles" to "الترجمة", "Off" to "إيقاف",
        "No subtitle tracks in this video." to "لا توجد ترجمة في هذا الفيديو.",
        "Sources & quality" to "المصادر والجودة", "No sources yet." to "لا توجد مصادر بعد.",
        "tap to load" to "اضغط للتحميل", "tap to load (lazy)" to "اضغط للتحميل",
        "Loading sources…" to "جارٍ تحميل المصادر…", "Loading videos…" to "جارٍ تحميل الفيديوهات…",
        "No playable video found. Open the sources menu (top right) to pick a hoster." to "لا يوجد فيديو قابل للتشغيل. افتح قائمة المصادر (أعلى اليمين) واختر مضيفاً.",
        "Offline" to "بدون إنترنت", "Downloaded" to "منزّل",
        // settings
        "Profiles" to "الحسابات", "Active" to "نشِط", "Add profile" to "إضافة حساب",
        "Each profile has its own library, favorites, watch history and look." to "لكل حساب مكتبته ومفضلته وسجل مشاهدته ومظهره.",
        "Appearance" to "المظهر", "Copied" to "تم النسخ", "Copy name" to "نسخ الاسم", "Pause all" to "إيقاف الكل", "Cancel all" to "إلغاء الكل", "Incognito" to "تخفي", "Incognito mode" to "وضع التخفي", "Watch history is not saved." to "لا يتم حفظ سجل المشاهدة.", "Text size" to "حجم الخط", "Network" to "الشبكة", "DNS over HTTPS" to "DNS مشفّر (DoH)", "Off" to "إيقاف", "Restart the app to apply" to "أعد تشغيل التطبيق للتطبيق", "Saved" to "تم الحفظ", "Save" to "حفظ", "Reset" to "إعادة ضبط", "Share" to "مشاركة", "Safe mode" to "الوضع الآمن", "The app crashed because of an extension, so extensions were not loaded." to "التطبيق تعطل بسبب إضافة، فلم يتم تحميل الإضافات.", "Load extensions" to "تحميل الإضافات", "Uninstall suspect" to "حذف الإضافة المشتبه بها", "Find in other sources" to "ابحث عنه بمصدر ثاني", "Hide filler" to "إخفاء الحشو", "Filler" to "حشو", "Remove from continue watching?" to "إزالة من متابعة المشاهدة؟", "Remove" to "إزالة", "Cheat code" to "الرمز السري", "Hidden content is unlocked." to "المحتوى المخفي مفتوح.", "Lock again" to "قفل مرة ثانية", "Hidden content locked" to "تم قفل المحتوى المخفي", "Unlocked" to "تم الفتح", "Wrong code" to "الرمز غلط", "Apply" to "تطبيق", "Extensions" to "الإضافات", "Search extensions" to "ابحث في الإضافات", "Nothing installed yet." to "لا توجد إضافات مثبتة.", "Multi" to "متعدد", "Repositories" to "المستودعات", "Discover" to "اكتشف", "List" to "قائمتي", "Now streaming" to "يُعرض الآن", "All" to "الكل", "See all" to "عرض الكل", "Watch now" to "شاهد الآن", "Good night" to "تصبح على خير", "Good morning" to "صباح الخير", "Good afternoon" to "مساء الخير", "Good evening" to "مساء الخير", "Sources" to "المصادر", "New & Popular" to "الجديد والشائع", "Nothing loaded. Check the source health page." to "لم يتم تحميل شيء. افحص صفحة صحة المصادر.", "Link copied" to "تم نسخ الرابط", "Ongoing" to "مستمر", "Completed" to "مكتمل", "Licensed" to "مرخّص", "Publishing finished" to "انتهى النشر", "Cancelled" to "ملغي", "On hiatus" to "متوقف مؤقتاً", "Upcoming" to "قادم", "Download quality" to "جودة التنزيل", "Source default" to "افتراضي المصدر", "Best available" to "أعلى جودة متاحة", "Download on Wi-Fi only" to "التنزيل عبر Wi-Fi فقط", "Delete episodes after watching" to "حذف الحلقات بعد مشاهدتها", "Ask quality before downloading" to "سؤال الجودة قبل التنزيل", "Default quality" to "الجودة الافتراضية", "Storage limit" to "حد التخزين", "No limit" to "بدون حد", "Source health check" to "فحص صحة المصادر", "Retry failed" to "إعادة المحاولة للفاشلة", "Test all" to "فحص الكل", "No sources installed." to "لا توجد مصادر مثبتة.", "Open site" to "فتح الموقع", "Testing…" to "جارٍ الفحص…", "Waiting…" to "بانتظار الدور…", "Returned no results" to "لم يرجع نتائج", "Timed out (20s)" to "انتهت المهلة (20 ثانية)", "Theme" to "الثيم", "Midnight" to "منتصف الليل", "Sakura" to "ساكورا", "Desert" to "صحراء", "Snow" to "ثلج", "Forest" to "غابة", "Ocean" to "محيط", "Mocha" to "موكا", "Lavender" to "لافندر", "Accent color" to "اللون الرئيسي", "Pure black (AMOLED)" to "أسود نقي (AMOLED)",
        "Nothing installed yet." to "لا شيء مثبّت بعد.", "Add extension" to "إضافة إضافة", "From APK file" to "من ملف APK",
        "Open downloads" to "فتح التنزيلات", "Backup & restore" to "النسخ الاحتياطي والاستعادة",
        "Saves all profiles (library, favorites, history, look) and the extension repository URL to a file. Extensions and downloaded videos are not included." to
            "يحفظ كل الحسابات (المكتبة والمفضلة والسجل والمظهر) ورابط مستودع الإضافات في ملف. لا يشمل الإضافات ولا الفيديوهات المنزّلة.",
        "Create backup" to "إنشاء نسخة احتياطية", "Restore" to "استعادة", "Data" to "البيانات",
        "Clear watch history (this profile)" to "مسح سجل المشاهدة (هذا الحساب)",
        "Name" to "الاسم", "OK" to "موافق", "Cancel" to "إلغاء", "Delete" to "حذف",
        "Rename profile" to "إعادة تسمية الحساب", "New profile" to "حساب جديد", "Delete profile?" to "حذف الحساب؟",
        "Its library, favorites and history will be removed." to "ستُحذف مكتبته ومفضلته وسجله.",
        "Restore backup?" to "استعادة النسخة؟",
        "This replaces all current profiles, libraries and history with the backup." to "سيستبدل هذا كل الحسابات والمكتبات والسجل الحالية بالنسخة.",
        "Language" to "اللغة", "Source error log" to "سجل أخطاء المصادر", "Open" to "فتح",
        "Zemon 0.4 · runs Aniyomi extensions" to "Zemon 0.4 · يشغّل إضافات Aniyomi",
        // crash dialog
        "The app crashed last time" to "التطبيق توقف في المرة الماضية", "Copy" to "نسخ", "Dismiss" to "تجاهل",
        // error log / webview
        "No errors recorded." to "لا توجد أخطاء مسجّلة.", "Clear" to "مسح", "Copy all" to "نسخ الكل",
        "Verification" to "التحقق", "Solve the check on the page, then press Done and retry." to "أكمل التحقق في الصفحة ثم اضغط تم وأعد المحاولة.",
        "Backup saved" to "تم حفظ النسخة الاحتياطية", "Restored" to "تمت الاستعادة", "History cleared" to "تم مسح السجل", "Repositories" to "المستودعات", "Remove" to "إزالة", "Add repository URL" to "أضف رابط مستودع", "Update all" to "تحديث الكل",
        "Filters" to "الفلاتر", "Apply" to "تطبيق", "Reset" to "إعادة ضبط", "Unwatched only" to "غير المشاهَد فقط",
        "Download all" to "تنزيل الكل", "Download unwatched" to "تنزيل غير المشاهَد", "Download next 5" to "تنزيل التالي 5", "Download next 10" to "تنزيل التالي 10",
        "Mark all as watched" to "تعليم الكل كمشاهَد", "Mark all as unwatched" to "تعليم الكل كغير مشاهَد",
        "Mark as watched" to "تعليم كمشاهَد", "Mark as unwatched" to "تعليم كغير مشاهَد", "Mark this and previous as watched" to "تعليم هذه وما قبلها كمشاهَدة",
        "Lock screen" to "قفل الشاشة", "Fit" to "ملائم", "Zoom" to "تكبير", "Stretch" to "تمديد", "Sleep timer" to "مؤقّت النوم",
        "15 min" to "15 دقيقة", "30 min" to "30 دقيقة", "45 min" to "45 دقيقة", "60 min" to "60 دقيقة", "End of episode" to "نهاية الحلقة",
        "Add subtitle file (SRT / VTT / ASS)" to "إضافة ملف ترجمة (SRT / VTT / ASS)", "Sleep timer: paused" to "مؤقّت النوم: تم الإيقاف",
        "Play in external player" to "تشغيل بمشغّل خارجي", "No external player installed" to "لا يوجد مشغّل خارجي مثبّت", "Player engine" to "محرّك التشغيل", "Auto" to "تلقائي", "Auto: ExoPlayer first, then mpv (the engine Aniyomi uses) when a stream fails." to "تلقائي: ExoPlayer أولاً، ثم mpv (محرّك Aniyomi) عند فشل البث.", "Play with mpv" to "تشغيل بـ mpv", "Audio" to "الصوت", "Subtitles" to "الترجمة", "Fav" to "مفضلة", "Playback info" to "معلومات التشغيل", "Picture in picture" to "صورة داخل صورة", "Installed" to "مثبّتة", "Install failed" to "فشل التثبيت",
        // v-next: library sort, jump, storage, login
        "Recently added" to "المضافة حديثاً", "Oldest first" to "الأقدم أولاً", "A-Z" to "أ-ي", "Last watched" to "آخر مشاهدة",
        "In progress only" to "قيد المشاهدة فقط", "Grid view" to "عرض شبكة", "List view" to "عرض قائمة",
        "Go to episode" to "اذهب للحلقة", "Episode number" to "رقم الحلقة", "Go" to "اذهب",
        "Download location" to "مكان التحميل", "Earlier downloads stay where they are." to "التحميلات السابقة تبقى بمكانها.",
        "Internal storage" to "الذاكرة الداخلية", "SD card" to "بطاقة الذاكرة",
        "Storage" to "التخزين", "Clear cache" to "مسح الكاش", "Cache cleared" to "تم مسح الكاش",
        "Delete watched downloads" to "حذف التحميلات المشاهَدة", "Watched downloads deleted" to "تم حذف التحميلات المشاهَدة",
        "Verification / Log in" to "التحقق / تسجيل الدخول",
        // v-next 2
        "Autoplay next episode" to "تشغيل الحلقة التالية تلقائياً", "Skip filler episodes" to "تخطي الحلقات الحشو", "Next episode" to "الحلقة التالية", "Play now" to "شغّل الآن",
        "Remove duplicates" to "إزالة المكررات", "Duplicate" to "مكرر", "Select all" to "تحديد الكل",
        "Action" to "أكشن", "Adventure" to "مغامرة", "Comedy" to "كوميدي", "Drama" to "دراما", "Fantasy" to "فانتازيا", "Romance" to "رومانسي", "Sci-Fi" to "خيال علمي",
        "Slice of Life" to "شريحة من الحياة", "Horror" to "رعب", "Mecha" to "ميكا", "Sports" to "رياضة", "Isekai" to "إيسيكاي",
        "Statistics" to "الإحصائيات", "Hours watched" to "ساعات المشاهدة", "Episodes watched" to "حلقات مشاهَدة", "This week" to "هذا الأسبوع", "This month" to "هذا الشهر", "Most watched" to "الأكثر مشاهدة",
        "Based on your watch history. Clearing the history resets these numbers." to "مبنية على سجل المشاهدة. مسح السجل يصفّر هذه الأرقام.",
        "Nothing to continue yet" to "لا شيء للمتابعة بعد",
        // v-next 3
        "Low" to "خفيف", "Medium" to "متوسط", "High" to "عالي", "Trying another source…" to "جارٍ تجربة مصدر ثاني…",
        "Watch history" to "سجل المشاهدة", "Clear watch history?" to "مسح سجل المشاهدة؟", "No watch history yet." to "لا يوجد سجل مشاهدة بعد.",
        "Search history" to "ابحث بالسجل", "Today" to "اليوم", "Yesterday" to "أمس", "Watched" to "تمت مشاهدتها", "Clear" to "مسح",
        "Cover saved" to "تم حفظ الغلاف", "Could not save the cover" to "تعذر حفظ الغلاف",
        // v-next 4
        "Light performance mode" to "وضع الأداء الخفيف", "Turns off animated backgrounds. Recommended for weak devices." to "يطفي الخلفيات المتحركة. مناسب للأجهزة الضعيفة.",
    )
}
