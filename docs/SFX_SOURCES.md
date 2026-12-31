# SFX sources & attribution (dev21)

Omni's sound set is original synthesis (`tools/make_sounds.py`,
fixed seed) **plus**, since dev21, a small number of
trimmed/filtered/pitch-shifted CC0 layers blended into the hero
suit sounds. No copyrighted/movie/game audio, no vanilla audio,
no raw third-party files in the repo or jar: only the finished
blended `.ogg` outputs ship.

## Third-party source actually used

**Kenney — "Sci-fi Sounds" (1.0)**, created/distributed by Kenney
(www.kenney.nl), released 2020-10-11, 70 assets.

- Page: https://kenney.nl/assets/sci-fi-sounds (shows
  "CC0 License", checked 2026-12-27)
- Official zip:
  https://kenney.nl/media/pages/assets/sci-fi-sounds/6b296f9ecf-1677589334/kenney_sci-fi-sounds.zip
  - SHA-256 of the downloaded zip:
    `119340f351a5098ad814f78719438c0da355a9ce8a4c8a3af6a8d48aa3d49e04`
- Licence, verified in the zip's own `License.txt`:
  "License: (Creative Commons Zero, CC0)
  http://creativecommons.org/publicdomain/zero/1.0/ — This content
  is free to use in personal, educational and commercial projects.
  Support us by crediting Kenney or www.kenney.nl (this is not
  mandatory)."
- Credit (voluntary under CC0, kept anyway):
  **Sci-fi Sounds by Kenney (www.kenney.nl) — CC0 1.0.**

Only **10 of the 70 files** are used, never raw: every clip is
trimmed, pitch-resampled and/or low-pass filtered, gain-staged
under/over the original synth, de-click faded, peak-normalised
with the synth (same peak targets as before — richer, not
louder), and encoded mono 44.1 kHz Vorbis (positional
attenuation). `laserSmall_002.ogg` is stereo in the pack and is
downmixed to mono. Exact recipes live in `tools/make_sounds.py`
(`KENNEY_BLENDS` / `KENNEY_LOOPS`); timings line up with the
`suit.animation.json` lock/cast keyframes so snaps land on the
motion.

| Source file (Audio/) | SHA-256 (source) | Blended into (outputs) | Modification summary |
|---|---|---|---|
| `doorOpen_001.ogg` | `8c204ca94eb722d3af95f29221f4551938ca3c217fda32c14dabe2cf6a9c782b` | `suit_faceplate_open`, `suit_fold`, `suit_servo1` | trim 0–0.45 s, pitch 0.94–1.35, lowpass 3.8–4.5 kHz (tames the 12 kHz hiss), gain 0.42–0.85 |
| `doorClose_001.ogg` | `2153e83ff9880c78f9539aa5dcce80fc9e3b39c6fa0f8dec9325ec6d7ea2c9d5` | `suit_faceplate_close`, `suit_assembly` (faceplate shut @1.24 s), `suit_servo2` | onset trim 0.06 s, pitch 1.0–1.30, lowpass 3.8–4.5 kHz, gain 0.42–0.85 |
| `impactMetal_002.ogg` | `0c1bb4db8a4d48b2b8c2e65a175d9056b845f1063837599995d81be1c5957d2c` | `suit_assembly` plate locks @0.45/0.80/1.58 s, `suit_fold`, `suit_faceplate_close`, `suit_land`, `suit_build`, `suit_repair` | pitch 0.72–1.18 per plate (rising suit-up, falling fold), gain 0.70–1.35 |
| `impactMetal_004.ogg` | `0032710d1fc88c217946cd54492f275eb4363bb8025a4bc1b7ce08df7b3c60de` | `suit_assembly` locks @0.65/1.05 s, `suit_fold`, `suit_faceplate_open`, `suit_land`, `suit_build`, `suit_repair` | pitch 0.85–1.28, gain 0.55–1.00 |
| `thrusterFire_000.ogg` | `0fdc474d93f209debf1fc4ea77765a669dcb7676db31b4d8a0a509685bccf374` | `suit_flight_start`, `suit_flight_loop`, `suit_afterburner_start`, `suit_afterburner_loop`, `suit_missiles` (×3 staggered) | mid-pack trims (1.2–3.2 s offsets), lowpass 3.6–6.5 kHz, loops tail-crossfaded seamless at the synth loop duration, gain 0.55–1.15 |
| `spaceEngineSmall_000.ogg` | `2bec8ff75d81f0c37a6b78bd63beea6c70375e49ee30b0bbe7f38d654d576831` | `suit_flight_start`, `suit_flight_loop`, `suit_afterburner_loop` | lowpass 2.4–2.8 kHz engine body under the jet wash, seamless-crossfaded in loops, gain 0.26–0.34 |
| `laserLarge_001.ogg` | `e678aca631495b7dfef4ac625f0349875ccac81a60f538d530e072241af3e4bd` | `suit_pulse` (repulsor), `feat_core_beam`, `suit_ult_fire` | chosen for the lowest spectral centroid of the laserLarge set (least retro-arcade); pitch 0.72–0.96, lowpass 7–9 kHz, gain 0.70–1.15 over attenuated synth zap/sub |
| `laserSmall_002.ogg` | `e70139466c3e801358c9041ee17db7ff82c0e9a9cdf44647ad0ea6b9f8458f63` | `suit_feature` (generic cast) | stereo→mono downmix, pitch 0.92, lowpass 8 kHz, gain 1.45 |
| `forceField_001.ogg` | `5574e69dd04e5f59322c5ddffde5978f077b09170ae5e29cec0bd9901828cd90` | `suit_shield` | trim 0–0.90 s, pitch 0.94, lowpass 3 kHz, gain 0.58 |
| `explosionCrunch_000.ogg` | `4b597d658d0ae101f0a030fbeea5fc3a4292ab85f017470a8254a8e7959cbd69` | `suit_ult_fire` | pitch 0.88, lowpass 5 kHz, gain 0.95 under synth boom |

19 output files changed; event names, `sounds.json`, subtitles,
registry and Java playback are unchanged (same durations except
`suit_fold` 1.51→1.58 s impact tail). Everything else (73 files:
all move/feature signatures, UI, warnings, steps, other powers)
remains 100% original synthesis.

## Evaluated but NOT used

- **Kenney "Digital Audio"** (https://kenney.nl/assets/digital-audio,
  CC0 verified on page + in-zip `License.txt`; zip SHA-256
  `24e6ce28b76a6d8c89cff4d331e0965ff5c3de8a73c612028e9d363cc64e4f06`):
  downloaded and analysed, but its phaser/powerUp/zap timbres read
  retro-arcade next to the suit synth, so nothing from it ships.
- **Oddwave "Signal Forge"** (itch.io): not downloaded/used;
  Kenney covered every needed layer with a cleaner licence trail.

## Regenerating

The raw pack is deliberately **not** in this repo. To rebuild the
blended files, download the official zip above, unzip it, then:

```bash
python3 tools/make_sounds.py --kenney-dir /path/to/unzipped-pack
# or: OMNI_KENNEY_SFX_DIR=/path/to/unzipped-pack python3 tools/make_sounds.py
# subset: add --only suit_pulse,suit_shield,...
```

Without the pack dir the script keeps the shipped blended `.ogg`
files untouched (it never silently downgrades them to synth-only)
and regenerates only the pure-synth sounds. If you add/change a
blend, update the table above in the same commit.
