#!/usr/bin/env python3
"""build_shadowmancer_pack.py — Shadowmancer v2 Master Orchestrator (Clean-Room).

Replaces the legacy v1 single-file generator so running this script NEVER
overwrites the rebuilt v2 models!

Responsibilities:
  1. Invokes the 4 modular v2 model/icon builders:
       - build_orbs_and_icons.py
       - build_humanoids.py
       - build_creatures.py
       - build_vfx.py
  2. Exports the 2 static Java item JSON models (preserving normalized 0..16 UVs,
     texture_size, single-axis +-45/0 rotations, light_emission, display slots,
     and shadowmancer:item/<name> texture refs) + syncs textures & item defs
     into both Vanilla resourcepack/ and ItemsAdder 4.x contents/.
  3. Synthesizes all 13 mono 44100 Hz Vorbis .ogg SFX using 4-layer procedural
     Shadowmancer RPG audio design (Telegraph / Whoosh / Impact / Spectral Tail)
     with distinct whiff vs hit-confirm timbre, peak -1.1 dB (0.88).
  4. Writes pack.mcmeta (format 46, supported [46, 64]), sounds.json, and
     ItemsAdder/contents/shadowmancer/configs/shadowmancer.yml.

Usage:
  python3 packs/shadowmancer/generators/build_shadowmancer_pack.py
  python3 packs/shadowmancer/generators/build_shadowmancer_pack.py --skip-models --skip-java-export
"""
from __future__ import annotations

import argparse
import json
import math
import shutil
import subprocess
import sys
import tempfile
import wave
from pathlib import Path
from typing import Callable, Tuple

import numpy as np

GEN_DIR = Path(__file__).resolve().parent
PACK_DIR = GEN_DIR.parent
MODELS_DIR = PACK_DIR / "models"
RP_DIR = PACK_DIR / "resourcepack"
RP_NS = RP_DIR / "assets" / "shadowmancer"
IA_ROOT = PACK_DIR / "ItemsAdder" / "contents" / "shadowmancer"
IA_RP_NS = IA_ROOT / "resourcepack" / "assets" / "shadowmancer"

SR = 44100
PEAK = 0.88  # ~ -1.1 dBFS

ORBS = ("orb_of_shadowmancer", "shiny_orb_of_shadowmancer")

SFX_NAMES = (
    "dark_monarch_hum",
    "dark_monarch_curse",
    "shadow_burst_cast",
    "shadow_burst_impact",
    "shadow_teleport_blink",
    "shadow_teleport_recall",
    "shadow_knight_summon",
    "shadow_knight_slash",
    "shadow_knight_spin",
    "shadow_archer_shoot",
    "shadow_wave_slow",
    "shadow_blade_strike",
    "shadow_dragon_roar_breath",
)


# ---------------------------------------------------------------------------
# 1. Java Block Model Export (clean parity with bbmodel_export_java_block)
# ---------------------------------------------------------------------------
def _rotation_to_java(rot: list[float] | None, origin: list[float] | None) -> dict | None:
    if not rot and not origin:
        return None
    rx, ry, rz = [float(v) for v in (rot or [0.0, 0.0, 0.0])]
    orig = [round(float(v), 4) for v in (origin or [8.0, 8.0, 8.0])]
    nonzero = [(ax, ang) for ax, ang in (("x", rx), ("y", ry), ("z", rz)) if abs(ang) > 1e-4]
    if len(nonzero) > 1:
        raise ValueError(f"Multi-axis rotation {rot} not supported in Java item JSON; use bbmodel_export_java_block")
    if not nonzero:
        return {"angle": 0, "axis": "y", "origin": orig}
    ax, ang = nonzero[0]
    return {"angle": int(ang) if float(ang).is_integer() else round(ang, 3), "axis": ax, "origin": orig}


