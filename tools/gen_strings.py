#!/usr/bin/env python3
"""Generates res/values-<lang>/strings.xml from tools/i18n/<lang>.txt (key=value per line).
Checks: every translatable key of values/strings.xml is present, no extras, and format
placeholders (%1$s, {{x}}) match the English source. Usage: python3 tools/gen_strings.py"""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
res = root / "app/src/main/res"
LANGS = {"ru": "values-ru", "zh": "values-zh", "fr": "values-fr", "ar": "values-ar"}
def parse_xml(p):
    out = {}
    for m in re.finditer(r'<string name="([^"]+)"([^>]*)>(.*?)</string>', p.read_text(encoding="utf-8"), re.S):
        if 'translatable="false"' in m.group(2): continue
        out[m.group(1)] = m.group(3)
    return out
def unescape(v): return v.replace("\\'", "'").replace("&amp;", "&").replace("&lt;", "<")
def esc(v):
    v = v.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'")
    if v.startswith("@") or v.startswith("?"): v = "\\" + v
    return v
tok = lambda s: sorted(re.findall(r"%\d\$[sdf]|\{\{\s*\w+\s*\}\}", s))
en = parse_xml(res / "values/strings.xml"); bad = 0
for lang, d in LANGS.items():
    f = root / "tools/i18n" / f"{lang}.txt"
    if not f.exists(): print("skip", lang); continue
    tr = {}
    for n, line in enumerate(f.read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip(): continue
        k, _, v = line.partition("=")
        if k in tr: print(f"{lang}: duplicate {k}"); bad += 1
        tr[k] = v.replace("\\n", "\n")
    for k in en:
        if k not in tr: print(f"{lang}: MISSING {k}"); bad += 1
        elif tok(unescape(en[k])) != tok(tr[k]): print(f"{lang}: PLACEHOLDER mismatch {k}: {tok(unescape(en[k]))} vs {tok(tr[k])}"); bad += 1
        elif not tr[k].strip(): print(f"{lang}: EMPTY {k}"); bad += 1
    for k in tr:
        if k not in en: print(f"{lang}: EXTRA {k}"); bad += 1
    out = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>"]
    for k in en:
        if k in tr: out.append(f'    <string name="{k}">{esc(tr[k]).replace(chr(10), chr(92)+"n")}</string>')
    out.append("</resources>\n")
    (res / d).mkdir(exist_ok=True); (res / d / "strings.xml").write_text("\n".join(out), encoding="utf-8")
    print(lang, "written", len(tr))
sys.exit(1 if bad else 0)
