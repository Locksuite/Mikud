package org.mikud.app.mdm

import org.mikud.app.mdm.PlayStoreCatalog.ACCESS_FULL
import org.mikud.app.mdm.PlayStoreCatalog.ACCESS_NO_WEB
import org.mikud.app.mdm.PlayStoreCatalog.StoreApp
import org.mikud.app.mdm.PlayStoreCatalog.TIER_KOSHER
import org.mikud.app.mdm.PlayStoreCatalog.TIER_LITE
import org.mikud.app.mdm.PlayStoreCatalog.TIER_WORK

/**
 * Built-in curated 3-tier Store catalog used when no remote override is saved locally.
 *
 * Strictly international/kosher-safe:
 *  - ZERO web browsers
 *  - ZERO social media feeds or video platforms
 *  - ZERO alternative app stores
 *  - ZERO private/owner backend dependencies
 *
 * Tiers are cumulative:
 *  - Tier 1 (Kosher): essential banking, health, transport, government, email, navigation, utilities.
 *  - Tier 2 (Work): Tier 1 + messaging, office/cloud, meetings, productivity.
 *  - Tier 3 (Lite): Tiers 1–2 + music, media tools (with DNS media filters), shopping (no-images toggles), study.
 */
object DefaultStoreCatalog {

    private fun app(
        pkg: String,
        label: String,
        tier: Int,
        access: String = ACCESS_FULL
    ): StoreApp = StoreApp(
        packageName = pkg,
        label = label,
        tier = tier,
        access = access,
        allow = emptyList(),
        block = emptyList(),
        iconUrl = null,
        extra = false,
        status = PlayStoreCatalog.STATUS_ENABLED
    )

    val APPS: List<StoreApp> = listOf(
        // ── Tier 1: Kosher (Banking, Health, Transport, Gov, Essential Utilities) ──
        app("com.ideomobile.hapoalim", "Bank Hapoalim", TIER_KOSHER),
        app("com.leumi.leumiwallet", "Bank Leumi", TIER_KOSHER),
        app("com.ideomobile.discount", "Discount Bank", TIER_KOSHER),
        app("com.mizrahi.android", "Mizrahi Tefahot", TIER_KOSHER),
        app("com.pepper.banking", "Pepper", TIER_KOSHER),
        app("com.bnhp.payments.paymentsapp", "bit", TIER_KOSHER),
        app("com.payboxapp", "PayBox", TIER_KOSHER),
        app("com.isracard.android", "Isracard", TIER_KOSHER),
        app("com.leumicard.lc", "Max", TIER_KOSHER),
        app("com.cal.android", "Cal", TIER_KOSHER),
        app("com.maccabi.maccabiapp", "Maccabi Health", TIER_KOSHER),
        app("com.clalit.mobile", "Clalit", TIER_KOSHER),
        app("com.meuhedet.app", "Meuhedet", TIER_KOSHER),
        app("com.leumit.mobile", "Leumit", TIER_KOSHER),
        app("com.tranzmate", "Moovit", TIER_KOSHER),
        app("com.hopon.ravpass", "Rav-Pass", TIER_KOSHER),
        app("com.hopon.app", "HopOn", TIER_KOSHER),
        app("com.unicell.pangoandroid", "Pango", TIER_KOSHER),
        app("com.cellopark.android", "Cello", TIER_KOSHER),
        app("il.co.rail.mobile", "Israel Railways", TIER_KOSHER),
        app("il.gov.app", "Gov.il", TIER_KOSHER),
        app("il.co.israelpost.app", "Israel Post", TIER_KOSHER),
        app("com.waze", "Waze", TIER_KOSHER, ACCESS_NO_WEB),
        app("com.google.android.gm", "Gmail", TIER_KOSHER),
        app("com.google.android.calendar", "Google Calendar", TIER_KOSHER),
        app("com.google.android.contacts", "Google Contacts", TIER_KOSHER),
        app("com.google.android.keep", "Google Keep", TIER_KOSHER),
        app("com.google.android.apps.translate", "Google Translate", TIER_KOSHER),
        app("com.google.android.apps.adm", "Find My Device", TIER_KOSHER),
        app("com.google.android.projection.gearhead", "Android Auto", TIER_KOSHER),
        app("com.hebdate.android", "HebDate", TIER_KOSHER),
        app("com.azure.authenticator", "Microsoft Authenticator", TIER_KOSHER),
        app("com.google.android.apps.authenticator2", "Google Authenticator", TIER_KOSHER),

        // ── Tier 2: Work (Messaging, Office, Meetings, Navigation, Smart Home) ──
        app("com.whatsapp", "WhatsApp", TIER_WORK),
        app("com.whatsapp.w4b", "WhatsApp Business", TIER_WORK),
        app("com.google.android.apps.docs", "Google Drive", TIER_WORK),
        app("com.google.android.apps.docs.editors.docs", "Google Docs", TIER_WORK),
        app("com.google.android.apps.docs.editors.sheets", "Google Sheets", TIER_WORK),
        app("com.google.android.apps.tachyon", "Google Meet", TIER_WORK),
        app("com.google.android.apps.dynamite", "Google Chat", TIER_WORK),
        app("us.zoom.videomeetings", "Zoom", TIER_WORK),
        app("com.microsoft.teams", "Microsoft Teams", TIER_WORK),
        app("com.microsoft.office.outlook", "Microsoft Outlook", TIER_WORK),
        app("com.adobe.reader", "Adobe Acrobat", TIER_WORK),
        app("com.google.android.apps.maps", "Google Maps", TIER_WORK),
        app("com.gettaxi.android", "Gett", TIER_WORK),
        app("com.ubercab", "Uber", TIER_WORK),
        app("com.tuya.smartlife", "Smart Life", TIER_WORK),
        app("com.google.android.apps.chromecast.app", "Google Home", TIER_WORK),
        app("com.Slack", "Slack", TIER_WORK),
        app("com.dropbox.android", "Dropbox", TIER_WORK),
        app("com.anydesk.anydeskandroid", "AnyDesk", TIER_WORK),

        // ── Tier 3: Lite (Music, Tools, Shopping, Learning) ──
        app("com.zing.jewishmusic", "Zing Music", TIER_LITE),
        app("com.tfs.app", "24Six", TIER_LITE),
        app("com.spotify.music", "Spotify", TIER_LITE),
        app("com.rhmsoft.pulsar", "Pulsar Music Player", TIER_LITE),
        app("org.videolan.vlc", "VLC", TIER_LITE),
        app("com.camerasideas.instashot", "InShot", TIER_LITE),
        app("org.thoughtcrime.securesms", "Signal", TIER_LITE),
        app("com.zzkko", "SHEIN", TIER_LITE),
        app("com.alibaba.aliexpresshd", "AliExpress", TIER_LITE),
        app("com.vorwerk.cookidoo", "Cookidoo", TIER_LITE),
        app("air.com.myheritage.mobile", "MyHeritage", TIER_LITE),
        app("org.sefaria.sefaria", "Sefaria", TIER_LITE),
        app("com.duolingo", "Duolingo", TIER_LITE),
        app("com.shazam.android", "Shazam", TIER_LITE)
    )
}
