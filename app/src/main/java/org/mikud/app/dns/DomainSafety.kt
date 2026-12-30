package org.mikud.app.dns

/**
 * DomainSafety — qué dominios NO se aceptan como permiso cuando vienen de una fuente
 * editable (catálogo por dispositivo, UI del celular, importación .txt/.docx).
 *
 * El Trie hereda subdominios, así que permitir una base de hosting o CDN compartido
 * (`cloudfront.net`, `amazonaws.com`, `web.app`, `googleapis.com`...) abriría cualquier
 * sitio alojado ahí con TLS válido. Un host concreto bajo esas bases sí se acepta
 * (`d1a3f4spazzrp4.cloudfront.net`, `apis.google.com`).
 *
 * Función pura sin dependencias de Android: se prueba directo en JVM.
 */
object DomainSafety {

    /** Bases de hosting/CDN multi-inquilino: nunca como permiso entero. */
    val HOSTING_BASES: Set<String> = setOf(
        // Google
        "googleapis.com", "storage.googleapis.com", "commondatastorage.googleapis.com",
        "firebasestorage.googleapis.com", "googleusercontent.com", "ggpht.com",
        "translate.goog", "sites.google.com", "script.google.com", "appspot.com",
        "web.app", "firebaseapp.com", "cloudfunctions.net", "run.app", "a.run.app",
        "blogspot.com", "firebaseio.com", "firebasedatabase.app",
        // Amazon
        "amazonaws.com", "s3.amazonaws.com", "cloudfront.net", "elasticbeanstalk.com",
        "amplifyapp.com", "on.aws",
        // Microsoft
        "azurewebsites.net", "azureedge.net", "blob.core.windows.net", "web.core.windows.net",
        "cloudapp.net", "azurestaticapps.net", "trafficmanager.net",
        // CDN
        "akamai.net", "akamaihd.net", "akamaized.net", "akamaiedge.net", "edgekey.net",
        "edgesuite.net", "fastly.net", "fastlylb.net", "global.ssl.fastly.net", "edgecompute.app",
        "b-cdn.net", "bunnycdn.com", "cdn77.org", "rsc.cdn77.org", "cdn77.com",
        // Plataformas de sitios / despliegue
        "vercel.app", "now.sh", "netlify.app", "netlify.com", "github.io",
        "githubusercontent.com", "gitlab.io", "bitbucket.io", "pages.dev", "workers.dev",
        "r2.dev", "trycloudflare.com", "herokuapp.com", "onrender.com", "railway.app",
        "fly.dev", "glitch.me", "repl.co", "replit.app", "replit.dev", "surge.sh",
        "deno.dev", "csb.app", "codesandbox.io", "stackblitz.io", "ngrok.io", "ngrok-free.app",
        "ngrok.app", "loca.lt", "duckdns.org", "wixsite.com", "wordpress.com", "weebly.com",
        "squarespace.com", "myshopify.com", "webflow.io", "framer.app", "framer.website",
        "notion.site", "carrd.co", "tumblr.com", "000webhostapp.com", "neocities.org",
        "pythonanywhere.com", "ipfs.io", "dweb.link", "cloudflare-ipfs.com"
    )

    /** Primera etiqueta típica de un sufijo público de dos niveles (`org.il`, `co.il`). */
    private val GENERIC_SLD = setOf(
        "com", "net", "org", "gob", "gov", "edu", "ac", "co", "mil", "int", "nom",
        "ltd", "plc", "sch", "or", "ne", "go", "muni", "tur"
    )

    private fun cleanInput(raw: String?): String {
        var d = (raw ?: "").trim().lowercase(java.util.Locale.ROOT)
        val schemeIdx = d.indexOf("://")
        if (schemeIdx >= 0) d = d.substring(schemeIdx + 3)
        d = d.substringBefore('/').substringBefore('?').substringBefore('#')
        if ('@' in d) d = d.substringAfterLast('@')
        d = d.substringBefore(':')
        while (d.startsWith("*.") || d.startsWith(".")) {
            d = if (d.startsWith("*.")) d.substring(2) else d.substring(1)
        }
        return d.trimEnd('.')
    }

    /** Motivo del rechazo, o `null` si el dominio se puede permitir. */
    fun rejectReason(raw: String?): String? {
        val input = (raw ?: "").trim().lowercase(java.util.Locale.ROOT)
        if (input.isEmpty()) return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_empty)
        if (input.contains("*")) return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_wildcard)
        val d = normalizeDomain(input).trimEnd('.')
        if (d.isEmpty()) return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_empty)
        if (d.any { !(it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '.') }) {
            return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_chars)
        }
        val labels = d.split('.')
        if (labels.any { it.isEmpty() || it.startsWith("-") || it.endsWith("-") }) {
            return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_label)
        }
        if (labels.size < 2) return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_tld)
        if (labels.last().none { it in 'a'..'z' }) return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_not_domain)
        if (labels.size == 2 && labels[0] in GENERIC_SLD && labels[1].length == 2) {
            return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_generic_suffix)
        }
        if (labels.size == 2 && labels[0].startsWith("akamai")) return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_akamai)
        if (d in HOSTING_BASES) return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_hosting)
        if (HOSTING_BASES.any { it.endsWith(".$d") }) return org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_contains_hosting)
        return null
    }

    /**
     * Exact-match check for `google.com` / `www.google.com` (never wildcards or subdomains).
     * Suffix-based callers MUST keep using [rejectReason] / [isSafeToAllow] so bare `google.com`
     * cannot open `*.google.com` portals inside a suffix Trie.
     */
    fun isExactAllowedGoogleHost(raw: String?): Boolean {
        val input = (raw ?: "").trim().lowercase(java.util.Locale.ROOT)
        if (input.isEmpty() || input.contains("*")) return false
        val d = cleanInput(input)
        return d in org.mikud.app.mdm.WebViewPolicy.EXACT_ALLOWED_GOOGLE_HOSTS
    }

    /** Limpia una URL o dominio pegado a mano antes de validarlo. Devuelve `Pair(domain, null)` o `Pair(null, reason)`. */
    fun cleanAndValidateAllow(raw: String?): Pair<String?, String?> {
        val cleaned = cleanInput(raw)
        if (cleaned.isEmpty()) return null to org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_empty)
        val why = rejectReason(cleaned)
        return if (why != null) null to why else cleaned to null
    }

    /**
     * Like [cleanAndValidateAllow], but also accepts exact `google.com` and `www.google.com`
     * for exact-aware engines (`DomainRuleEngine` / `DomainRuleIo`).
     * Never accepts `*.google.com` or portal subdomains such as `sites.google.com` / `script.google.com`.
     */
    fun cleanAndValidateExactOrSafeAllow(raw: String?): Pair<String?, String?> {
        val input = (raw ?: "").trim().lowercase(java.util.Locale.ROOT)
        if (input.isEmpty()) return null to org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_empty)
        if (input.contains("*")) return null to org.mikud.app.util.AppText.get(org.mikud.app.R.string.domain_reject_wildcard)
        val cleaned = cleanInput(input)
        if (cleaned in org.mikud.app.mdm.WebViewPolicy.EXACT_ALLOWED_GOOGLE_HOSTS) {
            return cleaned to null
        }
        return cleanAndValidateAllow(raw)
    }

    fun isSafeToAllow(raw: String?): Boolean = rejectReason(raw) == null
}
