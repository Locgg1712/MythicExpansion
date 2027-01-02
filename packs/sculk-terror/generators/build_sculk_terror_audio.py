#!/usr/bin/env python3
"""build_sculk_terror_audio.py — 4-Layer Procedural Boss Audio Synthesizer.

Synthesizes 24 crisp, positional-ready mono 44.1 kHz Ogg Vorbis SFX for
The Sculk Terror (Sculk Souls Boss — Boss Only Pack), organized into 4 families:
  - telegraph  (4): pillar_charge, laser_charge, roar_inhale, dig_rumble
  - whiff      (5): claw_whiff, spin_slash, chain_whip, dash_whoosh, leap_whoosh
  - hit        (8): claw_hit, heavy_slam, bite_crunch, chain_impact, spike_erupt,
                    crystal_erupt, table_flip_impact, echo_beam_hit
  - boss_state (7): spawn_roar, roar_of_the_deep, phase2_transform, stagger_break,
                    overload_surge, death_overload, rift_shatter

Every sound blends 4 layers:
  1. Sub / Weight (pitch-drop sine & low harmonic mass)
  2. Body / Character (FM growl, metallic ring, rock rumble, or resonant sweep)
  3. Transient / Air (crisp attack click, whip crack, slash noise, or shard chime)
  4. Elemental Sculk Tail (crystalline shimmer, eerie Deep Dark resonance, reverb decay)

Also emits:
  - packs/sculk-terror/resourcepack/assets/sculk_terror/sounds.json
  - packs/sculk-terror/resourcepack/pack.mcmeta
"""

from __future__ import annotations

import json
import math
from pathlib import Path
from typing import Callable

import numpy as np
import soundfile as sf
from scipy import signal

SR = 44100
PACK_DIR = Path(__file__).resolve().parents[1]
RP_DIR = PACK_DIR / "resourcepack"
SOUNDS_DIR = RP_DIR / "assets" / "sculk_terror" / "sounds"

RNG = np.random.default_rng(133709)


# ------------------------------------------------------------------------------
# DSP primitives
# ------------------------------------------------------------------------------

def t_axis(duration: float) -> np.ndarray:
    n = max(1, int(round(duration * SR)))
    return np.linspace(0.0, duration, n, endpoint=False, dtype=np.float64)


def white_noise(n: int) -> np.ndarray:
    return RNG.standard_normal(n).astype(np.float64)


def pink_noise(n: int) -> np.ndarray:
    w = white_noise(n)
    b = [0.049922035, -0.095993537, 0.050612699, -0.004408786]
    a = [1.0, -2.494956002, 2.017265875, -0.522189400]
    return signal.lfilter(b, a, w)


def butter_filter(x: np.ndarray, kind: str, cutoff, order: int = 3) -> np.ndarray:
    nyq = SR * 0.5
    if isinstance(cutoff, (tuple, list)):
        wn = [max(10.0, min(nyq * 0.96, c)) / nyq for c in cutoff]
    else:
        wn = max(10.0, min(nyq * 0.96, float(cutoff))) / nyq
    sos = signal.butter(order, wn, btype=kind, output="sos")
    return signal.sosfilt(sos, x)


