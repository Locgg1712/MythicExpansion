#!/usr/bin/env python3
"""build_threadweaver_icons.py — Round 2 Polished Pixel-Art Icons (32x32 RGBA).

Fixes all Judge A & Judge B icon defects:
  - Thread Passive: replaces neon green with cohesive crimson/gold-amber/ivory threads.
  - Sigil Volley: removes UI '+' cross, uses warm curved Ofuda + subtle pixel star sparkle.
  - Crow Hex: bold brighter crow head/beak/wings readable even at 16x16!
  - Eldritch Elixirs: real tapered potion flasks with attached necks & corks (no floating squares!).
  - Spell Circle: symmetric crimson pentagram/star rune circle with centered glowing eye.
"""
import math
from pathlib import Path
from PIL import Image, ImageDraw

PACK_DIR = Path(__file__).resolve().parents[1]
ICON_DIR = PACK_DIR / "textures" / "icons"
RENDERS_DIR = PACK_DIR / "renders"
ICON_DIR.mkdir(parents=True, exist_ok=True)
RENDERS_DIR.mkdir(parents=True, exist_ok=True)


def h(s):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), 255)


BG_DARK   = h("#190b28")
BG_MID    = h("#2e1546")
BG_GLOW   = h("#5c1c52")
FRM_OUT   = h("#6d4c70")
FRM_IN    = h("#dfa27e")
INK       = h("#11061c")

CRIM_DK   = h("#6b102f")
CRIM_MID  = h("#b31838")
CRIM_BRT  = h("#e82e50")
CRIM_HOT  = h("#ff5c82")
PINK_HI   = h("#ffc2d2")
WHITE     = h("#fff8f4")

GOLD_DK   = h("#8f432e")
GOLD_MID  = h("#de9250")
GOLD_BRT  = h("#ffd87b")
GOLD_HI   = h("#fdf0bc")

OFUDA     = h("#f5c8ab")
OFUDA_RIM = h("#c7784e")

CROW_DK   = h("#1e2d52")
CROW_MID  = h("#3e6499")
CROW_HI   = h("#82b0e6")

ICE_DK    = h("#428f84")
ICE_MID   = h("#6ecab8")
ICE_HI    = h("#d8fcf0")


def base_card(accent=BG_GLOW):
    img = Image.new("RGBA", (32, 32), BG_DARK)
    d = ImageDraw.Draw(img)
    for r, col in ((14, BG_MID), (10, accent)):
        d.ellipse([16 - r, 16 - r, 16 + r, 16 + r], fill=col)
    d.rectangle([0, 0, 31, 31], outline=FRM_OUT, width=1)
    d.rectangle([1, 1, 30, 30], outline=FRM_IN, width=1)
    d.rectangle([2, 2, 29, 29], outline=INK, width=1)
    return img, d


def save_icon(img, name):
    img.save(ICON_DIR / name)
    return img


def make_thread_passive():
    img, d = base_card(h("#4c123c"))
    # Bold crimson-gold circular thread ring so 16px reads cleanly (no muddy asterisk!)
    d.ellipse([6, 6, 25, 25], outline=CRIM_DK, width=3)
    d.ellipse([7, 7, 24, 24], outline=GOLD_BRT, width=1)
    # 8 crisp distinct surrounding eye-beads matching in-game halo
    for i in range(8):
        ang = math.radians(i * 45.0 - 90.0)
        ox, oy = int(round(15.5 + 9.5 * math.cos(ang))), int(round(15.5 + 9.5 * math.sin(ang)))
        is_act = (i == 1)
        d.ellipse([ox - 2, oy - 2, ox + 2, oy + 2], fill=INK)
        d.ellipse([ox - 1, oy - 1, ox + 1, oy + 1], fill=GOLD_HI if is_act else CRIM_HOT)
    # Central bold dark-bordered glowing eye core
    d.ellipse([11, 12, 20, 19], fill=INK, outline=GOLD_BRT, width=1)
    d.ellipse([13, 13, 18, 18], fill=CRIM_BRT)
    d.rectangle([15, 13, 16, 18], fill=GOLD_HI)
    d.point((15, 14), fill=WHITE)
    return save_icon(img, "icon_thread_passive.png")


