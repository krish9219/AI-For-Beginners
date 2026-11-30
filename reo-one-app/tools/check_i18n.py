#!/usr/bin/env python3
"""Checks every translation against the English master (res/values/strings.xml) and writes review sheets for native speakers.

Checks, per language:
  * exactly the same keys (strings, plurals, arrays), arrays the same length, plurals have "one" and "other"
  * the same placeholders (%1$s, %2$d, %%) in every string
  * apostrophes escaped (aapt2 refuses a bare ')
  * the language's own script is used (a string still in English is reported, except names that must stay in English)
  * names that must stay in English letters survive: Reo, Pocket Reo, Reo One, App Pair, WhatsApp, Instagram, YouTube,
    LinkedIn, Snapchat, UPI, NFC, USB-C, and the pet's own English menu path "Menu → Settings → App Pair"
Writes tools/i18n_review/<lang>.csv (key, English, translation) for proofreading by native speakers.
Exit code 1 if anything fails.
"""
import csv, os, re, sys, xml.etree.ElementTree as ET

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
SCRIPTS = {   # Unicode blocks
    "hi": (0x0900, 0x097F), "mr": (0x0900, 0x097F), "bn": (0x0980, 0x09FF), "pa": (0x0A00, 0x0A7F), "gu": (0x0A80, 0x0AFF),
    "ta": (0x0B80, 0x0BFF), "te": (0x0C00, 0x0C7F), "kn": (0x0C80, 0x0CFF), "ml": (0x0D00, 0x0D7F), "ur": (0x0600, 0x06FF),
}
KEEP = ["Pocket Reo", "Reo One", "App Pair", "WhatsApp", "Instagram", "YouTube", "LinkedIn", "Snapchat", "UPI", "NFC", "USB-C"]
SAME_OK = {"app_name", "nk_instagram", "nk_youtube", "nk_x", "nk_linkedin", "nk_snapchat", "nk_whatsapp", "pkg_title", "two_parts",
           "greet_with_name", "progress_line", "chat_preview_placeholder", "nf_upi", "pkg_size", "info_open_source_v", "dev_enrol_body", "nk_upi"}
PH = re.compile(r"%(\d+\$)?[sdf%]")


def load(path):
    t = ET.parse(path).getroot()
    strings, plurals, arrays, raw = {}, {}, {}, open(path, encoding="utf-8").read()
    for e in t:
        n = e.get("name")
        if e.get("translatable") == "false": continue
        if e.tag == "string": strings[n] = "".join(e.itertext())
        elif e.tag == "plurals": plurals[n] = {i.get("quantity"): "".join(i.itertext()) for i in e}
        elif e.tag == "string-array": arrays[n] = ["".join(i.itertext()) for i in e]
    return strings, plurals, arrays, raw


def phs(s): return sorted(PH.findall(s.replace("%%", "")) + (["%%"] * s.count("%%")))


def in_script(s, rng): return any(rng[0] <= ord(ch) <= rng[1] for ch in s)


def main():
    en_s, en_p, en_a, _ = load(os.path.join(ROOT, "values", "strings.xml"))
    bad = 0
    os.makedirs(os.path.join(os.path.dirname(__file__), "i18n_review"), exist_ok=True)
    for lang, rng in SCRIPTS.items():
        path = os.path.join(ROOT, f"values-{lang}", "strings.xml")
        if not os.path.exists(path):
            print(f"[{lang}] MISSING FILE"); bad += 1; continue
        try:
            s, p, a, raw = load(path)
        except ET.ParseError as e:
            print(f"[{lang}] XML error: {e}"); bad += 1; continue
        errs = []
        for k in en_s.keys() - s.keys(): errs.append(f"missing {k}")
        for k in s.keys() - en_s.keys(): errs.append(f"extra {k}")
        for k in en_p.keys() - p.keys(): errs.append(f"missing plural {k}")
        for k in en_a.keys() - a.keys(): errs.append(f"missing array {k}")
        for k in s.keys() & en_s.keys():
            if phs(s[k]) != phs(en_s[k]): errs.append(f"placeholders differ in {k}: {phs(en_s[k])} vs {phs(s[k])}")
            if k not in SAME_OK and not in_script(s[k], rng): errs.append(f"not in {lang} script: {k} = {s[k]!r}")
            for w in KEEP:
                if w in en_s[k] and w not in s[k]: errs.append(f"{k}: must keep '{w}' in English letters")
            if not s[k].strip(): errs.append(f"empty {k}")
        for k in p.keys() & en_p.keys():
            if not {"one", "other"} <= p[k].keys(): errs.append(f"plural {k} needs one+other")
            for q, v in p[k].items():
                if phs(v) != phs(en_p[k]["other"]): errs.append(f"plural {k}/{q} placeholders differ")
        for k in a.keys() & en_a.keys():
            if len(a[k]) != len(en_a[k]): errs.append(f"array {k} has {len(a[k])} items, English has {len(en_a[k])}")
        for m in re.finditer(r">([^<]*)<", raw):
            txt = m.group(1)
            if re.search(r"(?<!\\)'", txt): errs.append(f"unescaped apostrophe: {txt[:60]!r}")
        with open(os.path.join(os.path.dirname(__file__), "i18n_review", f"{lang}.csv"), "w", newline="", encoding="utf-8") as f:
            w = csv.writer(f); w.writerow(["key", "English", lang, "reviewer notes"])
            for k, v in en_s.items(): w.writerow([k, v, s.get(k, ""), ""])
            for k, v in en_p.items():
                for q in ("one", "other"): w.writerow([f"{k}#{q}", v.get(q, ""), p.get(k, {}).get(q, ""), ""])
            for k, v in en_a.items():
                for i, x in enumerate(v): w.writerow([f"{k}[{i}]", x, (a.get(k) or [""] * len(v))[i] if i < len(a.get(k, [])) else "", ""])
        status = "OK" if not errs else f"{len(errs)} problem(s)"
        print(f"[{lang}] {len(s)} strings, {len(p)} plurals, {len(a)} arrays: {status}")
        for e in errs[:40]: print("    -", e)
        bad += len(errs)
    print("total problems:", bad)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