def time_varying_bandpass(x: np.ndarray, f_start: float, f_end: float, bw_ratio: float = 0.45, blocks: int = 24) -> np.ndarray:
    n = len(x)
    out = np.zeros_like(x)
    freqs = np.geomspace(max(40.0, f_start), max(40.0, f_end), blocks)
    step = n // blocks
    win = np.hanning(max(4, step * 2))
    for i, fc in enumerate(freqs):
        i0 = max(0, i * step - step // 2)
        i1 = min(n, i0 + len(win))
        seg = x[i0:i1]
        if len(seg) < 16:
            continue
        low = max(25.0, fc * (1.0 - bw_ratio))
        high = min(SR * 0.46, fc * (1.0 + bw_ratio))
        if high <= low + 10.0:
            high = min(SR * 0.48, low + 20.0)
        filt = butter_filter(seg, "bandpass", (low, high), order=2)
        w = win[:len(seg)]
        out[i0:i1] += filt * w
    return out


def env_ad(t: np.ndarray, attack: float, decay_pow: float = 2.5) -> np.ndarray:
    dur = t[-1] if len(t) > 1 else 1.0
    a = max(0.0005, attack)
    atk = np.clip(t / a, 0.0, 1.0)
    rem = np.clip((dur - t) / max(0.001, dur - a), 0.0, 1.0)
    return atk * (rem ** decay_pow)


def env_rise_fall(t: np.ndarray, rise_frac: float = 0.78, curve: float = 2.0) -> np.ndarray:
    u = np.clip(t / max(1e-6, t[-1]), 0.0, 1.0)
    rf = max(0.05, min(0.95, rise_frac))
    out = np.where(u < rf, (u / rf) ** curve, ((1.0 - u) / (1.0 - rf)) ** 1.8)
    return out


def env_exp_decay(t: np.ndarray, attack: float, tau: float) -> np.ndarray:
    atk = np.clip(t / max(0.0005, attack), 0.0, 1.0)
    dec = np.exp(-np.maximum(0.0, t - attack) / max(0.001, tau))
    return atk * dec


def chirp_phase(t: np.ndarray, f0: float, f1: float, exp_curve: bool = True) -> np.ndarray:
    dur = max(1e-6, t[-1])
    u = t / dur
    if exp_curve:
        f = f0 * ((f1 / max(1e-3, f0)) ** u)
    else:
        f = f0 + (f1 - f0) * u
    dt = t[1] - t[0] if len(t) > 1 else 1.0 / SR
    return 2.0 * np.pi * np.cumsum(f) * dt


def sculk_tail(x: np.ndarray, decay: float = 0.42, shimmer_hz: float = 780.0, wet: float = 0.28) -> np.ndarray:
    """Layer 4: compact multi-tap Deep Dark cavern reverb + subtle crystalline sculk resonance."""
    n = len(x)
    t = t_axis(n / SR)
    tail = np.zeros(n, dtype=np.float64)
    taps_ms = [37, 73, 129, 197, 283, 391, 521]
    for idx, ms in enumerate(taps_ms):
        d = int(ms * SR / 1000.0)
        if d >= n:
            continue
        gain = (decay ** (idx * 0.65 + 0.4)) * (0.85 if idx % 2 == 0 else -0.68)
        tail[d:] += x[:-d] * gain
    tail = butter_filter(tail, "bandpass", (160.0, 5600.0), order=2)
    # Subtle crystalline sculk shimmer modulated by input envelope
    amp = np.abs(signal.hilbert(butter_filter(x, "lowpass", 1200.0, order=1)))
    amp = butter_filter(amp, "lowpass", 18.0, order=1)
    shimmer = (
        0.55 * np.sin(2.0 * np.pi * shimmer_hz * t)
        + 0.30 * np.sin(2.0 * np.pi * shimmer_hz * 1.498 * t + 0.7)
        + 0.15 * np.sin(2.0 * np.pi * shimmer_hz * 2.012 * t + 1.4)
    ) * amp * 0.18
    return x + wet * (tail + shimmer)


def master(x: np.ndarray, peak_db: float = -1.2, drive: float = 1.25) -> np.ndarray:
    # Remove DC offset
    x = x - np.mean(x)
    # Gentle saturation for punch without harsh clipping
    x = np.tanh(x * drive) / math.tanh(drive)
    # Smooth 4 ms fade-in and 18 ms fade-out to prevent edge clicks
    fi = min(len(x) // 8, int(0.004 * SR))
    fo = min(len(x) // 4, int(0.018 * SR))
    if fi > 1:
        x[:fi] *= np.linspace(0.0, 1.0, fi)
    if fo > 1:
        x[-fo:] *= np.linspace(1.0, 0.0, fo)
    peak = float(np.max(np.abs(x))) + 1e-9
    target = 10.0 ** (peak_db / 20.0)
    return (x * (target / peak)).astype(np.float32)


def crackle(t: np.ndarray, density: float = 42.0, decay_s: float = 0.004) -> np.ndarray:
    n = len(t)
    hits = RNG.random(n) < (density / SR)
    imp = hits.astype(np.float64) * RNG.uniform(0.3, 1.0, n)
    ker_n = max(8, int(decay_s * 5.0 * SR))
    kt = np.arange(ker_n) / SR
    ker = np.exp(-kt / decay_s) * np.sin(2.0 * np.pi * 2400.0 * kt)
    return signal.fftconvolve(imp, ker, mode="same")


# ------------------------------------------------------------------------------
# 24 Sound Recipes (4 families × 4-layer synthesis)
# ------------------------------------------------------------------------------

def sfx_pillar_charge() -> np.ndarray:
    t = t_axis(0.95)
    l1 = np.sin(chirp_phase(t, 42, 118)) * env_rise_fall(t, 0.85, 1.6) * 0.65
    l2 = np.sin(chirp_phase(t, 140, 620) + 1.8 * np.sin(2 * np.pi * 36 * t)) * env_rise_fall(t, 0.82, 2.0) * 0.42
    l3 = time_varying_bandpass(pink_noise(len(t)), 280, 2600, 0.35) * env_rise_fall(t, 0.86, 2.2) * 0.55
    l4 = crackle(t, 55, 0.004) * env_rise_fall(t, 0.80, 1.5) * 0.4
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.38, 690.0, 0.25))


def sfx_laser_charge() -> np.ndarray:
    t = t_axis(1.05)
    l1 = np.sin(chirp_phase(t, 55, 165)) * env_rise_fall(t, 0.88, 1.5) * 0.55
    fm = np.sin(chirp_phase(t, 260, 1380) + 2.4 * np.sin(2 * np.pi * 58 * t))
    l2 = fm * env_rise_fall(t, 0.86, 2.2) * 0.42
    l3 = np.sin(chirp_phase(t, 1200, 4200)) * env_rise_fall(t, 0.90, 3.0) * 0.22
    l3 += time_varying_bandpass(white_noise(len(t)), 900, 5200, 0.22) * env_rise_fall(t, 0.88, 2.5) * 0.30
    l4 = crackle(t, 80, 0.003) * env_rise_fall(t, 0.85, 2.0) * 0.35
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.40, 1180.0, 0.28))


