package org.mikud.app.mdm

/**
 * Local catalog of popular Israeli apps for the Profile 2 internet allowlist and Safe Google Play.
 *
 * Every package identifier below has been verified against Google Play Store listings.
 */
object IsraeliAppCatalog {

    enum class Category { PAYMENTS, BANKS, CARDS, HEALTH, TRANSPORT, GOVERNMENT }

    data class Suggestion(
        val packageName: String,
        /** Display brand name. */
        val label: String,
        val category: Category,
        /** True when verified against the official Google Play listing. */
        val confident: Boolean
    )

    val SUGGESTIONS: List<Suggestion> = listOf(
        // Payments
        Suggestion("com.bnhp.payments.paymentsapp", "Bit", Category.PAYMENTS, true),
        Suggestion("com.payboxapp", "PayBox", Category.PAYMENTS, true),
        Suggestion("com.pepper.ldb", "Pepper", Category.PAYMENTS, true),
        // Banks
        Suggestion("com.ideomobile.hapoalim", "Bank Hapoalim", Category.BANKS, true),
        Suggestion("com.leumi.leumiwallet", "Bank Leumi", Category.BANKS, true),
        Suggestion("com.ideomobile.discount", "Discount Bank", Category.BANKS, true),
        Suggestion("com.MizrahiTefahot.nh", "Mizrahi-Tefahot", Category.BANKS, true),
        Suggestion("com.fibi.nativeapp", "First International (FIBI)", Category.BANKS, true),
        Suggestion("com.ideomobile.mercantile", "Mercantile", Category.BANKS, true),
        Suggestion("il.co.yahav.mobbanking", "Bank Yahav", Category.BANKS, true),
        Suggestion("com.ubank.nativeapp", "UBank", Category.BANKS, true),
        Suggestion("com.masad.nativeapp", "Bank Massad", Category.BANKS, true),
        // Credit Cards
        Suggestion("com.ideomobile.leumicard", "Max", Category.CARDS, true),
        Suggestion("com.isracard.hatavot", "Isracard", Category.CARDS, true),
        Suggestion("com.onoapps.cal4u", "Cal (Cal4U)", Category.CARDS, true),
        // Health (HMOs / Kupot Holim)
        Suggestion("clalit.android", "Clalit", Category.HEALTH, true),
        Suggestion("com.ideomobile.maccabi", "Maccabi", Category.HEALTH, true),
        Suggestion("org.meuhedet.android", "Meuhedet", Category.HEALTH, true),
        Suggestion("leumit.mobile", "Leumit", Category.HEALTH, true),
        // Transport & Parking
        Suggestion("com.tranzmate", "Moovit", Category.TRANSPORT, true),
        Suggestion("com.pcentra.ravkavonlinemobile", "Rav-Kav Online", Category.TRANSPORT, true),
        Suggestion("co.hopon.client", "HopOn Rav-Pass", Category.TRANSPORT, true),
        Suggestion("com.gettaxi.android", "Gett", Category.TRANSPORT, true),
        Suggestion("com.unicell.pangoandroid", "Pango", Category.TRANSPORT, true),
        Suggestion("air.com.cellogroup.Cellopark", "Cello (Cellopark)", Category.TRANSPORT, true),
        Suggestion("com.moblin.israeltrain", "Israel Railways (Rakevet Israel)", Category.TRANSPORT, true),
        // Government & Postal Services
        Suggestion("com.israelpost.israelpost", "Israel Post (Doar Israel)", Category.GOVERNMENT, true),
        Suggestion("com.govil.mygov", "MyGov (gov.il)", Category.GOVERNMENT, true)
    )

    fun byPackage(packageName: String): Suggestion? = SUGGESTIONS.firstOrNull { it.packageName == packageName }

    /** Suggestions not yet included in the user's allowlist. */
    fun notYetIn(userList: Collection<String>): List<Suggestion> {
        val set = userList.toSet()
        return SUGGESTIONS.filter { it.packageName !in set }
    }

    /** Unverified package entries (empty once all Play listings are verified). */
    fun unverified(): List<Suggestion> = SUGGESTIONS.filter { !it.confident }
}
