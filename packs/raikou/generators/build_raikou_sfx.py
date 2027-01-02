#!/usr/bin/env python3
"""build_raikou_sfx.py — Original 4-layer procedural .ogg Vorbis SFX synthesizer for RAIKOU.

Synthesizes 14 distinct Minecraft-ready .ogg Vorbis sounds (44.1 kHz mono, normalized
with smooth fade-in/out, zero clipping) into:
  packs/raikou/resourcepack/assets/raikou/sounds/skills/*.ogg
  packs/raikou/resourcepack/assets/raikou/sounds.json
"""
import json
import shutil
import subprocess
import tempfile
from pathlib import Path

import numpy as np
from scipy.signal import butter, sosfilt

try:
    import soundfile as sf
except ImportError:
    sf = None

SR = 44100
PACK_DIR = Path(__file__).resolve().parents[1]
SOUNDS_DIR = PACK_DIR / "resourcepack" / "assets" / "raikou" / "sounds" / "skills"
SOUNDS_JSON = PACK_DIR / "resourcepack" / "assets" / "raikou" / "sounds.json"


def _t(dur):
    return np.linspace(0.0, dur, int(SR * dur), endpoint=False, dtype=np.float64)


def _bp(x, lo, hi, order=4):
    lo = max(20.0, min(lo, SR * 0.45))
    hi = max(lo + 20.0, min(hi, SR * 0.48))
    return sosfilt(butter(order, [lo, hi], btype="bandpass", fs=SR, output="sos"), x)


def _lp(x, cutoff, order=4):
    cutoff = max(20.0, min(cutoff, SR * 0.48))
    return sosfilt(butter(order, cutoff, btype="lowpass", fs=SR, output="sos"), x)


def _hp(x, cutoff, order=4):
    cutoff = max(20.0, min(cutoff, SR * 0.48))
    return sosfilt(butter(order, cutoff, btype="highpass", fs=SR, output="sos"), x)


def _sweep(t, f0, f1, exp=False):
    dur = t[-1] + 1.0 / SR
    if exp and f0 > 0 and f1 > 0:
        phase = 2.0 * np.pi * f0 * dur / np.log(f1 / f0) * ((f1 / f0) ** (t / dur) - 1.0)
    else:
        freqs = np.linspace(f0, f1, len(t))
        phase = 2.0 * np.pi * np.cumsum(freqs) / SR
    return np.sin(phase)


