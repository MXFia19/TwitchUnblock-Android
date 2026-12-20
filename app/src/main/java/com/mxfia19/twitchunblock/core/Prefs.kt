package com.mxfia19.twitchunblock.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Texte gardé dans les préférences (identifiant de thème, adresse…). */
class StringPref(private val key: String, private val default: String, loadNow: Boolean = false) {
    var value by mutableStateOf(if (loadNow) read() else default)
        private set

    private fun read(): String = AppState.prefs.getString(key, null) ?: default

    fun load() { value = read() }

    fun set(v: String) {
        val changed = v != value
        value = v
        AppState.prefs.edit().putString(key, v).apply()
        if (changed) PrefLog.changed(key, PrefLog.text(key, v))
    }
}

/** Réglage changé par set() (jamais par load()), noté au journal une fois
 *  ses changements arrêtés depuis 1,5 s : un curseur glissé ou un texte
 *  tapé ne donne qu'une ligne, avec la dernière valeur. Un texte sensible
 *  (adresse, identifiant, pseudo…) est masqué ; une liste de mots ne donne
 *  que son nombre d'éléments (WordsPref). */
internal object PrefLog {
    private val SENSITIVE = listOf("token", "key", "secret", "pass", "proxy", "worker", "url", "cookie", "auth",
                                   "custom_source", "pseudo", "user")
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val pending = HashMap<String, Runnable>()

    /** Valeur d'un réglage texte telle que notée : « *** » si la clé est sensible. */
    fun text(key: String, v: String): String {
        val k = key.lowercase()
        return when {
            v.isEmpty() -> "(vide)"
            SENSITIVE.any { k.contains(it) } -> "***"
            else -> v.take(100)
        }
    }

    fun changed(key: String, value: String) {
        val line = "$key = $value"
        val run = object : Runnable {
            override fun run() {
                synchronized(pending) { if (pending[key] === this) pending.remove(key) }
                Logger.info("SETTINGS", "Réglage changé", line)
            }
        }
        synchronized(pending) { pending.put(key, run)?.let { handler.removeCallbacks(it) } }
        handler.postDelayed(run, 1500)
    }
}

// Réglages ajoutés depuis la série 5 : chacun est lu dès sa création. L'objet
// qui les porte n'est créé qu'au premier accès, après AppState.init (App), et
// n'a donc pas besoin d'être ajouté à Features.load(). Ce premier accès peut
// se faire dans un instantané en lecture seule (snapshotFlow de SettingsSync) :
// la valeur enregistrée est donc donnée à la création de l'état, jamais écrite
// après (un réglage changé plantait l'app à chaque lancement).
fun boolPref(key: String, default: Boolean) = BoolPref(key, default, loadNow = true)
fun intPref(key: String, default: Int, range: IntRange) = IntPref(key, default, range, loadNow = true)
fun wordsPref(key: String, max: Int) = WordsPref(key, max, loadNow = true)
fun stringPref(key: String, default: String) = StringPref(key, default, loadNow = true)