def sfx_roar_inhale() -> np.ndarray:
    t = t_axis(1.10)
    l1 = np.sin(chirp_phase(t, 92, 46)) * env_rise_fall(t, 0.82, 1.4) * 0.6
    l2 = time_varying_bandpass(pink_noise(len(t)), 1400, 260, 0.38) * env_rise_fall(t, 0.86, 1.8) * 0.85
    l3 = time_varying_bandpass(white_noise(len(t)), 3200, 680, 0.28) * env_rise_fall(t, 0.82, 2.1) * 0.40
    l4 = np.sin(chirp_phase(t, 380, 185)) * np.sin(2 * np.pi * 17 * t) * env_rise_fall(t, 0.80, 1.7) * 0.22
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.44, 520.0, 0.32))


def sfx_dig_rumble() -> np.ndarray:
    t = t_axis(0.95)
    l1 = np.sin(chirp_phase(t, 68, 34)) * env_ad(t, 0.05, 1.3) * 0.80
    l2 = butter_filter(pink_noise(len(t)), "lowpass", 240, order=3) * env_ad(t, 0.04, 1.1) * 1.10
    gravel = butter_filter(crackle(t, 110, 0.009), "bandpass", (180, 1600), order=2)
    l3 = gravel * env_ad(t, 0.03, 1.4) * 0.85
    l4 = np.sin(2 * np.pi * 92 * t + 0.8 * np.sin(2 * np.pi * 23 * t)) * env_ad(t, 0.08, 1.8) * 0.22
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.35, 340.0, 0.22))


def sfx_claw_whiff() -> np.ndarray:
    t = t_axis(0.36)
    l1 = np.sin(chirp_phase(t, 175, 68)) * env_ad(t, 0.03, 2.1) * 0.32
    l2 = time_varying_bandpass(pink_noise(len(t)), 2600, 420, 0.42) * env_rise_fall(t, 0.35, 1.5) * 0.95
    l3 = time_varying_bandpass(white_noise(len(t)), 5400, 1100, 0.30) * env_rise_fall(t, 0.30, 1.8) * 0.50
    l4 = np.sin(chirp_phase(t, 1480, 560)) * env_rise_fall(t, 0.28, 2.2) * 0.14
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.28, 920.0, 0.18), drive=1.15)


def sfx_spin_slash() -> np.ndarray:
    t = t_axis(0.62)
    swirl = 0.65 + 0.35 * np.sin(2 * np.pi * 7.5 * t)
    l1 = np.sin(chirp_phase(t, 140, 52)) * env_rise_fall(t, 0.32, 1.5) * 0.42
    l2 = time_varying_bandpass(pink_noise(len(t)), 3400, 460, 0.45) * swirl * env_rise_fall(t, 0.36, 1.6) * 0.90
    l3 = np.sin(chirp_phase(t, 980, 340) + 1.2 * np.sin(2 * np.pi * 32 * t)) * env_rise_fall(t, 0.30, 2.0) * 0.25
    l4 = crackle(t, 65, 0.003) * env_rise_fall(t, 0.35, 1.8) * 0.32
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.34, 1040.0, 0.24))


