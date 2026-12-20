#!/usr/bin/env python3
"""Réglages de l'essai de lancement (tools/ci/smoke.sh).

Écrit le fichier des préférences de l'app (tu_prefs.xml) à partir de celui
lu sur l'émulateur, avec :
- « base » : seulement le comptage coupé (rien ne part vers /stats) ;
- « flipped » : en plus, chaque réglage oui/non déclaré dans le code
  (boolPref / BoolPref) inversé, chaque nombre (intPref / IntPref) au bout
  de sa plage, chaque liste de mots (wordsPref / WordsPref) remplie, et des
  emotes masquées et favorites. Un réglage qui n'est plus à sa valeur par
  défaut faisait planter chaque lancement (20/12) : l'essai les change tous.

Usage : smoke_prefs.py base|flipped <fichier lu> > <fichier à écrire>
"""
import json
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
SRC = os.path.join(ROOT, "app", "src", "main", "java")

BOOL = re.compile(r'(?:boolPref|BoolPref)\("([^"]+)",\s*(true|false)')
INT = re.compile(r'(?:intPref|IntPref)\("([^"]+)",\s*(-?\d+),\s*(-?\d+)\.\.(-?\d+)')
WORDS = re.compile(r'(?:wordsPref|WordsPref)\("([^"]+)",\s*(\d+)')

# Toujours coupé : l'émulateur ne compte pas comme une installation.
FORCED = {"usage_share": ("boolean", "false")}


def scan():
    bools, ints, words = {}, {}, set()
    for folder, _, files in os.walk(SRC):
        for name in files:
            if not name.endswith(".kt"):
                continue
            with open(os.path.join(folder, name), encoding="utf-8") as f:
                text = f.read()
            for key, default in BOOL.findall(text):
                bools[key] = default == "true"
            for key, default, low, high in INT.findall(text):
                ints[key] = (int(default), int(low), int(high))
            for key, _ in WORDS.findall(text):
                words.add(key)
    return bools, ints, words


def read(path):
    """Entrées déjà écrites par l'app : nom -> élément XML (gardés tels quels)."""
    try:
        root = ET.parse(path).getroot()
    except (ET.ParseError, OSError):
        return {}
    return {e.get("name"): e for e in root if e.get("name")}


def main():
    mode, path = sys.argv[1], sys.argv[2]
    entries = read(path)
    wanted = {}
    if mode == "flipped":
        bools, ints, words = scan()
        for key, default in bools.items():
            wanted[key] = ("boolean", "false" if default else "true")
        for key, (default, low, high) in ints.items():
            wanted[key] = ("int", str(low if default == high else high))
        for key in words:
            wanted[key] = ("string", json.dumps(["smoketest"]))
        wanted["chat_hidden_emotes"] = ("string", json.dumps(["Kappa", "LUL"]))
        wanted["chat_favorite_emotes"] = ("string", json.dumps(["PogChamp"]))
        print(f"{len(bools)} oui/non, {len(ints)} nombres, {len(words)} listes changés", file=sys.stderr)
    wanted.update(FORCED)

    root = ET.Element("map")
    for name, element in entries.items():
        if name not in wanted:
            root.append(element)
    for name, (kind, value) in sorted(wanted.items()):
        if kind == "string":
            e = ET.SubElement(root, "string", name=name)
            e.text = value
        else:
            ET.SubElement(root, kind, name=name, value=value)
    sys.stdout.write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n")
    sys.stdout.write(ET.tostring(root, encoding="unicode"))
    sys.stdout.write("\n")


if __name__ == "__main__":
    main()
