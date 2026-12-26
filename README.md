<div align="center">

<img src="assets/icons/purple.png" width="112" alt="TwitchUnblock icon">

# TwitchUnblock for Android

**Twitch lives, VODs and clips without a subscription, with the real chat.**<br>
One app for phones, tablets and Android TV.

<a href="https://github.com/TwitchUnblock/TwitchUnblock-Android/releases"><img src="https://img.shields.io/badge/Download-APK-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Download the APK"></a>

[![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](#-install)
[![Android TV](https://img.shields.io/badge/Android%20TV-yes-3DDC84?logo=android&logoColor=white)](#-install)
[![Discord](https://img.shields.io/badge/Discord-join%20the%20community-5865F2?logo=discord&logoColor=white)](https://discord.gg/cEsMRdxsVq)
[![License: MIT](https://img.shields.io/badge/license-MIT-2ea44f)](LICENSE)

[iPhone & iPad app](https://github.com/TwitchUnblock/TwitchUnblock) · [Website](https://twitchunblock-web.pages.dev) · [Discord](https://discord.gg/cEsMRdxsVq)

</div>

> [!NOTE]
> **Work in progress.** The app is ported from the [iPhone app](https://github.com/TwitchUnblock/TwitchUnblock)
> one batch of features at a time ([port status](#-details-in-french) below, in French).
> Bug reports on Discord help a lot.

## ✨ Features

- 📺 **Lives and VODs without a subscription**: lives from the Moldova relay (test) or official Twitch (or your own source or proxy), VODs from Twitch itself.
- 💬 **The real chat:** Twitch, BTTV, FFZ and 7TV emotes, badges, polls, predictions, hype trains and raids. Settings → Chat: **Timestamps** (the time in front of each message, on by default — turn it off to hide it), deleted messages, bots, gifted subs.
- 🛡️ **Who's in the chat, and tools for moderators:** delete a message, timeout, ban.
- 🎬 **Picture in picture, background playback, sleep timer, multi-live and downloads.**
- 🎁 **With your Twitch account:** writing in the chat and your account's follows; channel points, drops and predictions also need the web session (Settings → Account). Following channels and live notifications work without an account too.
- 🧭 **Twitch recommendations** 🧪: “Live channels for you” under your follows (your account's own list with the web session) and “…'s viewers also watch” on a live channel; Settings → General to turn them off. They can also come first in Discover's Live feed (off by default).
- 📡 **Android TV:** the same app, made for the remote.
- 🌍 **7 languages**, the same as the iPhone app. Languages translated by machine say so 🧪.
- 📖 **Every feature and every setting**, where it is and what it does: [Fonctionnalités and Réglages](#-details-in-french) below (in French, with the English labels).

## 📲 Install

1. Download the latest `TwitchUnblock-….apk` from [Releases](https://github.com/TwitchUnblock/TwitchUnblock-Android/releases).
2. Open it, and allow installs from this source if Android asks.

**Android TV, Google TV, Fire TV:** install the *Downloader* app, type in the address of the APK (its link in Releases), then install it.

**TU Test** (`test-N` pre-releases): test builds, a separate app that installs next to the normal one.

## 🛠️ Build

Kotlin, Jetpack Compose and Media3. The GitHub CI builds every APK; to build locally, use Android Studio or
`gradle :app:assembleRelease`. Texts, icons and the signing key: see the [details](#-details-in-french) below.

## 📚 Details (in French)

<details>
<summary><b>État du portage</b> · what is ported, batch by batch</summary>

- **Série 1** : directs (source **Moldavie** en test, « Bulgarie » jusqu'au 15/12/2026 — le relais TwitchUnblock d'un second VPS
  (bg.twitchunblock.tech ; à Chisinau, en Moldavie, depuis le 15/12/2026, à Sofia avant) prend
  le jeton, la liste maîtresse et les playlists de la vidéo depuis son pays, les segments restant en direct ;
  sans réponse alors que le réseau marche, il est écarté 30 min —, puis Twitch, dont le jeton est demandé comme Streamlink (lecteur
  « embed », sans Device-ID : bien moins de pubs), Ma source, Mon proxy (série 7), Worker en secours ; les proxys publics
  Luminous, PerfProd et nadeko/TTV.LOL ont été retirés le 18/11 : ils laissaient passer des centaines de
  pubs par jour, et un ordre rangé avec eux reprend l'ordre par défaut),
  qualité Auto (suit le débit) ou fixe, qualité en données mobiles, VODs (passages coupés lisibles, reprise),
  clips, recherche (chaînes, catégories, liens collés), catégories, chaînes suivies (compte Twitch ou appareil),
  page de chaîne (VODs, clips), chat (emotes Twitch, 7TV, BTTV, FFZ, badges, historique récent, écrire avec
  un compte), connexion Twitch par code, réglages, journal, 7 langues (français, anglais, espagnol, russe ; italien, japonais et chinois traditionnel
  traduits automatiquement, comme sur l'iPhone).
  Interface Android TV : onglets, rangées à la télécommande, lecteur plein écran avec le chat, connexion par
  QR code.
- **Série 2** : image dans l'image, lecture en arrière-plan, minuterie, multi-live, téléchargements hors ligne,
  chat des VODs.
- **Série 3** : points de chaîne, prédictions, sondages, hype train, raids, drops, notifications (ntfy),
  signalements, annonces, sauvegarde, mises à jour, comptage.
- **Série 4** : partager l'instant (VOD à la position en cours, chaîne, clip) et créer un clip du direct
  (session web) depuis le menu ⋮ du lecteur ; « Continuer à regarder » sur l'accueil (et sur la TV) ; téléchargements : taille estimée et espace libre avant de lancer, Wi-Fi seulement (le
  téléchargement attend le Wi-Fi), Reprendre / Réessayer dans l'onglet Téléchargements ; notifications de live enrichies (vignette du direct, groupées par chaîne, « Regarder »
  et « Ne plus notifier cette chaîne »), cloche par chaîne (page de la chaîne, saisie du chat) et liste des
  chaînes notifiées dans les réglages ; chat : fiche d'une personne au toucher d'un message ou d'un pseudo
  (badges, création du compte, date de suivi, derniers messages, Mentionner, Masquer, Sa chaîne), fiche d'une
  emote (source, auteur), autocomplétion (`@` pseudos récents, `:` et 2 lettres pour les emotes).

- **Série 5** (menée en cinq parties en parallèle) :
  - *Lecteur* : vitesse de 0,25× à 2× (menu ⋮ seulement, la roue dentée ne la propose plus ; retenue pour les VODs, les clips repartent à 1×, un direct
    reculé est rattrapé à cette vitesse jusqu'au bord) ; double-tap à gauche ou à droite pour reculer ou avancer de
    10 s (les touchers s'additionnent) ; remplir l'écran en paysage (Réglages → Lecteur) et zoom à deux doigts
    jusqu'à 4× ; heure réelle des archives (avec les commandes, sur la barre, ⋮ → Aller à une heure) ; toucher le
    titre ouvre une fiche (titre en entier, catégorie, spectateurs, durée ou date, chaîne) ; passages coupés en
    orange sur la barre, avec « Passer » ; compresseur audio comme sur le site ; plusieurs sons dans le multi-live
    (haut-parleur de chaque tuile, appui long pour le volume) ; qualité de chaque tuile comme sur l'iPhone
    (1080p seule, 720p à deux, 480p au-delà, bornée par la qualité préférée et celle des données mobiles) ; les tuiles
    restent, en pause, pendant la connexion ouverte depuis le chat.
  - *Direct* : un direct bloqué dans ton pays est dit tel quel ; pauses pub de la chaîne expliquées (bandeau,
    compte à rebours, son coupé le temps de la pause, tuiles du multi-live comprises) ; image verticale des
    directs en Dual Format (bouton sur l'image, choix retenu) ; barre de toute la diffusion quand l'enregistrement
    existe (avant la fenêtre du direct, l'enregistrement prend le relais ; au bout, retour au direct) ; Ma source
    (ton serveur luminous-ttv, essayé en premier) ; qualités supérieures (1440p…) par ton compte quand il regarde
    sans pub ; diffusion d'un direct sur un Chromecast (menu ⋮ ; une VOD ou un clip ouvert sur le
    téléphone y met fin).
  - *Chat* : emotes favorites (appui long ou fiche), en tête du sélecteur et de l'autocomplétion ; emotes masquées
    affichées comme le mot tapé (Réglages → Chat → Emotes masquées pour les réafficher) ; banni d'un chat, il reste
    lisible sans le compte (« Réessayer avec mon compte ») ; chat synchronisé avec la vidéo (pastille ⏱ : toucher
    pour le temps réel, appui long pour ±1 s) ; modes du salon au-dessus du champ, règles à accepter, refus de
    Twitch expliqués ; en paysage, chat en colonne à côté de l'image (à gauche ou à droite, le côté du réglage
    « Place du chat en paysage »), posé sur l'image (gauche, droite, coin) ou replié, largeur à la
    poignée ; toucher « ↩ @untel » au-dessus d'une réponse ouvre l'historique de la conversation (message
    d'origine, refait d'après la réponse s'il n'est plus là, puis tout le fil) ; zone d'envoi masquable ; tailles (espace, badges, emotes, 12/24 h) avec aperçu ; couleur du pseudo ; annonces des modérateurs
    encadrées de leur couleur ; le chat des VODs suit aussi les tailles du chat, l'heure y est la position dans la VOD ;
    identité dans le chat (Réglages → Chat, session web) : le badge montré à côté de son nom, sur Twitch aussi — le
    global, et celui de la chaîne en lecture (abonnement, bits…), qui le remplace sur cette chaîne.
  - *Navigation* : chaînes épinglées en tête des suivies (appui long, menu ⋮ de la chaîne) ; lives en liste ou en
    grille avec la durée du direct ; « Continuer à regarder » (appui long : reprendre, retirer — la position est aussi oubliée sur le compte, les autres appareils ne la ramènent plus) ; retour en haut en
    touchant l'onglet affiché ; catégories suivies (♡ sur leur page, rangée de l'accueil avec celles du compte
    Twitch) ; page d'une chaîne : Planning et À propos ; onglet Découvrir (un direct ou un clip par écran, aperçu
    muet, son au toucher) ; Personnaliser l'app (ordre et onglets masqués, onglet au lancement, parties de
    l'accueil) ; grands écrans (plus de colonnes, onglets à gauche) ; widget des chaînes suivies en direct et
    raccourcis de l'icône ; retour d'une page : l'accueil, la recherche, une chaîne ou une catégorie gardent leur
    défilement, la page d'une chaîne garde son onglet et sa période sans rien relire.
  - *App* : thèmes (7 couleurs d'accent, fonds sombre, noir OLED et ardoise) et icône de l'app au choix (celles de
    l'iPhone) ; changer de compte sans se reconnecter (les autres comptes restent gardés avec leur session web et
    leur historique ; à la déconnexion, l'historique reste au compte parti, repris s'il revient, jamais envoyé sur le
    compte suivant) ; réglages synchronisés avec le compte Twitch, partagés avec le site et l'app iPhone ; session
    web vérifiée au lancement et à la connexion ; signalements signés avec le compte Twitch ou un pseudo ; option
    « Sans compte Twitch » qui masque les invitations à se connecter.
  - Sauvegarde : ces réglages sont dans le fichier, sous les noms du site et de l'iPhone quand ils les ont, avec
    « Continuer à regarder » (positions des VODs), les réglages des drops, la synchro de l'historique et la source du
    direct.

- **Corrections du 5 novembre 2026** (analyse complète de l'app, menée en cinq parties) : 73 bugs corrigés, dont
  les notifications (permission d'Android 13 demandée pour les drops et expliquée pour les directs, plus de rafale ni
  de doublons, ntfy coupé pour de bon), le chat (annonces, messages supprimés et /clear respectés, emotes 7TV, BTTV et
  FFZ dans l'historique, gains de prédiction hors du suivi des points), les suivis gardés pendant une panne, le retour
  d'une page sans perte du défilement, l'historique gardé au compte qui se déconnecte, la reprise des VODs sur Android
  TV et les textes complets en italien, japonais et chinois traditionnel. Effacer l'historique des VODs ou le suivi
  des points demande confirmation.

- **Série 6** (fonctions encore absentes après l'analyse du 5 novembre, menée en six parties en parallèle) :
  - *Lecteur* : mini-lecteur (Retour, glisser l'image vers le bas ou ⌄ réduisent le lecteur en barre au-dessus des
    onglets ; un toucher le remet en grand sans recharger ; une fiche chaîne ou la connexion ouverte depuis le lecteur
    garde la vidéo en bas) et « PiP en quittant le lecteur » ; son seul en arrière-plan ; « Direct · −45 s » et latence
    affichée ; faible latence côté lecteur (jamais sous 4 s de retard, par petits sauts) ; reprise seule au retour du
    réseau ; écran de fin de direct (raid à suivre, Voir les VODs) ; minuterie (autre durée, temps restant, +15 min,
    multi-live) ; chapitres sur la barre ; haut-parleur et Recharger.
  - *Média* : sources du direct dans l'ordre choisi (Réglages → Lecteur) et choisies depuis le menu de qualité ;
    « Source » avec sa résolution ; son d'origine des passages coupés tant que Twitch l'a ; pubs cousues dans une VOD (certains pays : « Amazon » ou DATERANGE twitch-stitched-ad) retirées de la playlist, téléchargements compris, même règle que l'iPhone et le site 🧪 ; VOD sans son chez Twitch
    (piste audio vide, souvent la piste VOD d'OBS sans source) dite par un avis en haut du lecteur (croix ; 12 s sur
    une TV) : 4 s après le départ, `VodSilence.kt` lit le début de trois segments « audio seul » (10, 50, 90 %) et
    mesure leurs trames audio (6 octets = silence, 300 à 700 = son), comme le site et l'iPhone ; clips : « Voir dans la
    VOD » et « Télécharger le clip » ; téléchargement d'une partie (d'ici, 10 min, d'un instant à un autre, par
    chapitre), qualité préférée d'abord, export en un fichier, reprise au retour du réseau app fermée (par une
    notification depuis Android 12) ; multi-live avec des VODs, ⇄, ouvrir une tuile dans le lecteur, Réessayer /
    Revoir, relance au retour du réseau, chat en paysage, lien à partager, appui long sur une carte pour l'ajouter.
  - *Chat* : répondre à un message (fil, copier) ; sélecteur d'emotes en onglets (favorites, Mes emotes, la chaîne
    avec les emotes d'abonné verrouillées) ; fiches complètes des emotes, badges et GIF, aussi dans le chat des VODs
    et des clips ; BetterTTV en direct, FFZ animées ; menu ⋯ (reconnecter, recharger, présents, commandes des bots,
    chat seul) et échecs de connexion dits ; carte des drops ; raids rejoints avec la session web (bonus) ; minute
    regardée relayée par le Worker quand spade est bloqué ; points « en ce moment » ; bandeaux rangés en pastilles ;
    bouton suivre au-dessus du chat ; chat d'origine des clips ; premier message mis en avant, historique marqué ;
    correction automatique du clavier réglable.
  - *Navigation* : recherche en onglets (Chaînes, Catégories, Lives, VODs, avec leurs nombres), 10 dernières
    recherches, masqués signalés ; page d'une chaîne : Temps forts, Playlists avec « Tout lire », filtre des VODs,
    commandes des bots, chat d'une chaîne hors ligne, suivi refusé expliqué, onglets réglables ; catégories : langue et tri ; accueil : Top « ma
    langue » ou « Monde », cartes « Se connecter » et « Session web », ordre des parties ; tirer pour actualiser ;
    listes longues par le compte Twitch quand Twitch refuse la suite ; Top complété ; streamers récents retirables ;
    tags sous chaque live.
  - *App* : Worker perso vérifié et « Tout passer par ce Worker » ; comptage effacé côté serveur ; « Reprendre les
    VODs » ; avis dans l'app (drops, réponses aux signalements, relues chaque minute et en arrière-plan) et signaler
    depuis le lecteur ; journal exportable (en anglais, comme celui joint aux signalements ; dans la langue de l’app à l’écran) ; import « Tout » ou « Chaînes seulement » avec un
    résumé ; synchro du format de l'heure, de la zone d'envoi et de la personnalisation ; twitch.tv/activate dans
    l'app pour changer de compte ; visite guidée et journal des modifications (Réglages → À propos).
  - *Android TV* : bandeau des pauses pub ; chat posé sur l'image, place retenue par chaîne ; Suivies relues
    seules ; masquer une chaîne ou une catégorie (appui long) et les réafficher ; « Voir la chaîne » et touche
    Lecture ; clips par période et collections ; qualité retenue ; rangée « Continuer à regarder » réglable. Icône adaptative,
    avec sa version monochrome pour les icônes à thème d'Android 13.
  - Sauvegarde : les nouveaux réglages y sont (ordre des sources, son d'origine, réglages du chat, langue des
    catégories, chat et rangée « Continuer à regarder » de la TV, lecteur).

- **Série 7** (suggestions, faites en même temps que l'iPhone et le site) :
  - *Chat* : « Masquer les subs offerts » (Réglages → Chat, coupé par défaut) retire les lignes « X a offert un sub
    à Y » (USERNOTICE subgift et anonsubgift), le message du lot reste ; synchronisé avec le site et l'iPhone
    (hideGiftSubs). En paysage, le chat posé sur l'image se glisse par sa poignée du haut et s'aimante à la plus
    proche de 6 places (les 4 coins, le milieu des bords gauche et droit sur toute la hauteur), gardée comme le
    réglage « Chat posé sur l'image ».
  - *Multi-live* : « son seul » pour la vidéo qui a le son (casque en haut de sa tuile ; bouton sur la TV) : la
    variante audio_only, un fond avec l'avatar à la place de l'image ; une autre vidéo choisie, l'ancienne retrouve
    son image.
  - *Lecteur* : en paysage, glisser verticalement sur la moitié droite de l'image règle le volume, sur la moitié
    gauche la luminosité (celle du lecteur, rendue en le quittant), avec un indicateur. Réglage allumé d'office :
    aucun geste vertical n'existait en paysage (le glissé vers le bas qui réduit le lecteur est en portrait, où ce
    réglage ne joue pas ; l'image agrandie se déplace au doigt). Pas sur la TV.
  - *Navigation* : VODs d'une chaîne filtrées par jeu (« Tous les jeux » d'office ; sur place quand toutes les VODs
    sont chargées, sinon par le filtre de Twitch, sans requête à alias) ; avec la session web, le cœur d'une
    catégorie la suit ou la retire aussi sur le compte Twitch, comme les chaînes (si Twitch refuse de la suivre,
    elle est suivie sur l'appareil).
  - *Sources* : « Mon proxy », un proxy HTTP(S) à soi (hôte:port, identifiant et mot de passe facultatifs, le mot de
    passe chiffré), réglé à côté de Ma source et proposé dans l'ordre des sources seulement s'il est réglé : le
    jeton, la liste maîtresse et les playlists de la vidéo passent par lui, les segments restent en direct. Propre à
    l'appareil (ni sauvegarde ni synchro) ; son adresse n'est jamais écrite au journal.
  - Sauvegarde : « Masquer les subs offerts » (hideGiftSubs) et le volume et la luminosité en glissant.
  - Textes : `tools/i18n/android-strings-s7-suggestions.json` (7 langues).
- **Retours du 19 novembre 2026** : nombre de spectateurs au-delà d'un million écrit « 1.2M » (« 1234.6k »
  avant), comme sur l'iPhone et l'Apple TV.
- **Retours du 21 novembre 2026** (comme le site et l'iPhone) :
  - *Tags masqués* : champ dans l'écran des masqués (séparés par des virgules) et « Masquer le tag … » à l'appui
    long sur une carte (5 tags au plus ; aussi sur la TV). Les directs qui en portent un sortent du top et des
    catégories ; minuscules, sans « # », 100 au plus ; « hiddenTags » dans la synchro (section « common ») et la
    sauvegarde.
  - *Délai ajouté par la chaîne* : retard affiché moins distance au bord (LiveLatency.channelDelay, 10 s au moins,
    arrondi à 5 s) ; dit une fois par chaîne (bandeau), puis écrit sous les qualités.
  - *Chaîne sans transcodage* : une ligne sous les qualités dit qu'il n'y a que la Source.
  - *Sources du direct à distance* (`core/LiveSourceList.kt`, `core/SourceRules.kt`) : `GET /api/sources` sur le Worker au
    lancement, au retour dans l'app (une heure d'écart au moins, lancement compris) et après un relais sans réponse ; dernière liste gardée, adresses de
    `twitchunblock.tech` seulement, Twitch officiel toujours là. Mêmes règles d'ordre que l'iPhone et le site.
  - *Source Moldavie refusée par le réseau* : quand le second relais ne répond pas, son nom est résolu ; « introuvable »
    ou 0.0.0.0 alors que Twitch se résout, c'est un filtre DNS (NextDNS, AdGuard, Pi-hole…) : un bandeau le dit une
    fois par lancement, avec l'adresse à autoriser.
  - Comptes multiples et session web d'un autre compte refusée : déjà là (Accounts.kt, WebSession.checkAccount).
  - Textes repris de l'iPhone (`tools/i18n/gen-i18n.mjs`), journal traduit (3 morceaux).
- **Réserve du quota du jour du Worker** (README du site, *Daily quota reserve* ; comme l'iPhone) : Cloudflare
  compte même les requêtes que le Worker refuse. Passé 80 %, le Worker le dit sur le comptage, l'annonce et le
  sondage (`X-TU-Quota: reserve`, `Retry-After` jusqu'à minuit UTC, lus par `Http` dans `HttpResult`) :
  `QuotaPause` met ces envois automatiques en pause jusqu'à minuit UTC (Usage, News), les compteurs restent sur
  l'appareil. Le relais des minutes des points (`/api/spade`) répond 429 `quota_reserve` : Spade laisse ce Worker
  jusqu'à l'heure dite au lieu de 10 min. Passé 95 %, le principal répond à la lecture comme au quota atteint
  (« 1027 ») : Workers.kt passe déjà au secours jusqu'à minuit UTC. Au passage, le comptage ne demande plus à
  chaque signal si le Worker compte Android (GET /api/ping) : une fois par adresse, comme l'Apple TV.
- **Moins de requêtes au Worker principal** (23/12/2026, comme l'iPhone ; quota gratuit de 100 000 par jour pour
  tous les appareils) : relecture de la sauvegarde (`/api/sync/get`) et des réglages (`/api/sync/prefs`) au retour
  dans l'app au plus toutes les 30 min, date gardée entre deux lancements (tout de suite pour un autre compte, un
  réglage rallumé ou un changement d'ici pas encore parti) ; un envoi part toujours après une relecture, le Worker
  gardant la liste envoyée telle quelle. Annonce et sondage au plus toutes les 30 min, lancement compris, la
  dernière réponse affichée entre-temps (vote, réaction et ✕ tout de suite) ; liste des sources au plus toutes
  les heures. Minutes des points relayées (`/api/spade`, quand spade est bloqué) : Worker de secours avant le
  principal. L'ordre des Workers pour la lecture ne change pas.
- **Jeton de séance du proxy** (`core/ProxyToken.kt`, comme le site et l'iPhone) : le `tu` des réponses du Worker et
  de nos relais (ou de `GET /api/token`, 4 s, une fois) est gardé 24 h et ajouté aux adresses `/api/proxy` que l'app
  fabrique ; leurs liens et playlists le portent déjà. Sans jeton, rien ne change. 🧪
  - *Redirections* 🧪 (`core/TokenGuard.kt`, comme l'iPhone) : une adresse qui porte le jeton n'en suit une que vers
    le même serveur ou entre nos serveurs, et un jeton arrivé d'un autre serveur n'est pas gardé. Le lecteur et les
    téléchargements aussi : ces adresses-là passent par OkHttp (`player/TokenDataSource.kt`), les autres par
    `DefaultHttpDataSource` comme avant. Pas couvert : un Chromecast, qui lit l'adresse lui-même.
    Tests : `gradle :app:testDebugUnitTest` (`test-proxy-token.yml`).
- **Suggestions du 30 novembre 2026** (comme l'iPhone et le site) :
  - *Appui long sur l'image* (fb_mx2aancv) : 2× tant que le doigt reste posé (0,45 s sans bouger, pas sur un
    bouton), puis la vitesse d'avant ; la vitesse retenue des VODs ne change pas (PlayerSpeed.beginBoost). VOD,
    clip, ou direct reculé (rattrapé en 2× jusqu'au bord) ; pas en pause ni au bord d'un enregistrement en cours.
    « 2× ▶▶ » en haut de l'image pendant l'appui ; un doigt qui bouge avant (glissé vers le bas, volume) l'annule.
  - *Onglets du chat du multi-live* (fb_mwwd2snq) : dès deux vidéos, un onglet par vidéo au-dessus du chat (🔊 sur
    celle qui a le son) ; toucher un onglet montre son chat sans changer le son, toucher une tuile y ramène le chat.
  - *VODs en 1440p sans compte* : Twitch garde l'original (Enhanced Broadcasting, souvent en HEVC) mais le jeton
    sans compte s'arrête à 1080p (`maximum_resolution` FULL_HD), parfois 720p. L'original est repris sur le CDN,
    dossier « chunked » sous le même nom de playlist que les autres qualités (mêmes passages coupés), et devient
    « 1440p (Source) », sa hauteur et son codec lus dans le segment d'initialisation (VodApi.cdnOriginal). En HEVC
    ou en AV1 sans décodeur matériel (HigherQualities.codecs), il est écarté, aussi par le CDN et le Worker.
    En Auto (le défaut), la lecture part sur l'original (Wi-Fi, ou données mobiles réglées « comme en Wi-Fi ») ;
    deux arrêts en une minute et la liste adaptative d'usher reprend pour cette vidéo, avec un avis
    (PlaybackSession.onBuffering). Une VOD en 1080p ne change pas.
- **Annonces, boutons de signalement (1er décembre 2026)** (comme l'iPhone et le site) : une annonce du développeur
  peut porter « 🐞 Signaler un bug », « 💡 Proposer une idée » ou les deux (champ `action` du Worker, choisi dans
  /stats ou dans /announce sur Discord). Ils ouvrent le formulaire de signalement sur ce type (Feedback.pendingKind,
  NewsCards). Pas sur la TV, qui n'a pas de formulaire. Les sources de `tools/i18n/gen-i18n.mjs` reprennent
  `auto_original_slow` et `s7_chat_overlay_pos_sub`, écrits jusque-là seulement dans le JSON généré (une
  régénération les aurait perdus).
- **Lot du 1er décembre 2026 (cartes et analyse du 29/11)** :
  - *Masquer les infos sous la vidéo* (carte de dave, Réglages → Lecteur, coupé d'office) : en portrait, la barre de
    la diffusion, la ligne du titre et la barre des points partent avec les commandes du lecteur et le chat prend leur
    place. Elles reviennent en touchant la vidéo, en pause, avant que la lecture soit prête, menu des qualités ou ⋮
    ouvert, et 4 s après un toucher sur elles (rememberInfoShown, PlayerUi.holdInfo) ; la barre des points reste pour
    un coffre à réclamer. Bandeaux (prédiction, sondage, raid) et message épinglé ne bougent pas.
  - *Jusqu'à 5 Ma source et 5 Mon proxy* (carte du 30/11), comme l'iPhone : la 1re garde ses clés et sa source
    (`custom`, `proxy`), les suivantes sont `custom2`… et `proxy2`… (clés suffixées `_2`…), chacune une source de
    l'ordre avec ses identifiants et son client (MyProxy.Slot). « Ajouter une source » / « Ajouter un proxy » dans les
    réglages ; noms numérotés (sourceName). Sauvegarde : `customSources` (les proxys restent propres à l'appareil).
    /stats les compte sous `custom` et `proxy`.
  - *Bugs de l'analyse du 29/11* : rattrapage du direct mesuré sur la position de la faible latence (AN-50 : il
    fallait reculer de ~15 s ; même base au changement de flux, retour à sa position et non au point par défaut
    d'ExoPlayer) ; diffusion Cast reprise après une relance de l'app (AN-42, `cast_active`) ; repères d'une partie
    téléchargée ramenés une seule fois et relus pour la VOD en ligne (AN-75, `partFrom`) ; « Enregistrer sous » qui
    survit à la recréation de l'activité (AN-41 : clé fixe, MediaFiles.reattach dans MainActivity) ; Android TV, page
    d'une chaîne gardée sous le lecteur, sans rien relire, focus sur la carte ouverte (AN-53, TvChannelPage).
- **Journal détaillé (2 décembre 2026)** (comme l'iPhone et le site) : interrupteur en tête de l'écran du journal,
  coupé d'office. Actif, l'app note bien plus de choses, rangées à part (3 000 lignes au plus, `Logger.trace`) pour
  ne jamais pousser les lignes normales hors du journal : étapes du chargement du lecteur avec leur durée sur le fil
  principal (PlaybackSession.play), qualité demandée, ce que dit Media3 (état, qualité jouée, décodeur et son temps
  d'ouverture, première image, débit mesuré, images perdues, son en manque, erreurs : PlayerTrace), playlists lues
  (segments, taille, temps), chaque requête des clients OkHttp de l'app (méthode, hôte et chemin sans paramètres,
  opération GQL, code, temps, taille ; ni segments ni images : NetTrace), débit du chat, mémoire, chauffe et économie
  d'énergie (DeviceInfo). L'interrupteur « Détail » les mêle aux autres lignes ; l'export aussi. Un signalement, ou une
  réponse dans sa discussion, emporte alors les 400 dernières lignes (dit avant l'envoi), jetons, signatures et
  en-têtes d'autorisation retirés (Logger.scrub, puis le Worker). Nouveau aussi : « Fil principal bloqué » (gel de
  3 s ou plus au premier plan, MainWatch) avec la dernière étape notée avant le gel (`Logger.step`), comme l'iPhone.
  Lignes détaillées écrites pour le développeur, jamais traduites.
- **Portages du 3 décembre 2026** (liste des portages de l'inventaire du 29/11, lot 1) :
  - *Qualité de VOD refusée par le CDN* (comme l'iPhone, fb_mws3q3qr) : une playlist refusée (HTTP 403, 404, 410)
    ne finit plus sur « Réessayer » après les relances d'ExoPlayer et de l'app. La qualité est écartée jusqu'à la
    prochaine ouverture (avec la variante d'Auto refusée) et la lecture repart au même endroit : Auto si c'était
    l'original pris par Auto, sinon la qualité la plus proche en dessous, puis au-dessus, puis Auto ; pas retenue
    comme préférence (PlaybackSession.otherQualityAfterRefusal). Un segment refusé garde d'abord les relances des
    passages coupés (VodUnmute.distrust). Directs, clips et VODs téléchargées : rien ne change. Android TV aussi
    (même PlaybackSession).
  - *Chat masqué retenu pour une chaîne* (comme les TV) : en paysage, replier le chat au bouton du chat le fait pour
    la chaîne regardée seulement (« Chat masqué sur cette chaîne ») ; l'afficher, en colonne ou posé sur l'image,
    reste le réglage de toutes les chaînes et retire la chaîne de la liste (LandscapeChatPrefs, 200 chaînes).
    Appui long sur le bouton d'une chaîne masquée : « Garder pour toutes les chaînes » ou « Revenir au réglage par
    défaut ».
  - *Ouvrir dans un autre lecteur, copier le lien du flux* (comme l'iPhone et le site) : deux lignes du menu ⋮ du
    lecteur. Le flux de la qualité jouée (en Auto, la plus proche de la qualité préférée), tel que la lecture le
    reçoit, part dans la feuille d'Android (VLC, MX Player, mpv…) avec son titre, ou dans le presse-papiers. Pas pour
    une VOD téléchargée (fichier de l'app).
  - Textes : `tools/i18n/android-strings-portages.json` (7 langues).
- **Portages du 3 décembre 2026, lot 2** (ce qui restait de l'iPhone) :
  - *Pauses pub comptées dans /stats* : chaque pause vue sur la lecture principale compte une fois
    (`live_ad_break`), avec son heure, la source du direct et son type (`X-TV-TWITCH-AD-ROLL-TYPE` : PREROLL = pub de
    Twitch à l'ouverture, MIDROLL = pause lancée par la chaîne). Jointes au signal suivant (`adh`, 48 h au plus),
    retirées une fois parties, effacées si le partage est coupé (Usage.countAdBreak, AdBreakWatcher).
  - *Qualité baissée après des calages* : deux calages en une minute sur une qualité fixe (pas au départ, ni juste
    après un saut) → Auto si le flux l'a, sinon le cran du dessous, jamais une qualité refusée par le CDN, 90 s au
    moins entre deux baisses, avec l'avis « Connexion lente : qualité automatique ». La préférence ne change pas ; si
    le CDN refuse la qualité baissée, la lecture revient à celle d'avant (PlaybackSession.lowerAfterStalls).
  - *Audio spatial* : Réglages → Lecteur, « Automatique » (choix d'Android) ou « Désactivé » (son en stéréo, sans
    suivi de la tête), Android 12L et plus. Appliqué tout de suite aux lecteurs ouverts (PlayerFactory) ;
    `android_spatialAudio` dans la sauvegarde (celui de l'iPhone repris à l'import).
  - *Envoyer mes réglages à TU Test* (et à TwitchUnblock depuis TU Test) : Réglages → Sauvegarde, seulement si
    l'autre app est installée (`<queries>`). La sauvegarde lui est prêtée en lecture seule (FileProvider), puis elle
    s'ouvre et demande avant d'importer : Tout, Chaînes seulement ou Annuler (SettingsTransfer, TransferDialogs).
  - Reste de l'iPhone : connecter une TV LG (scanner son QR code). L'Activité en direct n'existe pas sur Android.
- **Signalements rattachés au compte Twitch (4 décembre 2026)** (comme l'iPhone et le site, carte du développeur) :
  un signalement signé avec le compte de l'app part avec son jeton (`Authorization`, jamais celui de la session web) ;
  le Worker vérifie le login et le rattache au compte. Après une réinstallation, ou depuis un autre appareil ou le
  site, « Mes signalements » le retrouve avec sa discussion (`/api/feedback/mine` : au lancement, à la connexion et à
  l'ouverture de l'écran, au plus toutes les 10 min ; Feedback.recoverFromAccount), marqué lu. Signé d'un pseudo ou
  pas signé : il reste sur l'appareil qui l'a envoyé. Texte de l'interrupteur « Signer avec mon compte Twitch »
  repris de l'iPhone.
- **Fond alterné des lignes du chat (5 décembre 2026)** (comme l'iPhone et le site, signalement d'un utilisateur) :
  Réglages → Chat, « Fond alterné des lignes » : une ligne sur deux sur un fond teinté, gris ou une couleur (violet,
  bleu, vert, orange, rouge), coupé par défaut. Fixé à l'arrivée de chaque message (`ChatMessage.alt`, l'inverse de
  la dernière ligne visible : seules celles que les filtres laissent comptent), l'historique en remontant ; chat du
  direct, des VODs et aperçu des réglages, pas sur l'image en paysage (texte ombré). Synchronisé avec le site et
  l'iPhone et dans la sauvegarde (`chatAltBg`, null = coupé).
- **Discord et Ko-fi (5 décembre 2026)** (comme l'iPhone et le site) : deux boutons dans la barre du haut, à côté de
  « Signaler un bug » (logo Discord au trait, même dessin que le site ; tasse pour Ko-fi : TopBarIcons), et
  « Me soutenir sur Ko-fi » sous Discord dans Réglages → À propos (`Config.KOFI_URL`, https://ko-fi.com/mxfia19) ;
  texte repris de l'iPhone (`kofi_support`). Titre de la barre sur une ligne (points de suspension).
  Les deux boutons de la barre demandent confirmation (« Ouvrir Discord ? », adresse en dessous, Ouvrir /
  Annuler : `open_link_confirm`, `open_link_go`, repris de l'iPhone) : un toucher par mégarde n'ouvre rien.
- **Chat hors ligne : la chaîne passe en direct (5 décembre 2026)** (comme l'iPhone ; le site lance le live tout
  seul) : tant que la fenêtre du chat d'une chaîne hors ligne est ouverte, toutes les 30 s (app au premier plan),
  `BrowseApi.liveByLogins` regarde si elle est en direct ; oui, un bandeau « … est en direct » (`went_live`) avec
  Regarder (`notif_action_watch`) remplace l'avis du haut, ferme la fenêtre et lance le live. Pas d'office : on
  était peut-être en train d'écrire.
- **0:00 dans un direct, fond flou, mode flex, nom de l'export (22 décembre 2026)** 🧪 (mêmes demandes que sur
  l'iPhone) :
  - *0:00* : la barre de la diffusion glissée tout à gauche rouvrait l'enregistrement sans position (un départ à 0
    était pris pour « aucun »), donc près de son bord, comme le direct ; la position 0 est maintenant demandée telle
    quelle (PlaybackSession.play). Sur la barre du lecteur, la faible latence prenait 0:00 pour une sortie de la
    fenêtre du direct et revenait au bord : après un recul voulu, elle mène au plus ancien instant qui tient
    (début de la fenêtre + 4 s + un segment + 1 s, LiveLatency.oldestSafeMs), le double-toucher −10 s aussi.
  - *Fond flou* (AmbientBlur.kt) : ExoPlayer ne rend la vidéo que sur une surface ; une capture de 96 px de large
    (PixelCopy, sur un fil à part, 10 par seconde en lecture, 1 par seconde en pause) est posée derrière la vidéo,
    étirée, assombrie et floutée par RenderEffect (Android 12 et plus). Rien n'est capturé sans bandes à remplir.
  - *Mode flex* (FlexMode.kt) : Jetpack WindowManager (`androidx.window` 1.3.0), pli `HALF_OPENED` et horizontal ;
    la vidéo occupe tout le haut, jusqu'au pli, quelle que soit l'orientation.
  - *Export* : `twitchunblock-android-<version>-<AAAA-MM-JJ>.json` (Backup.fileName).
- **Recommandations de Twitch (22 décembre 2026)** 🧪 (comme la colonne de twitch.tv) : `personalSections` de GQL
  (Recommendations.kt), document écrit sans operationName, Client-ID web, `X-Device-Id` de l'installation (celui
  de la session web ; sans lui, Twitch rend sa liste mondiale `POPULAR_SECTION`, gardée en repli) et la langue de
  l'app en `Accept-Language`. *Chaînes live pour toi* : `RECOMMENDED_SECTION`, `location: "home"`, avec le jeton de
  la session web s'il y en a une (liste du compte), sinon sans compte (liste de la langue) ; aucun jeton
  d'intégrité. *Regardent aussi* : `SIMILAR_SECTION`, `location: "channel"`, `channelName` et `contextChannelName`
  (pseudo validé avant d'entrer dans le texte de la requête), sans compte. Seuls les `PersonalSectionChannel` dont
  le contenu est un `Stream` sont gardés. Cache de 5 min (une liste « pour toi », 30 chaînes « regardent aussi ») ;
  panne ou refus : une ligne au journal (`RECO`), jamais d'erreur à l'écran. Réglage `show_recommendations`.
- **Corrections et ajouts (26 décembre 2026)** 🧪 :
  - *Traduit avec l'IA* : badge sur les langues traduites par une machine (russe, italien, japonais, chinois traditionnel :
    `Lang.machineTranslated`), note et lien pour signaler une erreur sous la liste, note aussi à la première ouverture.
  - *Recommandées dans Découvrir* (`discover_recommended`, DiscoverFeed.loadLives) : la liste « Chaînes live pour toi »
    avant la première page du top, sans les suivies ni les masquées.
  - *Deux comptes sur le même téléphone* : au changement de compte, les listes déjà sur le serveur du nouveau compte
    remplacent celles d'ici au lieu d'être mélangées (`Sec.foreign`) ; un changement pendant un envoi ne touche plus à la
    base de l'autre (CloudSync.kt).
  - *App balayée des apps récentes* : la lecture s'arrête toujours, en pause ou non (PlaybackService.onTaskRemoved).
  - *Retour au direct* : rouvrir un direct rembobiné revient au direct (Navigator.play).
  - *TV* : l'écran ouvert survit à la recréation de l'activité (TvNavHolder), le lien reçu ne se rejoue pas ; les
    collections d'une chaîne sont redemandées si Twitch n'a pas répondu.
  - *Chromecast* : l'échec tardif du média d'avant n'arrête plus celui qui joue (Cast.kt).
- **Neuf corrections, téléphone et TV (23 décembre 2026)** 🧪 :
  - *Relais écarté à tort* (RelayHealth.kt) : une coupure du réseau du téléphone l'écartait 30 min, et les directs
    passaient par Twitch. Il ne l'est plus que si un autre serveur répond et que le réseau n'a pas changé pendant
    l'essai ; un changement de réseau le remet en jeu.
  - *Pause gardée* : la lecture est demandée à l'ouverture seulement (PlaybackSession.open). Une pause pendant le
    chargement (app quittée, minuterie, accueil de la TV) tient, et une relance après une erreur ou un changement de
    qualité ne remet plus en route une vidéo en pause. Les nouveaux essais faits par l'app (`retryQuietly`) non plus.
  - *Passages coupés* (VodUnmute.kt) : sans réponse du CDN, un passage reste muet pour cette lecture mais sera
    redemandé à la suivante, au lieu de rester muet jusqu'au redémarrage.
  - *Workers de secours* (Workers.kt) : essayés aussi après une erreur 500 ou 520 à 530, et quand l'adresse du Worker
    personnel ne répond pas comme un Worker TwitchUnblock.
  - *Mon proxy* : un refus de la playlist garde son code HTTP, la fin du direct est donc reconnue.
  - *Android TV* : écran « Le live est terminé » (Voir les VODs, Réessayer) au lieu de la dernière image figée, et
    lecture relancée seule au retour du réseau.
  - *Emotes globales* : une source (7TV, BTTV ou FFZ) sans réponse est redemandée, au plus toutes les 2 min.
- **Récompenses automatiques de Twitch (23 décembre 2026)** 🧪 (comme l'iPhone et le site) : « Mettre mon message en
  évidence » (`SEND_HIGHLIGHTED_MESSAGE`) et « Envoyer un message en mode abonnés » (`SINGLE_MESSAGE_BYPASS_SUB_MODE`)
  dans la liste des récompenses, triées avec celles de la chaîne. Lues avec elles (`automaticRewards`, lecture
  publique) : allumées seulement, prix `cost` ou `defaultCost` (prix gardé par la chaîne), couleur et image de
  Twitch. Envoi (ChannelPoints.sendMessage) par `sendHighlightedChatMessage` ou
  `sendChatMessageThroughSubscriberMode`, écrites comme le rachat (même jeton d'intégrité, valeurs passées par
  `Gql.str`), au prix lu ; erreur `SendCopoMessageError` repérée par ses mots (MISMATCH, COOLDOWN…). Message d'une
  ligne, 500 points de code au plus, compteur dans la fenêtre (AutoReward.message). Le mode abonnés n'est proposé
  que si le chat l'est (`subs-only` du ROOMSTATE, ou les réglages du chat) et que le USERSTATE du compte n'a ni
  badge d'abonné ou de fondateur (ni `badge-info`), ni modérateur, ni VIP, ni la chaîne (`ChatClient.subsExempt`),
  et jamais pour un abonné d'après la session (`user.self.subscriptionBenefit`, lu seulement quand la chaîne
  propose cette récompense). Le message revient par l'IRC : `highlighted-message` sur fond jaune (déjà là),
  `skip-subs-mode-message` comme un message normal. Pas encore en arabe : l'app Android n'a pas cette langue.
- **Saisie du chat cachée par le clavier (23 décembre 2026)** 🧪 : le chat n'avait que la hauteur laissée sous la
  vidéo, les infos, la barre des points et les bandeaux (épinglé, drops…), moins le clavier ; sur un petit écran ou
  une chaîne à plusieurs bandeaux, la barre de saisie était écrasée et le texte tapé ne se voyait plus. Clavier
  ouvert (`WindowInsets.ime`, PlayerScreen) : infos sous la vidéo, barre des points et bandeaux repliés, en portrait,
  en paysage et en mode flex ; ils reviennent à la fermeture du clavier.
- **Mode flex revu, trois réglages pour masquer (22 décembre 2026)** 🧪 (comme l'iPhone et le site) :
  - *Mode flex* : barres du système masquées dans cette pose (l'effet de PlayerScreen sur les barres suit aussi
    `rememberFlexFold`) ; FlexControls en tuiles (FlexTile, gris 11 % sur noir) : −10 s, lecture/pause, +10 s
    (poids 0,29 / 0,42 / 0,29) sur toute la hauteur libre, puis une carte de progression ou « Direct » et une tuile
    du son ; effacées au bout de 3,5 s sans toucher, un toucher sur la zone noire les fait revenir.
  - *Séries de visionnage* : USERNOTICE `viewermilestone` masquées avec `chat_hide_watch_streaks`
    (« hideWatchStreaks », commun, `late`).
  - *Messages mis en évidence* : `pointsHighlight` (PRIVMSG `msg-id=highlighted-message`) prend un fond jaune comme
    sur l'iPhone et le site, sauf avec `chat_plain_highlights` (« plainHighlights », commun, `late`).
  - *Barre du haut* : `BrowsePrefs.hiddenHeader` (« discord », « kofi », « feedback ») dans la personnalisation,
    écrit seulement s'il n'est pas vide (« hiddenHeader » de ios_customization), absent = aucun bouton masqué.
- **Multi-live : un chat sous chaque vidéo (22 décembre 2026)** 🧪 (comme l'iPhone) : `MultiPrefs.splitChat`
  (`multi_split_chat`, coupé par défaut ; « multiSplitChat » dans la sauvegarde, commun ; pas dans la synchro, comme
  `multi_chat`). MultiSplitChat.kt : actif seulement avec deux vidéos, le chat du multi-live allumé (`show_chat` et
  `multi_chat`) et le paysage ; sinon MultiLiveScreen ne change pas. Deux colonnes (BoxWithConstraints) : la tuile
  (MultiGridTile, la tuile de MultiGrid sortie telle quelle) à 16:9, au plus 60 % de la hauteur, un trait, puis son
  chat ; chaque colonne a sa clé (⇄ ne rouvre pas les chats). Chaque direct a son ChatClient et sa connexion IRC,
  fermés avec la colonne ; le chat unique du multi-live n'est alors pas ouvert (pas de troisième connexion). Rien
  à changer dans le chat : ChatClient n'a que l'état de son instance, emotes et badges sont rangés par chaîne, et
  BetterTTV en direct compte les chats ouverts par chaîne. VOD : chat rejoué (rememberVodChat). Clavier ouvert :
  imePadding sur tout l'écran, la saisie reste visible. Bouton deux colonnes (MediaIcons.split / splitFill)
  au-dessus de celui du chat, au bord droit des vidéos, visible seulement quand le mode peut s'appliquer ; le
  réglage, sous « Chat dans le multi-live », n'apparaît que si ce dernier est allumé.

</details>

<details>
<summary><b>Construire</b> · build, texts and icons</summary>

Le projet (Kotlin, Jetpack Compose, Media3) se construit avec la CI GitHub (`.github/workflows/build.yml`) :
JDK 17, Gradle 8.9, Android SDK 34. En local : Android Studio, ou `gradle :app:assembleRelease`. Les icônes
du lanceur et la bannière TV sont créées par la CI depuis `assets/icon.png`.

Après chaque build, un **essai de lancement** 🧪 (job `smoke`, `tools/ci/smoke.sh`) installe l'APK dans un émulateur
Android 14 : ouvert, tué en arrière-plan comme une app balayée, rouvert, puis pareil avec tous les réglages changés
(`tools/ci/smoke_prefs.py` : oui/non inversés, nombres au bout de leur plage, listes remplies). Un plantage ou une app
absente fait échouer le job ; journaux, réglages écrits et captures d'écran dans son artefact `smoke-N`. Il ne bloque pas
la publication. Le comptage d'usage y est coupé.

Les textes viennent des dictionnaires de l'app iPhone et de l'Apple TV :

```bash
node tools/i18n/gen-i18n.mjs ../TwitchUnblock
```

(textes propres à Android : `tools/i18n/android-strings.json`, et un `android-strings-<partie>.json` par partie de l'app).

</details>

<details>
<summary><b>Clé de signature</b> · the signing key used by the CI</summary>

Sans clé, chaque build est signé avec une clé de débogage différente : il faut désinstaller l'app avant chaque
mise à jour. Pour signer toujours avec la même clé, crée-la une fois (et garde-en une copie : sans elle, plus
de mise à jour possible) :

```bash
keytool -genkeypair -v -keystore twitchunblock.jks -alias twitchunblock -keyalg RSA -keysize 2048 -validity 36500
```

puis ajoute ces secrets au dépôt (Settings → Secrets and variables → Actions) :
`ANDROID_KEYSTORE_B64` (le fichier en base64), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`
(`twitchunblock`), `ANDROID_KEY_PASSWORD`.

</details>

<details>
<summary><b>Fonctionnalités</b> · what the app does, area by area</summary>

Une seule APK pour le téléphone, la tablette et Android TV (la TV a sa propre interface : voir « Android TV » plus bas). Presque tout marche sans compte Twitch : le compte sert surtout à écrire dans le chat et à retrouver les chaînes suivies du compte ; la session web (Paramètres → Compte) sert aux points, aux drops, aux prédictions et au visionnage sans pub des chaînes où tu es abonné. Sa page de connexion (et celle de twitch.tv/activate pour la TV) restait vide, noire en thème sombre : la page de Twitch y recevait une hauteur nulle ; elle s'affiche maintenant en entier 🧪.

#### Lecture
- **Un seul lecteur** : directs, VODs, clips, VODs téléchargées et VODs retirées s'ouvrent d'un toucher sur leur carte. En cas d'erreur, un message et **Réessayer** ; la lecture repart toute seule après un calage ou au retour du réseau.
- **Qualité** : bouton en haut du lecteur (Source avec sa définition, Auto, les autres qualités, Audio uniquement) ; celle choisie en Wi-Fi devient la qualité préférée. Qualités par défaut en Wi-Fi et en données mobiles : Paramètres → Lecteur.
- **Qualité d'origine des VODs** : quand Twitch garde l'original d'une VOD (souvent du 1440p), il s'ajoute au menu de qualité, par exemple « 1440p (Source) » ; écarté si l'appareil ne sait pas décoder son format (HEVC, AV1).
- **Qualité de VOD refusée** : si le CDN refuse une qualité, la VOD reprend au même endroit dans une autre au lieu de s'arrêter (aussi sur Android TV).
- **Connexion lente** : après deux calages en une minute sur une qualité fixe, l'app passe en Auto (sinon une qualité en dessous) et l'annonce : « Connexion lente : qualité automatique ».
- **Gestes sur l'image** : double-toucher à gauche ou à droite pour −10 s / +10 s (chaque toucher suivant ajoute 10 s) ; appui long pour passer en 2× tant que le doigt reste posé (« 2× ▶▶ », sur une VOD, un clip ou un direct en retard) ; pincer pour zoomer jusqu'à 4× ; glisser verticalement à droite pour le volume, à gauche pour la luminosité ; glisser vers le bas pour le mini-lecteur.
- **Vitesse** de 0,25× à 2× (de 1× à 2× en direct, pour rattraper) : menu ⋮ du lecteur.
- **Son** : bouton pour couper le son, **Compresseur audio** (menu ⋮ ou Paramètres → Lecteur), **Remplir l'écran (paysage)** (Paramètres → Lecteur) ; bouton **Recharger** ; l'écran reste allumé pendant la lecture.
- **Audio spatial (écouteurs)** : Automatique ou Désactivé, Paramètres → Lecteur (Android 12L ou plus).
- **Fond flou en plein écran** 🧪 : en paysage, une copie floutée et assombrie de l'image remplace les bandes noires autour de la vidéo (Paramètres → Lecteur, coupé par défaut ; Android 12 ou plus). Coupé en économie d'énergie, avec « Remplir l'écran », en image dans l'image et dans le mini-lecteur ; pas sur Android TV.
- **Mode flex (pliables)** 🧪 : téléphone à clapet entrouvert, ou pliable posé à moitié ouvert (pli horizontal), la vidéo se met au-dessus du pli ; dessous, le chat s'il est affiché, sinon de grandes tuiles comme le lecteur de YouTube sur les pliables (−10 s, lecture/pause plus large, +10 s sur toute la hauteur libre ; dessous, une carte avec la barre de progression d'une VOD ou « Direct » pour un direct, et une tuile pour couper le son), qui s'effacent au bout de quelques secondes et reviennent d'un toucher sur la zone noire ; le titre et le streamer restent juste au-dessus, avec un bouton du chat qui l'affiche (il prend la place des tuiles) ou le coupe (les tuiles reviennent). L'heure et les barres du système sont masquées dans cette pose. Hors de cette pose, rien ne change.
- **Minuteur de veille** : menu ⋮ du lecteur ; 15, 30 ou 45 min, 1 h, 2 h ou une durée au choix (1 à 720 min), prolongeable de 15 min.
- **Fin du direct** : « Le live est terminé », avec **Regarder …** si la chaîne a lancé un raid, et **Voir les VODs**. Repérée aussi quand la playlist du direct est refusée plusieurs fois d'affilée (lecteur en pause, réduit ou app en arrière-plan compris, et aussi sur Android TV et le multi-live) : le lecteur s'arrête au lieu de la redemander sans fin ; si la chaîne est encore en ligne, le direct est rouvert une fois. 🧪

#### Arrière-plan, image dans l'image, mini-lecteur
- **Lecture en arrière-plan** (écran verrouillé, autre app) avec les commandes dans la notification ; **Audio uniquement en arrière-plan** pour économiser les données. Paramètres → Lecteur.
- **Image dans l'image** en quittant l'app pendant une lecture (Android 8 ou plus), aussi en quittant le lecteur. Paramètres → Lecteur.
- **Plein écran en glissant** : en portrait, glisser la vidéo vers le haut la passe en paysage, comme le bouton plein écran (Retour ramène en portrait). Pas sur l’image verticale.
- **Mini-lecteur** : glisser la vidéo vers le bas ; elle continue en bas de l'écran pendant que tu navigues.

#### Direct
- **Sources du direct** essayées dans l'ordre : Ma source, Mon proxy, Moldavie (test), Twitch officiel (pubs), et le serveur TwitchUnblock en dernier recours. Ordre dans Paramètres → Lecteur ; dans le menu de qualité, la ligne « Source du direct » en choisit une et relance le direct par elle. Avis « Source Moldavie bloquée » quand un filtre DNS du réseau la bloque. La liste des relais vient de mon serveur au lancement, comme l’annonce : un relais d’un autre pays s’ajoute, se range ou se coupe sans mise à jour de l’app, sous le nom de son pays.
- **Ma source** et **Mon proxy** : jusqu'à 5 de chaque, Paramètres → Lecteur (pour les experts).
- **Sans pub avec ton abonnement** : sur les chaînes où tu es abonné, le direct passe par ton compte (session web ; réglage dans Paramètres → Points, drops et prédictions). **Qualités supérieures** (1440p et plus des chaînes qui les proposent, quand ton compte regarde sans pub) et **Mode latence basse** : Paramètres → Lecteur.
- **Retard** : pastille « ⏭ Direct · −45 s » quand tu es en retard ou en pause, un toucher revient au direct ; pastille « ⏱ … s » de latence si « Afficher la latence » est activé. **Rembobiner** (menu ⋮) ouvre l'enregistrement du direct en cours pour revenir en arrière, **Revenir au direct** y ramène. La barre glissée tout à gauche (0:00) mène au plus ancien instant disponible au lieu de ramener au direct, sur la barre du lecteur comme sur celle de toute la diffusion 🧪.
- **Coupure publicitaire de la chaîne** : bandeau avec le compte à rebours ; le son est coupé pendant la pause (**Activer le son** pour le garder).
- **Pendant les pubs, le direct continue sur l’autre source ou en 360p** : quand Twitch met une pause pub (ou une pub à l’ouverture), le lecteur essaie d’abord l’**autre source dans ta qualité** (Twitch officiel, ou le relais de Moldavie si tu regardes déjà par Twitch officiel : Twitch coud ses pubs par séance, une pause sur une source manque souvent à l’autre), gardée seulement si le bord de sa playlist est sans pub, son nom dans le menu des sources le temps de la pause. Sinon, il passe sur le flux d’aperçu de Twitch (lecteur « autoplay », 360p au plus, presque jamais de pub : sans pub pendant 301 des 304 pubs d’un jeton « embed » les 08 et 09/12), comme un changement de qualité, puis revient dans ta qualité quand la pause est finie. Si les deux ont une pub, rien ne change, et la recherche reprend toutes les 20 s tant que la pause dure. Une pub sur le flux de secours lui-même ramène à ta source si elle n’en a plus, sinon à l’autre secours ; quand une pub revient moins de 30 s après un retour, le séjour suivant dure une minute de plus à chaque fois (5 au plus), au lieu d’arrêter le secours jusqu’à la fin du direct. Pas avec le flux du compte, l’image verticale ni le multi-live. Paramètres → Lecteur → *Pendant les pubs : autre source ou 360p*.
- **Son coupé** (haut-parleur du lecteur, ou volume d'une tuile du multi-live à zéro) : l'app laisse le son aux autres apps, une vidéo lancée ailleurs joue avec son pendant que le direct tourne muet en PiP ; le son remis, l'app le reprend comme toute vidéo.
- **Pauses pub dans /stats** : chaque pause vue est comptée (heure, source, type) avec « Compter mon utilisation ».
- **Image verticale** du streamer : bouton rond sur l'image d'un direct qui en a une (choix retenu). Message clair si la chaîne est bloquée dans ton pays ; avis quand la chaîne a un délai ou n'a que la qualité Source.

#### VODs et clips
- **VODs réservées aux abonnés** lues quand même, et **VODs retirées** : onglet de la page d'une chaîne. Les VODs retirées reprennent là où tu t'étais arrêté, avec la barre de progression dans la liste ; la position reste sur l'appareil.
- **Reprendre les VODs** là où tu t'étais arrêté (Paramètres → Général) ; **Continuer à regarder** sur l'accueil.
- **Heure réelle** 🕰 du passage pendant une VOD et **Aller à une heure** ; **Chapitres** (menu ⋮) ; passages coupés pour la musique en orange, avec **Passer** ⏭ ; son d'origine rétabli tant que Twitch le garde (Paramètres → Lecteur) ; avis quand une VOD est muette à la source.
- **Clips** par période (24 h, 7 j, 30 j, Tout) sur la page d'une chaîne ; sur un clip : **Voir dans la VOD** et **Télécharger le clip**.
- **Partager** une VOD au moment regardé ; **Créer un clip** (session web) ; **chat rejoué** sur les VODs ; **Tout lire** une playlist ; un lien Twitch (chaîne, VOD avec son temps, clip) collé dans la Recherche s'ouvre directement.

#### Multi-live
- Jusqu'à **4 directs ou VODs** à la fois : appui long sur une carte → **Ajouter au multi-live** (un « + » apparaît ensuite sur les cartes) ; la barre du bas « Multi-live · n/4 » le lance. Dans le multi-live, **Ajouter** une chaîne, un lien ou un ID de VOD.
- Touche une vidéo pour l'entendre ; **Volume**, **Audio uniquement**, **Changer de place** / **Échanger avec …**, **Retirer du multi-live** ; lecture, pause et ±10 s sur une VOD ; qualité adaptée au nombre de vidéos ; **Partager** le multi-live ; minuteur de veille.
- **Chat dans le multi-live** (Paramètres → Lecteur) : en paysage, le chat de la vidéo qui a le son, avec un onglet par chaîne.
- **Un chat sous chaque vidéo** 🧪 (Paramètres → Lecteur, coupé par défaut, ou le bouton deux colonnes sur les vidéos) : avec deux vidéos en paysage, chacune a son propre chat dessous (rejoué pour une VOD), les deux visibles en même temps, sans onglets. Toucher une vidéo lui donne toujours le son.

#### Chromecast et autres lecteurs
- **Diffuser sur un appareil (Chromecast)** : menu ⋮ du lecteur, directs seulement.
- **Ouvrir dans un autre lecteur** et **Copier le lien du flux** : menu ⋮ du lecteur.

#### Chat
- Chat lisible sans compte, **écrire** avec ton compte Twitch ; emotes Twitch, 7TV, BTTV et FFZ (animées), badges ; historique récent à l'ouverture ; messages supprimés gardés (réglable).
- **Répondre** à un message, avec le fil et l'historique de la conversation ; **fiche** d'une personne (toucher un message ou un pseudo), d'une emote ou d'un badge.
- **Sélecteur d'emotes** par onglets ; emotes **favorites** et **masquées** (appui long sur une emote) ; autocomplétion avec @ et :.
- **Filtres** (Paramètres → Chat) : mots masqués, personnes masquées, mots surlignés, bots, subs offerts, commandes ; premier message d'un spectateur et annonces des modos mis en avant. Banni d'un chat : lecture seule, avec **Réessayer avec mon compte**.
- **Modes du salon** affichés (emotes uniquement, abonnés, followers, mode lent…) et règles du chat à accepter.
- **Synchro avec la vidéo** : le chat attend l'image (pastille « ⏱ −6 s ») ; toucher la pastille coupe ou rallume la synchro, appui long pour avancer ou retarder d'une seconde.
- Menu **⋯** du chat : **Chat seul**, **Recharger émoticônes et badges**, **Reconnecter le chat**, **Couleur du pseudo**, **Chatteurs**, **Commandes des bots**.
- **Dans le chat** (menu ⋯, à la place de « Chatteurs ») : comme l'onglet Communauté de Twitch, la chaîne, ses modérateurs, ses VIP puis les autres, avec une recherche ; toucher quelqu'un ouvre sa fiche. Twitch ne donne la liste entière qu'aux modérateurs (après **Activer les outils de modération**) ; pour les autres, les personnes qui ont écrit depuis l'ouverture du chat, rangées d'après leurs badges.
- **Outils de modération** : si tu modères la chaîne, la fiche d'une personne propose **Retirer le message**, **Bannir** (confirmé), **Débannir** et l'exclusion 1 min, 10 min, 1 h ou 24 h. La première fois, **Activer les outils de modération** refait la connexion par code avec ce droit en plus.
- **Identité dans le chat** (badges montrés à côté de ton nom, session web) et **Couleur du pseudo** : Paramètres → Chat.
- **Chat hors ligne** d'une chaîne : bouton **Chat** de sa page.
- **Chaîne qui passe en direct** pendant son chat hors ligne : bandeau « … est en direct » avec **Regarder**.
- **En paysage** : chat en colonne, posé sur l'image ou masqué (bouton du chat) ; largeur à la poignée ; posé sur l'image, il se déplace et s'aimante à 6 places.
- **Chat masqué sur cette chaîne** : en paysage, masquer le chat ne vaut que pour la chaîne regardée (appui long sur le bouton : pour toutes les chaînes, ou le réglage par défaut).
- **Fond alterné des lignes** du chat : Paramètres → Chat → Taille du chat.

#### Bandeaux du direct
- **Raid** (bannière, l'app rejoint toute seule la chaîne raidée), **message épinglé**, **sondages** et **prédictions** (voter, miser des points avec la session web), **hype train**, cartes des **drops** et des **Special Events**, bouton **Suivre** au-dessus du chat.
- **Barre des points** : série de visionnage 🔥, points gagnés, bonus à réclamer, panneau des récompenses pour échanger tes points (session web).
- Chaque bandeau se règle dans Paramètres → Chat → Chat · bandeaux et Paramètres → Événements du direct ; en paysage, ils peuvent se replier en une ligne.

#### Accueil, Découvrir et Recherche
- **Onglets** Accueil, Découvrir, Recherche, Suivis, Téléchargements : ordre, onglets masqués et onglet au lancement dans Paramètres → Général → Personnaliser l'app.
- **Accueil** : annonces et sondages, carte de connexion, rappel de la session web (✕ : masqué une semaine), **Continuer à regarder** (les 10 dernières VODs commencées et pas finies), chaînes **suivies** en direct (épinglées d'abord), **catégories suivies**, **Top** des lives dans ta langue ou « Monde » ; tirer pour rafraîchir ; grille ou liste. Ordre des parties : Personnaliser l'app.
- **Découvrir** : un direct ou un clip récent par écran, à faire défiler vers le haut, avec un aperçu muet ; un toucher ouvre le lecteur. Colonne de droite : chaîne, spectateurs, partager, masquer ; bouton Suivre. Lecture automatique : Paramètres → Lecteur. **Suivis** (entre Live et Clips) : le même fil avec seulement les chaînes suivies en direct (compte Twitch et appareil), les plus regardées d'abord ; relu après 2 min, ou avec Réessayer. 🧪
- **Aperçu du direct sur la page d'une chaîne** : une chaîne en direct montre son direct muet en 16:9 au-dessus du titre, comme sur Twitch (360p, 160p en données mobiles, bouton du son) ; un toucher ouvre le direct. Rien sous la mini-barre d'un lecteur ; arrêté hors de l'app (repart du direct au retour) 🧪, comme l'aperçu de Découvrir, et arrêté si le direct se termine. Se coupe dans Paramètres → Lecteur. 🧪
- **Recherche** : onglets Chaînes, Catégories, Lives et VODs avec leur nombre ; 10 recherches récentes ; streamers récents ; catégories du top. Ce qui est masqué apparaît grisé, avec **Réafficher**.

#### Chaînes, catégories et suivis
- **Suivis** (onglet) : chaînes suivies du compte et de l'appareil, en direct d'abord, puis hors ligne avec la date du dernier direct ; **Épingler en tête des suivis** (appui long, 300 au plus).
- **Chaînes live pour toi** 🧪 : sous les chaînes suivies en direct (avant celles hors ligne, titrées « Hors ligne »), une dizaine de directs recommandés par Twitch, sans les chaînes déjà suivies ni ce qui est masqué. Avec la session web, la liste de ton compte Twitch ; sinon, celle de la langue de l'app. Un toucher ouvre le direct ; appui long : **Voir la chaîne** ou **Masquer cette chaîne**. Aussi sous le message quand tu ne suis encore aucune chaîne. Relue avec les suivies, gardée 5 min ; rien ne s'affiche si Twitch n'en donne pas ou ne répond pas. Se coupe dans Paramètres → Général → Recommandations de Twitch.
- **Les plus regardées d'abord** : Paramètres → Général → Personnaliser l'app → Ordre des chaînes suivies ; après les épinglées, les chaînes que tu regardes le plus sur cet appareil passent devant (le temps récent compte plus).
- **Les spectateurs de … regardent aussi** 🧪 : page d'une chaîne en direct, sous l'aperçu et le titre (avant les onglets), et fiche du direct dans le lecteur (toucher le titre) : 5 directs proches donnés par Twitch, sans compte, gardés 5 min par chaîne ; un toucher ouvre le direct à la place. Rien si la chaîne est hors ligne ou si Twitch ne répond pas. Même réglage que « Chaînes live pour toi ».
- **Page d'une chaîne** : **Regarder le live**, cloche des notifications, **Suivre**, menu ⋮ (épingler, masquer), **Chat**, **Commandes des bots** ; onglets Vidéos (filtre par mot et par jeu, **Chercher dans les VODs plus anciennes**), Temps forts, Collections, Clips, VODs retirées, Programme, À propos (ordre et onglets masqués : Personnaliser l'app).
- **Page d'une catégorie** : langue des lives (retenue pour toutes les catégories), tri, ♡ pour la suivre (200 au plus), grille ou liste.
- **Filtre par tag** : bouton 🏷 Tag de la page d'une catégorie ; seulement les lives qui portent tous les tags choisis (5 au plus, ✕ pour en retirer un), avec les tags les plus courants à toucher. Oublié en quittant la page.
- **Masquer** une chaîne (500 au plus), une catégorie (200) ou un tag (100) : appui long sur une carte ; « … masqué(s) ici · Gérer » ; liste et **Réafficher** dans Paramètres → Général → Chaînes et catégories masquées.
- **Suivre** : sur Twitch avec la session web, sinon sur l'appareil ; **Ne plus suivre** se confirme. Pas de bouton Suivre sur ta propre chaîne (compte connecté), au-dessus du chat, dans Découvrir, sur la page de la chaîne ni sur la TV : Twitch refuse qu'un compte se suive lui-même.

#### Téléchargements
- **Télécharger** une VOD : menu ⋮ du lecteur ; toute la VOD ou un passage (depuis ici, 10 min, début et fin, chapitres), qualité avec la taille estimée et l'espace libre, **Garder le son des passages coupés**, **Garder aussi le chat**.
- Onglet **Téléchargements** : 2 à la fois, avec une notification ; pause, reprise, **Réessayer**, suppression ; reprise au retour du réseau ; **Télécharger en Wi-Fi seulement** (attend le Wi-Fi) ; export en un seul fichier vidéo ; lecture hors ligne avec le chat.
- **Vos dernières VODs** (synchronisé avec le compte Twitch) avec **Effacer** : même onglet.

#### Compte Twitch, session web, points et drops
- **Connexion par code** (twitch.tv/activate dans le navigateur ou dans une page de l'app) ; jusqu'à 5 comptes gardés, **Changer de compte** : Paramètres → Compte.
- **Session web (points)** : Paramètres → Compte ; vérifiée au lancement (une session d'un autre compte est retirée), rappel sur l'accueil.
- **Points de chaîne** : solde, gains, coffres réclamés tout seuls, récompenses, avec celles de Twitch 🧪 : **Mettre mon message en évidence** (ton message ressort dans le chat) et **Envoyer un message en mode abonnés** (seulement quand le chat est réservé aux abonnés et que tu ne peux pas y écrire), un message de 500 caractères au plus ; bouton « Obtenir le bonus » avec une roue, grisé jusqu'à la réponse de Twitch ; suivi des points (Paramètres → Points, drops et prédictions → Points de chaîne) ; **Drops** (même groupe) ; **Regarder sans pub avec mon abonnement**.
- **Rétrospective Twitch** (Paramètres → Points, drops et prédictions → Rétrospective Twitch, session web) : ton année sur Twitch comme twitch.tv/annual-recap — heures regardées, jours, messages, subs offerts, trains de la Hype, clips, chaînes les plus regardées **avec leurs heures** (touchée : sa page s'ouvre), catégories (touchée : sa page), emotes, et la partie streamer si tu streames. Années passées (depuis 2023) en puces ; la nouvelle année arrive toute seule chaque décembre (requête qui s'adapte aux champs de Twitch, comme l'iPhone et le site). Quand la nouvelle sort (vérifié en décembre, et en janvier pour l'année d'avant), une carte de l'accueil l'annonce : « Voir ma rétrospective » l'ouvre, ✕ la retire jusqu'à l'an prochain ; plus de carte une fois cette année ouverte, et elle se masque dans Personnaliser (Accueil · cartes).
- **Sans compte Twitch** (Paramètres → Général) masque tout ce qui demande un compte.

#### Notifications, widget et raccourcis
- **Notifications de live** (Paramètres → Notifications) : vérifiées toutes les 15 min, avec **Regarder** et **Ne plus notifier cette chaîne** ; choix des chaînes dans **Chaînes notifiées** ou avec la cloche d'une chaîne. Dans la minute : le site ajouté à l'écran d'accueil (**Ouvrir le site**, mêmes paramètres) ; ntfy est retiré, et qui l'avait activé en est désabonné et l'apprend une fois.
- Avis dans l'app : réponses à tes signalements, drops.
- **Widget** « Chaînes suivies en direct » : jusqu'à 30 directs, épinglées d'abord, ⟳ pour rafraîchir, mis à jour toutes les 15 min.
- **Raccourcis** de l'icône (appui long sur l'icône) : les 4 dernières chaînes regardées, qui lancent leur direct ; retirés si « Streamers récents » est coupé.

#### Synchronisation et sauvegarde
- **Synchroniser mes réglages** avec le compte Twitch (les mêmes que sur le site et l'iPhone) : Paramètres → Général. **Synchroniser l'historique** : Paramètres → Sauvegarde.
- **Exporter** / **Importer** tes réglages (Tout ou Chaînes seulement, avec un résumé) : Paramètres → Sauvegarde. Le fichier s'appelle `twitchunblock-android-<version>-<date>.json` (même forme sur toutes les plateformes) 🧪 ; l'import accepte n'importe quel nom.
- **Envoyer mes réglages à TU Test** (et à TwitchUnblock depuis TU Test) : Paramètres → Sauvegarde.

#### Apparence et langues
- 7 couleurs d'accent, 3 fonds et 7 icônes (téléphone) : Paramètres → Général. **Personnaliser l'app** : onglets, accueil, page d'une chaîne, taille des jaquettes.
- **Taille du texte** de toute l'app, à la place de celle du système : Paramètres → Général (de 80 à 200 %).
- 7 langues : français, anglais, espagnol, russe, italien, japonais, chinois traditionnel (Paramètres → Général → Langue).
- Tutoriel au premier lancement, avec le choix de la langue ; **Revoir le tutoriel** : Paramètres → À propos.

#### Signalements, annonces et mises à jour
- **Signaler un bug ou une idée** : bouton de la barre du haut (un point quand une réponse t'attend), menu ⋮ du lecteur, Paramètres → À propos ; Bug, Idée ou Autre, contact, 3 photos, signé avec ton compte ou un pseudo ; **Mes signalements** avec les réponses.
- **Signalements rattachés au compte Twitch** : ceux signés avec ton compte reviennent dans « Mes signalements » après une réinstallation, sur un autre appareil ou depuis le site.
- **Annonces et sondages** sur l'accueil, avec **Signaler un bug** / **Proposer une idée** (pas sur la TV).
- **Mises à jour** cherchées sur GitHub (au plus toutes les 6 h), **Plus tard** ; **Journal des modifications** et **Vérifier les mises à jour** : Paramètres → À propos et Paramètres → Confidentialité et mises à jour.
- **Discord** et **Ko-fi** dans la barre du haut, avec une confirmation « Ouvrir … ? » ; **Me soutenir sur Ko-fi** dans Paramètres → À propos. 🧪 Discord, Ko-fi et Signaler un bug se masquent un par un dans Personnaliser l'app → En-tête ; ils restent dans les Paramètres.
- **Journal** de l'app (Paramètres → À propos → Journal, à exporter).
- **Plantages gardés** 🧪 : si l'app plante (même un service en arrière-plan), la trace est gardée sur le téléphone et ajoutée au journal à l'ouverture suivante, avec ce qu'Android a noté (plantage, blocage, mémoire faible) ; elle part avec ton prochain signalement, comme les autres erreurs. Rien n'est envoyé sans signalement.
- **Journal plus complet** 🧪 : écrans ouverts et fermés, actions du lecteur, du chat et du multi-live, réglages changés (valeurs sensibles masquées), requêtes réseau en échec (adresse sans paramètres ni IP), services de lecture et de téléchargement, notifications, TV, et ce que montre la page de connexion web (pages chargées, refus de Twitch, erreurs de la page). Les erreurs partent avec un signalement ; le reste sert au journal détaillé.
- **Journal détaillé** : en tête de la page Journal ; note bien plus de choses, ses 400 dernières lignes partent avec ton signalement.

#### Pour les experts
- **Worker personnel** (Paramètres → Worker personnel), avec « Tout passer par ce Worker » ; **Ma source** et **Mon proxy** (Paramètres → Lecteur).

#### Android TV
- Interface pour la télécommande, onglets **Accueil**, **Recherche**, **Suivis**, **Compte** ; connexion par QR code dans l'onglet Compte.
- **Accueil** : annonces, **Suivis** en direct, **Top streams**, **Catégories du moment**, rangée **Continuer à regarder** (place réglable dans Compte ; **Reprendre**, **Retirer de la liste**).
- **Suivis** (compte, ou chaînes suivies sur la TV), avec **Chaînes live pour toi** 🧪 après les directs suivis (celles de la langue de l'app : pas de session web sur la TV) ; recherche, page d'une chaîne (**Suivre** sur la TV, **Vidéos**, **Clips** par période, **Collections**, et en direct la rangée **Les spectateurs de … regardent aussi** 🧪) ; appui long sur le bouton central : **Masquer cette chaîne**, la catégorie ou un tag.
- **Lecteur** plein écran avec le chat posé dessus (retenu par chaîne) et le bandeau des pauses pub ; menu (↑ ou Menu) : **Qualité** (retenue), **Chat** (afficher, côté, hauteur, **Garder pour toutes les chaînes**, **Revenir au réglage par défaut**), **Minuteur de veille**, **Voir la chaîne**, **Ajouter au multi-live**, source du direct. À la fin d'un direct : « Le live est terminé », avec **Voir les VODs** et **Réessayer** ; après une coupure du réseau, la lecture repart seule. 🧪
- **Multi-live** : **Ajouter une chaîne ou une VOD**, **Audio uniquement**, **Retirer du multi-live**.
- Pas sur la TV : vitesse, compresseur, chapitres, heure réelle, retour en arrière du direct, image dans l'image et arrière-plan, écrire dans le chat, bandeaux, synchro du chat, points, drops, téléchargements, signalements, Ma source / Mon proxy, thèmes.

</details>

<details>
<summary><b>Réglages</b> · every setting, where it is and what it does</summary>

#### Où sont les réglages

Écran **Paramètres** : roue dentée en haut à droite (ton avatar si tu es connecté). Ce sont les réglages du téléphone et de la tablette ; Android TV a les siens, dans son onglet Compte (plus bas). « Synchronisé avec le compte Twitch » : le même réglage sur le site, l'app iPhone et tes autres appareils, tant que tu es connecté et que « Synchroniser mes réglages » est activé.

#### Paramètres → Compte
- **Se connecter avec Twitch** (*Sign in with Twitch*) — facultatif · connexion par code : l'app affiche un code à valider sur twitch.tv/activate, dans ton navigateur ou dans une page de l'app. Sert à écrire dans le chat, aux chaînes suivies du compte et au Top ; tout le reste marche sans compte.
- **Se déconnecter** (*Sign out*) — bouton à côté de ton nom · si la session web est connectée, l'app propose de la retirer aussi (**Retirer**) ou de la garder (**Se déconnecter**).
- **Changer de compte** (*Switch account*) — visible une fois connecté · connecte un autre compte par code ; le compte actuel reste tant que l'autre n'est pas connecté, puis il est gardé en dessous pour y revenir.
- **Autres comptes sur cet appareil** (*Other accounts on this device*) — liste des comptes gardés · **Utiliser** (*Use*) passe sur ce compte sans se reconnecter, **Retirer** (*Remove*) l'oublie après confirmation. 5 comptes gardés au plus : au-delà, le plus ancien est oublié.
- **Session web (points)** (*Web session (points)*) — non connectée par défaut · connexion à twitch.tv dans l'app, pour les points de chaîne, les drops, les prédictions et le visionnage sans pub des chaînes où tu es abonné. Boutons **Connecter** (*Connect*), **Rétablir la session** (*Restore the session*) quand elle a expiré, **Retirer** (*Remove*). Une session d'un autre compte que celui de l'app est retirée, avec un avis.

Ce groupe et le suivant sont masqués avec « Sans compte Twitch » (Paramètres → Général).

#### Paramètres → Points, drops et prédictions
- **Drops** (*Drops*) — page « Progression et récompenses » · campagnes en cours et ouvertes, **Obtenir**, **Lier** le compte de jeu ; ses trois interrupteurs sont détaillés juste en dessous. Demande la session web.
- **Rétrospective Twitch** (*Twitch Recap*) — page « Ton année sur Twitch » · la rétrospective annuelle de Twitch (session web), la dernière année d'office et les précédentes en puces ; lien vers la rétrospective complète sur twitch.tv.
- **Points de chaîne** (*Channel Points*) — page « Temps regardé et points gagnés » · minutes et points gagnés en regardant, comptés sur cet appareil par chaîne (avec la session web). **Effacer** (*Clear*) remet tout à zéro, après confirmation.
- **Obtenir les coffres auto** (*Auto-claim chests*) — activé par défaut · récupère les coffres de points dès qu'ils apparaissent (session web). Synchronisé avec le compte Twitch.
- **Regarder sans pub avec mon abonnement** (*Watch ad-free with my sub*) — activé par défaut · abonné à la chaîne (ou Turbo), le direct passe par ton compte Twitch : plus de pauses pub, et Twitch voit ton compte regarder la chaîne. Demande la session web. Synchronisé avec le compte Twitch.

#### Paramètres → Points, drops et prédictions → Drops
- **Faire progresser les drops** (*Earn drops while watching*) — activé par défaut · pendant un live qui a des drops, l'app fait compter ton visionnage par Twitch (petites requêtes, sans télécharger la vidéo une deuxième fois).
- **Obtenir automatiquement** (*Claim automatically*) — activé par défaut · un drop terminé est réclamé pour toi (vérifié toutes les 5 min pendant un live, et à l'ouverture de la page).
- **Me prévenir** (*Notify me*) — activé par défaut · une notification quand un drop est prêt à réclamer, ou quand l'app l'a réclamé. Android 13 et plus demande l'autorisation.

#### Paramètres → Général
- **Langue** (*Language*) — par défaut : celle de l'appareil (sinon English) · Français, English, Español, Русский, Italiano, 日本語 ou 繁體中文. Aussi sur Android TV.
- **Top des lives** (*Top streams*) — par défaut : Appareil (la langue de ton appareil) · langue des streamers du Top, parmi 33 langues. Synchronisé avec le compte Twitch.
- **Streamers récents** (*Recent Streamers*) — activé par défaut · raccourcis vers les dernières chaînes ouvertes, dans Recherche et sur l'icône de l'app. Coupé, les chaînes ouvertes ne sont plus retenues. Synchronisé avec le compte Twitch.
- **Chaînes et catégories masquées** (*Hidden channels and categories*) — page · chaînes et catégories masquées (appui long sur un live ou une catégorie → « Masquer »), à réafficher avec **Retirer**, et champ **Tags masqués** (*Hidden tags*) : tags séparés par des virgules, dont les lives sortent du Top, des catégories et de la recherche. Ce que tu suis n'est jamais masqué. Synchronisé avec le compte Twitch. Le nombre à côté du titre compte aussi les tags masqués.
- **Lives en liste** (*Streams as a list*) — coupé par défaut · lives en liste comme sur Twitch (miniature à gauche) au lieu de la grille, sur l'accueil et dans les catégories. Aussi au bouton grille / liste de ces pages.
- **Recommandations de Twitch** (*Twitch recommendations*) — activé par défaut · « Chaînes live pour toi » dans l'onglet Suivis et « Les spectateurs de … regardent aussi » pour une chaîne en direct (page de la chaîne, fiche du direct). Coupé, aucune de ces listes n'est demandée à Twitch. Dans la sauvegarde (`showRecommendations`). Aussi sur Android TV. 🧪
- **Recommandées dans Découvrir** 🧪 — coupé par défaut, seulement si les recommandations sont activées · les chaînes que Twitch te recommande passent en tête du fil Live de Découvrir, avant le top (les suivies ont leur propre fil). Dans la sauvegarde.
- **Personnaliser l'app** (*Customize the app*) — page « Onglets, accueil, catégories suivies » (détail juste en dessous). Toute la page est synchronisée avec le compte Twitch.
- **Couleur d'accent** (*Accent color*) — par défaut : Violet Twitch · couleur des boutons, de l'onglet actif et des liens : Violet Twitch, Bleu, Vert, Rose, Orange, Rouge ou Turquoise. Propre à l'appareil.
- **Fond** (*Background*) — par défaut : Sombre · Sombre, Noir OLED ou Ardoise. Propre à l'appareil.
- **Icône de l'app** (*App icon*) — par défaut : Classique · Classique, Violet, Nuit, Clair, Contraste, Néon ou Twitch (l'icône de l'app Twitch). Le lanceur peut mettre quelques secondes à l'afficher ; si l'app disparaît de l'écran d'accueil, remets-la depuis la liste des apps.
- **Taille du texte** (*Text size*) — par défaut : Taille du système · 80, 90, 100, 110, 120, 130, 150, 175 ou 200 % pour tout le texte de l'app, appliqué tout de suite ; les icônes et les boutons gardent leur taille. Propre à l'appareil, dans la sauvegarde.
- **Synchroniser mes réglages** (*Sync my settings*) — activé par défaut · avec ton compte Twitch, les mêmes réglages sur le site, l'app iPhone et tes autres appareils : chat, emotes masquées et favorites, langue du top, vitesse des VODs, chaînes épinglées, masqués, personnalisation, événements du direct. La langue, la qualité, les notifications et l'apparence restent propres à chaque appareil.
- **Sans compte Twitch** (*No Twitch account*) — coupé par défaut · masque tout ce qui demande un compte ou invite à se connecter : groupes Compte et Points, drops et prédictions, cartes de connexion de l'accueil, rappels du lecteur, du chat et des prédictions, création de clips. Grisé tant qu'un compte ou une session web est connecté. Les chaînes suivies restent sur l'appareil.
- **Reprendre les VODs** (*Resume VODs*) — activé par défaut · retient où tu t'es arrêté dans chaque VOD (« Continuer à regarder », barre des vignettes). Coupé, aucune position n'est gardée ni envoyée à ton compte, et les VODs partent du début.

#### Paramètres → Général → Personnaliser l'app
- **Onglets** (*Tabs*) — par défaut : Accueil, Découvrir, Recherche, Suivis, Téléchargements, tous affichés · les flèches changent l'ordre, l'interrupteur masque un onglet ; il en reste toujours un.
- **Onglet au lancement** (*Tab at launch*) — par défaut : Accueil · l'onglet ouvert au lancement, parmi ceux affichés.
- **Accueil · cartes** (*Home · cards*) — activées par défaut · **Annonces du développeur**, **Invitation à se connecter** et **Rappel de la session web**, chacune seulement quand elle a lieu d'être. Les deux dernières sont masquées d'office avec « Sans compte Twitch ».
- **Accueil · ordre des parties** (*Home · order of sections*) — par défaut : Continuer à regarder, Suivis, Catégories suivies, Top streams · flèches pour l'ordre, interrupteur pour masquer une partie.
- **Ordre des chaînes suivies** (*Followed channels order*) — par défaut : Par spectateurs · « Les plus regardées » : après les épinglées, les chaînes que tu regardes le plus sur cet appareil passent devant, dans Suivis et sur l'accueil (le temps récent compte plus ; chaque minute de direct ou de VOD compte, pas les clips). Le temps regardé reste sur l'appareil.
- **Épinglées triées par spectateurs** (*Pinned sorted by viewers*) — activé par défaut · les directs des chaînes épinglées restent en tête des Suivis, la plus regardée d'abord ; coupé, dans l'ordre où tu les as épinglées.
- **En-tête** (*Header*) — tous affichés par défaut · Discord, Ko-fi et Signaler un bug, les boutons de la barre du haut : chacun se masque ; ils restent dans les Paramètres. 🧪
- **Page d'une chaîne · onglets** (*Channel page · tabs*) — par défaut : Vidéos, Temps forts, Collections, Clips, VODs retirées, Programme, À propos · ordre et onglets masqués ; la page s'ouvre sur le premier affiché, et le Programme n'apparaît que si la chaîne en a un.
- **Taille des jaquettes** (*Cover size*) — par défaut : Normale · Normale ou Compacte, pour la rangée Catégories suivies de l'accueil.
- **Ordre** (*Order*) — par défaut : Plus de spectateurs · ou Nom (A → Z), pour les catégories suivies.
- **Rétablir la disposition d'origine** (*Restore the default layout*) — bouton · après confirmation, toute cette page revient comme au premier lancement.

#### Paramètres → Lecteur
- **Qualité préférée** (*Preferred quality*) — par défaut : Auto (selon le débit) · qualité de départ des directs et des VODs : Auto, Source, 1080p, 720p, 480p, 360p, 160p ou Audio uniquement. Une qualité choisie dans le lecteur en Wi-Fi devient la préférée. Aussi sur Android TV.
- **Qualité en données mobiles** (*Quality on mobile data*) — par défaut : Auto (selon le débit) · en données mobiles, directs et VODs démarrent dans cette qualité : Auto, Comme en Wi-Fi, 720p, 480p, 360p ou Audio uniquement. Auto suit le débit, l'image ne gèle plus quand le réseau faiblit.
- **Lecture automatique dans Découvrir** (*Autoplay in Discover*) — activé par défaut · la page affichée de Découvrir joue un aperçu muet ; coupée, seulement l'image, avec ▶︎ pour lancer l'aperçu.
- **Aperçu du direct sur la page d'une chaîne** (*Live preview on a channel page*) — activé par défaut · une chaîne en direct joue un aperçu muet sur sa page ; coupé, seulement le titre et Regarder. Gardé dans la sauvegarde (commun avec l'iPhone). 🧪
- **Mode latence basse** (*Low latency mode*) — activé par défaut · reste au plus près du direct, comme sur Twitch ; peut charger un peu plus souvent sur une connexion lente. S'applique au prochain direct lancé. Aussi sur Android TV.
- **Lecture en arrière-plan** (*Background playback*) — activé par défaut · le son continue quand tu quittes l'app ou éteins l'écran, avec les commandes dans la notification.
- **Image dans l'image** (*Picture-in-picture*) — activé par défaut · en quittant l'app pendant une lecture, la vidéo continue dans une petite fenêtre. Android 8 ou plus.
- **Télécharger en Wi-Fi seulement** (*Download on Wi-Fi only*) — coupé par défaut · rien ne se télécharge en données mobiles : un téléchargement attend le Wi-Fi, puis repart seul. Aussi dans l'onglet Téléchargements et la fenêtre de téléchargement.
- **Remplir l'écran (paysage)** (*Fill the screen (landscape)*) — coupé par défaut · en paysage, l'image va jusqu'aux bords (haut et bas coupés) ; coupé, l'image reste entière avec des bandes sur les côtés.
- **Fond flou en plein écran** (*Blurred background in fullscreen*) — coupé par défaut · en plein écran (paysage), une copie floutée et assombrie de l'image, étirée à tout le lecteur, remplace les bandes noires autour de la vidéo (petite capture de l'image dix fois par seconde, floutée par le GPU). Visible seulement sur Android 12 ou plus ; coupé en économie d'énergie, avec « Remplir l'écran », en image dans l'image et dans le mini-lecteur ; pas sur Android TV. Dans la sauvegarde (`android_ambientBlur`). 🧪
- **Volume et luminosité en glissant** (*Swipe for volume and brightness*) — activé par défaut · en paysage, glisser verticalement sur la moitié droite de l'image règle le volume, sur la moitié gauche la luminosité du lecteur (rendue en le quittant). Pas en portrait. Le couper (comme changer un autre réglage du lecteur ou du chat) ne fait plus planter l'app au lancement suivant 🧪.
- **Masquer les infos sous la vidéo** (*Hide the info under the video*) — coupé par défaut · en portrait, la barre de progression, le titre et les points de chaîne partent avec les commandes pour laisser la place au chat ; toucher la vidéo les fait revenir.
- **Compresseur audio** (*Audio compressor*) — coupé par défaut · rabote les pics de son et remonte les passages calmes, comme celui de FrankerFaceZ, en direct, en VOD et dans le multi-live. Aussi dans le menu ⋮ du lecteur.
- **Audio spatial (écouteurs)** (*Spatial audio (headphones)*) — par défaut : Automatique · « Désactivé » garde le son en stéréo, sans suivi de la tête, même avec des écouteurs compatibles ; « Automatique » laisse Android choisir. Android 12L ou plus.
- **Audio uniquement en arrière-plan** (*Audio only in the background*) — coupé par défaut · écran verrouillé ou autre app, sans image dans l'image : seul le son est chargé (beaucoup moins de données) ; l'image revient, dans la même qualité, au retour. Visible quand « Lecture en arrière-plan » est activée.
- **PiP en quittant le lecteur** (*PiP when leaving the player*) — coupé par défaut · réduire un direct ou une VOD (glissé vers le bas, Retour) l'ouvre en image dans l'image au lieu du mini-lecteur, si la vidéo joue. Android 8 ou plus.
- **Afficher la latence** (*Show latency*) — coupé par défaut · pastille sur le lecteur : le retard du direct, en secondes.
- **Ordre des sources du direct** (*Live source order*) — par défaut : Moldavie (test), puis Twitch officiel (pubs), avec Ma source et Mon proxy en tête quand ils sont réglés · les sources sont essayées dans cet ordre, la suivante prend le relais si une ne répond pas ; flèches **Monter** / **Descendre**, **Ordre par défaut** (*Default order*). Le serveur TwitchUnblock reste le dernier secours. La liste peut gagner ou perdre un relais sans mise à jour : l’ordre par défaut la suit, un ordre changé garde sa première source. Aucune source ne bloque les pauses pub de la chaîne : abonné, active « Regarder sans pub avec mon abonnement ».
- **Ma source** (*My source*) — vide par défaut · adresse de ton propre serveur luminous-ttv (https://, un nom de domaine, sans port ni paramètres), essayé avant les autres sources. **Enregistrer**, **Retirer** ; **Ajouter une source** (*Add a source*) pour en avoir jusqu'à 5.
- **Mon proxy** (*My proxy*) — vide par défaut · ton propre proxy HTTP (hôte:port, identifiant et mot de passe facultatifs) : quand il sert, le jeton, la liste maîtresse et les playlists passent par lui, les segments restent en direct ; il se place en tête de l'ordre. **Ajouter un proxy** (*Add a proxy*) pour en avoir jusqu'à 5. Propre à l'appareil : ni dans la sauvegarde ni synchronisé.
- **Qualités supérieures (si la chaîne les propose)** (*Higher qualities (if the channel offers them)*) — coupé par défaut · 1440p et plus, parfois en HEVC ou AV1, des chaînes en Enhanced Broadcasting ; sur Android, seulement quand ton compte regarde la chaîne sans pub (abonnement ou Turbo, session web et « Regarder sans pub avec mon abonnement »). Le texte dit quels codecs l'appareil décode. S'applique au prochain direct lancé.
- **Pendant les pubs : autre source ou 360p** (*During ad breaks: another source or 360p*) — activé par défaut · pendant une pause pub de Twitch, le lecteur essaie d’abord l’autre source dans ta qualité (Twitch officiel, ou la Moldavie si tu regardes déjà par Twitch officiel) ; si elle a aussi une pub, le flux d’aperçu de Twitch (« autoplay », 360p au plus), presque toujours sans pub. Il revient à ta source et ta qualité à la fin de la pause ; si les deux ont une pub, rien ne change (bandeau, son coupé). Pas avec le flux du compte, l’image verticale ni le multi-live. Synchronisé avec le compte Twitch.
- **Rétablir le son des passages coupés** (*Restore muted sound*) — activé par défaut · un jour ou deux après le live, l'app remet le son d'origine des passages coupés pour musique protégée, en lecture comme dans les téléchargements.
- **Chat dans le multi-live** (*Chat in multi-live*) — activé par défaut · en paysage, le chat de la vidéo qui a le son (rejoué pour une VOD), à droite de la mosaïque. Aussi au bouton du chat sur la mosaïque.
- **Un chat sous chaque vidéo** (*A chat under each video*) — coupé par défaut · multi-live à deux vidéos, en paysage : chaque vidéo a son propre chat dessous (rejoué pour une VOD), au lieu d'un seul chat à côté de la mosaïque ; avec trois ou quatre vidéos, ou en portrait, rien ne change. Visible quand « Chat dans le multi-live » est activé ; aussi au bouton deux colonnes, au-dessus de celui du chat, quand il peut s'appliquer. Dans la sauvegarde (`multiSplitChat`, commun avec l'iPhone). 🧪

#### Paramètres → Chat
- **Couper le chat** (*Turn off chat*) — désactivé par défaut · vidéo seule, comme sur l'iPhone et le site : ni chat ni bouton du chat, dans le lecteur et le multi-live ; en portrait, la vidéo prend la place du chat, centrée. L'ancien « Afficher le chat » de Paramètres → Lecteur, à l'envers (même réglage, gardé). Aussi sur Android TV (« Chat par défaut »). 🧪
- **Horodatage** (*Timestamps*) — activé par défaut · l'heure devant chaque message. Synchronisé avec le compte Twitch.
- **Afficher les messages supprimés** (*Show deleted messages*) — coupé par défaut · garde barrés les messages retirés par la modération au lieu de les faire disparaître. Synchronisé avec le compte Twitch.
- **Charger les messages récents** (*Load recent messages*) — activé par défaut · affiche les dernières lignes d'avant ton arrivée, prises chez recent-messages.robotty.de (service tiers). Synchronisé avec le compte Twitch.
- **Masquer les bots** (*Hide bots*) — coupé par défaut · Nightbot, StreamElements, Fossabot et les autres bots connus. Synchronisé avec le compte Twitch.
- **Masquer les subs offerts** (*Hide gifted subs*) — coupé par défaut · retire les lignes « X a offert un sub à Y » ; le message du lot reste. Synchronisé avec le compte Twitch.
- **Masquer les séries de visionnage** (*Hide watch streaks*) — coupé par défaut · retire les lignes « X a regardé N directs d'affilée ». Synchronisé avec le compte Twitch. 🧪
- **Messages mis en évidence sans couleur** (*Plain highlighted messages*) — coupé par défaut · les messages envoyés avec « Mettre mon message en évidence » (points de chaîne) perdent leur fond jaune et s'affichent comme les autres. Synchronisé avec le compte Twitch. 🧪
- **Masquer les commandes** (*Hide commands*) — coupé par défaut · les messages qui commencent par « ! ». Synchronisé avec le compte Twitch.
- **Mots masqués** (*Muted words*) — vide par défaut · mots séparés par des virgules (50 au plus) : les messages qui les contiennent ne s'affichent pas. Synchronisé avec le compte Twitch.
- **Mots surlignés** (*Highlighted words*) — vide par défaut · mots séparés par des virgules (30 au plus) : les messages qui les contiennent, ou qui te mentionnent, sont mis en avant. Synchronisé avec le compte Twitch.
- **{n} personne(s) masquée(s)** (*{n} hidden user(s)*) — visible quand tu as masqué quelqu'un (fiche d'une personne → « Masquer dans le chat ») · **Effacer** (*Clear*) les réaffiche toutes, après « Confirmer ? ». Synchronisé avec le compte Twitch.
- **Taille du texte** (*Font size*) — par défaut : 14 · curseur de 10 à 22.
- **Chat synchronisé avec la vidéo** (*Chat synced with the video*) — activé par défaut · les messages du direct attendent que l'image les rattrape, le retard suit le lecteur ; les tiens s'affichent tout de suite. La pastille ⏱ au-dessus du chat coupe ou rallume la synchro.
- **Ajustement de la synchro** (*Sync adjustment*) — par défaut : 0 s · de −20 à +20 s : ajoute des secondes si le chat est encore en avance sur l'image, retires-en s'il est en retard. Visible quand la synchro est activée ; aussi par un appui long sur la pastille ⏱.
- **Afficher la zone d'envoi** (*Show the message box*) — activé par défaut · champ, emotes et bouton Envoyer sous le chat ; masquée, la place revient aux messages, et les points et le menu ⋯ restent en bas à droite du chat. Synchronisé avec le compte Twitch.
- **Suggestions du clavier** (*Keyboard suggestions*) — activé par défaut · correction automatique du clavier dans le champ du chat ; coupe-la si le clavier corrige tes emotes. Synchronisé avec le compte Twitch.

#### Paramètres → Chat → Chat · bandeaux
- **Drops de la chaîne** (*Channel drops*) — activé par défaut · une carte en haut du chat quand la chaîne a des drops (à fermer). Synchronisé avec le compte Twitch.
- **Special Events** (*Special Events*) — activé par défaut · les campagnes de récompenses de Twitch elle-même (« 1 Month of Apple TV »…), en carte comme les drops ; masquées, les drops de la chaîne restent. Visible quand « Drops de la chaîne » est activé. Synchronisé avec le compte Twitch.
- **Bouton Suivre au-dessus du chat** (*Follow button above the chat*) — activé par défaut · dans le lecteur, au-dessus des messages ; la page de la chaîne garde le sien. Synchronisé avec le compte Twitch.
- **Bandeaux repliés en paysage** (*Collapsed banners in landscape*) — coupé par défaut · épinglé, drops, sondages, prédictions et raid sur une seule ligne au-dessus du chat ; la toucher les déplie.

#### Paramètres → Chat → Taille du chat
La **taille du texte** du chat (*Font size*) n'est pas dans cette carte : c'est le curseur **Taille du texte** juste au-dessus, dans Paramètres → Chat (de 10 à 22, 14 par défaut). La carte règle le reste de la mise en page :
- **Aperçu** — deux messages d'exemple, redessinés à chaque changement des réglages ci-dessous.
- **Espace entre messages** (*Message spacing*) — par défaut : 6 dp · de 0 à 16 dp.
- **Taille des badges** (*Badge scale*) — par défaut : 1.00× · de 0.50× à 2.00× ; les badges suivent aussi la taille du texte.
- **Taille des émoticônes** (*Emote scale*) — par défaut : 1.00× · de 0.50× à 2.00× ; les emotes suivent aussi la taille du texte.
- **Format de l'heure** (*Time format*) — par défaut : Auto · Auto (réglage de l'appareil), 12 h ou 24 h, pour l'heure des messages du chat et du journal. Synchronisé avec le compte Twitch.
- **Fond alterné des lignes** (*Alternating line background*) — par défaut : Non · une ligne sur deux sur un fond teinté, Gris, Violet, Bleu, Vert, Orange ou Rouge, pour suivre le chat plus facilement (pas quand le chat est posé sur la vidéo). Synchronisé avec le compte Twitch.
- **Largeur du chat** (*Chat width*) — par défaut : 32 % · de 20 à 60 %, en paysage seulement, que le chat soit en colonne ou posé sur l'image ; aussi en glissant la poignée du chat.
- **Place du chat en paysage** (*Chat position in landscape*) — par défaut : Droite · Toute la hauteur · à gauche ou à droite, en colonne à côté de l'image ou posé dessus ; posé sur l'image, il peut aussi aller en haut ou en bas (dans un coin), et se déplace en glissant sa poignée du haut : lâché, il se cale dans le coin ou au milieu du bord le plus proche.
- **Rétablir les valeurs par défaut** (*Reset to defaults*) — bouton · remet la taille du texte (14), l'horodatage (activé), l'espace entre messages (6 dp), les badges et les emotes (1.00×), la largeur (32 %), la place du chat (Droite · Toute la hauteur) et le fond alterné (Non).

#### Paramètres → Chat → bas du groupe
- **Émoticônes masquées** (*Hidden emotes*) — aucune par défaut · liste des emotes masquées (appui long sur une emote dans le chat, ou sa fiche → « Masquer cette émoticône ») : dans le chat, elles s'affichent comme le mot tapé. 👁 en réaffiche une, **Tout réafficher** (*Show them all again*) les réaffiche toutes. Synchronisé avec le compte Twitch.
- **Identité dans le chat** (*Chat identity*) — demande la session web · le badge montré à côté de ton nom : le badge global (dans tous les chats) et celui de la chaîne en lecture (abonnement, bits…), qui le remplace sur cette chaîne ; changé sur Twitch aussi.
- **Couleur du pseudo** (*Username color*) — demande un compte connecté · change ta couleur dans le chat parmi les couleurs de Twitch (sur ton compte Twitch). Aussi dans le menu ⋯ du chat.

#### Paramètres → Événements du direct
- **Messages épinglés** (*Pinned messages*) — activé par défaut · le bandeau des messages épinglés. Synchronisé avec le compte Twitch.
- **Sondages & prédictions** (*Polls & predictions*) — activé par défaut · sondages, prédictions et hype train au-dessus du chat (voter et parier demandent la session web). Synchronisé avec le compte Twitch.
- **Système de raid** (*Raid system*) — activé par défaut · bannière du raid, et l'app rejoint toute seule la chaîne raidée. Synchronisé avec le compte Twitch.
- **Série de visionnage** (*Watch streak*) — activé par défaut · le badge 🔥 de ta série. Synchronisé avec le compte Twitch.

#### Paramètres → Notifications
- **Notifications de live** (*Live notifications*) — coupé par défaut · prévient quand une chaîne suivie (compte Twitch ou appareil) passe en live, vérifié toutes les 15 minutes, même app fermée. Android 13 et plus demande l'autorisation ; si Android bloque les notifications, un lien ouvre ses réglages. Une fois activé : **Envoyer une notification de test** (*Send a test notification*).
- **Notifications instantanées : le site en web app** (*Instant notifications: the website as a web app*) · dans la minute, même app fermée : le site ajouté à l'écran d'accueil envoie lui-même les notifications ; **Ouvrir le site** (*Open the website*) ouvre son guide (`?install=notifications`). Pas sur Android TV. Remplace **Notifications instantanées (ntfy)**, retiré : qui l'avait activé en est désabonné (le Worker oublie son sujet, et ne lui envoyait plus qu'une invitation à passer au site) et l'apprend une fois (avis **Fin des notifications ntfy**, avec **Ouvrir le site**).
- **Chaînes notifiées** (*Notified channels*) — par défaut : toutes tes chaînes suivies · un interrupteur par chaîne, **Tout activer** / **Tout couper** ; une chaîne suivie plus tard est allumée d'office. Visible quand les notifications de live sont activées ; aussi la cloche de la page d'une chaîne et du champ du chat.

#### Paramètres → Confidentialité et mises à jour
- **Compter mon utilisation** (*Count my usage*) — activé par défaut · un signal par heure au plus pour les statistiques publiques (/stats) : langue, type d'appareil, sources des directs ; jamais de chaîne regardée. Le couper efface aussi ton installation côté serveur. Les pauses pub vues (heure, source, type) y sont aussi comptées.
- **Vérifier les mises à jour** (*Check for updates*) — bouton · cherche tout de suite une nouvelle version sur GitHub (l'app le fait d'elle-même au plus toutes les 6 h) ; dit « L'app est à jour », ou la version disponible, même une version écartée par « Plus tard ».

#### Paramètres → Sauvegarde
- **Exporter** (*Export*) — bouton · un fichier .json (`twitchunblock-android-<version>-<date>.json`, la forme commune à toutes les plateformes 🧪) avec tes chaînes (suivies, épinglées, masquées), tes réglages, ta personnalisation et « Continuer à regarder », à reprendre dans TU Test, après une réinstallation ou sur le site. Tes connexions Twitch n'y sont jamais.
- **Importer** (*Import*) — bouton · lit une sauvegarde TwitchUnblock (de l'app, du site ou de l'iPhone) et demande **Tout** (*Everything*) ou **Chaînes seulement** (*Channels only*) ; rien n'est retiré, et un résumé dit ce qui a été repris (300 chaînes suivies au plus sur l'appareil).
- **Envoyer mes réglages à TU Test** / **à TwitchUnblock** (*Send my settings to …*) — visible quand l'autre app est installée · sans fichier : l'autre app s'ouvre et reprend tes chaînes, tes réglages et « Continuer à regarder » après ta confirmation (Tout, Chaînes seulement ou Annuler).
- **Synchroniser l'historique** (*Sync history*) — activé par défaut · chaînes et VODs récentes, et la reprise des VODs, partagées avec l'app iPhone et le site (avec ton compte Twitch). L'heure de la dernière synchronisation s'affiche dessous.

#### Paramètres → Worker personnel
- **Adresse du Worker** + **Vérifier et utiliser** (*Check and use*) — vide par défaut (Workers officiels) · si le Worker de TwitchUnblock tombe, l'app peut passer par le tien (déployé depuis le dépôt du site, sur Cloudflare ou avec Docker) : vérifié avant d'être gardé (https seulement), il sert d'abord pour les lives, les VODs et les playlists, les Workers officiels restant en secours. **Revenir aux Workers officiels** (*Back to the official Workers*) le retire.
- **Tout passer par ce Worker** (*Send everything through this Worker*) — coupé par défaut · aussi la sauvegarde de l'historique, les retours, les annonces et le comptage ; ton jeton Twitch lui est alors envoyé, à n'activer que pour un Worker que tu héberges. Refusé si ce Worker n'a pas de base D1. Visible quand un Worker personnel est en service.

#### Paramètres → À propos
- **TwitchUnblock + numéro de version** — « · TU Test » pour l'app de test.
- **Versions sur GitHub** (*Releases on GitHub*) — ouvre la page des versions (APK).
- **Discord** (*Discord*) — ouvre le serveur Discord.
- **Me soutenir sur Ko-fi** (*Support me on Ko-fi*) — ouvre ko-fi.com/mxfia19.
- **Signaler un bug ou proposer une idée** (*Report a bug or suggest an idea*) — formulaire (Bug, Idée ou Autre ; message, contact, 3 photos, signé avec ton compte Twitch ou un pseudo) et **Mes signalements**, avec les réponses.
- **Journal** (*Log*) — page · ce que l'app a fait, avec un menu d'export (copier, partager, fichier .txt) et **Effacer** (*Clear*). Un plantage de la fois d'avant y apparaît en erreur « Plantage » 🧪.
- **Journal détaillé** (*Detailed log*) — coupé par défaut · en tête de la page Journal : note bien plus de choses (lecteur, réseau, chat) pour comprendre un bug ; à activer avant de refaire le bug, ses 400 dernières lignes partent alors avec ton signalement, sans mot de passe ni jeton. Le filtre **Détail** les mêle au journal.
- **Journal des modifications** (*Changelog*) — chaque version publiée avec ses nouveautés, marquée « Installée » ou « Disponible ».
- **Revoir le tutoriel** (*Replay the tutorial*) — relance la visite guidée.

#### Android TV · onglet Compte (TV seulement)
- **Connexion** — scanne le QR code avec ton téléphone, ou va sur twitch.tv/activate et entre le code affiché. **Se déconnecter** (*Sign out*) à côté de ton nom.
- **Langue** (*Language*) — par défaut : celle de l'appareil (sinon English) · les 7 langues de l'app.
- **Qualité préférée** (*Preferred quality*) — par défaut : Auto (selon le débit) · Auto, Source, 1080p, 720p, 480p, 360p, 160p ou Audio uniquement. Une qualité choisie dans le menu du lecteur devient la préférée (pas en données mobiles).
- **Source du direct** (*Live source*) — par défaut : Auto · Auto, Moldavie (test) ou Twitch officiel (pubs) : la source essayée en premier.
- **Mode latence basse** (*Low latency mode*) — activé par défaut · reste au plus près du direct.
- **Chat par défaut** (*Chat by default*) — par défaut : Affiché · Affiché ou Masqué, pour les chaînes sans réglage propre.
- **Côté du chat** (*Chat side*) — par défaut : À droite · À gauche ou À droite.
- **Hauteur du chat** (*Chat height*) — par défaut : Toute la hauteur · ou Moitié haute, Moitié basse.
- **Oublier les réglages propres aux chaînes** (*Forget per-channel chat settings*) — visible quand il y en a · efface le chat retenu chaîne par chaîne depuis le menu Chat du lecteur.
- **Rangée « Continuer à regarder »** (*“Continue watching” row*) — par défaut : Au-dessus des directs · Au-dessus des directs, Sous les directs ou Masquée, sur l'accueil.
- **Recommandations de Twitch** (*Twitch recommendations*) — activé par défaut · « Chaînes live pour toi » dans Suivis et la rangée « Les spectateurs de … regardent aussi » d'une chaîne en direct. 🧪
- **Chaînes et catégories masquées** (*Hidden channels and categories*) — liste des chaînes, catégories et tags masqués (bouton central maintenu sur une carte du Top ou d'une catégorie → « Masquer ») · **Réafficher** (*Show again*) un à un, **Tout réafficher** (*Show all again*).

#### Autres endroits
- **Qualité** (*Quality*) — bouton de qualité en haut du lecteur · la qualité choisie en Wi-Fi devient la « Qualité préférée ».
- **Source du direct** (*Live source*) — même menu, ligne « Source du direct : … ▾ » · choisir une source la met en tête de « Ordre des sources du direct » et relance le direct par elle.
- **Vitesse** (*Speed*) — menu ⋮ du lecteur · de 0,25× à 2× (de 1× à 2× en direct, pour rattraper un direct reculé) ; retenue d'une VOD à l'autre, les clips repartent à 1×. Synchronisé avec le compte Twitch.
- **Compresseur audio** (*Audio compressor*) — menu ⋮ du lecteur · le même réglage que dans Paramètres → Lecteur.
- **Image verticale** (*Vertical video*) — bouton rond sur l'image d'un direct qui en a une · choix retenu : les directs suivants qui ont une image verticale partent dessus.
- **Bouton du chat en paysage** — dans le lecteur · passe par « Chat : colonne », « Chat : superposé » et « Chat : masqué » (masqué par défaut) ; le choix est retenu.
- **Chat masqué sur cette chaîne** (*Chat hidden on this channel*) — bouton du chat en paysage · masquer le chat ne vaut que pour la chaîne regardée (200 chaînes au plus) ; appui long sur le bouton : **Garder pour toutes les chaînes** (*Use for all channels*) ou **Revenir au réglage par défaut** (*Back to the default*).
- **Poignée du chat** — en paysage · la glisser change la « Largeur du chat » ; posé sur l'image, glisser sa poignée du haut change la « Place du chat en paysage ».
- **Pastille ⏱** — au-dessus du chat d'un direct · toucher coupe ou rallume « Chat synchronisé avec la vidéo » ; appui long : **Retarder le chat (+1 s)**, **Avancer le chat (−1 s)**, **Revenir à la synchro auto seule** (« Ajustement de la synchro »).
- **Ligne des bandeaux** — en paysage · replier les bandeaux en une ligne, ou la toucher pour les déplier, change « Bandeaux repliés en paysage ».
- **Masquer ce bouton dans le lecteur** (*Hide this button in the player*) — fenêtre « Ne plus suivre » du bouton Suivre au-dessus du chat · coupe « Bouton Suivre au-dessus du chat ».
- **Masquer dans le chat** / **Réafficher dans le chat** (*Hide in chat*) — fiche d'une personne (toucher un message ou un pseudo) · ses messages disparaissent du chat ; liste dans Paramètres → Chat. Synchronisé avec le compte Twitch.
- **Ajouter aux favoris** / **Masquer cette émoticône** (*Add to favorites* / *Hide this emote*) — appui long sur une emote, ou sa fiche · favorites en tête du sélecteur et de l'autocomplétion (100 au plus), masquées affichées comme le mot tapé (200 au plus). Synchronisé avec le compte Twitch.
- **Couleur du pseudo** (*Username color*) — menu ⋯ du chat · comme dans Paramètres → Chat.
- **Activer les outils de modération** (*Enable moderation tools*) — liste « Dans le chat » ou fiche d'une personne, quand tu modères la chaîne · connexion par code avec le droit de modération en plus, redemandé aux connexions suivantes jusqu'à la déconnexion.
- **Cloche** — page d'une chaîne et champ du chat · notifications de live de cette chaîne (« Chaînes notifiées »).
- **Appui long sur un live** — accueil, catégories, Top · **Ajouter au multi-live**, **Épingler en tête des suivis** / **Ne plus épingler** (chaînes suivies), **Masquer cette chaîne**, **Masquer la catégorie « … »**, **Masquer le tag « … »** (5 tags au plus). Aussi : menu ⋮ de la page d'une chaîne (épingler, masquer) et appui long sur une catégorie (masquer). Épinglées et masqués synchronisés avec le compte Twitch ; la sélection du multi-live est gardée d'une fois à l'autre.
- **Grille / liste** (*Show as grid* / *Show as list*) — bouton de l'accueil et des catégories · le même réglage que « Lives en liste ».
- **Langue des lives d'une catégorie** — page d'une catégorie · par défaut : Toutes les langues ; la même pour toutes les catégories.
- **Filtre par tag** (*Tag*) — page d'une catégorie · bouton 🏷 : seulement les lives qui portent tous les tags choisis (5 au plus) ; pas retenu en quittant la page.
- **Filtre par tag du top** (*Tag*) — accueil, à côté de la langue du Top · bouton 🏷 : seulement les lives du top qui portent tous les tags choisis (5 au plus), dans ta langue ou dans le monde, page après page avec « Charger plus » (aussi avec un compte) ; gardé tant que l'app tourne.
- **✕ de la carte « Session web »** — accueil · la masque pendant une semaine.
- **Qualité, Chat, Garder pour toutes les chaînes, Revenir au réglage par défaut** (TV seulement) — menu du lecteur de la TV (↑ ou Menu) · la qualité choisie devient la préférée (pas en données mobiles) ; afficher, masquer ou déplacer le chat vaut pour la chaîne regardée, retenu par chaîne.

</details>

---

<sub>Not affiliated with Twitch. MIT license, like the iPhone app.</sub>