def sfx_chain_whip() -> np.ndarray:
    t = t_axis(0.46)
    l1 = np.sin(chirp_phase(t, 130, 62)) * env_ad(t, 0.02, 2.2) * 0.28
    # Whip crack + rattle
    l2 = time_varying_bandpass(white_noise(len(t)), 1200, 5800, 0.32) * env_rise_fall(t, 0.62, 2.5) * 0.55
    metal = (
        np.sin(2 * np.pi * 1120 * t)
        + 0.7 * np.sin(2 * np.pi * 1790 * t)
        + 0.5 * np.sin(2 * np.pi * 2630 * t)
    ) * env_exp_decay(t, 0.003, 0.09)
    l3 = np.roll(metal, int(0.18 * SR)) * 0.22 + butter_filter(white_noise(len(t)), "highpass", 3200, 2) * env_exp_decay(np.maximum(0.0, t - 0.19), 0.002, 0.018) * 0.75
    l4 = crackle(t, 95, 0.0035) * env_ad(t, 0.03, 1.6) * 0.36
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.32, 1320.0, 0.22))


def sfx_dash_whoosh() -> np.ndarray:
    t = t_axis(0.50)
    l1 = np.sin(chirp_phase(t, 110, 42)) * env_rise_fall(t, 0.28, 1.4) * 0.62
    l2 = time_varying_bandpass(pink_noise(len(t)), 420, 2400, 0.48) * env_rise_fall(t, 0.35, 1.6) * 1.0
    l3 = time_varying_bandpass(white_noise(len(t)), 4200, 900, 0.32) * env_rise_fall(t, 0.30, 1.9) * 0.42
    l4 = np.sin(chirp_phase(t, 640, 290)) * env_rise_fall(t, 0.25, 2.0) * 0.16
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.32, 740.0, 0.22))


def sfx_leap_whoosh() -> np.ndarray:
    t = t_axis(0.65)
    l1 = np.sin(chirp_phase(t, 52, 145)) * env_rise_fall(t, 0.42, 1.5) * 0.58
    l2 = time_varying_bandpass(pink_noise(len(t)), 260, 2900, 0.42) * env_rise_fall(t, 0.45, 1.6) * 0.92
    l3 = time_varying_bandpass(white_noise(len(t)), 800, 5000, 0.30) * env_rise_fall(t, 0.48, 2.0) * 0.42
    l4 = crackle(t, 40, 0.004) * env_rise_fall(t, 0.42, 1.5) * 0.24
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.36, 860.0, 0.25))


def sfx_claw_hit() -> np.ndarray:
    t = t_axis(0.44)
    l1 = np.sin(chirp_phase(t, 138, 38)) * env_exp_decay(t, 0.003, 0.12) * 0.88
    l2 = butter_filter(white_noise(len(t)), "bandpass", (320, 2200), 2) * env_exp_decay(t, 0.002, 0.065) * 0.95
    l3 = butter_filter(white_noise(len(t)), "highpass", 2800, 2) * env_exp_decay(t, 0.001, 0.028) * 0.65
    l4 = np.sin(chirp_phase(t, 1180, 410)) * env_exp_decay(t, 0.004, 0.11) * 0.26
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.32, 920.0, 0.22), drive=1.55)


def sfx_heavy_slam() -> np.ndarray:
    t = t_axis(0.92)
    l1 = np.sin(chirp_phase(t, 115, 29)) * env_exp_decay(t, 0.004, 0.34) * 1.05
    l2 = butter_filter(pink_noise(len(t)), "lowpass", 420, 3) * env_exp_decay(t, 0.003, 0.22) * 1.15
    rock = butter_filter(crackle(t, 130, 0.008), "bandpass", (220, 2600), 2) * env_exp_decay(t, 0.004, 0.18)
    l3 = rock * 0.90 + butter_filter(white_noise(len(t)), "bandpass", (900, 4500), 2) * env_exp_decay(t, 0.002, 0.045) * 0.72
    l4 = np.sin(2 * np.pi * 62 * t) * env_exp_decay(t, 0.015, 0.42) * 0.35
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.45, 420.0, 0.30), drive=1.7)


