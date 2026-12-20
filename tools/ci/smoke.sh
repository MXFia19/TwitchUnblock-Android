#!/usr/bin/env bash
# Essai de lancement (CI, émulateur ; job « smoke » de build.yml).
#
# L'APK du build est installé, ouvert, mis en arrière-plan et tué (comme
# une app balayée des récentes : un service relancé par Android planterait
# là), puis rouvert ; ensuite la même chose avec tous ses réglages changés
# (tools/ci/smoke_prefs.py) : un réglage qui n'était plus à sa valeur par
# défaut faisait planter chaque lancement (20/12).
#
# Échec : un plantage de l'app dans le tampon « crash » d'Android, ou l'app
# absente juste après son ouverture. Journaux, réglages écrits et captures
# d'écran dans smoke-out/ (artefact du job).
#
# Le comptage d'usage est coupé avant le premier lancement : l'émulateur ne
# compte pas comme une installation.
set -u

OUT=smoke-out
mkdir -p "$OUT"
APK=$(ls apk/*.apk | head -1)
AAPT2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
PKG=$("$AAPT2" dump packagename "$APK" | tr -d '\r')
PREFS_DIR="/data/data/$PKG/shared_prefs"
FAIL=0
echo "APK : $APK · paquet : $PKG"

# Image « google_apis » : adb peut passer en root, et écrire les préférences
# d'un APK de prod (non débogable).
adb root >/dev/null 2>&1
sleep 3
adb wait-for-device
adb install -r -g "$APK" || { echo "::error::Installation refusée"; exit 1; }
adb logcat -c
adb logcat -b crash -c

write_prefs() {
  local mode=$1
  adb shell am force-stop "$PKG"
  adb shell "mkdir -p $PREFS_DIR"
  adb shell "cat $PREFS_DIR/tu_prefs.xml 2>/dev/null" > "$OUT/prefs-avant-$mode.xml" || true
  python3 tools/ci/smoke_prefs.py "$mode" "$OUT/prefs-avant-$mode.xml" > "$OUT/prefs-$mode.xml" || {
    echo "::error::Réglages non écrits ($mode)"; FAIL=1; return
  }
  adb push "$OUT/prefs-$mode.xml" "$PREFS_DIR/tu_prefs.xml" >/dev/null
  local uid
  uid=$(adb shell stat -c %u "/data/data/$PKG" | tr -d '\r')
  adb shell "chown -R $uid:$uid $PREFS_DIR && chmod 771 $PREFS_DIR && chmod 660 $PREFS_DIR/tu_prefs.xml && restorecon -R $PREFS_DIR"
}

# Plantages de l'app depuis le dernier contrôle (tampon vidé ensuite).
check_crash() {
  local step=$1
  adb logcat -d -b crash > "$OUT/crash-$step.txt"
  if grep -q "Process: $PKG" "$OUT/crash-$step.txt"; then
    echo "::error::Plantage de l'app ($step)"
    sed -n '1,80p' "$OUT/crash-$step.txt"
    FAIL=1
  fi
  adb logcat -b crash -c
}

launch() {
  local step=$1
  adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  sleep 20
  if [ -z "$(adb shell pidof "$PKG" | tr -d '\r')" ]; then
    echo "::error::App absente 20 s après son ouverture ($step)"
    FAIL=1
  fi
  adb exec-out screencap -p > "$OUT/ecran-$step.png"
  check_crash "$step"
}

# Écran d'accueil, puis le processus tué en arrière-plan, comme Android le
# fait d'une app balayée ; 15 s pour qu'un service relancé ait le temps de planter.
kill_in_background() {
  local step=$1
  adb shell input keyevent KEYCODE_HOME
  sleep 3
  adb shell am kill "$PKG"
  sleep 15
  check_crash "$step-tuee"
}

echo "── Réglages d'origine"
write_prefs base
launch 1-premier-lancement
kill_in_background 1
launch 2-relance

echo "── Tous les réglages changés"
write_prefs flipped
launch 3-reglages-changes
kill_in_background 3
launch 4-relance-reglages-changes

adb logcat -d -v time > "$OUT/logcat.txt"
if [ "$FAIL" = 0 ]; then echo "Essai de lancement réussi"; fi
exit "$FAIL"
