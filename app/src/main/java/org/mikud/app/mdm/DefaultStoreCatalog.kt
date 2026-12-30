package org.mikud.app.mdm

import org.mikud.app.mdm.PlayStoreCatalog.ACCESS_FULL
import org.mikud.app.mdm.PlayStoreCatalog.ACCESS_NO_WEB
import org.mikud.app.mdm.PlayStoreCatalog.StoreApp
import org.mikud.app.mdm.PlayStoreCatalog.TIER_KOSHER
import org.mikud.app.mdm.PlayStoreCatalog.TIER_LITE
import org.mikud.app.mdm.PlayStoreCatalog.TIER_WORK

/**
 * Built-in lean modular Store catalog used when no local override is saved.
 *
 * Strictly kosher-safe:
 *  - ZERO web browsers
 *  - ZERO social media feeds or video platforms
 *  - ZERO shopping / unmoderated image-feed apps
 *  - ZERO alternative app stores
 *  - ZERO private/owner backend dependencies
 *
 * Modular [ProfileBundle] memberships:
 *  - [ProfileBundle.KOSHER] (10 apps): prayer/calendar/Torah basics + clean offline tools.
 *  - [ProfileBundle.NIVUT] (9 apps): navigation, ride-hailing, transit & parking.
 *  - [ProfileBundle.MUSIC] (3 apps): curated kosher Jewish music apps.
 *  - [ProfileBundle.COMPLETE] (6 apps): Gmail, Google Chat, Drive, Keep, Meet, Find Hub.
 *  - [ProfileBundle.WHATSAPP] (1 app): WhatsApp.
 *  - [ProfileBundle.CATALOG_ONLY]: other clean kosher Israeli/utility/work/finance/health apps
 *    available only via manual custom selection or catalog browsing.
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
        MESSAGING,
        ARGENTINA
    }

    enum class ProfileBundle(val id: String) {
        KOSHER("kosher"),
        NIVUT("nivut"),
        MUSIC("music"),
        COMPLETE("complete"),
        WHATSAPP("whatsapp"),
        CATALOG_ONLY("catalog_only");

        companion object {
            fun fromId(raw: String?): ProfileBundle? {
                val clean = raw?.trim()?.lowercase() ?: return null
                return entries.firstOrNull { it.id == clean }
            }
        }
    }

    data class CatalogMeta(
        val app: StoreApp,
        val category: Category,
        val summaryEn: String,
        val summaryHe: String,
        val bundle: ProfileBundle = app.bundle
    )

    private fun tierForBundle(bundle: ProfileBundle): Int = when (bundle) {
        ProfileBundle.KOSHER -> TIER_KOSHER
        ProfileBundle.NIVUT, ProfileBundle.MUSIC, ProfileBundle.CATALOG_ONLY -> TIER_WORK
        ProfileBundle.COMPLETE, ProfileBundle.WHATSAPP -> TIER_LITE
    }

    private fun entry(
        pkg: String,
        label: String,
        bundle: ProfileBundle,
        category: Category,
        summaryEn: String,
        summaryHe: String,
        access: String = ACCESS_FULL
    ): CatalogMeta = CatalogMeta(
        app = StoreApp(
            packageName = pkg,
            label = label,
            tier = tierForBundle(bundle),
            access = access,
            allow = emptyList(),
            block = emptyList(),
            iconUrl = null,
            extra = false,
            status = PlayStoreCatalog.STATUS_ENABLED,
            bundle = bundle
        ),
        category = category,
        summaryEn = summaryEn,
        summaryHe = summaryHe,
        bundle = bundle
    )

    val CATALOG: List<CatalogMeta> = listOf(
        // ── KOSHER (10 apps) ──
        entry("tfilon.tfilon", "Siddur Tfilon", ProfileBundle.KOSHER, Category.JEWISH, "Complete daily Siddur & prayers", "סידור תפילה מלא ליומיום"),
        entry("com.lionscribe.hebdate", "HebDate", ProfileBundle.KOSHER, Category.JEWISH, "Hebrew calendar, parasha & holidays", "לוח עברי, פרשת שבוע וחגים"),
        entry("net.sf.times", "Zmanim", ProfileBundle.KOSHER, Category.JEWISH, "Accurate Halachic times by location", "זמני היום ההלכתיים לפי מיקום"),
        entry("org.breezyweather", "Breezy Weather", ProfileBundle.KOSHER, Category.UTILITIES, "Clean ad-free weather & forecast", "תחזית מזג אוויר נקייה ללא פרסומות"),
        entry("com.gitlab.mudlej.MjPdfReader", "MJ PDF Reader", ProfileBundle.KOSHER, Category.UTILITIES, "Clean ad-free offline PDF reader", "קורא PDF נקי ללא פרסומות"),
        entry("com.google.android.inputmethod.latin", "Gboard", ProfileBundle.KOSHER, Category.UTILITIES, "Multilingual keyboard (GIFs filtered)", "מקלדת רב-לשונית (ללא GIF)"),
        entry("in.krosbits.musicolet", "Musicolet", ProfileBundle.KOSHER, Category.MEDIA, "Ad-free offline local music player", "נגן מוזיקה מקומי אופליין ללא פרסומות"),
        entry("org.chabad.tehillim", "Tehillim", ProfileBundle.KOSHER, Category.JEWISH, "Daily Tehillim & prayers offline", "ספר תהילים מלא ונוח לקריאה"),
        entry("ru.zdevs.zarchiver", "ZArchiver", ProfileBundle.KOSHER, Category.UTILITIES, "Simple archive & file manager", "ניהול קבצים וארכיונים במכשיר"),
        entry("com.google.android.apps.translate", "Google Translate", ProfileBundle.KOSHER, Category.UTILITIES, "Instant text, voice & camera translation", "תרגום טקסט, קול ומצלמה"),

        // ── NIVUT (9 apps) ──
        entry("com.waze", "Waze", ProfileBundle.NIVUT, Category.TRANSPORT, "Live GPS navigation & traffic alerts", "ניווט GPS חי והתראות תנועה", ACCESS_NO_WEB),
        entry("com.ubercab", "Uber", ProfileBundle.NIVUT, Category.TRANSPORT, "Ride-hailing & airport trips", "הזמנת נסיעות ותחבורה"),
        entry("com.tranzmate", "Moovit", ProfileBundle.NIVUT, Category.TRANSPORT, "Public transit routes & live schedules", "מסלולי תחבורה ציבורית בזמן אמת"),
        entry("com.unicell.pangoandroid", "Pango", ProfileBundle.NIVUT, Category.TRANSPORT, "Smart parking & vehicle services", "חניה חכמה ושירותי רכב"),
        entry("com.thetransitapp.droid", "Transit", ProfileBundle.NIVUT, Category.TRANSPORT, "Real-time bus & rail arrivals", "זמני הגעה של אוטובוסים ורכבות"),
        entry("com.pcentra.ravkavonlinemobile", "Rav-Kav Online", ProfileBundle.NIVUT, Category.TRANSPORT, "Load & check your Rav-Kav card", "טעינה ובדיקת כרטיס רב-קו"),
        entry("co.hopon.client", "HopOn Rav-Pass", ProfileBundle.NIVUT, Category.TRANSPORT, "Pay for public transport with your phone", "תשלום בתחבורה ציבורית מהנייד"),
        entry("com.gettaxi.android", "Gett", ProfileBundle.NIVUT, Category.TRANSPORT, "Order licensed taxis in seconds", "הזמנת מוניות במהירות"),
        entry("air.com.cellogroup.Cellopark", "Cello", ProfileBundle.NIVUT, Category.TRANSPORT, "Parking payments across Israel", "תשלום חניה בכל הארץ"),

        // ── MUSIC (3 apps) ──
        entry("fm.jewishmusic.application", "Zing", ProfileBundle.MUSIC, Category.MEDIA, "Curated Jewish music streaming", "מוזיקה יהודית מסוננת"),
        entry("com.lomdaat.apps.music", "Jusic", ProfileBundle.MUSIC, Category.MEDIA, "Jewish music & playlists", "מוזיקה יהודית ופלייליסטים"),
        entry("app.tfs.music", "24Six Music", ProfileBundle.MUSIC, Category.MEDIA, "Kosher Jewish music & podcasts", "מוזיקה ופודקאסטים כשרים"),

        // ── COMPLETE (6 apps — inherits KOSHER + NIVUT + MUSIC) ──
        entry("com.google.android.gm", "Gmail", ProfileBundle.COMPLETE, Category.MESSAGING, "Email by Google", "דוא״ל Gmail"),
        entry("com.google.android.apps.dynamite", "Google Chat", ProfileBundle.COMPLETE, Category.MESSAGING, "Team messaging & spaces", "צ׳אט צוותי וחדרים"),
        entry("com.google.android.apps.docs", "Google Drive", ProfileBundle.COMPLETE, Category.WORK, "Cloud file storage & sharing", "אחסון ושיתוף קבצים בענן"),
        entry("com.google.android.keep", "Google Keep", ProfileBundle.COMPLETE, Category.UTILITIES, "Notes, checklists & voice memos", "פתקים, רשימות ותזכורות"),
        entry("com.google.android.apps.tachyon", "Google Meet", ProfileBundle.COMPLETE, Category.MESSAGING, "Voice & video meetings", "שיחות ופגישות"),
        entry("com.google.android.apps.adm", "Google Find Hub", ProfileBundle.COMPLETE, Category.UTILITIES, "Locate, ring or lock a lost phone", "איתור ונעילת מכשיר אבוד"),

        // ── WHATSAPP (1 app) ──
        entry("com.whatsapp", "WhatsApp", ProfileBundle.WHATSAPP, Category.MESSAGING, "Chat & calls (Status & Channels filtered)", "צ׳אט ושיחות (סטטוס וערוצים חסומים)"),

        // ── CATALOG_ONLY (Clean kosher apps available manually / in Custom mode) ──
        // Transport & Navigation
        entry("com.moblin.israeltrain", "Israel Railways", ProfileBundle.CATALOG_ONLY, Category.TRANSPORT, "Train schedules & station updates", "לוחות זמנים של רכבת ישראל"),
        entry("com.google.android.apps.maps", "Google Maps", ProfileBundle.CATALOG_ONLY, Category.TRANSPORT, "Maps & places (photos DNS-filtered)", "מפות ומסלולים (תמונות מסוננות)"),

        // Jewish & Torah
        entry("org.sefaria.sefaria", "Sefaria", ProfileBundle.CATALOG_ONLY, Category.JEWISH, "Open library of Torah & Jewish texts", "ספריית ספרי קודש ומקורות"),

        // Clean Utilities & Safety
        entry("com.google.android.calendar", "Google Calendar", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Schedules, events & reminders", "יומן, אירועים ותזכורות"),
        entry("com.google.android.contacts", "Google Contacts", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Sync & back up your contacts", "ניהול וגיבוי אנשי קשר"),
        entry("com.google.android.projection.gearhead", "Android Auto", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Use Waze & calls on car display", "חיבור ווייז ושיחות למסך הרכב"),
        entry("com.duokan.phone.remotecontroller", "Mi Remote", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Infrared remote for AC & appliances", "שלט אינפרא-אדום למזגן ומכשירים"),
        entry("com.google.android.apps.walletnfcrel", "Google Wallet", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Tap-to-pay cards & digital passes", "תשלום ללא מגע וכרטיסים"),
        entry("com.google.android.apps.authenticator2", "Google Authenticator", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Two-factor security codes", "קודי אימות דו-שלבי"),
        entry("com.azure.authenticator", "Microsoft Authenticator", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Work & cloud 2FA sign-in codes", "קודי אימות ואבטחה לעבודה"),
        entry("com.akylas.documentscanner", "OSS Document Scanner", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Open-source offline PDF document scanner", "סורק מסמכים נקי בקוד פתוח"),
        entry("de.ph1b.audiobook", "Voice Audiobook Player", ProfileBundle.CATALOG_ONLY, Category.MEDIA, "Minimal offline audiobook player", "נגן ספרי שמע מקומי נקי"),
        entry("com.alert.meserhadash", "Home Front Command", ProfileBundle.CATALOG_ONLY, Category.GOVERNMENT, "Official emergency alerts (Pikud HaOref)", "התרעות פיקוד העורף הרשמיות"),
        entry("org.fossify.voicerecorder", "Fossify Voice Recorder", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Simple ad-free audio recorder", "מקליט קול נקי ללא פרסומות"),
        entry("org.fossify.notes", "Fossify Notes", ProfileBundle.CATALOG_ONLY, Category.UTILITIES, "Clean offline notes & checklists", "פתקים ורשימות אופליין ללא פרסומות"),

        // Banking, Payments & Cards
        entry("com.bnhp.payments.paymentsapp", "bit", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Instant mobile money transfers", "העברות כספים מהירות"),
        entry("com.payboxapp", "PayBox", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Group payments & digital wallet", "תשלומים קבוצתיים וארנק דיגיטלי"),
        entry("com.pepper.ldb", "Pepper", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Mobile digital banking", "בנקאות דיגיטלית בנייד"),
        entry("com.ideomobile.hapoalim", "Bank Hapoalim", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Manage your Hapoalim account", "ניהול חשבון בנק הפועלים"),
        entry("com.leumi.leumiwallet", "Bank Leumi", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Manage your Leumi account", "ניהול חשבון בנק לאומי"),
        entry("com.ideomobile.discount", "Discount Bank", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Discount mobile banking", "ניהול חשבון בנק דיסקונט"),
        entry("com.MizrahiTefahot.nh", "Mizrahi-Tefahot", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Mizrahi-Tefahot account & services", "בנקאות מזרחי-טפחות"),
        entry("com.fibi.nativeapp", "First International", ProfileBundle.CATALOG_ONLY, Category.BANKING, "FIBI mobile banking", "הבנק הבינלאומי בנייד"),
        entry("com.ideomobile.mercantile", "Mercantile", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Mercantile Bank account access", "ניהול חשבון בנק מרכנתיל"),
        entry("il.co.yahav.mobbanking", "Bank Yahav", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Bank Yahav mobile banking", "בנק יהב בנייד"),
        entry("com.ubank.nativeapp", "UBank", ProfileBundle.CATALOG_ONLY, Category.BANKING, "UBank account & investments", "יו-בנק בנייד"),
        entry("com.masad.nativeapp", "Bank Massad", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Bank Massad mobile app", "בנק מסד בנייד"),
        entry("com.ideomobile.leumicard", "Max", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Max credit cards & spending", "כרטיסי אשראי ופירוט Max"),
        entry("com.isracard.hatavot", "Isracard", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Isracard credit cards & bills", "כרטיסי אשראי ישראכרט"),
        entry("com.onoapps.cal4u", "Cal4U", ProfileBundle.CATALOG_ONLY, Category.BANKING, "Cal credit cards & charges", "ניהול כרטיסי אשראי כאל"),

        // Health & Government
        entry("clalit.android", "Clalit", ProfileBundle.CATALOG_ONLY, Category.HEALTH, "Appointments, labs & prescriptions", "תורים, בדיקות ומרשמים בכללית"),
        entry("com.ideomobile.maccabi", "Maccabi", ProfileBundle.CATALOG_ONLY, Category.HEALTH, "Maccabi Healthcare services", "שירותי בריאות מכבי"),
        entry("org.meuhedet.android", "Meuhedet", ProfileBundle.CATALOG_ONLY, Category.HEALTH, "Meuhedet clinics & doctor visits", "שירותי קופת חולים מאוחדת"),
        entry("leumit.mobile", "Leumit", ProfileBundle.CATALOG_ONLY, Category.HEALTH, "Leumit Health Services app", "שירותי קופת חולים לאומית"),
        entry("com.israelpost.israelpost", "Israel Post", ProfileBundle.CATALOG_ONLY, Category.GOVERNMENT, "Track packages & book branch visits", "מעקב משלוחים ותורים בדואר"),
        entry("com.govil.mygov", "MyGov (gov.il)", ProfileBundle.CATALOG_ONLY, Category.GOVERNMENT, "Official government services portal", "שירותים ממשלתיים רשמיים"),

        // Office & Work
        entry("com.google.android.apps.docs.editors.docs", "Google Docs", ProfileBundle.CATALOG_ONLY, Category.WORK, "Create & edit documents", "יצירה ועריכת מסמכים"),
        entry("com.google.android.apps.docs.editors.sheets", "Google Sheets", ProfileBundle.CATALOG_ONLY, Category.WORK, "Spreadsheets & formulas on the go", "גיליונות אלקטרוניים וטבלאות"),
        entry("com.google.android.apps.docs.editors.slides", "Google Slides", ProfileBundle.CATALOG_ONLY, Category.WORK, "View & edit presentations", "צפייה ועריכת מצגות"),
        entry("com.microsoft.office.officehubrow", "Microsoft 365", ProfileBundle.CATALOG_ONLY, Category.WORK, "Word, Excel & PowerPoint in one app", "מסמכי אופיס בקובץ אחד"),
        entry("com.adobe.reader", "Adobe Acrobat", ProfileBundle.CATALOG_ONLY, Category.WORK, "View, annotate & sign PDFs", "צפייה, הערות וחתימה על PDF"),
        entry("com.dropbox.android", "Dropbox", ProfileBundle.CATALOG_ONLY, Category.WORK, "Cloud folders & team files", "תיקיות ענן ושיתוף קבצים"),
        entry("com.anydesk.anydeskandroid", "AnyDesk", ProfileBundle.CATALOG_ONLY, Category.WORK, "Remote desktop support", "שליטה ותמיכה מרחוק"),
        entry("com.tuya.smartlife", "Smart Life", ProfileBundle.CATALOG_ONLY, Category.WORK, "Smart home lights, AC & sensors", "בית חכם, מזגנים וחיישנים"),
        entry("com.google.android.apps.chromecast.app", "Google Home", ProfileBundle.CATALOG_ONLY, Category.WORK, "Manage smart home devices", "ניהול מכשירי בית חכם"),

        // Clean Offline Media Tools
        entry("com.rhmsoft.pulsar", "Pulsar Music Player", ProfileBundle.CATALOG_ONLY, Category.MEDIA, "Offline local MP3 music player", "נגן מוזיקה מקומי אופליין"),
        entry("org.videolan.vlc", "VLC", ProfileBundle.CATALOG_ONLY, Category.MEDIA, "Local audio & video media player", "נגן מדיה מקומי"),
        entry("com.shazam.android", "Shazam", ProfileBundle.CATALOG_ONLY, Category.MEDIA, "Identify songs playing around you", "זיהוי שירים"),

        // Optional Messaging & Work Mail
        entry("com.whatsapp.w4b", "WhatsApp Business", ProfileBundle.CATALOG_ONLY, Category.MESSAGING, "Business messaging & calls", "וואטסאפ לעסקים"),
        entry("com.microsoft.office.outlook", "Microsoft Outlook", ProfileBundle.CATALOG_ONLY, Category.MESSAGING, "Work email & calendar", "דוא״ל ויומן לעבודה"),
        entry("com.fsck.k9", "Thunderbird / K-9 Mail", ProfileBundle.CATALOG_ONLY, Category.MESSAGING, "Open-source private email client", "לקוח דוא״ל בקוד פתוח"),
        entry("org.thoughtcrime.securesms", "Signal", ProfileBundle.CATALOG_ONLY, Category.MESSAGING, "Private encrypted messaging", "הודעות מוצפנות ופרטיות"),
        entry("us.zoom.videomeetings", "Zoom", ProfileBundle.CATALOG_ONLY, Category.MESSAGING, "Video & audio meetings", "פגישות ושיחות עבודה"),
        entry("com.microsoft.teams", "Microsoft Teams", ProfileBundle.CATALOG_ONLY, Category.MESSAGING, "Workplace chat & meetings", "צ׳אט ופגישות ארגוניות"),
        entry("com.Slack", "Slack", ProfileBundle.CATALOG_ONLY, Category.MESSAGING, "Team channels & direct messages", "ערוצי עבודה והודעות"),

        // Argentina (catalog-only — never added to default profiles)
        entry("com.beatmobile.ak", "Ajdut Kosher", ProfileBundle.CATALOG_ONLY, Category.ARGENTINA, "Kosher guide & product list in Argentina", "מדריך כשרות ורשימת מוצרים בארגנטינה"),
        entry("ar.vaad.catalogo.app", "Iahadut HaTorah", ProfileBundle.CATALOG_ONLY, Category.ARGENTINA, "Kosher certification catalog & directory", "קטלוג כשרות ומוצרים יהדות התורה"),
        entry("com.didiglobal.passenger", "DiDi", ProfileBundle.CATALOG_ONLY, Category.ARGENTINA, "Ride-hailing without embedded web", "הזמנת נסיעות ללא דפדפן פנימי", ACCESS_NO_WEB),
        entry("com.mercadopago.wallet", "Mercado Pago", ProfileBundle.CATALOG_ONLY, Category.ARGENTINA, "Digital wallet, QR payments & transfers", "ארנק דיגיטלי, תשלומי QR והעברות"),
        entry("ar.com.bancar.uala", "Ualá", ProfileBundle.CATALOG_ONLY, Category.ARGENTINA, "Digital account, card & payments", "חשבון דיגיטלי, כרטיס ותשלומים"),
        entry("ar.com.personalpay", "Personal Pay", ProfileBundle.CATALOG_ONLY, Category.ARGENTINA, "Digital wallet & bill payments", "ארנק דיגיטלי ותשלום חשבונות"),
        entry("com.brubank", "Brubank", ProfileBundle.CATALOG_ONLY, Category.ARGENTINA, "Digital bank in Argentina", "בנק דיגיטלי בארגנטינה"),
        entry("com.mosync.app_Banco_Galicia", "Banco Galicia", ProfileBundle.CATALOG_ONLY, Category.ARGENTINA, "Banco Galicia mobile banking", "בנקאות בנייד של Banco Galicia"),
        entry("ar.com.santander.rio.mbanking", "Santander", ProfileBundle.CATALOG_ONLY, Category.ARGENTINA, "Santander Argentina mobile banking", "בנקאות בנייד של Santander ארגנטינה")
    )

    val APPS: List<StoreApp> = CATALOG.map { it.app }

    val META_BY_PKG: Map<String, CatalogMeta> = CATALOG.associateBy { it.app.packageName }

    fun bundleOf(packageName: String): ProfileBundle =
        META_BY_PKG[packageName]?.bundle ?: ProfileBundle.CATALOG_ONLY

    fun packagesInBundle(bundle: ProfileBundle): List<String> =
        CATALOG.filter { it.bundle == bundle }.map { it.app.packageName }

    fun packagesInCategory(category: Category): List<String> =
        CATALOG.filter { it.category == category }.map { it.app.packageName }

    fun categoryOf(packageName: String): Category =
        META_BY_PKG[packageName]?.category ?: Category.UTILITIES

    fun summaryFor(packageName: String, isHebrew: Boolean): String {
        val meta = META_BY_PKG[packageName] ?: return ""
        return if (isHebrew) meta.summaryHe else meta.summaryEn
    }
}