def sfx_bite_crunch() -> np.ndarray:
    t = t_axis(0.50)
    l1 = np.sin(chirp_phase(t, 155, 42)) * env_exp_decay(t, 0.002, 0.11) * 0.85
    # Two micro-snap impulses for jaw clack + flesh crunch
    snap1 = butter_filter(white_noise(len(t)), "bandpass", (600, 3400), 2) * env_exp_decay(t, 0.001, 0.022)
    snap2 = butter_filter(white_noise(len(t)), "bandpass", (900, 4600), 2) * env_exp_decay(np.maximum(0.0, t - 0.032), 0.001, 0.028)
    l2 = (snap1 * 0.95 + snap2 * 0.80)
    l3 = butter_filter(crackle(t, 220, 0.005), "bandpass", (400, 3600), 2) * env_exp_decay(t, 0.002, 0.09) * 0.85
    l4 = np.sin(chirp_phase(t, 440, 130) + 1.5 * np.sin(2 * np.pi * 45 * t)) * env_exp_decay(t, 0.004, 0.13) * 0.25
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.30, 620.0, 0.20), drive=1.6)


def sfx_chain_impact() -> np.ndarray:
    t = t_axis(0.72)
    l1 = np.sin(chirp_phase(t, 125, 36)) * env_exp_decay(t, 0.003, 0.20) * 0.85
    # Inharmonic metallic clang partials
    clang = (
        0.55 * np.sin(2 * np.pi * 412 * t)
        + 0.42 * np.sin(2 * np.pi * 689 * t)
        + 0.32 * np.sin(2 * np.pi * 1193 * t)
        + 0.22 * np.sin(2 * np.pi * 1877 * t)
    ) * env_exp_decay(t, 0.002, 0.24)
    l2 = clang * 0.65
    l3 = butter_filter(white_noise(len(t)), "bandpass", (1200, 5600), 2) * env_exp_decay(t, 0.001, 0.05) * 0.70
    l4 = crackle(t, 120, 0.004) * env_exp_decay(t, 0.003, 0.22) * 0.42
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.42, 1240.0, 0.28), drive=1.55)


def sfx_spike_erupt() -> np.ndarray:
    t = t_axis(0.85)
    l1 = np.sin(chirp_phase(t, 98, 32)) * env_exp_decay(t, 0.004, 0.28) * 0.92
    l2 = butter_filter(pink_noise(len(t)), "bandpass", (140, 1200), 2) * env_exp_decay(t, 0.005, 0.25) * 1.1
    stone = butter_filter(crackle(t, 190, 0.007), "bandpass", (320, 3200), 2) * env_exp_decay(t, 0.004, 0.22)
    l3 = stone * 1.05
    l4 = np.sin(chirp_phase(t, 760, 320)) * env_exp_decay(t, 0.006, 0.26) * 0.22
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.42, 620.0, 0.26), drive=1.6)


def sfx_crystal_erupt() -> np.ndarray:
    t = t_axis(1.15)
    l1 = np.sin(chirp_phase(t, 112, 31)) * env_exp_decay(t, 0.004, 0.36) * 0.95
    # Shimmering harmonic glass/crystal cluster
    freqs = [784.0, 1046.5, 1318.5, 1568.0, 2093.0, 2637.0]
    chime = np.zeros_like(t)
    for i, f in enumerate(freqs):
        delay = int(i * 0.018 * SR)
        env = env_exp_decay(np.maximum(0.0, t - delay / SR), 0.002, 0.48 - i * 0.04)
        chime += (0.30 / (1.0 + i * 0.22)) * np.sin(2 * np.pi * f * t + i * 0.8) * env
    l2 = chime
    l3 = butter_filter(crackle(t, 240, 0.004), "highpass", 1800, 2) * env_exp_decay(t, 0.002, 0.24) * 0.82
    l4 = butter_filter(pink_noise(len(t)), "bandpass", (200, 1800), 2) * env_exp_decay(t, 0.008, 0.30) * 0.65
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.50, 1568.0, 0.34), drive=1.45)


def sfx_table_flip_impact() -> np.ndarray:
    t = t_axis(1.10)
    l1 = np.sin(chirp_phase(t, 92, 26)) * env_exp_decay(t, 0.005, 0.42) * 1.15
    l2 = butter_filter(pink_noise(len(t)), "lowpass", 520, 3) * env_exp_decay(t, 0.004, 0.30) * 1.25
    boulders = butter_filter(crackle(t, 160, 0.012), "bandpass", (120, 2400), 2) * env_exp_decay(t, 0.008, 0.34)
    l3 = boulders * 1.15 + butter_filter(white_noise(len(t)), "bandpass", (800, 3800), 2) * env_exp_decay(t, 0.003, 0.06) * 0.65
    l4 = np.sin(chirp_phase(t, 520, 180)) * env_exp_decay(t, 0.01, 0.38) * 0.22
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.48, 480.0, 0.32), drive=1.75)


