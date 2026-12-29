#!/usr/bin/env python3
"""Appends new strings to every language: en/fa XML directly, ru/zh/fr/ar into tools/i18n/*.txt (then run gen_strings.py).
Usage: python3 tools/add_strings.py tools/new_strings.json   # {"key": {"en": "...", "fa": "...", "ru": "...", "zh": "...", "fr": "...", "ar": "..."}}"""
import json, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
data = json.load(open(sys.argv[1], encoding="utf-8"))
def esc(v):
    v = v.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'")
    return ("\\" + v) if v[:1] in "@?" else v
for lang in ("en", "fa"):
    p = root / "app/src/main/res" / ("values" if lang == "en" else "values-fa") / "strings.xml"
    t = p.read_text(encoding="utf-8")
    add = "".join(f'    <string name="{k}">{esc(v[lang]).replace(chr(10), chr(92)+"n")}</string>\n' for k, v in data.items() if f'name="{k}"' not in t)
    p.write_text(t.replace("</resources>", add + "</resources>"), encoding="utf-8")
for lang in ("ru", "zh", "fr", "ar"):
    p = root / "tools/i18n" / f"{lang}.txt"
    t = p.read_text(encoding="utf-8")
    have = {l.partition("=")[0] for l in t.splitlines()}
    p.write_text(t.rstrip("\n") + "\n" + "".join(f"{k}={v[lang]}\n" for k, v in data.items() if k not in have), encoding="utf-8")
print("added", len(data))
