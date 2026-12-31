#!/usr/bin/env python3
"""
Omni premium sound design (dev12 synth + dev21 CC0 blend).

Base layer is original synthesis from maths: servo whirs
(swept harmonics + chopped noise), metallic clanks
(inharmonic partials), filtered-noise jets, sub thumps,
energy zaps and UI blips. No vanilla audio.

dev21: the hero suit sounds (assembly/fold/faceplate/
flight/cast/shield/ult/workshop, see KENNEY_BLENDS) also
blend a FEW trimmed/filtered/pitch-shifted layers from
Kenney "Sci-fi Sounds" (CC0 1.0, verified in the official
zip's License.txt). Exact files + modifications are in
docs/SFX_SOURCES.md. The raw pack is NOT bundled in this
repo; to regenerate the blended files, download the
official zip, unzip it, and point this script at it:

  python3 tools/make_sounds.py --kenney-dir /path/to/unzipped
  # (or set OMNI_KENNEY_SFX_DIR; the dir may be the pack
  #  root containing Audio/ or the Audio/ folder itself)

Without that dir the blended .ogg files already in the
repo are left untouched (never silently replaced by the
thinner synth-only version) and everything else still
regenerates. All other sounds stay 100% original synth.

Mono 44.1kHz on purpose: Minecraft positional attenuation
only works properly on mono sounds. Levels are normalised
per sound (peak targets below) and the Java side plays
them low with pitch variation + cooldowns, so nothing
spams or blasts.

Out:  src/main/resources/assets/omni/sounds/<name>.ogg
      (+ prints duration / peak / RMS for every file)
Needs: numpy, scipy, ffmpeg (ogg vorbis encode/decode).
"""
import os
import subprocess
import sys
import tempfile

import numpy as np
from scipy import signal

SR = 44100
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src/main/resources/assets/omni/sounds")
rng = np.random.default_rng(20261226)  # fixed seed: reproducible


# ---------- primitives ----------

def t(dur):
    return np.arange(int(dur * SR)) / SR


def env(n, attack=0.005, decay=None):
    """Attack ramp x exponential decay over n samples."""
    e = np.ones(n)
    a = max(1, int(attack * SR))
    e[:a] = np.linspace(0, 1, a) ** 1.5
    if decay:
        e *= np.exp(-np.arange(n) / (decay * SR))
    return e


def tone(dur, f0, f1=None, harmonics=(1.0,), attack=0.005,
         decay=None, phase=0.0):
    """Sine (with harmonics) sweeping f0 -> f1 (exp)."""
    x = t(dur)
    f1 = f0 if f1 is None else f1
    freq = f0 * (f1 / f0) ** (x / max(dur, 1e-6))
    ph = 2 * np.pi * np.cumsum(freq) / SR + phase
    y = sum(a * np.sin(ph * (i + 1)) for i, a in enumerate(harmonics))
    return y * env(len(x), attack, decay)


def noise(dur, kind="low", freq=1000, q=0.7, attack=0.005,
          decay=None):
    """Filtered white noise. kind: low/high/band."""
    x = rng.standard_normal(int(dur * SR))
    if kind == "low":
        sos = signal.butter(2, freq, "low", fs=SR, output="sos")
    elif kind == "high":
        sos = signal.butter(2, freq, "high", fs=SR, output="sos")
    else:
        lo = max(40, freq / (1 + q))
        hi = min(SR / 2 - 100, freq * (1 + q))
        sos = signal.butter(2, [lo, hi], "band", fs=SR, output="sos")
    y = signal.sosfilt(sos, x)
    y /= (np.max(np.abs(y)) + 1e-9)
    return y * env(len(y), attack, decay)


def sweep_noise(dur, f0, f1, q=0.55, attack=0.01, decay=None):
    """Band-passed noise whose centre sweeps f0 -> f1.
    Stepped biquads crossfaded in 128-sample chunks."""
    n = int(dur * SR)
    x = rng.standard_normal(n)
    y = np.zeros(n)
    chunk = 128
    state = None
    for start in range(0, n, chunk):
        frac = start / max(n, 1)
        fc = f0 * (f1 / f0) ** frac
        lo = max(40, fc / (1 + q))
        hi = min(SR / 2 - 100, fc * (1 + q))
        sos = signal.butter(2, [lo, hi], "band", fs=SR, output="sos")
        seg = x[start:start + chunk]
        if state is None:
            state = signal.sosfilt_zi(sos) * seg[0]
        out, state = signal.sosfilt(sos, seg, zi=state)
        y[start:start + chunk] = out
    y /= (np.max(np.abs(y)) + 1e-9)
    return y * env(n, attack, decay)


def clank(dur=0.4, base=620, amp=1.0, decay=0.09):
    """Metallic plate clank: inharmonic partials + click."""
    ratios = [1.0, 2.76, 5.40, 8.93, 13.3]
    amps = [1.0, 0.42, 0.20, 0.09, 0.04]  # dev24 deep, less toy ping
    y = np.zeros(int(dur * SR))
    for r, a in zip(ratios, amps):
        # higher partials die faster, like real metal
        y += a * tone(dur, base * r, base * r * 0.985,
                      attack=0.001, decay=decay / (1 + r * 0.35))
    y += 0.32 * noise(dur, "band", base * 3, 0.8,
                     attack=0.0005, decay=0.012)
    return y * amp


def servo(dur=0.35, f0=320, f1=880, amp=1.0):
    """Servo whir: swept harmonic tone chopped at ~28Hz
    (gear teeth) + a breath of band noise following it."""
    x = t(dur)
    y = tone(dur, f0, f1, harmonics=(1.0, 0.45, 0.2, 0.08),
             attack=0.02)
    chop = 0.66 + 0.34 * np.sin(2 * np.pi * 22 * x)
    y = y * chop
    y += 0.30 * sweep_noise(dur, f0 * 2.2, f1 * 2.2, attack=0.02)
    # dev24 hydraulic pressure hiss under the servo whine
    y += 0.28 * noise(dur, "band", 900, 0.55, attack=0.03,
                      decay=dur * 0.7)
    y += 0.22 * tone(dur, f0 * 0.5, f1 * 0.5,
                     harmonics=(1.0, 0.3), attack=0.02)
    # gentle in/out so it never clicks
    y *= env(len(y), 0.02) * np.linspace(1, 0.25, len(y))
    return y * amp


def sub(dur=0.5, f0=95, f1=42, amp=1.0, decay=0.16):
    """Sub thump you feel more than hear."""
    return tone(dur, f0, f1, harmonics=(1.0, 0.25),
                attack=0.004, decay=decay) * amp


def blip(dur=0.16, f0=1320, f1=None, amp=1.0, decay=0.05):
    """Clean UI ping with a soft octave halo."""
    return tone(dur, f0, f1, harmonics=(1.0, 0.28, 0.08),
                attack=0.002, decay=decay) * amp


def zap(dur=0.45, f0=2400, f1=320, amp=1.0):
    """Energy discharge: descending harmonic stack + hiss."""
    y = tone(dur, f0, f1, harmonics=(1.0, 0.6, 0.38, 0.2, 0.1),
             attack=0.002, decay=dur * 0.42)
    y += 0.45 * sweep_noise(dur, 5200, 900, attack=0.002,
                            decay=dur * 0.35)
    return y * amp


