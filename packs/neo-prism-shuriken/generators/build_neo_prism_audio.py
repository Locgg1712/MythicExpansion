#!/usr/bin/env python3
"""Synthesize 22 four-layer Cyber-Neon Ogg Vorbis SFX for Neo Prism Shuriken.

Layers:
  1. Telegraph  - sweeping resonant synth riser / lock-on chirp
  2. Whiff      - bandpass-filtered air/blade spin whoosh
  3. HitConfirm - crisp sub punch + crystalline metallic transient (distinct from whiff)
  4. GlitchTail - harmonic prism shimmer + controlled digital bit-jitter decay

All files: 44100 Hz mono, Ogg Vorbis (valid 'OggS' header), normalized to -1.5 dBFS.
"""
from __future__ import annotations

import json
import math
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal

SR = 44100
ROOT = Path(__file__).resolve().parent.parent
SOUNDS_DIR = ROOT / "resourcepack" / "assets" / "neo_prism_shuriken" / "sounds" / "skills"
SOUNDS_JSON = ROOT / "resourcepack" / "assets" / "neo_prism_shuriken" / "sounds.json"
SOUNDS_DIR.mkdir(parents=True, exist_ok=True)


def t_axis(dur: float) -> np.ndarray:
    return np.linspace(0.0, dur, int(SR * dur), endpoint=False)


def env_ad(n: int, att: float = 0.01, dec_pow: float = 2.0) -> np.ndarray:
    a = max(1, int(att * SR))
    a = min(a, n)
    e = np.empty(n, dtype=np.float64)
    e[:a] = np.linspace(0.0, 1.0, a)
    rem = max(1, n - a)
    e[a:] = np.linspace(1.0, 0.0, rem) ** dec_pow
    return e


def bp_noise(n: int, low: float, high: float, rng: np.random.Generator) -> np.ndarray:
    x = rng.standard_normal(n)
    sos = signal.butter(4, [max(40.0, low), min(SR * 0.45, high)], btype="bandpass", fs=SR, output="sos")
    return signal.sosfilt(sos, x)


def sweep_sine(t: np.ndarray, f0: float, f1: float) -> np.ndarray:
    # Exponential frequency sweep
    f0 = max(20.0, f0)
    f1 = max(20.0, f1)
    if abs(f1 - f0) < 1e-3:
        return np.sin(2 * np.pi * f0 * t)
    k = (f1 / f0) ** (1.0 / max(1e-6, t[-1]))
    phase = 2 * np.pi * f0 * (k ** t - 1.0) / np.log(k)
    return np.sin(phase)


def glitch_chop(sig: np.ndarray, rate_hz: float = 32.0, depth: float = 0.45) -> np.ndarray:
    t = np.arange(len(sig)) / SR
    gate = 1.0 - depth * (0.5 * (1.0 + np.sign(np.sin(2 * np.pi * rate_hz * t))))
    return sig * gate


def prism_shimmer(t: np.ndarray, base_hz: float) -> np.ndarray:
    return (
        0.50 * np.sin(2 * np.pi * base_hz * t)
        + 0.30 * np.sin(2 * np.pi * base_hz * 1.498 * t)
        + 0.20 * np.sin(2 * np.pi * base_hz * 2.005 * t)
    )


def normalize_and_write(name: str, audio: np.ndarray, peak_db: float = -1.5) -> None:
    audio = np.nan_to_num(audio, nan=0.0, posinf=0.0, neginf=0.0)
    # Soft fade-out last 15ms to guarantee zero click
    fade = min(len(audio), int(0.015 * SR))
    if fade > 0:
        audio[-fade:] *= np.linspace(1.0, 0.0, fade)
    peak = float(np.max(np.abs(audio)))
    target = 10.0 ** (peak_db / 20.0)
    if peak > 1e-9:
        audio = audio * (target / peak)
    out = SOUNDS_DIR / f"{name}.ogg"
    sf.write(str(out), audio.astype(np.float32), SR, format="OGG", subtype="VORBIS")


