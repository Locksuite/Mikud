package org.mikud.app.dns

import android.content.Context
import org.mikud.app.util.PrefsHelper

class DomainRuleManager(
    private val context: Context,
    private val engine: DomainRuleEngine
) {
    constructor(context: Context) : this(
        context,
        try {
            org.mikud.app.MikudApplication.domainRuleEngine
        } catch (_: Throwable) {
            DomainRuleEngine()
        }
    )

    private fun prefs() = PrefsHelper.getMdmPrefs(context)

    private fun readSet(key: String): MutableSet<String> =
        (prefs().getStringSet(key, emptySet()) ?: emptySet()).toMutableSet()

    /** Carga las reglas desde SharedPreferences y actualiza el engine. */
    fun loadRules() {
        val map = mutableMapOf<String, RuleType>()
        for ((type, key) in KEY_BY_TYPE) {
            for (d in readSet(key)) map[normalizeDomain(d)] = type
        }
        engine.updateRules(map)
    }

    /**
     * Fija una regla para el dominio. Un dominio solo puede tener UNA regla
     * activa a la vez: al fijarla se lo saca de los otros 3 conjuntos (normal
     * bloqueado/permitido, forzado bloqueado/permitido) para que no queden
     * estados contradictorios guardados en simultaneo. Tambien se asegura de
     * que la VPN este corriendo: antes, si esta era la UNICA politica activa
     * (sin webview bloqueado, sin adblock, sin gifs), la regla quedaba
     * guardada pero nunca se aplicaba hasta el proximo reinicio del equipo.
     */
    fun setRule(domain: String, rule: RuleType) {
        val normalized = normalizeDomain(domain)
        val editor = prefs().edit()
        for ((type, key) in KEY_BY_TYPE) {
            val set = readSet(key)
            if (type == rule) set.add(normalized) else set.remove(normalized)
            editor.putStringSet(key, set)
        }
        editor.apply()
        loadRules() // Recarga atomica del Trie
        refreshVpnState()
    }

    fun clearRule(domain: String) {
        val normalized = normalizeDomain(domain)
        val editor = prefs().edit()
        for (key in KEY_BY_TYPE.values) {
            val set = readSet(key)
            set.remove(normalized)
            editor.putStringSet(key, set)
        }
        editor.apply()
        loadRules()
        refreshVpnState()
    }

    private fun refreshVpnState() {
        try {
            if (org.mikud.app.receiver.BootReceiver.shouldVpnBeRunning(context)) {
                // : antes acá iba "RESTART_VPN", o sea que tocar UNA regla
                // DNS tiraba abajo el túnel entero. Rehacer el túnel para recargar un Trie
                // que se lee en memoria no aporta nada y sí cuesta: unos segundos sin que
                // ninguna app del equipo pueda resolver, más el riesgo de la carrera de
                // reestablecimiento que dejaba al equipo sin DNS (ver scheduleRestart
                // en MikudVpnService). "RELOAD_RULES" recarga en caliente, y si la VPN
                // no estaba corriendo la arranca igual.
                val vpnIntent = android.content.Intent(context, org.mikud.app.service.MikudVpnService::class.java).apply {
                    action = "RELOAD_RULES"
                }
                org.mikud.app.util.ManagedServiceStarter.start(context, vpnIntent)
            } else {
                // Usar stopService en lugar de startForegroundService("STOP_VPN") evita
                // ForegroundServiceDidNotStartInTimeException en Android 8+ cuando el servicio
                // no estaba activo o termina antes de promoverse a primer plano.
                context.stopService(
                    android.content.Intent(
                        context,
                        org.mikud.app.service.MikudVpnService::class.java
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    data class ImportResult(
        val addedAllowed: Int,
        val addedBlocked: Int,
        val skipped: Int
    )

    fun getAllRules(): Map<String, RuleType> {
        val map = mutableMapOf<String, RuleType>()
        for ((type, key) in KEY_BY_TYPE) {
            for (d in readSet(key)) map[normalizeDomain(d)] = type
        }
        return map
    }

    /** Exports current DNS allow/block rules (incl. forced rules) in [DomainRuleIo] `.txt` format. */
    fun exportRules(): String {
        val (allowed, blocked) = splitRulesFromPrefs(prefs())
        return DomainRuleIo.export(allowed, blocked)
    }

    /**
     * Imports validated allow/block rule sets into preferences, reloads the Trie atomically,
     * and refreshes the VPN state.
     *
     * When [replace] is `true`, all existing custom DNS rule sets (including `FORCE_*`) are
     * replaced by the validated imported sets. When `false`, imported entries are merged and
     * moved out of opposite sets. If a host appears in both inputs, block wins.
     */
    fun importRules(
        allowed: Set<String>,
        blocked: Set<String>,
        replace: Boolean = false
    ): ImportResult {
        var skipped = 0
        val validAllowed = LinkedHashSet<String>()
        val validBlocked = LinkedHashSet<String>()

        for (raw in allowed) {
            val host = DomainRuleIo.validateAllowHost(raw)
            if (host == null) skipped++ else validAllowed.add(host)
        }
        for (raw in blocked) {
            val host = DomainRuleIo.validateBlockHost(raw)
            if (host == null) skipped++ else validBlocked.add(host)
        }
        // Fail-closed conflict resolution: block wins over allow.
        validAllowed.removeAll(validBlocked)

        val newAllowed: MutableSet<String>
        val newBlocked: MutableSet<String>
        val newForceAllowed: MutableSet<String>
        val newForceBlocked: MutableSet<String>

        if (replace) {
            newAllowed = validAllowed.toMutableSet()
            newBlocked = validBlocked.toMutableSet()
            newForceAllowed = mutableSetOf()
            newForceBlocked = mutableSetOf()
        } else {
            newAllowed = readSet(KEY_ALLOWED).map(::normalizeDomain).filter { it.isNotEmpty() }.toMutableSet()
            newBlocked = readSet(KEY_BLOCKED).map(::normalizeDomain).filter { it.isNotEmpty() }.toMutableSet()
            newForceAllowed = readSet(KEY_FORCE_ALLOWED).map(::normalizeDomain).filter { it.isNotEmpty() }.toMutableSet()
            newForceBlocked = readSet(KEY_FORCE_BLOCKED).map(::normalizeDomain).filter { it.isNotEmpty() }.toMutableSet()

            for (d in validAllowed) {
                newBlocked.remove(d)
                newForceBlocked.remove(d)
                newAllowed.add(d)
            }
            for (d in validBlocked) {
                newAllowed.remove(d)
                newForceAllowed.remove(d)
                newBlocked.add(d)
            }
        }

        prefs().edit()
            .putStringSet(KEY_ALLOWED, newAllowed)
            .putStringSet(KEY_BLOCKED, newBlocked)
            .putStringSet(KEY_FORCE_ALLOWED, newForceAllowed)
            .putStringSet(KEY_FORCE_BLOCKED, newForceBlocked)
            .apply()

        loadRules()
        refreshVpnState()
        return ImportResult(
            addedAllowed = validAllowed.size,
            addedBlocked = validBlocked.size,
            skipped = skipped
        )
    }

    companion object {
        private const val KEY_BLOCKED = "dns_custom_blocked_domains"
        private const val KEY_ALLOWED = "dns_custom_allowed_domains"
        private const val KEY_FORCE_BLOCKED = "dns_custom_force_blocked_domains"
        private const val KEY_FORCE_ALLOWED = "dns_custom_force_allowed_domains"

        private val KEY_BY_TYPE = mapOf(
            RuleType.BLOCK to KEY_BLOCKED,
            RuleType.ALLOW to KEY_ALLOWED,
            RuleType.FORCE_BLOCK to KEY_FORCE_BLOCKED,
            RuleType.FORCE_ALLOW to KEY_FORCE_ALLOWED
        )

        fun exportRules(context: Context): String =
            DomainRuleManager(context).exportRules()

        fun importRules(
            context: Context,
            allowed: Set<String>,
            blocked: Set<String>,
            replace: Boolean = false
        ): ImportResult = DomainRuleManager(context).importRules(allowed, blocked, replace)

        /**
         * Extrae en un único paso ligero los conjuntos de dominios permitidos y bloqueados
         * desde `SharedPreferences` (para Capa 3 IAB/WebView sin allocar en cada evento).
         */
        fun splitRulesFromPrefs(prefs: android.content.SharedPreferences): Pair<Set<String>, Set<String>> {
            val allowed = LinkedHashSet<String>()
            val blocked = LinkedHashSet<String>()
            for (d in prefs.getStringSet(KEY_ALLOWED, emptySet()) ?: emptySet()) {
                val n = normalizeDomain(d)
                if (n.isNotEmpty()) allowed.add(n)
            }
            for (d in prefs.getStringSet(KEY_FORCE_ALLOWED, emptySet()) ?: emptySet()) {
                val n = normalizeDomain(d)
                if (n.isNotEmpty()) allowed.add(n)
            }
            for (d in prefs.getStringSet(KEY_BLOCKED, emptySet()) ?: emptySet()) {
                val n = normalizeDomain(d)
                if (n.isNotEmpty()) blocked.add(n)
            }
            for (d in prefs.getStringSet(KEY_FORCE_BLOCKED, emptySet()) ?: emptySet()) {
                val n = normalizeDomain(d)
                if (n.isNotEmpty()) blocked.add(n)
            }
            return allowed to blocked
        }

        /**
         * Construye un [DomainRuleTrie] desde `SharedPreferences` preservando la precedencia
         * exacta (`FORCE_BLOCK` / `FORCE_ALLOW` sobre reglas normales y más específico gana).
         */
        fun buildRuleTrieFromPrefs(prefs: android.content.SharedPreferences): DomainRuleTrie {
            val map = LinkedHashMap<String, RuleType>()
            for ((type, key) in KEY_BY_TYPE) {
                for (d in prefs.getStringSet(key, emptySet()) ?: emptySet()) {
                    val n = normalizeDomain(d)
                    if (n.isNotEmpty()) map[n] = type
                }
            }
            return DomainRuleTrie.build(map)
        }
    }
}
