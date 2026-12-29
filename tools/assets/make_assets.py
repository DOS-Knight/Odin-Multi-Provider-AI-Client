#!/usr/bin/env python3
"""Regenerates the repository artwork (docs/assets/*) from SVG sources using rsvg-convert.
The logo geometry is the SAME as app/src/main/res/drawable/ic_launcher_foreground.xml (artwork units 22..86 of a 108 grid).
Application screenshots are never generated here: they must be captured from the real app (docs/SCREENSHOTS.md)."""
import subprocess, pathlib, textwrap
OUT = pathlib.Path(__file__).resolve().parents[2] / "docs" / "assets"
OUT.mkdir(parents=True, exist_ok=True)
(OUT / "screenshots").mkdir(exist_ok=True)

RING = "M62.99,31.75 A24,24 0 1,1 45.01,31.75"
HEAD = "M54,22 C57,28 60,33 60,37 L54,45 L48,37 C48,33 51,28 54,22 Z"
GUARD = "M54,43 L43,39 L47,47 L54,47 Z M54,43 L65,39 L61,47 L54,47 Z"
SHAFT = "M53,45 L55,45 L55,80 L54,86 L53,80 Z"
EYE = "M54,50 L58,54 L54,58 L50,54 Z"

DEFS = """
<linearGradient id="ring" gradientUnits="userSpaceOnUse" x1="30" y1="30" x2="78" y2="78"><stop offset="0" stop-color="#F4F7FB"/><stop offset="1" stop-color="#8E9BB0"/></linearGradient>
<linearGradient id="head" gradientUnits="userSpaceOnUse" x1="48" y1="22" x2="60" y2="45"><stop offset="0" stop-color="#FFFFFF"/><stop offset="1" stop-color="#A9B4C6"/></linearGradient>
<linearGradient id="guard" gradientUnits="userSpaceOnUse" x1="43" y1="39" x2="65" y2="47"><stop offset="0" stop-color="#E6ECF4"/><stop offset="1" stop-color="#8E9BB0"/></linearGradient>
<linearGradient id="shaft" gradientUnits="userSpaceOnUse" x1="54" y1="45" x2="54" y2="86"><stop offset="0" stop-color="#DDE3EC"/><stop offset="1" stop-color="#7F8CA1"/></linearGradient>
<linearGradient id="eye" gradientUnits="userSpaceOnUse" x1="50" y1="50" x2="58" y2="58"><stop offset="0" stop-color="#8FE0FF"/><stop offset="1" stop-color="#3D7BFF"/></linearGradient>
"""

def mark(cx, cy, size):
    """The Odin mark centred at (cx, cy); `size` = height in px of the 22..86 artwork box."""
    s = size / 64.0
    return (f'<g transform="translate({cx},{cy}) scale({s}) translate(-54,-54)">'
            f'<path d="{RING}" fill="none" stroke="url(#ring)" stroke-width="3.4" stroke-linecap="round"/>'
            f'<path d="{HEAD}" fill="url(#head)"/><path d="{GUARD}" fill="url(#guard)"/>'
            f'<path d="{SHAFT}" fill="url(#shaft)"/><path d="{EYE}" fill="url(#eye)"/></g>')

def svg(w, h, body, defs_extra=""):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">'
            f'<defs>{DEFS}{defs_extra}</defs>{body}</svg>')

FONT = "Inter, 'Inter Display', 'DejaVu Sans', sans-serif"