def build_all() -> dict[str, dict]:
    rng = np.random.default_rng(20270102)
    sounds: dict[str, tuple[np.ndarray, str, str]] = {}

    # 1. Cyber Ricochet
    t = t_axis(0.28)
    s = 0.55 * bp_noise(len(t), 900, 4200, rng) * env_ad(len(t), 0.02, 2.2)
    s += 0.35 * sweep_sine(t, 1200, 480) * env_ad(len(t), 0.005, 1.8)
    s += 0.20 * np.sin(2 * np.pi * 2400 * t) * np.sin(2 * np.pi * 18 * t) * env_ad(len(t), 0.01, 2.0)
    sounds["ricochet_throw"] = (s, "skill.ricochet.throw", "Neo Prism Shuriken throw")

    t = t_axis(0.32)
    s = 0.70 * sweep_sine(t, 190, 58) * env_ad(len(t), 0.003, 3.0)
    s += 0.55 * prism_shimmer(t, 1680) * env_ad(len(t), 0.002, 3.2)
    s += 0.35 * bp_noise(len(t), 2400, 7500, rng) * env_ad(len(t), 0.002, 4.0)
    sounds["ricochet_impact"] = (s, "skill.ricochet.impact", "Cyber Ricochet X-slash hit")

    t = t_axis(0.22)
    s = 0.55 * sweep_sine(t, 820, 2350) * env_ad(len(t), 0.004, 2.5)
    s += 0.35 * glitch_chop(prism_shimmer(t, 1920), 42, 0.5) * env_ad(len(t), 0.005, 2.8)
    sounds["ricochet_bounce"] = (s, "skill.ricochet.bounce", "Cyber Ricochet bounce")

    # 2. Cyber Tether
    t = t_axis(0.55)
    s = 0.50 * sweep_sine(t, 280, 980) * env_ad(len(t), 0.04, 1.8)
    s += 0.35 * prism_shimmer(t, 640) * env_ad(len(t), 0.06, 1.6)
    s += 0.25 * bp_noise(len(t), 600, 2600, rng) * env_ad(len(t), 0.03, 2.0)
    sounds["tether_cast"] = (s, "skill.tether.cast", "Cyber Tether field deploy")

    t = t_axis(0.26)
    s = 0.55 * sweep_sine(t, 520, 140) * env_ad(len(t), 0.008, 2.8)
    s += 0.40 * glitch_chop(np.sin(2 * np.pi * 1120 * t), 28, 0.4) * env_ad(len(t), 0.004, 2.4)
    s += 0.25 * bp_noise(len(t), 1600, 5200, rng) * env_ad(len(t), 0.005, 3.2)
    sounds["tether_pulse"] = (s, "skill.tether.pulse", "Cyber Tether pull slash pulse")

    t = t_axis(0.40)
    s = 0.50 * sweep_sine(t, 920, 210) * env_ad(len(t), 0.01, 2.2)
    s += 0.30 * prism_shimmer(t, 880) * env_ad(len(t), 0.02, 2.8)
    sounds["tether_end"] = (s, "skill.tether.end", "Cyber Tether collapse")

    # 3. Cyber Vortex Cross
    t = t_axis(0.48)
    s = 0.55 * sweep_sine(t, 320, 1450) * env_ad(len(t), 0.03, 1.4)
    s += 0.35 * bp_noise(len(t), 1200, 4800, rng) * env_ad(len(t), 0.04, 1.6)
    sounds["vortex_telegraph"] = (s, "skill.vortex.telegraph", "Vortex Cross rail deploy")

    t = t_axis(0.62)
    s = 0.55 * bp_noise(len(t), 400, 3800, rng) * (np.linspace(0.2, 1.0, len(t)) ** 1.6) * env_ad(len(t), 0.05, 1.2)
    s += 0.45 * sweep_sine(t, 260, 1780) * env_ad(len(t), 0.06, 1.1)
    s += 0.25 * glitch_chop(prism_shimmer(t, 760), 22, 0.35)
    sounds["vortex_converge"] = (s, "skill.vortex.converge", "Vortex Cross plasma pull")

    t = t_axis(0.55)
    s = 0.85 * sweep_sine(t, 240, 48) * env_ad(len(t), 0.004, 2.6)
    s += 0.50 * prism_shimmer(t, 1280) * env_ad(len(t), 0.003, 3.0)
    s += 0.45 * bp_noise(len(t), 1200, 6800, rng) * env_ad(len(t), 0.003, 3.4)
    sounds["vortex_impact"] = (s, "skill.vortex.impact", "Vortex Cross nexus blast")

    # 4. System Collapse (Ultimate)
    t = t_axis(0.85)
    s = 0.65 * sweep_sine(t, 90, 480) * env_ad(len(t), 0.08, 1.3)
    s += 0.40 * prism_shimmer(t, 520) * env_ad(len(t), 0.05, 1.5)
    s += 0.25 * glitch_chop(bp_noise(len(t), 800, 3600, rng), 16, 0.5) * env_ad(len(t), 0.06, 1.6)
    sounds["collapse_open"] = (s, "skill.collapse.open", "System Collapse domain open")

    t = t_axis(0.45)
    s = 0.55 * sweep_sine(t, 2200, 420) * env_ad(len(t), 0.005, 2.0)
    s += 0.40 * signal.sawtooth(2 * np.pi * 220 * t) * 0.4 * env_ad(len(t), 0.005, 2.6)
    s += 0.35 * bp_noise(len(t), 2200, 8200, rng) * env_ad(len(t), 0.004, 2.8)
    sounds["collapse_laser"] = (s, "skill.collapse.laser", "System Collapse laser beam")

    t = t_axis(0.95)
    s = 0.85 * sweep_sine(t, 280, 42) * env_ad(len(t), 0.005, 2.0)
    s += 0.55 * glitch_chop(prism_shimmer(t, 1440), 34, 0.45) * env_ad(len(t), 0.01, 2.2)
    s += 0.50 * bp_noise(len(t), 700, 6200, rng) * env_ad(len(t), 0.005, 2.4)
    sounds["collapse_overload"] = (s, "skill.collapse.overload", "System Collapse spire overload")

    t = t_axis(0.80)
    s = 0.75 * sweep_sine(t, 160, 38) * env_ad(len(t), 0.004, 2.2)
    s += 0.45 * glitch_chop(prism_shimmer(t, 2100), 48, 0.6) * env_ad(len(t), 0.004, 2.6)
    s += 0.40 * bp_noise(len(t), 2600, 9000, rng) * env_ad(len(t), 0.003, 3.0)
    sounds["collapse_shatter"] = (s, "skill.collapse.shatter", "System Collapse ground shatter")

    # 5. Plasma Updraft
    t = t_axis(0.60)
    s = 0.60 * bp_noise(len(t), 300, 3200, rng) * env_ad(len(t), 0.03, 1.8)
    s += 0.50 * sweep_sine(t, 180, 1250) * env_ad(len(t), 0.02, 1.5)
    s += 0.25 * prism_shimmer(t, 740) * env_ad(len(t), 0.04, 2.0)
    sounds["updraft_launch"] = (s, "skill.updraft.launch", "Plasma Updraft vortex launch")

    t = t_axis(0.42)
    s = 0.55 * prism_shimmer(t, 1180) * env_ad(len(t), 0.015, 2.2)
    s += 0.35 * bp_noise(len(t), 1400, 5600, rng) * env_ad(len(t), 0.015, 2.6)
    sounds["updraft_wings"] = (s, "skill.updraft.wings", "Plasma Wings unfold")

    t = t_axis(0.50)
    s = 0.50 * bp_noise(len(t), 500, 2400, rng) * env_ad(len(t), 0.08, 1.4)
    s += 0.22 * np.sin(2 * np.pi * 440 * t) * env_ad(len(t), 0.06, 1.8)
    sounds["updraft_glide"] = (s, "skill.updraft.glide", "Plasma Wings glide loop")

    # 6. Glitch Counter (Passive)
    t = t_axis(0.55)
    s = 0.35 * prism_shimmer(t, 660) * env_ad(len(t), 0.08, 1.2)
    s += 0.20 * np.sin(2 * np.pi * 1320 * t) * (0.5 + 0.5 * np.sin(2 * np.pi * 6 * t)) * env_ad(len(t), 0.05, 1.4)
    sounds["counter_hum"] = (s, "skill.counter.hum", "Glitch Counter orbital hum")

    t = t_axis(0.46)
    s = 0.70 * sweep_sine(t, 260, 62) * env_ad(len(t), 0.002, 3.0)
    s += 0.65 * glitch_chop(prism_shimmer(t, 2480), 56, 0.55) * env_ad(len(t), 0.002, 2.6)
    s += 0.45 * bp_noise(len(t), 3000, 9500, rng) * env_ad(len(t), 0.002, 3.8)
    sounds["counter_shatter"] = (s, "skill.counter.shatter", "Glitch Counter crystal burst")

    # 7. Binary Barrage
    t = t_axis(0.65)
    s = 0.55 * sweep_sine(t, 240, 1520) * env_ad(len(t), 0.04, 1.2)
    s += 0.35 * glitch_chop(prism_shimmer(t, 820), 20, 0.35) * env_ad(len(t), 0.04, 1.4)
    sounds["barrage_charge"] = (s, "skill.barrage.charge", "Binary Barrage lotus charge")

    t = t_axis(0.45)
    s = 0.60 * sweep_sine(t, 420, 110) * env_ad(len(t), 0.01, 2.0)
    s += 0.45 * prism_shimmer(t, 1320) * env_ad(len(t), 0.015, 2.2)
    sounds["barrage_giant"] = (s, "skill.barrage.giant", "Binary Barrage giant shuriken")

    t = t_axis(0.42)
    s = 0.55 * bp_noise(len(t), 1000, 5600, rng) * env_ad(len(t), 0.01, 2.0)
    s += 0.45 * sweep_sine(t, 1650, 520) * env_ad(len(t), 0.006, 2.1)
    sounds["barrage_release"] = (s, "skill.barrage.release", "Binary Barrage radial launch")

    t = t_axis(0.40)
    s = 0.72 * sweep_sine(t, 210, 52) * env_ad(len(t), 0.003, 2.8)
    s += 0.55 * prism_shimmer(t, 1840) * env_ad(len(t), 0.002, 2.9)
    s += 0.38 * bp_noise(len(t), 2200, 7800, rng) * env_ad(len(t), 0.003, 3.6)
    sounds["barrage_impact"] = (s, "skill.barrage.impact", "Binary Barrage X-slash burst")

    manifest: dict[str, dict] = {}
    for fname, (arr, event_id, subtitle) in sounds.items():
        normalize_and_write(fname, arr)
        manifest[event_id] = {
            "subtitle": subtitle,
            "sounds": [
                {"name": f"neo_prism_shuriken:skills/{fname}", "stream": False}
            ],
        }
    SOUNDS_JSON.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {len(sounds)} Ogg Vorbis files to {SOUNDS_DIR}")
    print(f"Wrote {SOUNDS_JSON}")
    return manifest


if __name__ == "__main__":
    build_all()