def export_java_orb_models() -> None:
    """Export both static Orb .bbmodel files to Vanilla + ItemsAdder item JSONs."""
    for name in ORBS:
        bb_path = MODELS_DIR / f"{name}.bbmodel"
        bb = json.loads(bb_path.read_text(encoding="utf-8"))
        res_w = int((bb.get("resolution") or {}).get("width", 128))
        res_h = int((bb.get("resolution") or {}).get("height", 128))
        sx, sy = 16.0 / res_w, 16.0 / res_h
        tex_ref = f"shadowmancer:item/{name}"

        elements = []
        for elem in bb.get("elements", []):
            je = {
                "name": elem.get("name", "cube"),
                "from": [round(float(v), 4) for v in elem["from"]],
                "to": [round(float(v), 4) for v in elem["to"]],
            }
            jrot = _rotation_to_java(elem.get("rotation"), elem.get("origin"))
            if jrot is not None:
                je["rotation"] = jrot
            le = int(elem.get("light_emission", 0) or 0)
            if le > 0:
                je["light_emission"] = le
            faces_out = {}
            for fn, fd in (elem.get("faces") or {}).items():
                if fd.get("texture") is None:
                    continue
                u0, v0, u1, v1 = [float(x) for x in fd["uv"]]
                jf = {
                    "uv": [round(u0 * sx, 4), round(v0 * sy, 4), round(u1 * sx, 4), round(v1 * sy, 4)],
                    "texture": "#0",
                }
                if fd.get("rotation"):
                    jf["rotation"] = int(fd["rotation"])
                faces_out[fn] = jf
            je["faces"] = faces_out
            elements.append(je)

        java_model = {
            "format_version": "26.3",
            "credit": "Made with Blockbench",
            "texture_size": [res_w, res_h],
            "textures": {"0": tex_ref, "particle": tex_ref},
            "elements": elements,
            "display": bb.get("display") or {},
        }

        for ns in (RP_NS, IA_RP_NS):
            model_dir = ns / "models" / "item"
            tex_dir = ns / "textures" / "item"
            model_dir.mkdir(parents=True, exist_ok=True)
            tex_dir.mkdir(parents=True, exist_ok=True)
            (model_dir / f"{name}.json").write_text(json.dumps(java_model, indent=2), encoding="utf-8")
            for suffix in (".png", "_e.png"):
                src = MODELS_DIR / f"{name}{suffix}"
                if src.is_file():
                    shutil.copy2(src, tex_dir / src.name)

        # Ensure Vanilla 1.21.4+ item definition exists
        items_dir = RP_NS / "items"
        items_dir.mkdir(parents=True, exist_ok=True)
        (items_dir / f"{name}.json").write_text(
            json.dumps({"model": {"type": "minecraft:model", "model": tex_ref}}, indent=2),
            encoding="utf-8",
        )
        print(f"[java] exported {name}.json ({len(elements)} elements, texture_size=[{res_w},{res_h}])")


# ---------------------------------------------------------------------------
# 2. 4-Layer Procedural Shadowmancer SFX Synthesizer (Mono 44.1 kHz Vorbis)
# ---------------------------------------------------------------------------
def _env_ar(t: np.ndarray, attack: float, decay: float, power: float = 1.0) -> np.ndarray:
    att = np.clip(t / max(1e-4, attack), 0.0, 1.0) ** power
    rel = np.exp(-np.maximum(0.0, t - attack) * decay)
    return att * rel


def _bandpass(sig: np.ndarray, lo_hz: float, hi_hz: float) -> np.ndarray:
    """FFT-domain smooth cosine bandpass filter (pure numpy, zero scipy dependency)."""
    n = sig.size
    if n < 8:
        return sig
    freqs = np.fft.rfftfreq(n, d=1.0 / SR)
    spec = np.fft.rfft(sig)
    lo = max(10.0, lo_hz)
    hi = min(SR * 0.48, hi_hz)
    w = np.zeros_like(freqs)
    inside = (freqs >= lo) & (freqs <= hi)
    w[inside] = 1.0
    # Smooth shoulders
    ramp = max(40.0, (hi - lo) * 0.25)
    lo_edge = (freqs >= max(1.0, lo - ramp)) & (freqs < lo)
    hi_edge = (freqs > hi) & (freqs <= hi + ramp)
    if np.any(lo_edge):
        w[lo_edge] = 0.5 * (1.0 + np.cos(np.pi * (lo - freqs[lo_edge]) / ramp))
    if np.any(hi_edge):
        w[hi_edge] = 0.5 * (1.0 + np.cos(np.pi * (freqs[hi_edge] - hi) / ramp))
    return np.fft.irfft(spec * w, n=n)


def _chirp(t: np.ndarray, f0: float, f1: float, exp_curve: bool = False) -> np.ndarray:
    dur = max(1e-4, float(t[-1]))
    if exp_curve:
        k = math.log(max(1.0, f1) / max(1.0, f0)) / dur
        phase = 2.0 * np.pi * f0 * (np.exp(k * t) - 1.0) / k
    else:
        phase = 2.0 * np.pi * (f0 * t + 0.5 * (f1 - f0) * (t ** 2) / dur)
    return np.sin(phase)