def sfx_echo_beam_hit() -> np.ndarray:
    t = t_axis(0.95)
    l1 = np.sin(chirp_phase(t, 165, 34)) * env_exp_decay(t, 0.004, 0.34) * 1.0
    # Iconic sonic boom harmonic pulse
    boom = (
        np.sin(chirp_phase(t, 320, 96) + 2.2 * np.sin(2 * np.pi * 44 * t))
        + 0.45 * np.sin(chirp_phase(t, 880, 220))
    ) * env_exp_decay(t, 0.003, 0.28)
    l2 = boom * 0.58
    l3 = time_varying_bandpass(white_noise(len(t)), 4600, 480, 0.35) * env_exp_decay(t, 0.002, 0.22) * 0.78
    l4 = crackle(t, 95, 0.004) * env_exp_decay(t, 0.004, 0.30) * 0.42
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.52, 980.0, 0.36), drive=1.55)


def sfx_spawn_roar() -> np.ndarray:
    t = t_axis(1.75)
    l1 = np.sin(chirp_phase(t, 88, 34)) * env_rise_fall(t, 0.22, 1.5) * 0.95
    # Deep formant FM monster bellow
    mod = 2.6 * np.sin(2 * np.pi * 31 * t) + 1.1 * np.sin(2 * np.pi * 13 * t)
    growl = np.sin(chirp_phase(t, 142, 74) + mod) + 0.5 * np.sin(chirp_phase(t, 284, 148) + 0.7 * mod)
    l2 = butter_filter(growl, "bandpass", (110, 980), 2) * env_rise_fall(t, 0.24, 1.4) * 0.78
    l3 = time_varying_bandpass(pink_noise(len(t)), 1400, 380, 0.42) * env_rise_fall(t, 0.26, 1.6) * 0.85
    l4 = np.sin(chirp_phase(t, 540, 220)) * env_rise_fall(t, 0.28, 1.9) * 0.22 + crackle(t, 45, 0.005) * env_rise_fall(t, 0.25, 1.6) * 0.30
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.54, 540.0, 0.38), drive=1.6)


def sfx_roar_of_the_deep() -> np.ndarray:
    t = t_axis(1.90)
    l1 = np.sin(chirp_phase(t, 128, 28)) * env_rise_fall(t, 0.14, 1.3) * 1.10
    mod = 3.2 * np.sin(2 * np.pi * 42 * t) + 1.6 * np.sin(2 * np.pi * 19 * t)
    l2 = butter_filter(np.sin(chirp_phase(t, 210, 68) + mod), "bandpass", (100, 1800), 2) * env_rise_fall(t, 0.18, 1.4) * 0.82
    l3 = time_varying_bandpass(white_noise(len(t)), 3600, 420, 0.38) * env_rise_fall(t, 0.16, 1.8) * 0.80
    chord = (
        np.sin(2 * np.pi * 220 * t)
        + 0.7 * np.sin(2 * np.pi * 261.6 * t)
        + 0.6 * np.sin(2 * np.pi * 329.6 * t)
    ) * env_rise_fall(t, 0.20, 2.0) * 0.18
    l4 = chord + crackle(t, 110, 0.004) * env_rise_fall(t, 0.18, 1.5) * 0.38
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.58, 784.0, 0.42), drive=1.65)


def sfx_phase2_transform() -> np.ndarray:
    t = t_axis(1.80)
    l1 = np.sin(chirp_phase(t, 42, 130)) * (t < 0.7) * env_rise_fall(t, 0.38, 1.5) * 0.75
    l1 += np.sin(chirp_phase(t, 130, 30)) * env_exp_decay(np.maximum(0.0, t - 0.68), 0.006, 0.45) * 1.05
    # Bursting voxel chains + cyan halo chord
    chains = (
        0.5 * np.sin(2 * np.pi * 518 * t)
        + 0.4 * np.sin(2 * np.pi * 876 * t)
        + 0.3 * np.sin(2 * np.pi * 1412 * t)
    ) * env_exp_decay(np.maximum(0.0, t - 0.68), 0.003, 0.38)
    l2 = chains * 0.68 + time_varying_bandpass(pink_noise(len(t)), 240, 3800, 0.4) * env_rise_fall(t, 0.40, 2.0) * 0.65
    l3 = butter_filter(white_noise(len(t)), "highpass", 1500, 2) * env_exp_decay(np.maximum(0.0, t - 0.68), 0.002, 0.12) * 0.75
    l4 = crackle(t, 130, 0.004) * env_rise_fall(t, 0.42, 1.6) * 0.45
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.56, 1175.0, 0.40), drive=1.55)