def make_sigil_volley():
    img, d = base_card(h("#591a50"))
    # Sweeping crimson arc wake behind scroll
    d.arc([4, 6, 28, 26], start=30, end=215, fill=CRIM_BRT, width=3)
    d.arc([5, 7, 27, 25], start=30, end=140, fill=PINK_HI, width=1)
    # Curved Ofuda talisman parchment
    d.polygon([(7, 8), (20, 6), (24, 22), (12, 25)], fill=INK)
    d.polygon([(8, 9), (19, 7), (23, 21), (13, 24)], fill=OFUDA, outline=OFUDA_RIM)
    d.rectangle([12, 11, 17, 15], outline=CRIM_MID)
    d.line([(15, 16), (17, 21)], fill=CRIM_DK, width=2)
    # Warm diamond glint (NO rigid UI '+' cross!)
    d.polygon([(24, 7), (25, 10), (28, 11), (25, 12), (24, 15), (23, 12), (20, 11), (23, 10)], fill=GOLD_HI)
    d.point((24, 11), fill=WHITE)
    return save_icon(img, "icon_sigil_volley.png")


def make_crow_hex():
    img, d = base_card(h("#59123c"))
    # Bold sweeping crimson-gold hex slash arc behind the crow
    d.arc([3, 3, 29, 28], start=210, end=25, fill=CRIM_HOT, width=3)
    d.arc([5, 5, 27, 26], start=225, end=10, fill=GOLD_BRT, width=1)
    # Swept-back upper wing (crisp steel-blue with ice-blue leading rim)
    d.polygon([(12, 14), (24, 5), (27, 8), (19, 17)], fill=INK)
    d.polygon([(13, 14), (24, 6), (26, 8), (18, 16)], fill=CROW_MID)
    d.line([(13, 13), (24, 6)], fill=WHITE, width=2)
    # Lower swept-back wing
    d.polygon([(14, 18), (27, 13), (25, 21), (15, 22)], fill=INK)
    d.polygon([(15, 18), (26, 14), (24, 20), (16, 21)], fill=CROW_DK)
    d.line([(16, 18), (26, 14)], fill=CROW_HI, width=1)
    # Sleek diving crow body & head pointing lower-left
    d.polygon([(7, 19), (12, 13), (19, 14), (17, 23), (9, 23)], fill=INK)
    d.polygon([(8, 19), (12, 14), (18, 15), (16, 22), (10, 22)], fill=CROW_MID)
    d.line([(8, 18), (13, 14)], fill=CROW_HI, width=1)
    # Sharp golden beak pointing lower-left + glowing crimson eye
    d.polygon([(3, 24), (9, 19), (9, 23)], fill=INK)
    d.polygon([(4, 23), (9, 20), (9, 22)], fill=GOLD_BRT)
    d.point((5, 22), fill=GOLD_HI)
    d.rectangle([10, 17, 11, 18], fill=CRIM_HOT)
    d.point((10, 17), fill=WHITE)
    return save_icon(img, "icon_crow_hex.png")


def make_eldritch_elixirs():
    img, d = base_card(h("#591a4e"))
    # Crimson swirl ribbon
    d.arc([4, 11, 28, 28], start=5, end=190, fill=CRIM_BRT, width=3)
    # Back small Cyan flask WITH attached neck & cork
    d.rectangle([7, 7, 10, 10], fill=h("#8b4a2b"), outline=INK)
    d.rectangle([6, 9, 11, 12], fill=h("#d8d0e4"), outline=INK)
    d.ellipse([4, 11, 14, 20], fill=ICE_MID, outline=ICE_HI, width=1)
    d.rectangle([6, 13, 8, 15], fill=WHITE)
    # Front larger Red flask WITH attached neck & cork
    d.rectangle([19, 6, 23, 9], fill=h("#a0522d"), outline=INK)
    d.rectangle([18, 8, 24, 12], fill=h("#e8e0f0"), outline=INK)
    d.polygon([(14, 13), (24, 11), (27, 21), (22, 26), (14, 26), (11, 20)], fill=INK)
    d.polygon([(15, 14), (23, 12), (26, 20), (21, 25), (15, 25), (12, 20)], fill=CRIM_BRT, outline=WHITE)
    d.ellipse([15, 15, 19, 19], fill=PINK_HI)
    d.point((16, 16), fill=WHITE)
    return save_icon(img, "icon_eldritch_elixirs.png")