def _layer_telegraph(t: np.ndarray, f0: float, f1: float, gain: float, dur: float) -> np.ndarray:
    """Layer 1: Rising spectral-void charge / anticipation sweep."""
    env = np.sin(np.pi * np.clip(t / max(1e-4, dur), 0.0, 1.0)) ** 1.3
    tone = _chirp(t, f0, f1, exp_curve=True)
    fifth = 0.45 * _chirp(t, f0 * 1.498, f1 * 1.498, exp_curve=True)
    return gain * (tone + fifth) * env


def _layer_whoosh(t: np.ndarray, rng: np.random.Generator, lo: float, hi: float, peak_t: float, decay: float, gain: float) -> np.ndarray:
    """Layer 2: Filtered metallic/shadow air slice transient."""
    noise = _bandpass(rng.standard_normal(t.size), lo, hi)
    env = _env_ar(t, peak_t, decay, power=1.5)
    return gain * noise * env


def _layer_impact(t: np.ndarray, rng: np.random.Generator, sub_hi: float, sub_lo: float, sub_decay: float, crack_gain: float, gain: float) -> np.ndarray:
    """Layer 3: Punchy sub-bass drop + sharp transient crack (weight & hit confirm)."""
    sub = _chirp(t, sub_hi, sub_lo, exp_curve=True) * np.exp(-t * sub_decay)
    crack = _bandpass(rng.standard_normal(t.size), 1400.0, 5200.0) * np.exp(-t * 48.0)
    return gain * (sub + crack_gain * crack)


def _layer_shimmer(t: np.ndarray, base_hz: float, ratios: Tuple[float, ...], decay: float, gain: float) -> np.ndarray:
    """Layer 4: Hollow spectral seafoam-cyan harmonic tail / void resonance."""
    acc = np.zeros_like(t)
    for i, ratio in enumerate(ratios):
        wob = 1.0 + 0.008 * np.sin(2.0 * np.pi * (3.1 + i * 1.2) * t)
        acc += (0.8 ** i) * np.sin(2.0 * np.pi * base_hz * ratio * wob * t) * np.exp(-t * (decay + i * 0.7))
    return gain * acc / max(1.0, len(ratios) * 0.55)


