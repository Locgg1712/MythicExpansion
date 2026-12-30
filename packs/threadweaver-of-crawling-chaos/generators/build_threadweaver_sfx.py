#!/usr/bin/env python3
"""build_threadweaver_sfx.py — Signature Ogg Vorbis SFX Generator for Threadweaver.

Synthesizes 3 acoustic signature events matched to RESEARCH.md video analysis and
merges them cleanly into resourcepack/assets/threadweaver/sounds.json:
  1. threadweaver:skill.elixir.glass_shatter     (~3800 Hz crystal flask shatter + bubble chime)
  2. threadweaver:skill.crucible.combo_detonate  (~2680 Hz cauldron resonance + volcanic sub-drop)
  3. threadweaver:skill.outer_god.cataclysm_slam (115 -> 32 Hz sub-bass clap slam + eldritch choir tail)
"""
import json
import math
import subprocess
import sys
from pathlib import Path

import numpy as np

SR = 44100
PACK_DIR = Path(__file__).resolve().parents[1]
RP_DIR = PACK_DIR / "resourcepack"
SOUNDS_DIR = RP_DIR / "assets" / "threadweaver" / "sounds" / "skills"
SOUNDS_JSON = RP_DIR / "assets" / "threadweaver" / "sounds.json"
STUDIO_DIR = Path(__file__).resolve().parents[3] / "tools" / "mc3d"
STUDIO = STUDIO_DIR / "bbmodel_studio.py"
sys.path.insert(0, str(STUDIO_DIR / "scripts"))
import sfx_synth  # noqa: E402


def _normalize(sig: np.ndarray, peak: float = 0.90) -> np.ndarray:
    m = float(np.max(np.abs(sig))) if sig.size else 0.0
    if m < 1e-9:
        return sig
    return (sig / m) * peak


def _bandpass_fft(noise: np.ndarray, low_hz: float, high_hz: float) -> np.ndarray:
    n = len(noise)
    spec = np.fft.rfft(noise)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    filt = np.zeros_like(freqs)
    band = (freqs >= low_hz) & (freqs <= high_hz)
    filt[band] = 1.0
    return np.fft.irfft(spec * filt, n=n)


def _write_ogg(path: Path, sig: np.ndarray) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    base_no_ext = path.with_suffix("")
    out_path, fmt = sfx_synth._save_audio(base_no_ext, np.clip(sig, -1.0, 1.0))
    if fmt != "ogg" or out_path.read_bytes()[:4] != b"OggS":
        raise RuntimeError(f"Expected Ogg Vorbis output for {path}, got {out_path} (fmt={fmt})")


def gen_glass_shatter(duration: float = 0.72, seed: int = 101) -> np.ndarray:
    """Bright ~3800 Hz crystal flask shatter + fizzy alchemy bubble shimmer."""
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    t = np.linspace(0.0, duration, n, endpoint=False)

    # Sharp glass crack transient focused near 3200-5200 Hz (matches RESEARCH.md 3835 Hz peak)
    crack = _bandpass_fft(rng.standard_normal(n), 2800.0, 8800.0) * np.exp(-t * 28.0)
    high_ring = _bandpass_fft(rng.standard_normal(n), 3500.0, 10500.0) * np.exp(-t * 11.0) * 0.45

    # Sparkling falling glass shard pings
    shards = np.zeros(n, dtype=np.float64)
    for i in range(9):
        onset = 0.008 + i * 0.032 + rng.uniform(0.0, 0.015)
        dt = np.maximum(0.0, t - onset)
        active = (t >= onset).astype(np.float64)
        freq = rng.uniform(2900.0, 5600.0)
        shards += np.sin(2.0 * math.pi * freq * dt) * np.exp(-dt * rng.uniform(14.0, 26.0)) * active * (0.28 / (1.0 + i * 0.14))

    # Alchemy fizz / bubble pop sweep
    bubbles = np.zeros(n, dtype=np.float64)
    for i in range(4):
        onset = 0.09 + i * 0.095
        dt = np.maximum(0.0, t - onset)
        active = (t >= onset).astype(np.float64)
        f0 = 620.0 + i * 190.0
        phase = 2.0 * math.pi * (f0 * dt + 0.5 * 1400.0 * dt * dt)
        bubbles += np.sin(phase) * np.exp(-dt * 24.0) * active * 0.16

    return _normalize(crack * 0.85 + high_ring + shards + bubbles, peak=0.90)


def gen_crucible_combo_detonate(duration: float = 1.05, seed: int = 202) -> np.ndarray:
    """Cauldron ~2680 Hz metallic resonance + volcanic sub-bass eruption."""
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    t = np.linspace(0.0, duration, n, endpoint=False)

    # Heavy volcanic sub-drop (122 -> 33 Hz)
    sub_f = 33.0 + (122.0 - 33.0) * np.exp(-t * 9.5)
    sub_phase = 2.0 * math.pi * np.cumsum(sub_f) / SR
    sub = np.tanh(np.sin(sub_phase) * 1.7) * np.exp(-t * 3.8)

    # Cauldron bell resonance centered around 2680 Hz (matches RESEARCH.md!)
    bell = (
        np.sin(2.0 * math.pi * 2680.0 * t) * 0.35 * np.exp(-t * 4.5)
        + np.sin(2.0 * math.pi * 1340.0 * t) * 0.25 * np.exp(-t * 3.6)
        + np.sin(2.0 * math.pi * 670.0 * t) * 0.22 * np.exp(-t * 3.1)
        + np.sin(2.0 * math.pi * 3920.0 * t) * 0.14 * np.exp(-t * 7.5)
    )

    # Magma roar burst + sizzling ember crackle
    roar = _bandpass_fft(rng.standard_normal(n), 180.0, 2900.0) * np.exp(-t * 5.2) * 0.72
    sizzle = _bandpass_fft(rng.standard_normal(n), 2400.0, 7600.0) * np.exp(-t * 3.2) * 0.26

    return _normalize(sub * 0.88 + bell + roar + sizzle, peak=0.92)