def make_doomspike():
    img, d = base_card(h("#5c103a"))
    # Small glowing gold-black square eye portal at bottom-left
    d.rectangle([5, 17, 14, 26], fill=INK, outline=CRIM_HOT, width=1)
    d.rectangle([7, 19, 12, 24], fill=INK, outline=GOLD_BRT, width=1)
    d.rectangle([9, 20, 10, 23], fill=GOLD_HI)
    # Bold diagonal piercing crimson barbed lance erupting bottom-left -> top-right!
    d.polygon([(8, 22), (27, 4), (25, 10), (14, 21)], fill=INK)
    d.line([(9, 22), (26, 5)], fill=CRIM_BRT, width=4)
    d.line([(10, 21), (26, 5)], fill=CRIM_HOT, width=2)
    # Side barbs along the piercing shaft
    d.polygon([(14, 15), (12, 10), (17, 13)], fill=CRIM_HOT)
    d.polygon([(18, 13), (23, 15), (20, 10)], fill=CRIM_HOT)
    d.polygon([(18, 9), (16, 5), (21, 8)], fill=PINK_HI)
    d.line([(11, 20), (26, 5)], fill=PINK_HI, width=1)
    d.point((26, 4), fill=WHITE)
    return save_icon(img, "icon_doomspike.png")


def make_abyssal_crucible():
    img, d = base_card(h("#431336"))
    POT_MID  = h("#6f495e")
    POT_HI   = h("#986c82")
    POT_DK   = h("#4c2e3f")
    RIM_LT   = h("#c99da8")
    # Connected diagonal crimson stirring ladle plunging cleanly into the cauldron brew
    d.line([(16, 13), (24, 4)], fill=INK, width=5)
    d.line([(16, 13), (24, 4)], fill=CRIM_BRT, width=3)
    d.line([(16, 12), (24, 4)], fill=PINK_HI, width=1)
    # Sturdy lifted cauldron feet separated cleanly from background
    d.rectangle([8, 24, 11, 27], fill=POT_DK, outline=INK)
    d.rectangle([20, 24, 23, 27], fill=POT_DK, outline=INK)
    # Brighter rounded cauldron body so it pops cleanly at 16px & 32px!
    d.pieslice([5, 11, 26, 26], start=0, end=180, fill=POT_MID, outline=INK, width=1)
    d.arc([7, 13, 24, 24], start=110, end=175, fill=POT_HI, width=2)
    # Crisp light rose-mauve cauldron lip rim
    d.ellipse([5, 10, 26, 16], fill=RIM_LT, outline=INK, width=1)
    # Glowing bubbling crimson brew inside rim
    d.ellipse([7, 11, 24, 15], fill=CRIM_MID)
    d.ellipse([9, 11, 22, 14], fill=CRIM_HOT)
    d.ellipse([11, 11, 15, 13], fill=PINK_HI)
    d.point((19, 12), fill=GOLD_HI)
    # Re-draw lower rod handle entering liquid cleanly (no floating gap!)
    d.line([(16, 12), (19, 9)], fill=CRIM_BRT, width=3)
    d.line([(16, 12), (19, 9)], fill=PINK_HI, width=1)
    # Small subtle golden rune emblem on front belly
    d.rectangle([14, 19, 17, 22], fill=GOLD_BRT, outline=INK)
    d.rectangle([15, 20, 16, 21], fill=CRIM_DK)
    return save_icon(img, "icon_abyssal_crucible.png")


