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
        value = v
        AppState.prefs.edit().putString(key, v).apply()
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