def sfx_stagger_break() -> np.ndarray:
    t = t_axis(0.88)
    l1 = np.sin(chirp_phase(t, 160, 38)) * env_exp_decay(t, 0.003, 0.28) * 0.90
    # Hollow posture-break bell + crack
    bell = (
        0.6 * np.sin(2 * np.pi * 293.7 * t)
        + 0.45 * np.sin(2 * np.pi * 415.3 * t)
        + 0.3 * np.sin(2 * np.pi * 622.3 * t)
    ) * env_exp_decay(t, 0.002, 0.38)
    l2 = bell * 0.65
    l3 = butter_filter(white_noise(len(t)), "bandpass", (800, 4800), 2) * env_exp_decay(t, 0.001, 0.045) * 0.85
    l4 = np.sin(chirp_phase(t, 920, 210)) * env_exp_decay(t, 0.004, 0.34) * 0.24
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.48, 830.0, 0.34), drive=1.5)


def sfx_overload_surge() -> np.ndarray:
    t = t_axis(1.55)
    l1 = np.sin(chirp_phase(t, 48, 175)) * env_rise_fall(t, 0.62, 1.8) * 0.92
    # Crimson unstable distorted alarm-growl
    mod = 4.2 * np.sin(2 * np.pi * 64 * t) + 2.0 * np.sin(2 * np.pi * 11 * t)
    l2 = np.sin(chirp_phase(t, 180, 740) + mod) * env_rise_fall(t, 0.62, 1.7) * 0.62
    l3 = time_varying_bandpass(white_noise(len(t)), 500, 4600, 0.35) * env_rise_fall(t, 0.64, 2.1) * 0.72
    l4 = crackle(t, 190, 0.0035) * env_rise_fall(t, 0.65, 1.6) * 0.55
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.50, 990.0, 0.32), drive=1.95)


def sfx_death_overload() -> np.ndarray:
    t = t_axis(2.20)
    l1 = np.sin(chirp_phase(t, 52, 220)) * env_rise_fall(t, 0.78, 1.6) * 0.85
    l1 += np.sin(chirp_phase(t, 220, 28)) * env_exp_decay(np.maximum(0.0, t - 1.65), 0.004, 0.35) * 1.15
    # Rising dimensional cage tension
    mod = 3.5 * np.sin(2 * np.pi * (18 + 62 * (t / 2.20)) * t)
    l2 = np.sin(chirp_phase(t, 150, 960) + mod) * env_rise_fall(t, 0.76, 1.9) * 0.58
    l3 = time_varying_bandpass(pink_noise(len(t)), 280, 5200, 0.34) * env_rise_fall(t, 0.78, 2.0) * 0.82
    l4 = crackle(t, 160, 0.004) * env_rise_fall(t, 0.75, 1.4) * 0.50
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.56, 1320.0, 0.36), drive=1.8)


def sfx_rift_shatter() -> np.ndarray:
    t = t_axis(1.65)
    l1 = np.sin(chirp_phase(t, 140, 24)) * env_exp_decay(t, 0.003, 0.52) * 1.05
    # Shattering dimensional glass partials with staggered scatter
    shards = [932, 1175, 1480, 1760, 2217, 2794, 3322, 4186]
    glass = np.zeros_like(t)
    for i, f in enumerate(shards):
        d_s = 0.014 * i + float(RNG.uniform(0.0, 0.035))
        env = env_exp_decay(np.maximum(0.0, t - d_s), 0.001, 0.42 + (i % 3) * 0.14)
        glass += (0.28 / (1.0 + i * 0.14)) * np.sin(2 * np.pi * f * t + i * 1.1) * env
    l2 = glass
    l3 = butter_filter(white_noise(len(t)), "highpass", 2200, 2) * env_exp_decay(t, 0.002, 0.22) * 0.90
    l4 = butter_filter(crackle(t, 280, 0.003), "highpass", 1600, 2) * env_exp_decay(t, 0.004, 0.45) * 0.70
    return master(sculk_tail(l1 + l2 + l3 + l4, 0.62, 1760.0, 0.44), drive=1.5)


