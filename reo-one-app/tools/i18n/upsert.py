#!/usr/bin/env python3
"""Adds or replaces strings in tools/i18n/<lang>.txt from a patch file of "key = text" lines (same format, plurals as
key#one / key#other). For English it also updates the master res/values/strings.xml (new keys are appended).

  python3 i18n/upsert.py en patch_en.txt        then   python3 i18n/build.py <langs>   and   python3 check_i18n.py
"""
import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from build import esc, HERE, RES   # same escaping as the generated files

def read(path):
    out = {}
    for ln in open(path, encoding="utf-8"):
        ln = ln.rstrip("\n")
        if not ln.strip() or ln.startswith("#"): continue
        k, _, v = ln.partition(" = ")
        out[k.strip()] = v
    return out

def upsert_txt(lang, patch):
    p = os.path.join(HERE, f"{lang}.txt")
    lines = open(p, encoding="utf-8").read().split("\n")
    done = set()
    for i, ln in enumerate(lines):
        k = ln.partition(" = ")[0].strip()
        if not ln.startswith("#") and k in patch: lines[i] = f"{k} = {patch[k]}"; done.add(k)
    while lines and lines[-1] == "": lines.pop()
    lines += [f"{k} = {v}" for k, v in patch.items() if k not in done]
    open(p, "w", encoding="utf-8").write("\n".join(lines) + "\n")
    return len(done), len(patch) - len(done)

def upsert_xml(patch):
    p = os.path.join(RES, "values", "strings.xml")
    s = open(p, encoding="utf-8").read()
    plurals = {}
    for k, v in patch.items():
        if "#" in k: base, q = k.split("#"); plurals.setdefault(base, {})[q] = v; continue
        fmt = ' formatted="false"' if "%" in v and not re.search(r"%\d+\$", v) else ""
        new = f'    <string name="{k}"{fmt}>{esc(v)}</string>'
        pat = re.compile(rf'    <string name="{re.escape(k)}"[^>]*>.*?</string>')
        if pat.search(s): s = pat.sub(lambda _: new, s, count=1)
        else: s = s.replace("</resources>", new + "\n</resources>")
    for base, qs in plurals.items():
        new = f'    <plurals name="{base}">\n' + "".join(f'        <item quantity="{q}">{esc(qs[q])}</item>\n' for q in ("one", "other")) + "    </plurals>"
        pat = re.compile(rf'    <plurals name="{re.escape(base)}">.*?</plurals>', re.S)
        if pat.search(s): s = pat.sub(lambda _: new, s, count=1)
        else: s = s.replace("</resources>", new + "\n</resources>")
    open(p, "w", encoding="utf-8").write(s)

if __name__ == "__main__":
    lang, patch_file = sys.argv[1], sys.argv[2]
    patch = read(patch_file)
    changed, added = upsert_txt(lang, patch)
    if lang == "en": upsert_xml(patch)
    print(f"{lang}: {changed} changed, {added} added")