def gen_outer_god_cataclysm_slam(duration: float = 1.65, seed: int = 303) -> np.ndarray:
    """Devastating clap/slam (115 -> 32 Hz) with ~2.5x perceived punch + eldritch choir tail."""
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    t = np.linspace(0.0, duration, n, endpoint=False)

    # 1. Brief pre-clap vacuum suck (0..0.06s)
    vacuum_env = np.clip(t / 0.06, 0.0, 1.0) * (t < 0.06).astype(np.float64)
    vacuum = _bandpass_fft(rng.standard_normal(n), 400.0, 2400.0) * vacuum_env * 0.25

    # 2. Primary cataclysm clap slam starting at t=0.05s
    ts = np.maximum(0.0, t - 0.05)
    on = (t >= 0.05).astype(np.float64)
    sub_f = 32.0 + (115.0 - 32.0) * np.exp(-ts * 7.5)
    sub_phase = 2.0 * math.pi * np.cumsum(sub_f * on) / SR
    sub = np.tanh(np.sin(sub_phase) * 2.2) * np.exp(-ts * 2.6) * on

    # Sharp slap crack transient
    clap_crack = _bandpass_fft(rng.standard_normal(n), 600.0, 9200.0) * np.exp(-ts * 18.0) * on * 0.85

    # Deep void shockwave rumble
    rumble = _bandpass_fft(rng.standard_normal(n), 55.0, 480.0) * np.exp(-ts * 2.1) * on * 0.65

    # 3. Dissonant eldritch choir / bell tail (slow swell after slam)
    choir_env = (1.0 - np.exp(-np.maximum(0.0, t - 0.08) * 6.0)) * np.exp(-np.maximum(0.0, t - 0.14) * 1.9) * (t >= 0.08)
    choir = (
        np.sin(2.0 * math.pi * 110.0 * t + 0.12 * np.sin(2.0 * math.pi * 3.1 * t)) * 0.26
        + np.sin(2.0 * math.pi * 155.56 * t) * 0.20   # tritone dissonance
        + np.sin(2.0 * math.pi * 233.08 * t) * 0.16
        + np.sin(2.0 * math.pi * 311.13 * t) * 0.11
    ) * choir_env

    # Slight soft clipping saturation for authoritative boss/ultimate dynamic weight
    raw = vacuum + sub * 1.05 + clap_crack + rumble + choir
    return _normalize(np.tanh(raw * 1.35), peak=0.96)


def main():
    # Step 1: Run base 4-layer void synth via bundled studio CLI
    cmd = [
        sys.executable, str(STUDIO), "synth-sfx",
        "--namespace", "threadweaver",
        "--out", str(RP_DIR),
        "--skills", "sigil,crow_hex,elixir,doomspike,crucible,spell_circle,outer_god",
        "--theme", "void",
    ]
    res = subprocess.run(cmd, capture_output=True, text=True, check=True)
    print(res.stdout.strip())

    # Step 2: Generate 3 signature Threadweaver Ogg Vorbis SFX events
    custom_specs = [
        (
            "skill.elixir.glass_shatter",
            "elixir_glass_shatter.ogg",
            "Eldritch Elixir shatters",
            gen_glass_shatter(),
            0.95,
        ),
        (
            "skill.crucible.combo_detonate",
            "crucible_combo_detonate.ogg",
            "Abyssal Crucible explodes",
            gen_crucible_combo_detonate(),
            1.0,
        ),
        (
            "skill.outer_god.cataclysm_slam",
            "outer_god_cataclysm_slam.ogg",
            "Outer God cataclysm slam",
            gen_outer_god_cataclysm_slam(),
            1.0,
        ),
    ]

    data = json.loads(SOUNDS_JSON.read_text(encoding="utf-8"))
    for event_key, filename, subtitle, sig, vol in custom_specs:
        out_path = SOUNDS_DIR / filename
        _write_ogg(out_path, sig)
        rel = f"skills/{Path(filename).stem}"
        data[event_key] = {
            "subtitle": subtitle,
            "sounds": [{"name": f"threadweaver:{rel}", "volume": vol, "pitch": 1.0}],
        }
        print(f"[OK] Wrote {out_path.name} ({out_path.stat().st_size} bytes, OggS verified)")

    SOUNDS_JSON.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")

    # Step 3: Verify ZERO .wav files and ALL .ogg files start with OggS magic bytes
    wavs = list(SOUNDS_DIR.glob("*.wav"))
    if wavs:
        raise RuntimeError(f"Unexpected WAV fallback files found: {wavs}")
    oggs = sorted(SOUNDS_DIR.glob("*.ogg"))
    for og in oggs:
        if og.read_bytes()[:4] != b"OggS":
            raise RuntimeError(f"Invalid Ogg Vorbis header: {og}")
    print(f"[OK] Verified {len(oggs)} Ogg Vorbis files (0 WAV fallbacks) & {len(data)} sound events in sounds.json")


if __name__ == "__main__":
    main()