def _norm_fade(x, peak=0.88, fade_in=0.004, fade_out=0.02):
    x = np.asarray(x, dtype=np.float64)
    n_in = min(len(x) // 4, max(1, int(SR * fade_in)))
    n_out = min(len(x) // 2, max(1, int(SR * fade_out)))
    x[:n_in] *= np.linspace(0.0, 1.0, n_in)
    x[-n_out:] *= np.linspace(1.0, 0.0, n_out)
    m = np.max(np.abs(x))
    if m > 1e-6:
        x = x * (peak / m)
    return np.clip(x, -0.98, 0.98)


def _crackle(rng, n, density=0.004, decay=0.008):
    imp = (rng.random(n) < density).astype(np.float64) * rng.uniform(-1.0, 1.0, n)
    ker_len = max(8, int(SR * decay))
    ker = np.exp(-np.linspace(0, 5, ker_len))
    return np.convolve(imp, ker, mode="same")


def _write_ogg(path, samples):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    if sf is not None:
        sf.write(str(path), samples.astype(np.float32), SR, format="OGG", subtype="VORBIS")
        return
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tf:
        wav_path = Path(tf.name)
    try:
        import wave
        pcm = np.int16(np.clip(samples, -1.0, 1.0) * 32767)
        with wave.open(str(wav_path), "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(SR)
            wf.writeframes(pcm.tobytes())
        if shutil.which("oggenc"):
            subprocess.run(["oggenc", "-Q", "-q", "5", "-o", str(path), str(wav_path)], check=True)
        else:
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(wav_path), "-c:a", "libvorbis", "-q:a", "5", str(path)], check=True)
    finally:
        wav_path.unlink(missing_ok=True)


def synthesize_all():
    rng = np.random.default_rng(42)
    sounds = {}

    # 1. slash.whoosh — crisp high metallic blade air slice (no impact punch!)
    t = _t(0.32)
    noise = rng.standard_normal(len(t))
    env = np.sin(np.pi * (t / 0.32) ** 0.7) ** 1.4
    whoosh = _bp(noise, 1400, 6800) * env + 0.30 * _sweep(t, 3200, 950, exp=True) * np.exp(-t * 14)
    sounds["slash_whoosh"] = _norm_fade(whoosh, peak=0.80)

    # 2. slash.hit — distinct metallic crack + electric snap + short sub thump
    t = _t(0.40)
    sub = _sweep(t, 130, 42, exp=True) * np.exp(-t * 11)
    crack = _hp(rng.standard_normal(len(t)), 2200) * np.exp(-t * 28)
    spark = _bp(_crackle(rng, len(t), 0.012, 0.004), 1800, 8500) * np.exp(-t * 9)
    ring = np.sin(2 * np.pi * 1980 * t) * np.exp(-t * 14) * 0.22
    sounds["slash_hit"] = _norm_fade(sub * 0.9 + crack * 0.75 + spark * 0.55 + ring)

    # 3. galaxy_dash.launch — sleek forward warp whoosh + rising harmonic ping
    t = _t(0.45)
    air = _bp(rng.standard_normal(len(t)), 600, 5200) * np.exp(-((t - 0.14) / 0.12) ** 2)
    warp = _sweep(t, 240, 1450, exp=True) * np.exp(-t * 6.5) * 0.45
    sub = _sweep(t, 95, 48, exp=True) * np.exp(-t * 9) * 0.5
    sounds["galaxy_dash_launch"] = _norm_fade(air + warp + sub)

    # 4. galaxy_dash.hit — sharp rift burst + star chime
    t = _t(0.45)
    sub = _sweep(t, 150, 38, exp=True) * np.exp(-t * 10)
    burst = _bp(rng.standard_normal(len(t)), 1500, 7200) * np.exp(-t * 20)
    chime = (np.sin(2 * np.pi * 1320 * t) + 0.5 * np.sin(2 * np.pi * 1980 * t)) * np.exp(-t * 8) * 0.25
    sounds["galaxy_dash_hit"] = _norm_fade(sub + burst * 0.7 + chime)

    # 5. voltaic.charge — 1.8kHz–3.2kHz rising electric sweep + orbital hum + crackle
    t = _t(1.40)
    env = np.clip(t / 1.15, 0.0, 1.0) ** 1.2 * np.exp(-np.maximum(0, t - 1.25) * 20)
    sweep_hi = _sweep(t, 1800, 3200, exp=True) * 0.35 + _sweep(t, 420, 1180, exp=True) * 0.30
    hum = np.sin(2 * np.pi * 120 * t) * 0.25 * (0.6 + 0.4 * np.sin(2 * np.pi * 9 * t))
    zap = _bp(_crackle(rng, len(t), 0.008, 0.006), 1600, 9000) * (0.3 + 0.7 * (t / 1.4))
    sounds["voltaic_charge"] = _norm_fade((sweep_hi + hum + zap) * env, peak=0.82)

    # 6. voltaic.cleave — massive thunder snap + sub-bass drop + sizzling tail
    t = _t(0.85)
    sub = _sweep(t, 140, 34, exp=True) * np.exp(-t * 6.0)
    snap = _hp(rng.standard_normal(len(t)), 1800) * np.exp(-t * 24)
    rumble = _lp(rng.standard_normal(len(t)), 280) * np.exp(-t * 3.8) * 0.85
    sizzle = _bp(_crackle(rng, len(t), 0.015, 0.005), 2000, 9500) * np.exp(-t * 5.2) * 0.5
    sounds["voltaic_cleave"] = _norm_fade(sub + snap * 0.8 + rumble + sizzle)

    # 7. abyssal.open — deep 60-110Hz void sub-bass pull + reversed cosmic swell
    t = _t(0.95)
    pull = np.sin(2 * np.pi * np.linspace(110, 58, len(t)) * t) * np.sin(np.pi * (t / 0.95) ** 0.8)
    rumble = _bp(rng.standard_normal(len(t)), 45, 220) * (t / 0.95) ** 0.9 * np.exp(-np.maximum(0, t - 0.75) * 8)
    shimmer = np.sin(2 * np.pi * 880 * t) * (t / 0.95) ** 2 * 0.14
    sounds["abyssal_open"] = _norm_fade(pull * 0.85 + rumble * 0.9 + shimmer)

    # 8. abyssal.erupt — obsidian/crystal spike impale + low boom
    t = _t(0.75)
    sub = _sweep(t, 125, 36, exp=True) * np.exp(-t * 7.5)
    cryst = (np.sin(2 * np.pi * 2460 * t) * np.exp(-t * 16) +
             np.sin(2 * np.pi * 3290 * t) * np.exp(-t * 20) * 0.7 +
             np.sin(2 * np.pi * 1640 * t) * np.exp(-t * 12) * 0.5)
    tear = _bp(rng.standard_normal(len(t)), 800, 4800) * np.exp(-t * 11)
    sounds["abyssal_erupt"] = _norm_fade(sub * 1.0 + cryst * 0.4 + tear * 0.65)

    # 9. stance.alter — Mitsudomoe harmonic chime + cosmic resonance chord
    t = _t(1.10)
    freqs = (440.0, 659.25, 880.0, 1318.5, 1760.0)
    chime = sum(np.sin(2 * np.pi * f * t) * np.exp(-t * (2.6 + i * 0.5)) / (i + 1)
                for i, f in enumerate(freqs))
    swell = _bp(rng.standard_normal(len(t)), 500, 2600) * np.exp(-((t - 0.22) / 0.18) ** 2) * 0.25
    sub = np.sin(2 * np.pi * 110 * t) * np.exp(-t * 3.8) * 0.35
    sounds["stance_alter"] = _norm_fade(chime + swell + sub, peak=0.82)

    # 10. galaxy_slash.fire — hilt X-focus snap + long dimensional tear
    t = _t(0.95)
    snap = np.sin(2 * np.pi * 2640 * t) * np.exp(-t * 32) * 0.5
    tear = _bp(rng.standard_normal(len(t)), 1200, 7600) * np.exp(-t * 4.5) * 0.75
    beam = (_sweep(t, 680, 180, exp=True) + 0.5 * _sweep(t, 1360, 360, exp=True)) * np.exp(-t * 3.5) * 0.45
    sub = _sweep(t, 120, 35, exp=True) * np.exp(-t * 5.0) * 0.85
    sounds["galaxy_slash_fire"] = _norm_fade(snap + tear + beam + sub)

    # 11. raijin_down.rift — sharp sky-to-earth tearing whistle + crackling fissure
    t = _t(1.05)
    whistle = _sweep(t, 1900, 420, exp=True) * np.exp(-t * 2.8) * 0.38
    crack = _bp(_crackle(rng, len(t), 0.011, 0.008), 1100, 6800) * np.exp(-t * 2.4)
    low = _lp(rng.standard_normal(len(t)), 240) * np.sin(np.pi * t / 1.05) * 0.65
    sounds["raijin_down_rift"] = _norm_fade(whistle + crack * 0.8 + low)

    # 12. raijin_down.impact — divine pillar thunder boom + electric tail
    t = _t(1.30)
    sub = _sweep(t, 135, 30, exp=True) * np.exp(-t * 3.4)
    boom = _lp(rng.standard_normal(len(t)), 340) * np.exp(-t * 2.7)
    crack = _hp(rng.standard_normal(len(t)), 1600) * np.exp(-t * 18) * 0.9
    tail = _bp(_crackle(rng, len(t), 0.010, 0.009), 1400, 8200) * np.exp(-t * 3.0) * 0.45
    sounds["raijin_down_impact"] = _norm_fade(sub * 1.1 + boom * 0.85 + crack + tail)

    # 13. raijin_ult.open — colossal sky eye rift tear (massive sub drop + harmonic choir tone)
    t = _t(1.60)
    sub = _sweep(t, 92, 28, exp=True) * np.sin(np.pi * np.clip(t / 1.60, 0, 1) ** 0.5)
    choir = (np.sin(2 * np.pi * 220 * t) + 0.6 * np.sin(2 * np.pi * 330 * t) + 0.35 * np.sin(2 * np.pi * 440 * t)) * \
            np.sin(np.pi * t / 1.60) * 0.25
    tear = _bp(rng.standard_normal(len(t)), 400, 4200) * np.exp(-((t - 0.55) / 0.35) ** 2) * 0.6
    sounds["raijin_ult_open"] = _norm_fade(sub + choir + tear)

    # 14. raijin_ult.cleave — god-arm slam + roaring thunder + crystal shatter tail
    t = _t(1.85)
    sub = _sweep(t, 155, 26, exp=True) * np.exp(-t * 2.5)
    boom = _lp(rng.standard_normal(len(t)), 360) * np.exp(-t * 2.0) * 0.95
    crack = _hp(rng.standard_normal(len(t)), 1500) * np.exp(-t * 16) * 1.0
    shatter = np.zeros_like(t)
    for k in range(7):
        delay_s = 0.08 + k * 0.11
        idx = int(delay_s * SR)
        if idx < len(t):
            dt = np.linspace(0, (len(t) - idx) / SR, len(t) - idx, endpoint=False)
            freq = 1600 + k * 340
            shatter[idx:] += np.sin(2 * np.pi * freq * dt) * np.exp(-dt * 12) * 0.18
    zap = _bp(_crackle(rng, len(t), 0.012, 0.008), 1800, 9200) * np.exp(-t * 2.8) * 0.45
    sounds["raijin_ult_cleave"] = _norm_fade(sub * 1.15 + boom + crack + shatter + zap)

    # Save all OGG files and build sounds.json
    SOUNDS_DIR.mkdir(parents=True, exist_ok=True)
    registry = {}
    for fname, samples in sounds.items():
        ogg_path = SOUNDS_DIR / f"{fname}.ogg"
        _write_ogg(ogg_path, samples)
        hdr = ogg_path.read_bytes()[:4]
        assert hdr == b"OggS", f"{ogg_path} invalid Ogg header: {hdr!r}"
        event_key = "skill." + fname.replace("_", ".", 1)
        # Keep exact requested event keys
        event_map = {
            "slash_whoosh": "skill.slash.whoosh",
            "slash_hit": "skill.slash.hit",
            "galaxy_dash_launch": "skill.galaxy_dash.launch",
            "galaxy_dash_hit": "skill.galaxy_dash.hit",
            "voltaic_charge": "skill.voltaic.charge",
            "voltaic_cleave": "skill.voltaic.cleave",
            "abyssal_open": "skill.abyssal.open",
            "abyssal_erupt": "skill.abyssal.erupt",
            "stance_alter": "skill.stance.alter",
            "galaxy_slash_fire": "skill.galaxy_slash.fire",
            "raijin_down_rift": "skill.raijin_down.rift",
            "raijin_down_impact": "skill.raijin_down.impact",
            "raijin_ult_open": "skill.raijin_ult.open",
            "raijin_ult_cleave": "skill.raijin_ult.cleave",
        }
        ek = event_map[fname]
        registry[ek] = {
            "category": "player",
            "sounds": [{"name": f"raikou:skills/{fname}", "stream": False}],
        }
        print(f"Synthesized {ogg_path.name} ({ogg_path.stat().st_size} bytes, {len(samples)/SR:.2f}s) -> raikou:{ek}")

    SOUNDS_JSON.write_text(json.dumps(registry, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {SOUNDS_JSON} ({len(registry)} events)")


if __name__ == "__main__":
    synthesize_all()
