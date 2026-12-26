package com.mxfia19.twitchunblock.core

import android.content.Context
import org.json.JSONObject

enum class Lang(val code: String, val label: String) {
    FR("fr", "Français"),
    EN("en", "English"),
    ES("es", "Español"),
    RU("ru", "Русский"),
    // Comme l'app iPhone : textes traduits automatiquement.
    IT("it", "Italiano"),
    JA("ja", "日本語"),
    ZH_HANT("zh-Hant", "繁體中文");

    /** Traduite avec l'IA, sans relecture : dit à côté du choix de la langue
     *  (comme machineTranslated de l'iPhone). */
    val machineTranslated: Boolean get() = this == RU || this == IT || this == JA || this == ZH_HANT

    companion object {
        fun of(code: String?): Lang? = entries.firstOrNull { it.code.equals(code, ignoreCase = true) }

        /** Langue de l'appareil : le chinois seulement en écriture
         *  traditionnelle (Taïwan, Hong Kong, Macao), comme l'iPhone. */
        fun fromLocale(locale: java.util.Locale): Lang? {
            if (locale.language != "zh") return of(locale.language)
            val traditional = locale.script.equals("Hant", ignoreCase = true) || locale.country in setOf("TW", "HK", "MO")
            return if (traditional) ZH_HANT else null
        }
    }
}

/**
 * Textes de l'app, dans les quatre langues de l'app iPhone : assets/i18n,
 * créés depuis ses dictionnaires (tools/i18n/gen-i18n.mjs), plus les textes
 * propres à Android. Même règle qu'iOS : clé absente → anglais → la clé.
 */
object I18n {
    private val tables = HashMap<String, Map<String, String>>()

    fun load(context: Context) {
        for (lang in Lang.entries) {
            val map = HashMap<String, String>()
            try {
                val text = context.assets.open("i18n/${lang.code}.json").bufferedReader().use { it.readText() }
                val o = JSONObject(text)
                val keys = o.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = o.optString(k)
                }
            } catch (e: Exception) {
                Logger.error("I18N", "Textes illisibles", "${lang.code} — ${e.message}")
            }
            tables[lang.code] = map
        }
    }

    fun t(key: String, lang: Lang): String =
        tables[lang.code]?.get(key) ?: tables["en"]?.get(key) ?: key

    /** Texte accordé au nombre (« 1 spectateur », « 2 зрителя ») : `clé_one`,
     *  ou `clé_few` en russe, quand la langue l'a ; sinon `clé` (pluriel).
     *  Nombre abrégé (« 1.2k ») : pluriel. Comme translatePlural (iOS). */
    fun tn(key: String, n: Int, lang: Lang, abbreviated: Boolean = false): String {
        if (abbreviated) return t(key, lang)
        val a = kotlin.math.abs(n)
        val form = when (lang) {
            Lang.RU -> {
                val d = a % 10
                val h = a % 100
                if (d == 1 && h != 11) "one" else if (d in 2..4 && h !in 12..14) "few" else "many"
            }
            Lang.FR -> if (a < 2) "one" else "other"
            else -> if (a == 1) "one" else "other"
        }
        return tables[lang.code]?.get("${key}_$form") ?: t(key, lang)
    }
}
