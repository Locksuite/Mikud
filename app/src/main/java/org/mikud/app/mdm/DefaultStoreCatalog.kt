package org.mikud.app.mdm

import org.mikud.app.mdm.PlayStoreCatalog.ACCESS_FULL
import org.mikud.app.mdm.PlayStoreCatalog.ACCESS_NO_WEB
import org.mikud.app.mdm.PlayStoreCatalog.StoreApp
import org.mikud.app.mdm.PlayStoreCatalog.TIER_KOSHER
import org.mikud.app.mdm.PlayStoreCatalog.TIER_LITE
import org.mikud.app.mdm.PlayStoreCatalog.TIER_WORK

/**
 * Built-in curated 3-tier Store catalog used when no local override is saved.
 *
 * Strictly international/kosher-safe:
 *  - ZERO web browsers
 *  - ZERO social media feeds or video platforms
 *  - ZERO alternative app stores
 *  - ZERO private/owner backend dependencies
 *
 * Tiers are cumulative:
 *  - Tier 1 (Kosher): essential strict kosher apps + verified Israeli banking, health, transport,
 *    government, Jewish calendars/prayer books, and core utilities (NO WhatsApp/mail/messaging).
 *  - Tier 2 (Work): Tier 1 + all remaining curated office, maps, smart home, music, media tools,
 *    learning, and shopping apps (still NO WhatsApp/mail/messaging).
 *  - Tier 3 (Complete / מלא): Tiers 1–2 + ONLY WhatsApp, Email, and Messaging/Meetings apps.
 */
object DefaultStoreCatalog {

    enum class Category {
        TRANSPORT,
        BANKING,
        HEALTH,
        GOVERNMENT,
        JEWISH,
        UTILITIES,
        WORK,
        MEDIA,
        SHOPPING,
        MESSAGING
    }

    data class CatalogMeta(
        val app: StoreApp,
        val category: Category,
        val summaryEn: String,
        val summaryHe: String
    )

    private fun entry(
        pkg: String,
        label: String,
        tier: Int,
        category: Category,
        summaryEn: String,
        summaryHe: String,
        access: String = ACCESS_FULL
    ): CatalogMeta = CatalogMeta(
        app = StoreApp(
            packageName = pkg,
            label = label,
            tier = tier,
            access = access,
            allow = emptyList(),
            block = emptyList(),
            iconUrl = null,
            extra = false,
            status = PlayStoreCatalog.STATUS_ENABLED
        ),
        category = category,
        summaryEn = summaryEn,
        summaryHe = summaryHe
    )