def boom(dur=1.2, amp=1.0, lp=420):
    """Deep boom: swelling low noise + sub drop. No crackle
    top-end, so it reads huge without hurting."""
    y = noise(dur, "low", lp, attack=0.012, decay=dur * 0.34)
    y += 0.9 * sub(dur, 110, 34, decay=dur * 0.3)
    y += 0.25 * noise(dur, "band", 900, 0.7,
                      attack=0.004, decay=0.08)
    return y * amp


def jet(dur, lp=900, whistle=2600, amp=1.0, attack=0.05,
        decay=None, pulse_hz=0.0):
    """Jet wash: low rumble + mid roar + faint turbine whine."""
    y = 1.05 * noise(dur, "low", lp * 0.8, attack=attack, decay=decay)
    y += 0.5 * noise(dur, "band", lp * 2.2, 0.8,
                     attack=attack, decay=decay)
    y += 0.06 * tone(dur, whistle * 0.8, whistle * 0.83,
                     harmonics=(1.0, 0.3), attack=attack,
                     decay=decay)
    if pulse_hz:
        x = t(dur)
        y *= 0.88 + 0.12 * np.sin(2 * np.pi * pulse_hz * x)
    return y * amp


def reverb(y, seconds=0.35, wet=0.22, lp=3800):
    """Tiny synthetic room: decaying noise IR, low-passed.
    Gives metal/energy sounds a premium tail."""
    n = int(seconds * SR)
    ir = rng.standard_normal(n) * np.exp(-np.arange(n) / (0.09 * SR))
    sos = signal.butter(2, lp, "low", fs=SR, output="sos")
    ir = signal.sosfilt(sos, ir)
    ir /= (np.max(np.abs(ir)) + 1e-9)
    tail = signal.fftconvolve(y, ir)[:len(y) + n // 2]
    out = np.zeros(len(tail))
    out[:len(y)] += y
    out += wet * tail / (np.max(np.abs(tail)) + 1e-9) \
        * (np.max(np.abs(y)) + 1e-9)
    return out


def mix(dur, *layers):
    """Place (signal, start_seconds, gain) layers on a canvas."""
    y = np.zeros(int(dur * SR))
    for sig, start, gain in layers:
        i = int(start * SR)
        end = min(len(y), i + len(sig))
        if end > i:
            y[i:end] += sig[:end - i] * gain
    return y


def seamless(y, fade=0.45):
    """Crossfade the tail into the head so the loop wraps
    with no click or level jump. Input must be fade longer
    than the wanted loop."""
    n = int(fade * SR)
    head, tail = y[:n].copy(), y[-n:].copy()
    ramp = np.linspace(0, 1, n)
    y = y[:-n].copy()
    y[:n] = head * ramp + tail * (1 - ramp)
    return y


def finish(y, peak_db=-4.0):
    """DC-block, soft-clip, fade ends, normalise to peak."""
    sos = signal.butter(2, 28, "high", fs=SR, output="sos")
    y = signal.sosfilt(sos, y)
    y = np.tanh(y * 1.15) / np.tanh(1.15)
    fade = min(int(0.004 * SR), len(y) // 4)
    if fade > 0:
        y[:fade] *= np.linspace(0, 1, fade)
        y[-fade:] *= np.linspace(1, 0, fade)
    peak = np.max(np.abs(y)) + 1e-9
    return y * (10 ** (peak_db / 20)) / peak


# ---------- per-move identity signatures ----------
# Every move/feature gets its OWN layered signature so no
# two casts sound the same: element timbre (family) x slot
# contour (rhythm/pitch shape) x per-power root note.
# Played low UNDER the move's existing effect sound.

MOVES = {
    # power id: (root Hz, [slot move names])
    "emberheart": (196, ["Fireball", "Ember Dash", "Meteor Call",
                         "Magma Eruption", "Inferno Nova"]),
    "stormborn": (220, ["Lightning Strike", "Thunder Weapon Throw",
                        "Chain Lightning", "Storm Fly", "Tempest"]),
    "voidwalker": (174, ["Blink", "Shadow Veil", "Phase Strike",
                         "Void Rift", "Void Grasp"]),
    "stonefist": (147, ["Seismic Slam", "Stone Skin", "Earth Wall",
                        "Boulder Throw", "Meteor Fist"]),
    "warden": (131, ["Super Punch", "Carry", "Sculk Dive",
                     "Darkness Roar", "Sonic Boom"]),
    "frost": (262, ["Frost Shard", "Ice Dash", "Glacial Prison",
                    "Ice Spikes", "Absolute Zero"]),
    "wood": (165, ["Wood Whip", "Root Trap", "Poison Bloom",
                   "Wood Build", "Giant Tree"]),
    "spectral": (233, ["Spectral Spear", "Chakrams",
                       "Spectral Hands", "Spectral Crossbow",
                       "Spectral Hammer"]),
}

FEATURES = {
    # feature id: display name (pulse/blink/missiles/shield
    # already have their own custom sounds, no layer needed)
    "heat_beam": "Heat Beam", "freeze_shots": "Freeze Shots",
    "sonic_pulse": "Sonic Pulse", "grapple_web": "Grapple Web",
    "boost_burst": "Boost Burst", "rapid_bolts": "Rapid Bolts",
    "lightning_call": "Lightning Call",
    "spear_throw": "Energy Spear",
    "wrist_crossbow": "Wrist Crossbow",
    "auto_turret": "Auto Turret", "smoke_bomb": "Smoke Bomb",
    "overdrive": "Overdrive", "orbital_strike": "Orbital Strike",
    "core_beam": "Core Beam", "siege_slam": "Siege Slam",
    "phase_storm": "Phase Storm",
}


def crackle(dur, freq, count, amp=0.5):
    """Random short bursts: fire crackle / arc ticks / clicks."""
    layers = []
    for _ in range(count):
        at = rng.uniform(0, dur * 0.85)
        layers.append((noise(0.05, "band", freq * rng.uniform(0.7, 1.5),
                             0.9, attack=0.001, decay=0.012),
                       at, amp * rng.uniform(0.4, 1.0)))
    return mix(dur, *layers)


def element_layer(power, dur, root):
    """The family timbre every move of a power shares."""
    if power == "emberheart":
        return mix(dur,
                   (noise(dur, "low", 620, attack=0.02,
                          decay=dur * 0.5), 0, 0.75),
                   (crackle(dur, 2600, 14, 0.4), 0, 1.0),
                   (tone(dur, root, root * 1.5, harmonics=(1, 0.4),
                         attack=0.02, decay=dur * 0.55), 0, 0.4))
    if power == "stormborn":
        return mix(dur,
                   (zap(dur, 3200, 500), 0, 0.7),
                   (crackle(dur, 5200, 10, 0.45), 0, 1.0),
                   (tone(dur, root * 2, root * 3, harmonics=(1, 0.3),
                         attack=0.01, decay=dur * 0.4), 0, 0.3))
    if power == "voidwalker":
        return mix(dur,
                   (tone(dur, root * 3, root * 0.9,
                         harmonics=(1, 0.5, 0.2), attack=0.03,
                         decay=dur * 0.6), 0, 0.5),
                   (tone(dur, root * 3.06, root * 0.92,
                         harmonics=(1, 0.4), attack=0.03,
                         decay=dur * 0.6), 0, 0.35),  # detuned hollow
                   (sweep_noise(dur, 2400, 380, attack=0.03,
                                decay=dur * 0.5), 0, 0.4))
    if power == "stonefist":
        return mix(dur,
                   (clank(dur, root * 1.4, decay=0.13), 0, 0.8),
                   (noise(dur, "low", 380, attack=0.005,
                          decay=dur * 0.4), 0, 0.6),
                   (crackle(dur, 900, 8, 0.35), 0.02, 1.0))
    if power == "warden":
        return mix(dur,
                   (sub(dur, 72, 44, decay=dur * 0.35), 0, 0.9),
                   (sub(dur, 66, 42, decay=dur * 0.3), 0.16, 0.6),
                   (crackle(dur, 1800, 7, 0.4), 0, 1.0),  # sculk clicks
                   (tone(dur, root, root * 0.8, harmonics=(1, 0.35),
                         attack=0.02, decay=dur * 0.6), 0, 0.4))
    if power == "frost":
        layers = [(noise(dur, "band", 4200, 0.6, attack=0.02,
                          decay=dur * 0.45), 0, 0.3)]
        for i, ratio in enumerate((4.0, 5.4, 8.0)):
            layers.append((clank(dur, root * ratio / 2, decay=0.16),
                           i * 0.05, 0.42))
        return mix(dur, *layers)
    if power == "wood":
        return mix(dur,
                   (tone(dur, 175, 120, harmonics=(1, 0.5, 0.15),
                         attack=0.003, decay=0.11), 0, 0.85),  # knock
                   (noise(dur, "band", 1500, 0.8, attack=0.03,
                          decay=dur * 0.5), 0, 0.4),          # leaves
                   (tone(dur, root * 1.5, root * 2.1,
                         harmonics=(1, 0.3), attack=0.04,
                         decay=dur * 0.5), 0.03, 0.32))       # creak
    # spectral: detuned shimmer chorus + soft zap
    return mix(dur,
               (tone(dur, root * 2, root * 2.6, harmonics=(1, 0.4),
                     attack=0.02, decay=dur * 0.55), 0, 0.42),
               (tone(dur, root * 2.03, root * 2.64,
                     harmonics=(1, 0.35), attack=0.02,
                     decay=dur * 0.55), 0, 0.36),
               (zap(dur, 2100, 700), 0, 0.38))


# Slot contour: (duration, motif notes as root multipliers,
# note spacing, extra layer kind). This is what makes slot
# 1 vs 2 vs 3 of the SAME power audibly different moves.
SLOT_SHAPE = [
    (0.55, [2.0], 0.0, "hit"),              # slot 1: single strike
    (0.60, [1.5, 2.25], 0.13, "dash"),      # slot 2: two-step whoosh
    (0.85, [1.0, 1.5, 2.0], 0.16, "rise"),  # slot 3: rising charge
    (0.75, [1.0, 1.0, 2.0], 0.15, "heavy"), # slot 4: double + lift
    (1.35, [1.0, 1.5, 2.0, 3.0], 0.17, "ult"),  # slot 5: ult fanfare
]


def move_signature(power, slot):
    root, _ = MOVES[power]
    dur, notes, spacing, kind = SLOT_SHAPE[slot]
    layers = [(element_layer(power, dur, root), 0, 0.85)]
    for i, mul in enumerate(notes):
        layers.append((blip(0.34, root * mul * 2, decay=0.13),
                       i * spacing, 0.42))
    if kind == "dash":
        layers.append((sweep_noise(dur, 600, 3400, attack=0.03,
                                   decay=0.3), 0, 0.45))
    elif kind == "rise":
        layers.append((tone(dur, root, root * 3,
                            harmonics=(1, 0.35), attack=0.05,
                            decay=dur * 0.6), 0, 0.35))
    elif kind == "heavy":
        layers.append((sub(dur, 88, 40, decay=0.2), 0, 0.7))
        layers.append((clank(0.45, root * 1.2, decay=0.1),
                       spacing, 0.55))
    elif kind == "ult":
        layers.append((boom(1.15, lp=480), 0.30, 0.75))
        layers.append((sub(dur, 95, 36, decay=0.4), 0.28, 0.8))
        layers.append((sweep_noise(0.7, 500, 5200, attack=0.05,
                                   decay=0.45), 0, 0.35))
    else:
        layers.append((sub(dur, 92, 46, decay=0.14), 0, 0.5))
    peak = -5 if slot == 4 else -7
    return (reverb(mix(dur + 0.25, *layers), 0.32, 0.16), peak)


def feature_signature(feature):
    """Suit feature identity: servo/tech family, motif per
    feature so Heat Beam never sounds like Freeze Shots."""
    recipes = {
        # feature: (dur, layers builder root Hz, motif notes)
        "heat_beam": (0.8, 174, [1.0, 1.5]),
        "freeze_shots": (0.7, 294, [3.0, 2.25, 1.5]),
        "sonic_pulse": (0.85, 131, [1.0, 1.0]),
        "grapple_web": (0.65, 208, [1.5, 2.0]),
        "boost_burst": (0.7, 185, [1.0, 2.0, 3.0]),
        "rapid_bolts": (0.65, 247, [2.0, 2.25, 2.5, 3.0]),
        "lightning_call": (0.9, 220, [1.0, 3.0]),
        "spear_throw": (0.7, 233, [1.5, 3.0]),
        "wrist_crossbow": (0.55, 262, [2.0, 2.0]),
        "auto_turret": (0.9, 165, [1.0, 1.25, 1.5]),
        "smoke_bomb": (0.8, 147, [1.0, 0.75]),
        "overdrive": (1.1, 196, [1.0, 1.5, 2.0, 3.0]),
        "orbital_strike": (1.2, 156, [1.0, 1.5, 2.0]),
        "core_beam": (1.2, 139, [1.0, 2.0, 3.0]),
        "siege_slam": (1.1, 123, [1.0, 1.0, 2.0]),
        "phase_storm": (1.1, 208, [2.0, 1.5, 2.0, 3.0]),
    }
    dur, root, notes = recipes[feature]
    layers = [(servo(min(dur, 0.45), root * 2.2, root * 4.4),
               0, 0.4)]
    spacing = dur / (len(notes) + 1.5)
    for i, mul in enumerate(notes):
        layers.append((blip(0.32, root * mul * 2, decay=0.12),
                       0.05 + i * spacing, 0.45))
    # feature-flavoured body layer
    if feature in ("heat_beam", "core_beam"):
        layers.append((noise(dur, "low", 700, attack=0.03,
                             decay=dur * 0.5), 0, 0.65))
        layers.append((zap(dur, 2400, 420), 0.04, 0.5))
    elif feature == "freeze_shots":
        layers.append((clank(dur, 1320, decay=0.18), 0, 0.55))
        layers.append((noise(dur, "band", 4600, 0.6,
                             attack=0.02, decay=0.3), 0, 0.3))
    elif feature in ("sonic_pulse", "siege_slam"):
        layers.append((sub(dur, 78, 38, decay=0.3), 0.05, 0.9))
        layers.append((clank(dur, 240, decay=0.15), 0.05, 0.6))
    elif feature in ("boost_burst", "phase_storm"):
        layers.append((sweep_noise(dur, 500, 4200, attack=0.04,
                                   decay=dur * 0.45), 0, 0.55))
        layers.append((jet(dur, lp=900, whistle=2600,
                           attack=0.04, decay=dur * 0.45), 0, 0.5))
    elif feature in ("lightning_call", "rapid_bolts"):
        layers.append((zap(dur, 3400, 520), 0, 0.65))
        layers.append((crackle(dur, 5400, 9, 0.4), 0, 1.0))
    elif feature == "smoke_bomb":
        layers.append((noise(dur, "band", 1100, 0.7,
                             attack=0.09, decay=dur * 0.5), 0, 0.7))
        layers.append((sub(dur, 80, 42, decay=0.2), 0, 0.5))
    elif feature in ("orbital_strike", "overdrive"):
        layers.append((tone(dur, root, root * 3,
                            harmonics=(1, 0.4), attack=0.06,
                            decay=dur * 0.6), 0, 0.4))
        layers.append((sub(dur, 65, 110, decay=0.4), 0, 0.5))
    else:  # grapple / spear / crossbow / turret: mechanical
        layers.append((clank(0.4, root * 2.6, decay=0.07),
                       0.08, 0.6))
        layers.append((sweep_noise(dur, 900, 3200, attack=0.03,
                                   decay=0.3), 0.02, 0.4))
    ult = feature in ("overdrive", "orbital_strike",
                       "core_beam", "siege_slam", "phase_storm")
    return (reverb(mix(dur + 0.25, *layers), 0.3, 0.15),
            -5 if ult else -7)


def move_signatures():
    out = {}
    for power in MOVES:
        for slot in range(5):
            out[f"move_{power}_{slot}"] = move_signature(power, slot)
    for feature in FEATURES:
        out[f"feat_{feature}"] = feature_signature(feature)
    return out


# ---------- the sounds ----------

def build_all():
    s = {}

    # --- suit assembly / fold: plates fly in and lock ---
    # Sequence of servo sweeps + clanks rising in pitch,
    # final heavy lock + sub + power-up shimmer.
    layers = []
    for i, (at, base) in enumerate(
            [(0.05, 300), (0.28, 380), (0.52, 470),
             (0.78, 580), (1.02, 720)]):
        layers.append((servo(0.34, base, base * 2.4), at, 0.34))
        layers.append((clank(0.35, base * 1.6, decay=0.07),
                       at + 0.16, 0.55))
        layers.append((sweep_noise(0.3, 700, 2600), at, 0.16))
    layers += [
        (clank(0.6, 240, decay=0.16), 1.28, 0.95),
        (sub(0.7, 100, 40, decay=0.22), 1.28, 0.85),
        (tone(0.55, 520, 1560, harmonics=(1, 0.4, 0.15),
              attack=0.03, decay=0.3), 1.30, 0.30),
        (tone(0.34, 392, 587, harmonics=(1, 0.3), attack=0.01, decay=0.2), 1.52, 0.26),
    ]
    s["suit_assembly"] = (reverb(mix(2.0, *layers), 0.4, 0.20), -4)

    layers = []
    for i, (at, base) in enumerate(
            [(0.02, 700), (0.20, 560), (0.38, 440), (0.56, 340)]):
        layers.append((servo(0.26, base * 2.2, base), at, 0.30))
        layers.append((clank(0.3, base * 1.4, decay=0.06),
                       at + 0.10, 0.45))
    layers += [
        (tone(0.5, 980, 330, harmonics=(1, 0.35),
              attack=0.02, decay=0.28), 0.72, 0.26),
        (sub(0.45, 80, 38, decay=0.16), 0.78, 0.55),
    ]
    s["suit_fold"] = (reverb(mix(1.35, *layers), 0.32, 0.16), -5)

    # --- faceplate: servo + latch clank + air seal ---
    s["suit_faceplate_open"] = (reverb(mix(0.55,
        (servo(0.30, 520, 1180), 0.0, 0.42),
        (noise(0.22, "band", 3200, 0.6, attack=0.03,
               decay=0.07), 0.05, 0.30),          # seal hiss
        (clank(0.35, 880, decay=0.06), 0.24, 0.62),
        (tone(0.2, 523, 784, harmonics=(1, 0.25), attack=0.008, decay=0.12), 0.30, 0.18),
    ), 0.25, 0.14), -6)
    s["suit_faceplate_close"] = (reverb(mix(0.55,
        (servo(0.26, 1150, 540), 0.0, 0.40),
        (clank(0.4, 640, decay=0.08), 0.18, 0.78),
        (sub(0.35, 90, 45, decay=0.11), 0.18, 0.50),
        (tone(0.30, 440, 880, harmonics=(1, 0.3),
              attack=0.02, decay=0.16), 0.22, 0.22),
    ), 0.25, 0.14), -6)

    # --- flight ---
    s["suit_flight_start"] = (mix(0.85,
        (jet(0.8, lp=700, whistle=1800, attack=0.09,
             decay=0.55), 0.0, 0.9),
        (servo(0.4, 380, 1020), 0.0, 0.30),
        (tone(0.6, 300, 900, harmonics=(1, 0.35),
              attack=0.05, decay=0.4), 0.02, 0.24),
        (sub(0.5, 85, 40, decay=0.18), 0.05, 0.55),
    ), -5)
    # loops: generated long, tail crossfaded into head
    loop = jet(3.0, lp=780, whistle=2300, attack=0.0,
               pulse_hz=2.0)  # 2Hz x 2.55s... use integer-ish
    s["suit_flight_loop"] = (seamless(loop, 0.45), -9)
    s["suit_afterburner_start"] = (mix(0.75,
        (sweep_noise(0.65, 500, 4200, attack=0.04,
                     decay=0.4), 0.0, 0.75),
        (jet(0.7, lp=760, whistle=2000, attack=0.05,
             decay=0.45), 0.03, 0.85),
        (sub(0.55, 95, 38, decay=0.2), 0.02, 0.7),
        (tone(0.5, 420, 1260, harmonics=(1, 0.3),
              attack=0.04, decay=0.32), 0.0, 0.20),
    ), -5)
    ab = jet(2.6, lp=820, whistle=2100, attack=0.0,
             pulse_hz=3.0)
    ab += 0.45 * noise(2.6, "low", 520, 0.7, attack=0.0)
    ab += 0.20 * noise(2.6, "band", 2400, 0.7, attack=0.0)
    s["suit_afterburner_loop"] = (seamless(ab, 0.45), -5)
    s["suit_land"] = (reverb(mix(0.7,
        (clank(0.5, 210, decay=0.14), 0.0, 0.9),
        (clank(0.4, 330, decay=0.09), 0.035, 0.5),
        (sub(0.6, 95, 36, decay=0.2), 0.0, 0.95),
        (noise(0.3, "low", 500, attack=0.005, decay=0.09),
         0.0, 0.55),
        (servo(0.3, 760, 420), 0.08, 0.22),
        (jet(0.35, lp=650, whistle=1500, attack=0.01,
             decay=0.12), 0.0, 0.4),
    ), 0.3, 0.16), -5)

    # --- hydraulic steps (2 variants, pitch varies in code) ---
    for name, base, seed_off in [("suit_step1", 185, 0.0),
                                 ("suit_step2", 165, 0.03)]:
        s[name] = (mix(0.42,
            (clank(0.38, base, decay=0.10), 0.0, 0.85),
            (sub(0.4, 78, 36, decay=0.13), 0.0, 0.8),
            (noise(0.2, "low", 420, attack=0.003, decay=0.06),
             0.0, 0.5),
            (servo(0.22, 640, 980), 0.02 + seed_off, 0.16),
            (noise(0.16, "band", 2400, 0.7, attack=0.01,
                   decay=0.05), 0.01, 0.18),   # hydraulic hiss
        ), -7)

    # --- cast servo (2 variants) ---
    s["suit_servo1"] = (mix(0.4,
        (servo(0.34, 420, 1080), 0.0, 0.8),
        (clank(0.25, 760, decay=0.05), 0.20, 0.35)), -9)
    s["suit_servo2"] = (mix(0.4,
        (servo(0.34, 980, 460), 0.0, 0.8),
        (clank(0.25, 540, decay=0.05), 0.22, 0.35)), -9)

    # --- warnings / power ---
    # low power: two soft double-beeps, never shrill
    s["suit_warning"] = (mix(0.62,
        (blip(0.2, 1180, decay=0.09), 0.0, 0.8),
        (blip(0.2, 1180, decay=0.09), 0.24, 0.8),
        (tone(0.5, 590, harmonics=(1, 0.2), attack=0.01,
              decay=0.3), 0.0, 0.18)), -8)
    # critical condition: three descending urgent beeps
    s["suit_critical"] = (mix(0.95,
        (blip(0.22, 1420, decay=0.10), 0.0, 0.85),
        (blip(0.22, 1180, decay=0.10), 0.26, 0.85),
        (blip(0.3, 880, decay=0.14), 0.52, 0.9),
        (sub(0.5, 70, 40, decay=0.2), 0.52, 0.35)), -7)
    # power empty: full power-down sweep + dying servo
    s["suit_power_empty"] = (reverb(mix(1.25,
        (tone(1.0, 1240, 155, harmonics=(1, 0.45, 0.18),
              attack=0.01, decay=0.55), 0.0, 0.55),
        (servo(0.8, 900, 240), 0.05, 0.35),
        (clank(0.5, 300, decay=0.12), 0.72, 0.55),
        (sub(0.6, 80, 34, decay=0.24), 0.72, 0.6),
        (noise(0.5, "band", 1800, 0.6, attack=0.02,
               decay=0.2), 0.1, 0.22)), 0.35, 0.16), -6)
    # power up / reload / charge absorbed
    s["suit_power_up"] = (mix(0.9,
        (tone(0.7, 330, 1320, harmonics=(1, 0.4, 0.14),
              attack=0.03, decay=0.45), 0.0, 0.5),
        (sweep_noise(0.6, 600, 3800, attack=0.05,
                     decay=0.35), 0.0, 0.28),
        (tone(0.34, 440, 880, harmonics=(1, 0.3), attack=0.01, decay=0.22), 0.55, 0.34),
        (sub(0.5, 70, 110, decay=0.25), 0.05, 0.35)), -6)

    # --- feature casts ---
    # dev24 repulsor: rising whine snap + deep discharge
    s["suit_pulse"] = (reverb(mix(0.6,
        (tone(0.16, 620, 1480, harmonics=(1, 0.35, 0.12),
              attack=0.05, decay=0.10), 0.0, 0.38),
        (zap(0.42, 1500, 240), 0.10, 0.72),
        (sub(0.48, 130, 42, decay=0.15), 0.10, 0.80),
        (noise(0.34, "low", 640, attack=0.004, decay=0.11),
         0.10, 0.52),
        (servo(0.25, 480, 920), 0.0, 0.20)), 0.30, 0.15), -6)
    # Twin deep charge/release (dev22 owner: remove pew).
    # Pure synth sub/rumble only - NO zap/laser/Kenney layer.
    s["suit_twin_charge"] = (reverb(mix(1.15,
        (tone(1.05, 52, 118, harmonics=(1, 0.35, 0.12),
              attack=0.16, decay=0.62), 0.0, 0.85),
        (tone(1.05, 104, 236, harmonics=(1, 0.22),
              attack=0.20, decay=0.58), 0.0, 0.34),
        (noise(1.0, "low", 420, attack=0.22,
               decay=0.55), 0.0, 0.42),
        (sub(1.0, 38, 62, decay=0.55), 0.0, 0.72)), 0.32, 0.14), -6)
    s["suit_twin_release"] = (reverb(mix(1.45,
        (boom(1.25, lp=380), 0.0, 0.98),
        (sub(1.15, 92, 34, decay=0.34), 0.0, 0.95),
        (noise(1.05, "low", 720, attack=0.008,
               decay=0.34), 0.0, 0.58),
        (tone(0.9, 196, 58, harmonics=(1, 0.28, 0.08),
              attack=0.006, decay=0.30), 0.0, 0.46)), 0.42, 0.18), -4)
    s["suit_blink"] = (mix(0.6,
        (sweep_noise(0.5, 3800, 500, attack=0.02,
                     decay=0.28), 0.0, 0.7),
        (tone(0.5, 1500, 380, harmonics=(1, 0.4, 0.15),
              attack=0.01, decay=0.3), 0.0, 0.45),
        (blip(0.25, 1980, decay=0.09), 0.34, 0.3)), -7)
    # micro-missiles: three staggered launches
    layers = []
    for at in (0.0, 0.14, 0.28):
        layers.append((jet(0.65, lp=950, whistle=2800,
                           attack=0.03, decay=0.34), at, 0.75))
        layers.append((clank(0.25, 340, decay=0.06), at, 0.45))
        layers.append((sub(0.4, 105, 44, decay=0.14), at, 0.55))
        layers.append((sweep_noise(0.5, 800, 3600,
                                   attack=0.03, decay=0.3),
                       at, 0.4))
    s["suit_missiles"] = (mix(1.1, *layers), -5)
    s["suit_shield"] = (reverb(mix(0.95,
        (tone(0.8, 392, 784, harmonics=(1, 0.5, 0.22, 0.08),
              attack=0.04, decay=0.5), 0.0, 0.5),
        (tone(0.8, 587, 1175, harmonics=(1, 0.35),
              attack=0.05, decay=0.5), 0.03, 0.32),
        (noise(0.6, "band", 2600, 0.5, attack=0.06,
               decay=0.35), 0.0, 0.22),
        (sub(0.6, 65, 98, decay=0.3), 0.0, 0.4)), 0.4, 0.2), -6)
    # generic feature cast (beam/bolts/etc layer on top)
    s["suit_feature"] = (mix(0.6,
        (servo(0.3, 500, 1200), 0.0, 0.45),
        (zap(0.5, 1900, 520), 0.06, 0.6),
        (sub(0.4, 100, 48, decay=0.14), 0.06, 0.4)), -7)
    s["suit_ult_charge"] = (mix(1.35,
        (tone(1.2, 220, 1760, harmonics=(1, 0.5, 0.25, 0.1),
              attack=0.08, decay=0.9), 0.0, 0.5),
        (sweep_noise(1.15, 400, 5200, attack=0.1,
                     decay=0.8), 0.0, 0.4),
        (servo(1.0, 300, 1400), 0.05, 0.28),
        (sub(1.1, 55, 110, decay=0.7), 0.0, 0.5)), -6)
    s["suit_ult_fire"] = (reverb(mix(1.6,
        (boom(1.4, lp=520), 0.0, 0.95),
        (zap(0.9, 3000, 240), 0.0, 0.55),
        (clank(0.7, 260, decay=0.18), 0.02, 0.6),
        (sweep_noise(1.0, 4600, 600, attack=0.01,
                     decay=0.5), 0.0, 0.4)), 0.5, 0.22), -4)
    s["suit_emergency"] = (reverb(mix(1.35,
        (boom(1.0, lp=600), 0.0, 0.7),
        (tone(1.1, 523, 1046, harmonics=(1, 0.5, 0.2),
              attack=0.03, decay=0.6), 0.05, 0.45),
        (tone(1.1, 784, 1568, harmonics=(1, 0.35),
              attack=0.04, decay=0.6), 0.08, 0.3),
        (clank(0.6, 420, decay=0.14), 0.0, 0.55)), 0.45, 0.22), -5)
    s["suit_destroyed"] = (reverb(mix(1.6,
        (boom(1.3, lp=380), 0.0, 0.9),
        (clank(0.8, 180, decay=0.22), 0.0, 0.9),
        (clank(0.6, 340, decay=0.12), 0.16, 0.6),
        (clank(0.5, 520, decay=0.09), 0.34, 0.45),
        (tone(1.1, 1100, 140, harmonics=(1, 0.4),
              attack=0.01, decay=0.6), 0.05, 0.4),
        (noise(0.9, "band", 1400, 0.7, attack=0.02,
               decay=0.4), 0.05, 0.35)), 0.5, 0.2), -4)

    # --- workshop: build / repair / dismantle ---
    s["suit_build"] = (reverb(mix(1.45,
        (servo(0.5, 340, 900), 0.0, 0.4),
        (clank(0.4, 480, decay=0.09), 0.34, 0.6),
        (servo(0.45, 520, 1240), 0.42, 0.4),
        (clank(0.45, 700, decay=0.09), 0.74, 0.65),
        (clank(0.6, 300, decay=0.15), 1.02, 0.85),
        (sub(0.6, 90, 40, decay=0.2), 1.02, 0.7),
        (tone(0.45, 660, 1320, harmonics=(1, 0.35),
              attack=0.03, decay=0.26), 1.04, 0.3),
        (blip(0.3, 1760, decay=0.12), 1.2, 0.3)), 0.4, 0.18), -5)
    # repair: ratchet clicks + plate reseat + confirm blip
    layers = [(servo(0.55, 460, 860), 0.0, 0.32)]
    for i, at in enumerate((0.08, 0.20, 0.32, 0.44)):
        layers.append((clank(0.22, 900 + i * 160, decay=0.045),
                       at, 0.5))
    layers += [
        (clank(0.5, 380, decay=0.12), 0.60, 0.8),
        (sub(0.45, 85, 42, decay=0.16), 0.60, 0.55),
        (blip(0.28, 1560, decay=0.11), 0.80, 0.38),
        (blip(0.3, 2090, decay=0.12), 0.94, 0.34),
    ]
    s["suit_repair"] = (reverb(mix(1.3, *layers), 0.32, 0.15), -6)
    s["suit_dismantle"] = (reverb(mix(1.0,
        (servo(0.45, 980, 420), 0.0, 0.38),
        (clank(0.4, 620, decay=0.08), 0.3, 0.6),
        (clank(0.45, 420, decay=0.1), 0.52, 0.65),
        (clank(0.5, 280, decay=0.13), 0.74, 0.7),
        (sub(0.5, 80, 38, decay=0.18), 0.74, 0.55)), 0.32, 0.16), -6)

    # --- UI (played forUI, low volume in code) ---
    s["suit_ui_click"] = (mix(0.14,
        (blip(0.12, 1480, decay=0.035), 0.0, 0.8),
        (noise(0.05, "band", 3400, 0.6, attack=0.001,
               decay=0.012), 0.0, 0.35)), -10)
    s["suit_ui_select"] = (mix(0.24,
        (blip(0.16, 1180, decay=0.06), 0.0, 0.7),
        (blip(0.18, 1760, decay=0.07), 0.07, 0.7)), -10)
    s["suit_ui_error"] = (mix(0.34,
        (tone(0.28, 330, 262, harmonics=(1, 0.4, 0.15),
              attack=0.004, decay=0.16), 0.0, 0.8),
        (blip(0.2, 660, decay=0.08), 0.0, 0.25)), -9)

    # --- other powers: worst cheap spots upgraded ---
    # deny (was NOTE_BLOCK_BASS toy thud everywhere)
    s["power_deny"] = (mix(0.32,
        (tone(0.26, 196, 147, harmonics=(1, 0.5, 0.2),
              attack=0.003, decay=0.14), 0.0, 0.85),
        (sub(0.3, 75, 45, decay=0.12), 0.0, 0.5),
        (noise(0.12, "band", 900, 0.7, attack=0.002,
               decay=0.05), 0.0, 0.25)), -7)
    # awakening (was UI_TOAST_CHALLENGE_COMPLETE jingle)
    s["power_awaken"] = (reverb(mix(2.2,
        (boom(1.5, lp=460), 0.0, 0.8),
        (tone(1.8, 262, 1046, harmonics=(1, 0.5, 0.24, 0.1),
              attack=0.06, decay=1.0), 0.05, 0.5),
        (tone(1.8, 392, 1568, harmonics=(1, 0.4, 0.15),
              attack=0.08, decay=1.0), 0.1, 0.34),
        (sweep_noise(1.4, 500, 6000, attack=0.08,
                     decay=0.8), 0.05, 0.35),
        (blip(0.5, 2090, decay=0.22), 1.35, 0.3)), 0.6, 0.24), -4)
    # level / mastery up (was PLAYER_LEVELUP)
    s["power_levelup"] = (reverb(mix(1.1,
        (tone(0.85, 440, 880, harmonics=(1, 0.45, 0.18),
              attack=0.03, decay=0.5), 0.0, 0.5),
        (tone(0.85, 660, 1320, harmonics=(1, 0.35),
              attack=0.04, decay=0.5), 0.06, 0.36),
        (blip(0.4, 1760, decay=0.16), 0.5, 0.34),
        (sub(0.6, 65, 98, decay=0.3), 0.0, 0.35)), 0.4, 0.18), -6)
    # heal (was EXPERIENCE_ORB_PICKUP)
    s["power_heal"] = (mix(0.9,
        (tone(0.75, 523, 784, harmonics=(1, 0.4, 0.12),
              attack=0.05, decay=0.45), 0.0, 0.45),
        (tone(0.75, 784, 1175, harmonics=(1, 0.3),
              attack=0.06, decay=0.45), 0.05, 0.3),
        (noise(0.6, "band", 2200, 0.5, attack=0.08,
               decay=0.35), 0.0, 0.16)), -8)
    # per-move / per-feature identity signatures
    s.update(move_signatures())
    return s


# ---------- dev21 Kenney CC0 blend layer ----------
# Only these 10 source files from Kenney Sci-fi Sounds
# (CC0) are used, always trimmed/filtered/pitch-shifted
# and layered UNDER/OVER the original synth - never raw,
# never the whole pack. docs/SFX_SOURCES.md is the exact
# attribution + modification record; keep it in sync.
KENNEY_SOURCES = [
    "doorOpen_001.ogg", "doorClose_001.ogg",
    "impactMetal_002.ogg", "impactMetal_004.ogg",
    "thrusterFire_000.ogg", "spaceEngineSmall_000.ogg",
    "laserLarge_001.ogg", "laserSmall_002.ogg",
    "forceField_001.ogg", "explosionCrunch_000.ogg",
]

# output name -> (synth gain, [layer, ...]) where a layer is
# (source file, source start s, place at s, gain, pitch,
#  lowpass Hz or None, take seconds). Pitch > 1 = higher +
# shorter (plain resample). Timings line up with the
# suit.animation.json lock/cast keyframes (assembly plates
# lock 0.45/0.65/0.80/1.05, faceplate shuts ~1.58-1.70,
# palm_blast peak 0.24) so snap sounds land ON the motion.
KENNEY_BLENDS = {
    "suit_assembly": (0.92, [
        ("impactMetal_002.ogg", 0.0, 0.45, 1.05, 1.18, None, 0.40),
        ("impactMetal_004.ogg", 0.0, 0.65, 1.00, 1.08, None, 0.34),
        ("impactMetal_002.ogg", 0.0, 0.80, 1.10, 0.98, None, 0.40),
        ("impactMetal_004.ogg", 0.0, 1.05, 1.00, 0.92, None, 0.34),
        ("doorClose_001.ogg", 0.06, 1.24, 0.55, 1.00, 3800, 0.47),
        ("impactMetal_002.ogg", 0.0, 1.58, 1.25, 0.78, None, 0.45),
    ]),
    "suit_fold": (0.95, [
        ("doorOpen_001.ogg", 0.0, 0.00, 0.60, 0.94, 3800, 0.47),
        ("impactMetal_004.ogg", 0.0, 0.88, 0.85, 0.90, None, 0.34),
        ("impactMetal_002.ogg", 0.0, 1.08, 0.95, 0.80, None, 0.40),
    ]),
    "suit_faceplate_open": (0.90, [
        ("doorOpen_001.ogg", 0.0, 0.00, 0.85, 1.06, 4200, 0.45),
        ("impactMetal_004.ogg", 0.0, 0.30, 0.55, 1.25, None, 0.30),
    ]),
    "suit_faceplate_close": (0.90, [
        ("doorClose_001.ogg", 0.06, 0.00, 0.85, 1.04, 4200, 0.47),
        ("impactMetal_002.ogg", 0.0, 0.30, 0.70, 0.95, None, 0.35),
    ]),
    "suit_flight_start": (0.90, [
        ("thrusterFire_000.ogg", 1.20, 0.00, 1.05, 1.00, 5200, 0.85),
        ("spaceEngineSmall_000.ogg", 1.00, 0.00, 0.30, 1.12, 2400, 0.85),
    ]),
    "suit_afterburner_start": (0.90, [
        ("thrusterFire_000.ogg", 2.10, 0.00, 1.15, 1.08, 6500, 0.75),
    ]),
    "suit_land": (0.88, [
        ("impactMetal_002.ogg", 0.0, 0.00, 1.35, 0.72, None, 0.50),
        ("impactMetal_004.ogg", 0.0, 0.04, 0.80, 0.85, None, 0.34),
    ]),
    # repulsor: laserLarge_001 has the lowest spectral
    # centroid of the laserLarge set = least retro-arcade,
    # most body; synth zap/sub stay underneath for weight.
    "suit_pulse": (0.78, [
        ("laserLarge_001.ogg", 0.0, 0.00, 1.15, 0.96, 9000, 0.52),
    ]),
    "suit_feature": (0.82, [
        ("laserSmall_002.ogg", 0.0, 0.02, 1.45, 0.92, 8000, 0.36),
    ]),
    "suit_shield": (0.88, [
        ("forceField_001.ogg", 0.0, 0.00, 0.58, 0.94, 3000, 0.90),
    ]),
    "suit_missiles": (0.90, [
        ("thrusterFire_000.ogg", 1.40, 0.00, 0.55, 1.15, 6000, 0.55),
        ("thrusterFire_000.ogg", 2.30, 0.14, 0.55, 1.22, 6000, 0.55),
        ("thrusterFire_000.ogg", 3.20, 0.28, 0.55, 1.30, 6000, 0.55),
    ]),
    "suit_ult_fire": (0.85, [
        ("explosionCrunch_000.ogg", 0.0, 0.00, 0.95, 0.88, 5000, 0.80),
        ("laserLarge_001.ogg", 0.0, 0.02, 0.70, 0.72, 7000, 0.65),
    ]),
    "suit_servo1": (0.90, [
        ("doorOpen_001.ogg", 0.05, 0.00, 0.42, 1.35, 4500, 0.34),
    ]),
    "suit_servo2": (0.90, [
        ("doorClose_001.ogg", 0.10, 0.00, 0.42, 1.30, 4500, 0.34),
    ]),
    "suit_build": (0.92, [
        ("impactMetal_004.ogg", 0.0, 0.34, 0.85, 1.10, None, 0.34),
        ("impactMetal_002.ogg", 0.0, 0.74, 0.95, 0.98, None, 0.40),
        ("impactMetal_002.ogg", 0.0, 1.02, 1.10, 0.82, None, 0.42),
    ]),
    "suit_repair": (0.92, [
        ("impactMetal_004.ogg", 0.0, 0.44, 0.70, 1.28, None, 0.30),
        ("impactMetal_002.ogg", 0.0, 0.60, 0.95, 0.90, None, 0.40),
    ]),
    "feat_core_beam": (0.82, [
        ("laserLarge_001.ogg", 0.0, 0.04, 0.95, 0.78, 7500, 0.70),
    ]),
}

# Seamless-loop blends: output -> (synth gain, [(source,
# source start, gain, lowpass)]). Each Kenney segment is
# taken loop-length + 0.45s and tail-crossfaded with the
# same seamless() as the synth loops, so the wrap stays
# click-free at exactly the synth loop's duration.
KENNEY_LOOPS = {
    "suit_flight_loop": (0.88, [
        ("spaceEngineSmall_000.ogg", 1.10, 0.34, 2400),
        ("thrusterFire_000.ogg", 1.60, 0.62, 3600),
    ]),
    "suit_afterburner_loop": (0.88, [
        ("thrusterFire_000.ogg", 2.40, 0.85, 6500),
        ("spaceEngineSmall_000.ogg", 2.00, 0.26, 2800),
    ]),
}

_kenney_cache = {}


def load_kenney(kenney_dir, name):
    """Decode one Kenney .ogg to mono 44.1k float via
    ffmpeg (laserSmall is stereo in the pack - downmix
    here so positional attenuation still works)."""
    if name in _kenney_cache:
        return _kenney_cache[name]
    for cand in (os.path.join(kenney_dir, "Audio", name),
                 os.path.join(kenney_dir, name)):
        if os.path.isfile(cand):
            path = cand
            break
    else:
        raise FileNotFoundError(
            f"{name} not found under {kenney_dir} "
            "(expected the unzipped Kenney Sci-fi Sounds "
            "pack root or its Audio/ folder)")
    raw = subprocess.check_output(
        ["ffmpeg", "-v", "error", "-i", path,
         "-ac", "1", "-ar", str(SR), "-f", "s16le", "-"])
    y = np.frombuffer(raw, dtype="<i2").astype(float) / 32768.0
    _kenney_cache[name] = y
    return y


def kenney_clip(kenney_dir, name, start, dur, pitch=1.0,
                lowpass=None):
    """Trim + pitch-resample + lowpass + de-click fades."""
    src = load_kenney(kenney_dir, name)
    i0 = int(start * SR)
    seg = src[i0:i0 + int(dur * SR)]
    if len(seg) < int(0.05 * SR):
        raise ValueError(f"{name}@{start}s: segment too short")
    if pitch != 1.0:
        n = max(1, int(len(seg) / pitch))
        seg = np.interp(np.linspace(0, len(seg) - 1, n),
                        np.arange(len(seg)), seg)
    if lowpass:
        sos = signal.butter(2, lowpass, "low", fs=SR,
                            output="sos")
        seg = signal.sosfilt(sos, seg)
    fade = min(int(0.006 * SR), len(seg) // 4)
    if fade > 0:
        seg = seg.copy()
        seg[:fade] *= np.linspace(0, 1, fade)
        seg[-fade:] *= np.linspace(1, 0, fade)
    return seg


def apply_kenney_blends(sounds, kenney_dir):
    """Layer the CC0 clips into the synth dict in place.
    Peak targets are unchanged - finish() renormalises,
    so blends get richer, not louder."""
    for name, (synth_gain, layers) in KENNEY_BLENDS.items():
        base, peak_db = sounds[name]
        placed = [(base, 0.0, synth_gain)]
        end = len(base) / SR
        for src, start, at, gain, pitch, lp, dur in layers:
            clip = kenney_clip(kenney_dir, src, start, dur,
                               pitch, lp)
            placed.append((clip, at, gain))
            end = max(end, at + len(clip) / SR)
        sounds[name] = (mix(end, *placed), peak_db)
    for name, (synth_gain, layers) in KENNEY_LOOPS.items():
        base, peak_db = sounds[name]
        dur = len(base) / SR
        placed = [(base, 0.0, synth_gain)]
        for src, start, gain, lp in layers:
            seg = kenney_clip(kenney_dir, src, start,
                              dur + 0.45, 1.0, lp)
            placed.append((seamless(seg.copy(), 0.45),
                           0.0, gain))
        sounds[name] = (mix(dur, *placed), peak_db)
    return sorted(KENNEY_BLENDS) + sorted(KENNEY_LOOPS)


def write_move_json():
    """Merge move/feat events into sounds.json + subtitles
    so regenerating audio never desyncs the registry."""
    import collections
    import json
    sj_path = os.path.join(ROOT, "src/main/resources/assets/omni/sounds.json")
    lang_path = os.path.join(ROOT, "src/main/resources/assets/omni/lang/en_us.json")
    sj = json.load(open(sj_path), object_pairs_hook=collections.OrderedDict)
    lang = json.load(open(lang_path), object_pairs_hook=collections.OrderedDict)
    for power, (_, names) in MOVES.items():
        for slot, name in enumerate(names):
            ev = f"move_{power}_{slot}"
            sj[ev] = {"subtitle": f"subtitles.omni.{ev}",
                      "sounds": [{"name": f"omni:{ev}",
                                  "attenuation_distance": 36 if slot == 4 else 26}]}
            lang[f"subtitles.omni.{ev}"] = name + " cast"
    for feature, name in FEATURES.items():
        ev = f"feat_{feature}"
        sj[ev] = {"subtitle": f"subtitles.omni.{ev}",
                  "sounds": [{"name": f"omni:{ev}",
                              "attenuation_distance": 32}]}
        lang[f"subtitles.omni.{ev}"] = name + " fires"
    with open(sj_path, "w") as fh:
        json.dump(sj, fh, indent=2, ensure_ascii=False); fh.write("\n")
    with open(lang_path, "w") as fh:
        json.dump(lang, fh, indent=2, ensure_ascii=False); fh.write("\n")
    print(f"sounds.json: {len(sj)} events")


def main(argv=None):
    import argparse
    ap = argparse.ArgumentParser(
        description="Regenerate Omni .ogg sounds "
                    "(synth + optional Kenney CC0 blend)")
    ap.add_argument(
        "--kenney-dir",
        default=os.environ.get("OMNI_KENNEY_SFX_DIR"),
        help="unzipped Kenney Sci-fi Sounds pack root "
             "(or its Audio/ folder); see docs/SFX_SOURCES.md")
    ap.add_argument(
        "--only", default=None,
        help="comma-separated sound names to write "
             "(default: all); e.g. --only suit_pulse,suit_shield")
    args = ap.parse_args(argv)
    os.makedirs(OUT, exist_ok=True)
    sounds = build_all()
    blended = set(KENNEY_BLENDS) | set(KENNEY_LOOPS)
    if args.kenney_dir:
        done = apply_kenney_blends(sounds, args.kenney_dir)
        print(f"Kenney CC0 blend applied to {len(done)} "
              f"files from {args.kenney_dir}")
        skip = set()
    else:
        # Never silently downgrade the shipped blends to
        # synth-only: keep the existing .ogg files.
        skip = {n for n in blended
                if os.path.isfile(os.path.join(OUT, n + ".ogg"))}
        missing = sorted(blended - skip)
        print("WARNING: no --kenney-dir / "
              "OMNI_KENNEY_SFX_DIR given; keeping existing "
              f"blended .ogg for {len(skip)} files "
              "(docs/SFX_SOURCES.md has the download).")
        if missing:
            print("WARNING: blended files missing and will "
                  "be written SYNTH-ONLY: "
                  + ", ".join(missing))
    total = 0
    written = 0
    print(f"{'file':28s} {'dur':>6s} {'peak dB':>8s} {'rms dB':>8s} {'KB':>6s}")
    only = ({n.strip() for n in args.only.split(",") if n.strip()}
            if args.only else None)
    if only:
        unknown = sorted(only - set(sounds))
        if unknown:
            ap.error("unknown sound names: " + ", ".join(unknown))
    for name in sorted(sounds):
        if name in skip or (only and name not in only):
            continue
        written += 1
        y, peak_db = sounds[name]
        y = finish(y, peak_db)
        rms = float(np.sqrt(np.mean(y ** 2)))
        with tempfile.NamedTemporaryFile(suffix=".wav",
                                         delete=False) as f:
            wav = f.name
            pcm = (np.clip(y, -1, 1) * 32767).astype("<i2")
            import wave
            with wave.open(wav, "wb") as w:
                w.setnchannels(1)
                w.setsampwidth(2)
                w.setframerate(SR)
                w.writeframes(pcm.tobytes())
        ogg = os.path.join(OUT, name + ".ogg")
        subprocess.run(
            ["ffmpeg", "-y", "-v", "error", "-i", wav,
             "-c:a", "libvorbis", "-q:a", "5", ogg],
            check=True)
        os.unlink(wav)
        size = os.path.getsize(ogg)
        total += size
        print(f"{name + '.ogg':28s} {len(y)/SR:5.2f}s "
              f"{20*np.log10(np.max(np.abs(y))):8.1f} "
              f"{20*np.log10(rms + 1e-9):8.1f} {size/1024:6.1f}")
    print(f"{written} files written"
          + (f", {len(skip)} blended kept" if skip else "")
          + f", {total/1024:.0f} KB written -> {OUT}")
    if not only:
        write_move_json()


if __name__ == "__main__":
    sys.exit(main())