def backdrop(w, h):
    return f'''
<linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#12161D"/><stop offset="1" stop-color="#06080B"/></linearGradient>
<radialGradient id="glowA" cx="0.2" cy="0.3" r="0.6"><stop offset="0" stop-color="#3D7BFF" stop-opacity="0.30"/><stop offset="1" stop-color="#3D7BFF" stop-opacity="0"/></radialGradient>
<radialGradient id="glowB" cx="0.9" cy="0.9" r="0.6"><stop offset="0" stop-color="#8FE0FF" stop-opacity="0.16"/><stop offset="1" stop-color="#8FE0FF" stop-opacity="0"/></radialGradient>
<linearGradient id="glass" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF" stop-opacity="0.11"/><stop offset="1" stop-color="#FFFFFF" stop-opacity="0.03"/></linearGradient>
<linearGradient id="edge" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF" stop-opacity="0.45"/><stop offset="1" stop-color="#FFFFFF" stop-opacity="0.08"/></linearGradient>
<linearGradient id="word" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"/><stop offset="1" stop-color="#A9B4C6"/></linearGradient>
<filter id="blur" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="{max(w,h)/40}"/></filter>
'''

def bg(w, h):
    # faint Nordic-geometry: concentric ring arcs and thin diagonal lines, kept very low contrast
    lines = "".join(f'<line x1="{x}" y1="0" x2="{x - h*0.45}" y2="{h}" stroke="#FFFFFF" stroke-opacity="0.025" stroke-width="1"/>' for x in range(int(w*0.35), int(w*1.4), int(w/22)))
    rings = "".join(f'<circle cx="{w*0.80}" cy="{h*0.5}" r="{r}" fill="none" stroke="#8FE0FF" stroke-opacity="{o}" stroke-width="1.2"/>' for r, o in ((h*0.36,0.10),(h*0.50,0.07),(h*0.66,0.045),(h*0.85,0.03)))
    return (f'<rect width="{w}" height="{h}" fill="url(#bg)"/><rect width="{w}" height="{h}" fill="url(#glowA)"/><rect width="{w}" height="{h}" fill="url(#glowB)"/>'
            + lines + rings)

def banner(w=2400, h=800):
    m = h * 0.50
    cx, cy = w * 0.205, h * 0.5
    pw, ph = w * 0.72, h * 0.60
    px, py = w * 0.075, (h - ph) / 2
    body = bg(w, h)
    body += f'<rect x="{px}" y="{py}" width="{pw}" height="{ph}" rx="{h*0.07}" fill="url(#glass)"/>'
    body += f'<rect x="{px}" y="{py}" width="{pw}" height="{ph}" rx="{h*0.07}" fill="none" stroke="url(#edge)" stroke-width="2"/>'
    body += f'<ellipse cx="{cx}" cy="{cy}" rx="{h*0.20}" ry="{h*0.20}" fill="#3D7BFF" opacity="0.22" filter="url(#blur)"/>'
    body += mark(cx, cy, m)
    tx = w * 0.30
    body += f'<text x="{tx}" y="{h*0.545}" font-family="{FONT}" font-size="{h*0.25}" font-weight="600" letter-spacing="{h*0.04}" fill="url(#word)">ODIN</text>'
    body += f'<text x="{tx+4}" y="{h*0.655}" font-family="{FONT}" font-size="{h*0.052}" font-weight="400" letter-spacing="{h*0.006}" fill="#B5C0D0">Multi-provider AI client for Android</text>'
    body += f'<rect x="{tx+4}" y="{h*0.70}" width="{w*0.05}" height="3" rx="1.5" fill="#8FE0FF"/>'
    body += f'<text x="{tx+4}" y="{h*0.765}" font-family="{FONT}" font-size="{h*0.036}" fill="#7F8CA1" letter-spacing="{h*0.003}">OpenAI-compatible  ·  Anthropic  ·  Gemini  ·  Ollama  ·  Custom REST</text>'
    return svg(w, h, body, backdrop(w, h))

