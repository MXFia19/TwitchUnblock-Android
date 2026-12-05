<div align="center">

<img src="assets/icons/purple.png" width="112" alt="TwitchUnblock icon">

# TwitchUnblock for Android

**Twitch lives, VODs and clips without a subscription, with the real chat.**<br>
One app for phones, tablets and Android TV.

<a href="https://github.com/MXFia19/TwitchUnblock-Android/releases"><img src="https://img.shields.io/badge/Download-APK-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Download the APK"></a>

[![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](#-install)
[![Android TV](https://img.shields.io/badge/Android%20TV-yes-3DDC84?logo=android&logoColor=white)](#-install)
[![Discord](https://img.shields.io/badge/Discord-join%20the%20community-5865F2?logo=discord&logoColor=white)](https://discord.gg/cEsMRdxsVq)
[![License: MIT](https://img.shields.io/badge/license-MIT-2ea44f)](LICENSE)

[iPhone & iPad app](https://github.com/MXFia19/TwitchUnblock) · [Website](https://twitchunblock-web.pages.dev) · [Discord](https://discord.gg/cEsMRdxsVq)

</div>

> [!NOTE]
> **Work in progress.** The app is ported from the [iPhone app](https://github.com/MXFia19/TwitchUnblock)
> one batch of features at a time ([port status](#-details-in-french) below, in French).
> Bug reports on Discord help a lot.

## ✨ Features

- 📺 **Lives and VODs without a subscription**, from the Bulgaria relay (test) or official Twitch.
- 💬 **The real chat:** Twitch, BTTV, FFZ and 7TV emotes, badges, polls, predictions, hype trains and raids. Settings → Chat: **Timestamps** (the time in front of each message, on by default — turn it off to hide it), deleted messages, bots, gifted subs.
- 🎬 **Picture in picture, background playback, sleep timer, multi-live and downloads.**
- 🎁 **With your Twitch account:** channel points, drops, follows and live notifications.
- 📡 **Android TV:** the same app, made for the remote.
- 🌍 **7 languages**, the same as the iPhone app.

## 📲 Install

1. Download the latest `TwitchUnblock-….apk` from [Releases](https://github.com/MXFia19/TwitchUnblock-Android/releases).
2. Open it, and allow installs from this source if Android asks.

**Android TV, Google TV, Fire TV:** install the *Downloader* app, type in the address of the APK (its link in Releases), then install it.

**TU Test** (`test-N` pre-releases): test builds, a separate app that installs next to the normal one.

## 🛠️ Build

Kotlin, Jetpack Compose and Media3. The GitHub CI builds every APK; to build locally, use Android Studio or
`gradle :app:assembleRelease`. Texts, icons and the signing key: see the [details](#-details-in-french) below.

## 📚 Details (in French)

<details>
<summary><b>État du portage</b> · what is ported, batch by batch</summary>

- **Série 1** : directs (source **Bulgarie** en test — le relais TwitchUnblock d'un VPS à
  Sofia prend le jeton, la liste maîtresse et les playlists de la vidéo depuis la Bulgarie, par son IPv6,
  les segments restant en direct —, puis Twitch, dont le jeton est demandé comme Streamlink (lecteur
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
  (session web) depuis le menu ⋮ du lecteur ; « Continuer à regarder » sur l'accueil (rangée « Reprendre »
  sur la TV) ; téléchargements : taille estimée et espace libre avant de lancer, Wi-Fi seulement (le
  téléchargement attend le Wi-Fi), Reprendre / Réessayer dans la Bibliothèque ; notifications de live enrichies (vignette du direct, groupées par chaîne, « Regarder »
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
    « Source » avec sa résolution ; son d'origine des passages coupés tant que Twitch l'a ; VOD sans son chez Twitch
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
  - *Navigation* : recherche en onglets (Chaînes, Catégories, En direct, VODs, avec leurs nombres), 10 dernières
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
    Lecture ; clips par période et collections ; qualité retenue ; rangée « Reprendre » réglable. Icône adaptative,
    avec sa version monochrome pour les icônes à thème d'Android 13.
  - Sauvegarde : les nouveaux réglages y sont (ordre des sources, son d'origine, réglages du chat, langue des
    catégories, chat et rangée « Reprendre » de la TV, lecteur).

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
  - *Source Bulgarie refusée par le réseau* : quand le relais de Sofia ne répond pas, son nom est résolu ; « introuvable »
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

</details>

<details>
<summary><b>Construire</b> · build, texts and icons</summary>

Le projet (Kotlin, Jetpack Compose, Media3) se construit avec la CI GitHub (`.github/workflows/build.yml`) :
JDK 17, Gradle 8.9, Android SDK 34. En local : Android Studio, ou `gradle :app:assembleRelease`. Les icônes
du lanceur et la bannière TV sont créées par la CI depuis `assets/icon.png`.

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

---

<sub>Not affiliated with Twitch. MIT license, like the iPhone app.</sub>