    val CATALOG: List<CatalogMeta> = listOf(
        // ── Tier 1: Kosher (Core Kosher + Verified Israeli Essentials, NO WhatsApp/Mail/Messaging) ──
        // Navigation & Transport
        entry("com.waze", "Waze", TIER_KOSHER, Category.TRANSPORT, "Live GPS navigation & traffic alerts", "ניווט GPS חי והתראות תנועה", ACCESS_NO_WEB),
        entry("com.ubercab", "Uber", TIER_KOSHER, Category.TRANSPORT, "Ride-hailing & airport trips", "הזמנת נסיעות ותחבורה"),
        entry("com.didiglobal.passenger", "DiDi", TIER_KOSHER, Category.TRANSPORT, "Ride-hailing without embedded web", "הזמנת נסיעות ללא דפדפן פנימי", ACCESS_NO_WEB),
        entry("com.thetransitapp.droid", "Transit", TIER_KOSHER, Category.TRANSPORT, "Real-time bus & rail arrivals", "זמני הגעה של אוטובוסים ורכבות"),
        entry("com.tranzmate", "Moovit", TIER_KOSHER, Category.TRANSPORT, "Public transit routes & live schedules", "מסלולי תחבורה ציבורית בזמן אמת"),
        entry("com.pcentra.ravkavonlinemobile", "Rav-Kav Online", TIER_KOSHER, Category.TRANSPORT, "Load & check your Rav-Kav card", "טעינה ובדיקת כרטיס רב-קו"),
        entry("co.hopon.client", "HopOn Rav-Pass", TIER_KOSHER, Category.TRANSPORT, "Pay for public transport with your phone", "תשלום בתחבורה ציבורית מהנייד"),
        entry("com.gettaxi.android", "Gett", TIER_KOSHER, Category.TRANSPORT, "Order licensed taxis in seconds", "הזמנת מוניות במהירות"),
        entry("com.unicell.pangoandroid", "Pango", TIER_KOSHER, Category.TRANSPORT, "Smart parking & vehicle services", "חניה חכמה ושירותי רכב"),
        entry("air.com.cellogroup.Cellopark", "Cello", TIER_KOSHER, Category.TRANSPORT, "Parking payments across Israel", "תשלום חניה בכל הארץ"),
        entry("com.moblin.israeltrain", "Israel Railways", TIER_KOSHER, Category.TRANSPORT, "Train schedules & station updates", "לוחות זמנים של רכבת ישראל"),

        // Jewish & Kosher
        entry("tfilon.tfilon", "Siddur Tfilon", TIER_KOSHER, Category.JEWISH, "Complete daily Siddur & prayers", "סידור תפילה מלא ליומיום"),
        entry("net.sf.times", "Zmanim", TIER_KOSHER, Category.JEWISH, "Accurate Halachic times by location", "זמני היום ההלכתיים לפי מיקום"),
        entry("com.lionscribe.hebdate", "HebDate", TIER_KOSHER, Category.JEWISH, "Hebrew calendar, parasha & holidays", "לוח עברי, פרשת שבוע וחגים"),
        entry("org.sefaria.sefaria", "Sefaria", TIER_KOSHER, Category.JEWISH, "Open library of Torah & Jewish texts", "ספריית ספרי קודש ומקורות"),

        // Core Utilities
        entry("com.google.android.apps.translate", "Google Translate", TIER_KOSHER, Category.UTILITIES, "Instant text, voice & camera translation", "תרגום טקסט, קול ומצלמה"),
        entry("com.google.android.keep", "Google Keep", TIER_KOSHER, Category.UTILITIES, "Notes, checklists & voice memos", "פתקים, רשימות ותזכורות"),
        entry("com.google.android.calendar", "Google Calendar", TIER_KOSHER, Category.UTILITIES, "Schedules, events & reminders", "יומן, אירועים ותזכורות"),
        entry("com.google.android.contacts", "Google Contacts", TIER_KOSHER, Category.UTILITIES, "Sync & back up your contacts", "ניהול וגיבוי אנשי קשר"),
        entry("com.google.android.inputmethod.latin", "Gboard", TIER_KOSHER, Category.UTILITIES, "Multilingual keyboard (GIFs filtered)", "מקלדת רב-לשונית (ללא GIF)"),
        entry("com.gitlab.mudlej.MjPdfReader", "MJ PDF Reader", TIER_KOSHER, Category.UTILITIES, "Clean ad-free offline PDF reader", "קורא PDF נקי ללא פרסומות"),
        entry("com.google.android.apps.adm", "Find My Device", TIER_KOSHER, Category.UTILITIES, "Locate, ring or lock a lost phone", "איתור ונעילת מכשיר אבוד"),
        entry("com.google.android.projection.gearhead", "Android Auto", TIER_KOSHER, Category.UTILITIES, "Use Waze & calls on car display", "חיבור ווייז ושיחות למסך הרכב"),
        entry("com.duokan.phone.remotecontroller", "Mi Remote", TIER_KOSHER, Category.UTILITIES, "Infrared remote for AC & appliances", "שלט אינפרא-אדום למזגן ומכשירים"),
        entry("com.google.android.apps.walletnfcrel", "Google Wallet", TIER_KOSHER, Category.UTILITIES, "Tap-to-pay cards & digital passes", "תשלום ללא מגע וכרטיסים"),
        entry("com.google.android.apps.authenticator2", "Google Authenticator", TIER_KOSHER, Category.UTILITIES, "Two-factor security codes", "קודי אימות דו-שלבי"),
        entry("com.azure.authenticator", "Microsoft Authenticator", TIER_KOSHER, Category.UTILITIES, "Work & cloud 2FA sign-in codes", "קודי אימות ואבטחה לעבודה"),
        entry("life.channel.accurate.local.weather.forecast", "Weather Forecast", TIER_KOSHER, Category.UTILITIES, "Local weather & daily forecast", "תחזית מזג אוויר מקומית"),

        // Banking, Payments & Cards
        entry("com.bnhp.payments.paymentsapp", "bit", TIER_KOSHER, Category.BANKING, "Instant mobile money transfers", "העברות כספים מהירות"),
        entry("com.payboxapp", "PayBox", TIER_KOSHER, Category.BANKING, "Group payments & digital wallet", "תשלומים קבוצתיים וארנק דיגיטלי"),
        entry("com.pepper.ldb", "Pepper", TIER_KOSHER, Category.BANKING, "Mobile digital banking", "בנקאות דיגיטלית בנייד"),
        entry("com.ideomobile.hapoalim", "Bank Hapoalim", TIER_KOSHER, Category.BANKING, "Manage your Hapoalim account", "ניהול חשבון בנק הפועלים"),
        entry("com.leumi.leumiwallet", "Bank Leumi", TIER_KOSHER, Category.BANKING, "Manage your Leumi account", "ניהול חשבון בנק לאומי"),
        entry("com.ideomobile.discount", "Discount Bank", TIER_KOSHER, Category.BANKING, "Discount mobile banking", "ניהול חשבון בנק דיסקונט"),
        entry("com.MizrahiTefahot.nh", "Mizrahi-Tefahot", TIER_KOSHER, Category.BANKING, "Mizrahi-Tefahot account & services", "בנקאות מזרחי-טפחות"),
        entry("com.fibi.nativeapp", "First International", TIER_KOSHER, Category.BANKING, "FIBI mobile banking", "הבנק הבינלאומי בנייד"),
        entry("com.ideomobile.mercantile", "Mercantile", TIER_KOSHER, Category.BANKING, "Mercantile Bank account access", "ניהול חשבון בנק מרכנתיל"),
        entry("il.co.yahav.mobbanking", "Bank Yahav", TIER_KOSHER, Category.BANKING, "Bank Yahav mobile banking", "בנק יהב בנייד"),
        entry("com.ubank.nativeapp", "UBank", TIER_KOSHER, Category.BANKING, "UBank account & investments", "יו-בנק בנייד"),
        entry("com.masad.nativeapp", "Bank Massad", TIER_KOSHER, Category.BANKING, "Bank Massad mobile app", "בנק מסד בנייד"),
        entry("com.ideomobile.leumicard", "Max", TIER_KOSHER, Category.BANKING, "Max credit cards & spending", "כרטיסי אשראי ופירוט Max"),
        entry("com.isracard.hatavot", "Isracard", TIER_KOSHER, Category.BANKING, "Isracard credit cards & bills", "כרטיסי אשראי ישראכרט"),
        entry("com.onoapps.cal4u", "Cal4U", TIER_KOSHER, Category.BANKING, "Cal credit cards & charges", "ניהול כרטיסי אשראי כאל"),

        // Health & Government
        entry("clalit.android", "Clalit", TIER_KOSHER, Category.HEALTH, "Appointments, labs & prescriptions", "תורים, בדיקות ומרשמים בכללית"),
        entry("com.ideomobile.maccabi", "Maccabi", TIER_KOSHER, Category.HEALTH, "Maccabi Healthcare services", "שירותי בריאות מכבי"),
        entry("org.meuhedet.android", "Meuhedet", TIER_KOSHER, Category.HEALTH, "Meuhedet clinics & doctor visits", "שירותי קופת חולים מאוחדת"),
        entry("leumit.mobile", "Leumit", TIER_KOSHER, Category.HEALTH, "Leumit Health Services app", "שירותי קופת חולים לאומית"),
        entry("com.israelpost.israelpost", "Israel Post", TIER_KOSHER, Category.GOVERNMENT, "Track packages & book branch visits", "מעקב משלוחים ותורים בדואר"),
        entry("com.govil.mygov", "MyGov (gov.il)", TIER_KOSHER, Category.GOVERNMENT, "Official government services portal", "שירותים ממשלתיים רשמיים"),

        // ── Tier 2: Work / Trabajo (Everything else EXCEPT WhatsApp / Mail / Messaging) ──
        // Office & Productivity
        entry("com.google.android.apps.docs", "Google Drive", TIER_WORK, Category.WORK, "Cloud file storage & sharing", "אחסון ושיתוף קבצים בענן"),
        entry("com.google.android.apps.docs.editors.docs", "Google Docs", TIER_WORK, Category.WORK, "Create & edit documents", "יצירה ועריכת מסמכים"),
        entry("com.google.android.apps.docs.editors.sheets", "Google Sheets", TIER_WORK, Category.WORK, "Spreadsheets & formulas on the go", "גיליונות אלקטרוניים וטבלאות"),
        entry("com.google.android.apps.docs.editors.slides", "Google Slides", TIER_WORK, Category.WORK, "View & edit presentations", "צפייה ועריכת מצגות"),
        entry("com.microsoft.office.officehubrow", "Microsoft 365", TIER_WORK, Category.WORK, "Word, Excel & PowerPoint in one app", "מסמכי אופיס בקובץ אחד"),
        entry("com.adobe.reader", "Adobe Acrobat", TIER_WORK, Category.WORK, "View, annotate & sign PDFs", "צפייה, הערות וחתימה על PDF"),
        entry("com.dropbox.android", "Dropbox", TIER_WORK, Category.WORK, "Cloud folders & team files", "תיקיות ענן ושיתוף קבצים"),
        entry("com.anydesk.anydeskandroid", "AnyDesk", TIER_WORK, Category.WORK, "Remote desktop support", "שליטה ותמיכה מרחוק"),
        entry("com.google.android.apps.maps", "Google Maps", TIER_WORK, Category.TRANSPORT, "Maps & places (photos DNS-filtered)", "מפות ומסלולים (תמונות מסוננות)"),
        entry("com.tuya.smartlife", "Smart Life", TIER_WORK, Category.WORK, "Smart home lights, AC & sensors", "בית חכם, מזגנים וחיישנים"),
        entry("com.google.android.apps.chromecast.app", "Google Home", TIER_WORK, Category.WORK, "Manage smart home devices", "ניהול מכשירי בית חכם"),

        // Music, Media & Learning
        entry("fm.jewishmusic.application", "Zing Music", TIER_WORK, Category.MEDIA, "Curated Jewish music streaming", "מוזיקה יהודית מסוננת"),
        entry("com.lomdaat.apps.music", "Jusic", TIER_WORK, Category.MEDIA, "Jewish music & playlists", "מוזיקה יהודית ופלייליסטים"),
        entry("com.tfs.app", "24Six", TIER_WORK, Category.MEDIA, "Kosher Jewish music & podcasts", "מוזיקה ופודקאסטים כשרים"),
        entry("com.spotify.music", "Spotify", TIER_WORK, Category.MEDIA, "Music (covers/Canvas DNS-filterable)", "מוזיקה (עטיפות ניתנות לסינון)"),
        entry("com.rhmsoft.pulsar", "Pulsar Music Player", TIER_WORK, Category.MEDIA, "Offline local MP3 music player", "נגן מוזיקה מקומי אופליין"),
        entry("org.videolan.vlc", "VLC", TIER_WORK, Category.MEDIA, "Local audio & video media player", "נגן מדיה מקומי"),
        entry("com.camerasideas.instashot", "InShot", TIER_WORK, Category.MEDIA, "Photo/video editor (offline option)", "עריכת מדיה (אופציית אופליין)"),
        entry("com.shazam.android", "Shazam", TIER_WORK, Category.MEDIA, "Identify songs playing around you", "זיהוי שירים"),
        entry("com.duolingo", "Duolingo", TIER_WORK, Category.WORK, "Learn languages with daily lessons", "לימוד שפות בשיעורים קצרים"),

        // Shopping & Lifestyle (image filtering available in App Blocks)
        entry("com.zzkko", "SHEIN", TIER_WORK, Category.SHOPPING, "Shopping (no-images filter available)", "קניות (סינון תמונות זמין)"),
        entry("com.alibaba.aliexpresshd", "AliExpress", TIER_WORK, Category.SHOPPING, "Shopping (no-images filter available)", "קניות (סינון תמונות זמין)"),
        entry("com.vorwerk.cookidoo", "Cookidoo", TIER_WORK, Category.SHOPPING, "Recipes (no-images filter available)", "מתכונים (סינון תמונות זמין)"),
        entry("air.com.myheritage.mobile", "MyHeritage", TIER_WORK, Category.SHOPPING, "Family tree (no-images filter available)", "אילן יוחסין (סינון תמונות זמין)"),

        // ── Tier 3: Complete / מלא (ONLY WhatsApp, Email & Messaging) ──
        entry("com.whatsapp", "WhatsApp", TIER_LITE, Category.MESSAGING, "Chat & calls (media filters available)", "צ׳אט ושיחות (סינון מדיה זמין)"),
        entry("com.whatsapp.w4b", "WhatsApp Business", TIER_LITE, Category.MESSAGING, "Business messaging & calls", "וואטסאפ לעסקים"),
        entry("com.google.android.gm", "Gmail", TIER_LITE, Category.MESSAGING, "Email by Google", "דוא״ל Gmail"),
        entry("com.microsoft.office.outlook", "Microsoft Outlook", TIER_LITE, Category.MESSAGING, "Work email & calendar", "דוא״ל ויומן לעבודה"),
        entry("com.fsck.k9", "Thunderbird / K-9 Mail", TIER_LITE, Category.MESSAGING, "Open-source private email client", "לקוח דוא״ל בקוד פתוח"),
        entry("org.thoughtcrime.securesms", "Signal", TIER_LITE, Category.MESSAGING, "Private encrypted messaging", "הודעות מוצפנות ופרטיות"),
        entry("com.google.android.apps.dynamite", "Google Chat", TIER_LITE, Category.MESSAGING, "Team messaging & spaces", "צ׳אט צוותי וחדרים"),
        entry("com.google.android.apps.tachyon", "Google Meet", TIER_LITE, Category.MESSAGING, "Voice & video meetings", "שיחות ופגישות"),
        entry("us.zoom.videomeetings", "Zoom", TIER_LITE, Category.MESSAGING, "Video & audio meetings", "פגישות ושיחות עבודה"),
        entry("com.microsoft.teams", "Microsoft Teams", TIER_LITE, Category.MESSAGING, "Workplace chat & meetings", "צ׳אט ופגישות ארגוניות"),
        entry("com.Slack", "Slack", TIER_LITE, Category.MESSAGING, "Team channels & direct messages", "ערוצי עבודה והודעות")
    )

    val APPS: List<StoreApp> = CATALOG.map { it.app }

    val META_BY_PKG: Map<String, CatalogMeta> = CATALOG.associateBy { it.app.packageName }

    fun categoryOf(packageName: String): Category =
        META_BY_PKG[packageName]?.category ?: Category.UTILITIES

    fun summaryFor(packageName: String, isHebrew: Boolean): String {
        val meta = META_BY_PKG[packageName] ?: return ""
        return if (isHebrew) meta.summaryHe else meta.summaryEn
    }
}
