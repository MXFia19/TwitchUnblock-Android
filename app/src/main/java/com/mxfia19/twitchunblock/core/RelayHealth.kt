package com.mxfia19.twitchunblock.core

import java.util.concurrent.ConcurrentHashMap

/**
 * Relais sans réponse (délai dépassé, connexion impossible) : écarté 30 min,
 * comme sur le site et l'iPhone, au lieu de l'attendre 8 s à chaque direct (le
 * VPS de Sofia a disparu le 15/12/2026). Par adresse : un relais remplacé à
 * distance repart de zéro.
 *
 * Seulement si c'est bien lui qui manque : un téléphone sans réseau (métro,
 * passage du Wi-Fi à la 4G) écartait un relais en bon état, et les directs
 * passaient 30 min par Twitch, avec ses pubs. `online` demande donc une
 * réponse à un autre serveur ; `changes` compte les changements de réseau
 * (NetworkStatus) : un échec à cheval sur l'un d'eux ne dit rien du relais.
 */
class RelayHealth(private val changes: () -> Int, private val online: suspend () -> Boolean) {
    private val downUntil = ConcurrentHashMap<String, Long>()

    fun isDown(relay: String): Boolean = System.currentTimeMillis() < (downUntil[relay] ?: 0L)

    /** Sans réponse à une demande partie quand `changes` valait `before`. Vrai : écarté. */
    suspend fun failed(relay: String, before: Int): Boolean {
        if (changes() != before || !online() || changes() != before) return false
        downUntil[relay] = System.currentTimeMillis() + 30 * 60_000L
        return true
    }

    /** Il a donné un direct. */
    fun works(relay: String) {
        downUntil.remove(relay)
    }

    /** Autre réseau : ce que l'ancien refusait ne vaut plus. */
    fun forget() = downUntil.clear()
}