RECIPES: list[tuple[str, str, Callable[[], np.ndarray], str]] = [
    # telegraph (4)
    ("telegraph", "pillar_charge", sfx_pillar_charge, "Sculk Terror: Telegraph Pillar Charge"),
    ("telegraph", "laser_charge", sfx_laser_charge, "Sculk Terror: Laser Charge"),
    ("telegraph", "roar_inhale", sfx_roar_inhale, "Sculk Terror: Roar Inhale"),
    ("telegraph", "dig_rumble", sfx_dig_rumble, "Sculk Terror: Burrow Rumble"),
    # whiff (5)
    ("whiff", "claw_whiff", sfx_claw_whiff, "Sculk Terror: Claw Swing"),
    ("whiff", "spin_slash", sfx_spin_slash, "Sculk Terror: Spin Slash"),
    ("whiff", "chain_whip", sfx_chain_whip, "Sculk Terror: Chain Whip"),
    ("whiff", "dash_whoosh", sfx_dash_whoosh, "Sculk Terror: Dash Whoosh"),
    ("whiff", "leap_whoosh", sfx_leap_whoosh, "Sculk Terror: Leap Whoosh"),
    # hit (8)
    ("hit", "claw_hit", sfx_claw_hit, "Sculk Terror: Claw Impact"),
    ("hit", "heavy_slam", sfx_heavy_slam, "Sculk Terror: Heavy Slam"),
    ("hit", "bite_crunch", sfx_bite_crunch, "Sculk Terror: Bite Crunch"),
    ("hit", "chain_impact", sfx_chain_impact, "Sculk Terror: Chain Impact"),
    ("hit", "spike_erupt", sfx_spike_erupt, "Sculk Terror: Spikes Erupt"),
    ("hit", "crystal_erupt", sfx_crystal_erupt, "Sculk Terror: Crystal Forest Erupt"),
    ("hit", "table_flip_impact", sfx_table_flip_impact, "Sculk Terror: Rock Upheaval"),
    ("hit", "echo_beam_hit", sfx_echo_beam_hit, "Sculk Terror: Echo Beam Impact"),
    # boss_state (7)
    ("boss_state", "spawn_roar", sfx_spawn_roar, "Sculk Terror: Emergence Roar"),
    ("boss_state", "roar_of_the_deep", sfx_roar_of_the_deep, "Sculk Terror: Roar of the Deep"),
    ("boss_state", "phase2_transform", sfx_phase2_transform, "Sculk Terror: Chains Unleash"),
    ("boss_state", "stagger_break", sfx_stagger_break, "Sculk Terror: Posture Broken"),
    ("boss_state", "overload_surge", sfx_overload_surge, "Sculk Terror: Overload Enrage"),
    ("boss_state", "death_overload", sfx_death_overload, "Sculk Terror: Collapse Overload"),
    ("boss_state", "rift_shatter", sfx_rift_shatter, "Sculk Terror: Dimensional Rift Shatters"),
]


def main() -> None:
    SOUNDS_DIR.mkdir(parents=True, exist_ok=True)
    sounds_json: dict[str, dict] = {}

    for category, name, fn, subtitle in RECIPES:
        out_dir = SOUNDS_DIR / category
        out_dir.mkdir(parents=True, exist_ok=True)
        out_path = out_dir / f"{name}.ogg"
        pcm = fn()
        sf.write(str(out_path), pcm, SR, format="OGG", subtype="VORBIS")
        event_key = f"{category}.{name}"
        sounds_json[event_key] = {
            "subtitle": subtitle,
            "sounds": [
                {
                    "name": f"sculk_terror:{category}/{name}",
                    "stream": False,
                    "volume": 1.0,
                    "pitch": 1.0,
                }
            ],
        }
        print(f"[OK] {event_key:32s} -> {out_path.relative_to(RP_DIR)} ({len(pcm)/SR:.2f}s)")

    sounds_json_path = RP_DIR / "assets" / "sculk_terror" / "sounds.json"
    sounds_json_path.write_text(json.dumps(sounds_json, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    pack_mcmeta = {
        "pack": {
            "pack_format": 46,
            "supported_formats": {"min_inclusive": 46, "max_inclusive": 75},
            "description": "The Sculk Terror — Boss Only Audio Pack (MythicMobs Free + MythicExpansion + BetterModel)",
        }
    }
    (RP_DIR / "pack.mcmeta").write_text(json.dumps(pack_mcmeta, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"\nGenerated {len(RECIPES)} Vorbis .ogg files, sounds.json, and pack.mcmeta in {RP_DIR}")


if __name__ == "__main__":
    main()