def social(w=1280, h=640):
    cx, cy = w * 0.20, h * 0.46
    body = bg(w, h)
    body += f'<rect x="{w*0.05}" y="{h*0.12}" width="{w*0.90}" height="{h*0.76}" rx="34" fill="url(#glass)"/>'
    body += f'<rect x="{w*0.05}" y="{h*0.12}" width="{w*0.90}" height="{h*0.76}" rx="34" fill="none" stroke="url(#edge)" stroke-width="2"/>'
    body += f'<ellipse cx="{cx}" cy="{cy}" rx="150" ry="150" fill="#3D7BFF" opacity="0.25" filter="url(#blur)"/>'
    body += mark(cx, cy, h*0.50)
    tx = w * 0.36
    body += f'<text x="{tx}" y="{h*0.46}" font-family="{FONT}" font-size="150" font-weight="600" letter-spacing="14" fill="url(#word)">ODIN</text>'
    body += f'<text x="{tx+4}" y="{h*0.60}" font-family="{FONT}" font-size="38" fill="#C3CCDA">Multi-provider AI client for Android</text>'
    body += f'<text x="{tx+4}" y="{h*0.70}" font-family="{FONT}" font-size="27" fill="#8794A8">Bring your own API key  ·  Local-first  ·  Liquid Glass UI</text>'
    return svg(w, h, body, backdrop(w, h))

def logo_square(size=1024, rounded=True):
    r = size * 0.22 if rounded else 0
    body = (f'<rect width="{size}" height="{size}" rx="{r}" fill="url(#bg)"/><rect width="{size}" height="{size}" rx="{r}" fill="url(#glowA)"/>'
            + mark(size/2, size/2, size*0.62))
    return svg(size, size, body, backdrop(size, size))

def logo_mark(size=1024):
    return svg(size, size, mark(size/2, size/2, size*0.86))

def placeholder(num, title, w=1080, h=2400):
    body = f'''<rect width="{w}" height="{h}" fill="#1B1E24"/>
<rect x="40" y="40" width="{w-80}" height="{h-80}" rx="48" fill="none" stroke="#FFB020" stroke-width="8" stroke-dasharray="36 24"/>
<text x="{w/2}" y="{h*0.36}" text-anchor="middle" font-family="{FONT}" font-size="72" font-weight="700" fill="#FFB020">REAL ODIN</text>
<text x="{w/2}" y="{h*0.36+96}" text-anchor="middle" font-family="{FONT}" font-size="72" font-weight="700" fill="#FFB020">SCREENSHOT REQUIRED</text>
<text x="{w/2}" y="{h*0.36+230}" text-anchor="middle" font-family="{FONT}" font-size="54" fill="#E8EAEE">{num}  {title}</text>
<text x="{w/2}" y="{h*0.36+330}" text-anchor="middle" font-family="{FONT}" font-size="36" fill="#9AA3B2">This is a placeholder, not a screenshot.</text>
<text x="{w/2}" y="{h*0.36+380}" text-anchor="middle" font-family="{FONT}" font-size="36" fill="#9AA3B2">Replace it with a capture from the app.</text>'''
    return svg(w, h, body)