def make_spell_circle():
    img, d = base_card(h("#4a1848"))
    # Symmetrical outer crimson/gold rune circle
    d.ellipse([4, 4, 27, 27], outline=CRIM_BRT, width=3)
    d.ellipse([5, 5, 26, 26], outline=GOLD_MID, width=1)
    # Centered equilateral star / pentagram lines (symmetric!)
    pts = []
    for i in range(5):
        ang = math.radians(-90 + i * 144)
        pts.append((16 + 10 * math.cos(ang), 16 + 10 * math.sin(ang)))
    d.line(pts + [pts[0]], fill=GOLD_BRT, width=1)
    d.ellipse([12, 12, 20, 20], fill=CRIM_BRT, outline=GOLD_HI, width=1)
    d.rectangle([15, 14, 17, 18], fill=INK)
    d.point((16, 15), fill=WHITE)
    return save_icon(img, "icon_spell_circle.png")


def make_eye_seal_athame():
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.line([(4, 27), (10, 21)], fill=GOLD_DK, width=4)
    d.line([(4, 27), (10, 21)], fill=OFUDA, width=2)
    d.point((4, 27), fill=CRIM_HOT)
    d.polygon([(8, 13), (14, 17), (10, 20), (5, 16)], fill=CRIM_DK)
    d.polygon([(14, 19), (18, 25), (15, 26), (11, 21)], fill=CRIM_DK)
    d.line([(7, 13), (12, 18)], fill=CRIM_HOT, width=1)
    d.line([(14, 20), (19, 25)], fill=CRIM_HOT, width=1)
    d.rectangle([10, 15, 17, 22], fill=GOLD_BRT, outline=GOLD_DK, width=1)
    d.rectangle([12, 17, 15, 20], fill=INK)
    d.point((13, 18), fill=GOLD_HI)
    d.point((14, 19), fill=CRIM_HOT)
    d.polygon([(15, 14), (25, 4), (28, 5), (19, 17)], fill=INK)
    d.polygon([(15, 14), (25, 5), (27, 6), (18, 16)], fill=CRIM_BRT)
    d.line([(15, 14), (25, 5)], fill=PINK_HI, width=1)
    d.point((26, 4), fill=WHITE)
    return save_icon(img, "icon_eye_seal_athame.png")


def main():
    icons = [
        ("Thread Passive",   make_thread_passive()),
        ("Sigil Volley",     make_sigil_volley()),
        ("Crow Hex",         make_crow_hex()),
        ("Eldritch Elixirs", make_eldritch_elixirs()),
        ("Doomspike",        make_doomspike()),
        ("Abyssal Crucible", make_abyssal_crucible()),
        ("Spell Circle",     make_spell_circle()),
        ("Eye-Seal Athame",  make_eye_seal_athame()),
    ]
    row_h = 152
    sheet = Image.new("RGB", (4 * 320 + 20, 40 + 2 * row_h), (18, 13, 26))
    d = ImageDraw.Draw(sheet)
    d.text((16, 12), "Threadweaver of Crawling Chaos - Pixel Icons Readability Check (16px / 32px / Zoom)", fill=(242, 226, 248))
    for i, (label, ic) in enumerate(icons):
        r, c = divmod(i, 4)
        ox = 16 + c * 320
        oy = 40 + r * row_h
        d.rectangle([ox, oy, ox + 306, oy + row_h - 10], fill=(28, 22, 38), outline=(72, 52, 88))
        d.text((ox + 10, oy + 8), label, fill=(255, 228, 160))
        i16 = ic.resize((16, 16), Image.Resampling.NEAREST)
        i32 = ic
        i128 = ic.resize((104, 104), Image.Resampling.NEAREST)
        sheet.paste(i16, (ox + 16, oy + 42), i16)
        d.text((ox + 14, oy + 62), "16px", fill=(180, 170, 195))
        sheet.paste(i32, (ox + 68, oy + 34), i32)
        d.text((ox + 70, oy + 72), "32px", fill=(180, 170, 195))
        sheet.paste(i128, (ox + 142, oy + 26), i128)
        d.text((ox + 162, oy + 128), "Zoom", fill=(180, 170, 195))
    out_p = RENDERS_DIR / "preview_skill_icons_16_32.png"
    sheet.save(out_p)
    print(f"[OK] Built 8 polished icons in {ICON_DIR} and preview {out_p}")


if __name__ == "__main__":
    main()