def _finalize(sig: np.ndarray) -> np.ndarray:
    # Subtle soft saturation for punch without clipping + click-free fades
    sig = np.tanh(sig * 1.25)
    fade_in = min(sig.size // 12, int(SR * 0.005))
    fade_out = min(sig.size // 6, int(SR * 0.025))
    if fade_in > 1:
        sig[:fade_in] *= np.linspace(0.0, 1.0, fade_in)
    if fade_out > 1:
        sig[-fade_out:] *= np.linspace(1.0, 0.0, fade_out)
    peak = float(np.max(np.abs(sig))) if sig.size else 0.0
    if peak > 1e-8:
        sig = sig * (PEAK / peak)
    return np.clip(sig, -1.0, 1.0)


def _write_mono_ogg(sig: np.ndarray, out_ogg: Path) -> None:
    out_ogg.parent.mkdir(parents=True, exist_ok=True)
    pcm = (sig * 32767.0).astype("<i2")
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tf:
        wav_path = Path(tf.name)
    try:
        with wave.open(str(wav_path), "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(SR)
            wf.writeframes(pcm.tobytes())
        subprocess.run(
            [
                "ffmpeg", "-y", "-loglevel", "error",
                "-i", str(wav_path),
                "-ac", "1", "-ar", str(SR),
                "-c:a", "libvorbis", "-q:a", "4",
                str(out_ogg),
            ],
            check=True,
        )
    finally:
        wav_path.unlink(missing_ok=True)


def _build_sfx_defs() -> list[Tuple[str, float, int, Callable[[np.ndarray, np.random.Generator], np.ndarray]]]:
    """13 distinct 4-layer Shadowmancer v2 SFX (exact names required by contract test)."""
    return [
        # 0. Passive ambient hum (deep spectral void breath)
        ("dark_monarch_hum", 0.90, 201, lambda t, r: (
            _layer_telegraph(t, 76, 86, 0.42, 0.90)
            + _layer_whoosh(t, r, 160, 540, 0.25, 1.6, 0.16)
            + 0.22 * np.sin(2.0 * np.pi * 154 * t) * np.sin(np.pi * t / 0.90)
            + _layer_shimmer(t, 308, (1.0, 1.49, 2.02), 1.8, 0.22)
        )),
        # 0b. Passive curse hit-confirm (sharp downward spectral sting + sub thump)
        ("dark_monarch_curse", 0.65, 202, lambda t, r: (
            _layer_telegraph(t, 280, 118, 0.35, 0.28)
            + _layer_whoosh(t, r, 500, 2800, 0.03, 5.5, 0.42)
            + _layer_impact(t, r, 130, 34, 8.5, 0.55, 0.72)
            + _layer_shimmer(t, 440, (1.0, 1.41, 1.98, 2.83), 4.2, 0.38)
        )),
        # 1a. Shadow Burst cast (airy rising whiff — NO sub boom, cleanly separated from impact!)
        ("shadow_burst_cast", 0.35, 203, lambda t, r: (
            _layer_telegraph(t, 170, 620, 0.48, 0.30)
            + _layer_whoosh(t, r, 750, 3800, 0.08, 9.5, 0.52)
            + _layer_shimmer(t, 520, (1.0, 1.5, 2.01), 7.5, 0.26)
        )),
        # 1b. Shadow Burst impact (heavy punchy sub drop + sharp crack + cyan shimmer)
        ("shadow_burst_impact", 0.45, 204, lambda t, r: (
            _layer_telegraph(t, 220, 90, 0.20, 0.16)
            + _layer_whoosh(t, r, 420, 2400, 0.015, 8.0, 0.48)
            + _layer_impact(t, r, 142, 32, 9.2, 0.85, 0.96)
            + _layer_shimmer(t, 610, (1.0, 1.38, 2.04, 3.01), 6.2, 0.34)
        )),
        # 2a. Shadow Teleport blink (crisp vacuum zip + spectral whoosh)
        ("shadow_teleport_blink", 0.42, 205, lambda t, r: (
            _layer_telegraph(t, 880, 145, 0.42, 0.34)
            + _layer_whoosh(t, r, 900, 5200, 0.03, 7.2, 0.58)
            + _layer_impact(t, r, 96, 36, 11.0, 0.35, 0.48)
            + _layer_shimmer(t, 760, (1.0, 1.49, 2.12), 5.8, 0.28)
        )),
        # 2b. Shadow Teleport recall (reverse rising chime snap)
        ("shadow_teleport_recall", 0.48, 206, lambda t, r: (
            _layer_telegraph(t, 165, 960, 0.52, 0.40)
            + _layer_whoosh(t, r, 600, 4200, 0.14, 6.2, 0.38)
            + _layer_impact(t, r, 115, 42, 10.5, 0.40, 0.45)
            + _layer_shimmer(t, 580, (1.0, 1.5, 2.0, 3.0), 4.0, 0.46)
        )),
        # 3a. Shadow Knight summon (heavy armored bell resonance + low rumble)
        ("shadow_knight_summon", 0.72, 207, lambda t, r: (
            _layer_telegraph(t, 110, 210, 0.36, 0.35)
            + _layer_whoosh(t, r, 220, 1400, 0.05, 4.2, 0.38)
            + _layer_impact(t, r, 108, 30, 5.2, 0.50, 0.85)
            + _layer_shimmer(t, 294, (1.0, 1.71, 2.41, 3.37), 3.4, 0.36)
        )),
        # 3b. Shadow Knight slash (razor steel air slice + crisp mid-bite)
        ("shadow_knight_slash", 0.34, 208, lambda t, r: (
            _layer_telegraph(t, 540, 140, 0.25, 0.18)
            + _layer_whoosh(t, r, 1100, 6200, 0.025, 11.5, 0.78)
            + _layer_impact(t, r, 135, 42, 13.0, 0.65, 0.62)
            + _layer_shimmer(t, 1180, (1.0, 1.73, 2.42), 9.5, 0.30)
        )),
        # 3c. Shadow Knight spin airborne (360 swirling vortex + heavy launch slam)
        ("shadow_knight_spin", 0.62, 209, lambda t, r: (
            _layer_telegraph(t, 180, 520, 0.38, 0.32)
            + _layer_whoosh(t, r, 600, 4800, 0.12, 4.8, 0.68) * (0.65 + 0.35 * np.sin(2.0 * np.pi * 6.5 * t))
            + _layer_impact(t, r, 148, 30, 6.8, 0.72, 0.90)
            + _layer_shimmer(t, 740, (1.0, 1.49, 2.02, 2.98), 4.8, 0.34)
        )),
        # 4. Shadow Archer shoot (taut bowstring snap + crisp feathered zip)
        ("shadow_archer_shoot", 0.28, 210, lambda t, r: (
            _layer_telegraph(t, 760, 180, 0.36, 0.15)
            + _layer_whoosh(t, r, 1600, 6800, 0.015, 15.0, 0.74)
            + _layer_impact(t, r, 165, 58, 18.0, 0.80, 0.55)
            + _layer_shimmer(t, 980, (1.0, 1.5, 2.24), 12.0, 0.22)
        )),
        # 5. Shadow Wave slow (expanding resonant low-mid water-void wash)
        ("shadow_wave_slow", 0.52, 211, lambda t, r: (
            _layer_telegraph(t, 280, 96, 0.44, 0.45)
            + _layer_whoosh(t, r, 320, 1800, 0.06, 5.2, 0.46)
            + _layer_impact(t, r, 118, 34, 7.2, 0.28, 0.64)
            + _layer_shimmer(t, 420, (1.0, 1.41, 1.97, 2.75), 4.6, 0.36)
        )),
        # 6. Shadow Blade strike (massive sky-sword anvil slam + metallic ring tail)
        ("shadow_blade_strike", 0.46, 212, lambda t, r: (
            _layer_telegraph(t, 340, 82, 0.28, 0.20)
            + _layer_whoosh(t, r, 780, 4600, 0.012, 10.0, 0.55)
            + _layer_impact(t, r, 162, 28, 8.2, 0.95, 1.00)
            + _layer_shimmer(t, 1240, (1.0, 1.73, 2.41, 3.38), 6.0, 0.44)
        )),
        # 7. Shadow Dragon roar + breath (deep guttural warble + sweeping dark flame rush)
        ("shadow_dragon_roar_breath", 1.15, 213, lambda t, r: (
            0.55 * np.sin(2.0 * np.pi * (86.0 + 28.0 * np.sin(2.0 * np.pi * 8.5 * t)) * t) * np.sin(np.pi * np.clip(t / 1.15, 0.0, 1.0)) ** 0.7
            + _layer_whoosh(t, r, 240, 2600, 0.16, 2.1, 0.62) * (0.55 + 0.45 * np.sin(np.pi * np.clip(t / 1.15, 0.0, 1.0)))
            + _layer_impact(t, r, 125, 28, 3.6, 0.42, 0.78)
            + _layer_shimmer(t, 260, (1.0, 1.49, 2.02, 2.98), 2.4, 0.30)
        )),
    ]


def build_sfx() -> None:
    sounds_dir = RP_NS / "sounds"
    ia_sounds_dir = IA_RP_NS / "sounds"
    sounds_dir.mkdir(parents=True, exist_ok=True)
    ia_sounds_dir.mkdir(parents=True, exist_ok=True)

    sounds_json = {}
    for name, dur, seed, fn in _build_sfx_defs():
        n = int(round(SR * dur))
        t = np.linspace(0.0, dur, n, endpoint=False)
        rng = np.random.default_rng(seed)
        sig = _finalize(fn(t, rng))
        ogg = sounds_dir / f"{name}.ogg"
        _write_mono_ogg(sig, ogg)
        shutil.copy2(ogg, ia_sounds_dir / ogg.name)
        sounds_json[name] = {
            "category": "player",
            "sounds": [{"name": f"shadowmancer:{name}", "volume": 1.0, "pitch": 1.0}],
        }
        print(f"[sfx] {name}.ogg ({dur:.2f}s, mono 44.1 kHz, peak={float(np.max(np.abs(sig))):.2f})")

    assert tuple(sounds_json.keys()) == SFX_NAMES, "SFX name list drifted from contract test"
    (RP_NS / "sounds.json").write_text(json.dumps(sounds_json, indent=2), encoding="utf-8")
    shutil.copy2(RP_NS / "sounds.json", IA_RP_NS / "sounds.json")


# ---------------------------------------------------------------------------
# 3. pack.mcmeta & ItemsAdder 4.x Config (synced with v2 Charcoal + Cyan)
# ---------------------------------------------------------------------------
def build_pack_metadata() -> None:
    mcmeta = {
        "pack": {
            "pack_format": 46,
            "supported_formats": [46, 64],
            "description": "Shadowmancer v2 RPG Class Pack (MythicExpansion + BetterModel, Vanilla 1.21.4-26.x)",
        }
    }
    RP_DIR.mkdir(parents=True, exist_ok=True)
    (RP_DIR / "pack.mcmeta").write_text(json.dumps(mcmeta, indent=2), encoding="utf-8")

    ia_cfg = """info:
  namespace: shadowmancer
items:
  orb_of_shadowmancer:
    display_name: "&3&lOrb of Shadowmancer &8[&bMonarch&8]"
    permission: shadowmancer.use
    lore:
      - "&7Carved dark-silver lattice relic with a spectral seafoam-cyan core."
      - "&3Passive: &fDark Monarch &8(Spirit orbit & curse)"
      - "&bLMB: &fShadow Burst &8| &bRMB: &fShadow Teleport / Recall"
      - "&b2x Shift: &fShadow Knight &8| &bShift+RMB: &fShadow Archer"
      - "&bHold Shift: &fBlades of Shadow &8| &3Shift+LMB: &fShadow Dragon"
    resource:
      material: ECHO_SHARD
      generate: false
      model_path: item/orb_of_shadowmancer
    durability:
      unbreakable: true
    attribute_modifiers:
      mainhand:
        attackDamage: 7.0
        attackSpeed: 1.6

  shiny_orb_of_shadowmancer:
    display_name: "&d&lShiny Orb of Shadowmancer &8[&bAwakened&8]"
    permission: shadowmancer.use
    lore:
      - "&7Awakened carved amethyst lattice relic with a radiant spectral core."
      - "&3Passive: &fDark Monarch &8| &bReduced Cooldowns"
    resource:
      material: ECHO_SHARD
      generate: false
      model_path: item/shiny_orb_of_shadowmancer
    durability:
      unbreakable: true
    attribute_modifiers:
      mainhand:
        attackDamage: 8.5
        attackSpeed: 1.75

  orb_of_shadowmancer_nocool:
    display_name: "&3&lOrb of Shadowmancer &8(&eNo Cooldown Test&8)"
    permission: shadowmancer.admin
    lore:
      - "&eNo-cooldown showcase relic for testing all 7 Shadowmancer skills."
    resource:
      material: ECHO_SHARD
      generate: false
      model_path: item/orb_of_shadowmancer
    durability:
      unbreakable: true
    attribute_modifiers:
      mainhand:
        attackDamage: 10.0
        attackSpeed: 2.0

  icon_dark_monarch:
    display_name: "&3Dark Monarch"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_dark_monarch]
  icon_shadow_burst:
    display_name: "&bShadow Burst"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_burst]
  icon_shadow_teleport:
    display_name: "&bShadow Teleport"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_teleport]
  icon_shadow_knight:
    display_name: "&3Shadow Knight"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_knight]
  icon_shadow_archer:
    display_name: "&3Shadow Archer"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_archer]
  icon_blades_of_shadow:
    display_name: "&3Blades of Shadow"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_blades_of_shadow]
  icon_shadow_dragon:
    display_name: "&bShadow Dragon"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_dragon]
"""
    cfg_path = IA_ROOT / "configs" / "shadowmancer.yml"
    cfg_path.parent.mkdir(parents=True, exist_ok=True)
    cfg_path.write_text(ia_cfg, encoding="utf-8")


def main() -> None:
    ap = argparse.ArgumentParser(description="Shadowmancer v2 master pack orchestrator")
    ap.add_argument("--skip-models", action="store_true", help="Do not rebuild .bbmodel files or skill icons")
    ap.add_argument("--skip-java-export", action="store_true", help="Do not overwrite exported Java item JSONs")
    ap.add_argument("--skip-sfx", action="store_true", help="Do not re-synthesize 4-layer .ogg SFX")
    args = ap.parse_args()

    if not args.skip_models:
        sys.path.insert(0, str(GEN_DIR))
        import build_orbs_and_icons
        import build_humanoids
        import build_creatures
        import build_vfx

        build_orbs_and_icons.main()
        build_humanoids.main()
        build_creatures.main()
        build_vfx.main()

    if not args.skip_java_export:
        export_java_orb_models()

    if not args.skip_sfx:
        build_sfx()

    build_pack_metadata()
    print(f"Shadowmancer v2 pack build complete under {PACK_DIR}")


if __name__ == "__main__":
    main()