def arch(w=2000, h=1200):
    """Architecture diagram: boxes and arrows taken from the real packages/classes (see docs/ARCHITECTURE.md)."""
    def box(x, y, bw, bh, title, lines, accent=False):
        stroke = "#8FE0FF" if accent else "url(#edge)"
        out = f'<rect x="{x}" y="{y}" width="{bw}" height="{bh}" rx="22" fill="url(#glass)" stroke="{stroke}" stroke-width="2"/>'
        out += f'<text x="{x+28}" y="{y+48}" font-family="{FONT}" font-size="30" font-weight="600" fill="#F2F5FA">{title}</text>'
        for i, l in enumerate(lines):
            out += f'<text x="{x+28}" y="{y+90+i*34}" font-family="{FONT}" font-size="22" fill="#A9B4C6">{l}</text>'
        return out
    def arrow(x1, y1, x2, y2):
        return f'<line x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}" stroke="#8FE0FF" stroke-opacity="0.7" stroke-width="3" marker-end="url(#ah)"/>'
    body = bg(w, h)
    body += f'<text x="80" y="100" font-family="{FONT}" font-size="46" font-weight="600" fill="url(#word)">Odin architecture</text>'
    body += f'<text x="80" y="148" font-family="{FONT}" font-size="24" fill="#7F8CA1">Single :app module · Clean Architecture + MVVM · package com.aura.ai</text>'
    body += box(80, 220, 540, 300, "presentation/", ["Compose screens + ViewModels", "chat · history · providers · models", "settings · library · voice · data · nav", "StateFlow + collectAsStateWithLifecycle"], True)
    body += box(730, 220, 540, 300, "design/", ["Theme.kt tokens and palettes", "Liquid.kt (liquid clock, logo)", "Components.kt (glass, buttons, menus)", "Dana font for Arabic script"])
    body += box(1380, 220, 540, 300, "domain/model/", ["ProviderConfig, ChatRequest", "ModelInfo, ProviderType", "FreePolicy (pure Kotlin)"])
    body += box(80, 640, 540, 330, "data/repo/", ["ChatRepository", "  generate, stream, stream draft,", "  2 s checkpoints, regenerate rules", "ProviderRepository, ModelRepository"], True)
    body += box(900, 600, 1020, 170, "data/remote/", ["ChatClient (OkHttp + Flow) · one ProviderAdapter per protocol", "SseParser · custom REST engine"])
    body += box(900, 800, 1020, 170, "data/local/ and data/prefs/", ["Room (schema v4): conversations, messages, providers, attachments, bookmarks …", "DataStore: settings"])
    body += box(80, 1040, 1840, 110, "core/ · media/ · di/", [])
    body += f'<text x="470" y="1102" font-family="{FONT}" font-size="22" fill="#A9B4C6">core: markdown, bidi, security (Keystore AES-256-GCM), error, io, ocr, video  ·  media: attachments, OCR, TTS, recorder  ·  di: Hilt</text>'
    body += arrow(350, 520, 350, 640)                  # ViewModels call repositories
    body += arrow(620, 330, 730, 330)                  # screens use the design system
    body += arrow(620, 740, 900, 690) + arrow(620, 870, 900, 880)   # repositories use remote and local data
    body += f'<text x="362" y="590" font-family="{FONT}" font-size="20" fill="#8FE0FF">calls</text>'
    body += f'<text x="636" y="318" font-family="{FONT}" font-size="20" fill="#8FE0FF">uses</text>'
    body += f'<text x="1380" y="556" font-family="{FONT}" font-size="20" fill="#7F8CA1">domain models are shared by presentation and data layers</text>'
    extra = backdrop(w, h) + '<marker id="ah" markerWidth="12" markerHeight="12" refX="9" refY="6" orient="auto"><path d="M0,0 L12,6 L0,12 Z" fill="#8FE0FF"/></marker>'
    return svg(w, h, body, extra)

def write(name, content, png_w=None):
    p = OUT / name
    p.write_text(content, encoding="utf-8")
    if png_w:
        subprocess.run(["rsvg-convert", "-w", str(png_w), str(p), "-o", str(p.with_suffix(".png"))], check=True)

SHOTS = ["Main chat", "Liquid Glass composer", "AI providers", "Model management", "Chat history", "Bookmarks", "Settings", "About and GitHub", "Attachments", "Voice interaction"]
FILES = ["01-main-chat", "02-liquid-glass-composer", "03-ai-providers", "04-model-management", "05-chat-history", "06-bookmarks", "07-settings", "08-about-github", "09-attachments", "10-voice-interaction"]

if __name__ == "__main__":
    write("odin-github-banner.svg", banner(), 2400)
    write("odin-social-preview.svg", social(), 1280)
    write("odin-logo.svg", logo_square(), 512)
    write("odin-mark.svg", logo_mark(), 512)
    write("odin-architecture.svg", arch(), 2000)
    for i, (f, t) in enumerate(zip(FILES, SHOTS), 1):
        svgp = OUT / "screenshots" / f"{f}.placeholder.svg"
        svgp.write_text(placeholder(f"{i:02d}", t), encoding="utf-8")
        subprocess.run(["rsvg-convert", "-w", "540", str(svgp), "-o", str(OUT / "screenshots" / f"{f}.png")], check=True)
        svgp.unlink()
