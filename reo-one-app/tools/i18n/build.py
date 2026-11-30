#!/usr/bin/env python3
"""Builds res/values-<lang>/strings.xml from tools/i18n/<lang>.txt ("key = text", "key#one = ", "key[3] = ").
Text is written plainly (apostrophes, quotes, & are escaped here); "\\n" means a new line. English order and attributes are kept."""
import os, sys, re, xml.etree.ElementTree as ET
HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "..", "app", "src", "main", "res")

def esc(s):
    s = s.replace("\\'", "'").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("'", "\\'").replace('"', '\\"')
    return s

def build(lang):
    tr = {}
    for ln in open(os.path.join(HERE, f"{lang}.txt"), encoding="utf-8"):
        ln = ln.rstrip("\n")
        if not ln.strip() or ln.startswith("#"): continue
        k, _, v = ln.partition(" = ")
        tr[k.strip()] = v
    root = ET.parse(os.path.join(RES, "values", "strings.xml")).getroot()
    out = ['<?xml version="1.0" encoding="utf-8"?>', f'<!-- GENERATED from tools/i18n/{lang}.txt by tools/i18n/build.py: edit the .txt, not this file. -->', "<resources>"]
    missing = []
    def get(k):
        if k not in tr: missing.append(k); return ""
        return esc(tr[k])
    for e in root:
        n = e.get("name")
        if e.get("translatable") == "false": continue
        fmt = ' formatted="false"' if e.get("formatted") == "false" else ""
        if e.tag == "string": out.append(f'    <string name="{n}"{fmt}>{get(n)}</string>')
        elif e.tag == "plurals":
            out.append(f'    <plurals name="{n}">')
            for q in ("one", "other"): out.append(f'        <item quantity="{q}">{get(n + "#" + q)}</item>')
            out.append("    </plurals>")
        else:
            out.append(f'    <string-array name="{n}">')
            for i, _ in enumerate(e): out.append(f"        <item>{get(f'{n}[{i}]')}</item>")
            out.append("    </string-array>")
    out.append("</resources>")
    d = os.path.join(RES, f"values-{lang}"); os.makedirs(d, exist_ok=True)
    open(os.path.join(d, "strings.xml"), "w", encoding="utf-8").write("\n".join(out) + "\n")
    print(f"{lang}: {len(tr)} lines, missing {len(missing)}", missing[:10])

if __name__ == "__main__":
    for l in sys.argv[1:]: build(l)
