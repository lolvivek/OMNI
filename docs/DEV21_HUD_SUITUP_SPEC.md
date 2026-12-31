# CANCELLED HUD spec — user: no HUD changes; keep dev20 HUD exactly (suit-up part only used)

Owner direction (2026-12-27): reference video
https://youtu.be/r_5QjscMdak — **take the HUD style, the cool
suit-up animation feel, and the first-person inside-helmet
blue GUI. Do NOT take that mod's mechanism.** Original Omni
art/code/text only: no copied HUD art, icons, names, sounds,
models or layout pixel-for-pixel. This file is the builder
brief; reference analysis + access status live in
`docs/reference-research/VIDEO_R5QJSCMDAK_QUALITY_NOTES.md`.

## The player moment

Faceplate snaps shut -> world briefly darkens inside the
helmet -> a blue scan line sweeps the visor -> panels blink
in one by one -> "SUIT ONLINE" -> clean blue HUD lives at
the screen edges. Suit-up in third person reads the same:
plates fly in, lock with servo clicks, core ignites, visor
eyes light last. Inside the helmet must feel like a machine
waking up, not boxes pasted on the screen (owner: current
HUD "feels off", right-side column read as a business chart).

## Palette (original, code-drawn, no textures needed)

- Panel fill: deep navy `#06121E` at ~55% alpha (see-through,
  never a solid slab).
- Primary line/text: cyan `#7FE7FF` (already VisorHud CYAN).
- Accent/active: electric blue `#2EA8FF`; white `#FFFFFF`
  only for the one highlighted number per panel.
- Dim/inactive: `#3E7E96` (existing CYAN_DIM).
- Amber `#FFAA22` / red `#FF5555` ONLY for real warnings
  (low condition, low Power, hostile lock). Green only for
  condition-good. No rainbow, no gold except ult-ready.
- Style: 1px lines, corner brackets instead of full box
  borders, small angled corner cuts, thin tick marks on
  bars. Few-word labels, actual key bindings, "?" help rule
  unchanged. Everything code-drawn with GuiGraphics fills;
  cache strings, no per-frame allocation (dev19 lag lesson).

## First-person inside-helmet frame (NEW)

Only in first person, Battle, suit worn, faceplate CLOSED.
Faceplate open = frame + HUD fully off (owner rule stands).

- Stepped dark visor edge: translucent near-black border
  hugging the outer 3-6% of the screen, heavier at corners,
  thin cyan pinstripe just inside it. Centre stays 100%
  clear; never cover crosshair, hotbar or held item.
- Top brow shadow slightly deeper; bottom chin shadow
  shallow. Left/right edges taper (stepped pixels, Minecraft
  feel, no smooth curves).
- Subtle blue tint wash at very low alpha over the whole
  view while closed (like looking through tinted glass);
  keep it weak enough that night/caves stay readable.
- Frame scales with GUI width/height, identical read at
  GUI scale 2 and 3; hide with F1 like vanilla HUD.

## HUD layout (keeps owner-locked positions, new skin)

```
+----------------------------------------------------------+
| [X 2000 Y 100 Z 2000]        ^ compass ^     [target]    |
|  Overworld - Badlands                        [controls]  |
|                                                          |
| SUIT 100%                                                |
| [====----]  Hover                     (scanner brackets) |
|                                                          |
|                                    + crosshair brackets  |
|                                                          |
|                                    [slots auto-hide]     |
|                                    [power|] [dust]       |
+----------------------------------------------------------+
```

- Top-left: coordinates + dimension/biome (existing data,
  corner-bracket panel, no slab).
- Top-centre: thin compass strip with cardinal ticks,
  heading tick centre; capped width so it never touches
  the side panels at GUI 3.
- Top-right: look-at target (name / one detail line),
  controls hint under it, fading out after a few seconds
  and waking on state change (existing behaviour, new skin).
- Left-middle: SUIT condition % (biggest number on screen),
  segmented condition bar, situation word under it
  (Hover/Flying/Afterburner/Descending/Grounded/Casting/
  Dead suit), last-hit line expiring as today. While flying
  add one small line: speed + altitude. Nothing else.
- Centre: small cyan crosshair corner brackets that expand
  slightly over a valid target; scanner hostiles get corner
  brackets + distance, capped and throttled as today
  (5x/s refresh, reused list — do not regress dev19).
- Bottom-right: ability slots MINIMAL — small icons, no
  tall chart column look; whole cluster auto-hides when
  idle, wakes on select/cast/cooldown-ready/low Power.
  Slim vertical Power bar + dust count stay, same wake rule.
- Warnings: one centred-top pill only when real (low
  condition / low Power / dead suit exit hint), amber/red
  border, few words.

## Boot sequence (faceplate close + suit-up finish)

Total ~0.8s, skippable by gameplay (never blocks input):

1. Faceplate shuts: frame edges slide/fade in (4 ticks),
   brief darkening, servo sound (existing faceplate sound).
2. Blue scan line sweeps top->bottom once (~8 ticks),
   panels blink in staggered: coords -> condition ->
   target/controls -> slots/power (2 ticks apart).
3. Tiny calibration readout in condition panel counts
   0->100% during the sweep, then settles to real SUIT %.
   One "SUIT ONLINE" pill centre-top, fades in 1s.
4. Reverse on open: HUD dies instantly with the plate
   (no lingering panels over the real face view).

Suit-up (third person, existing 38t assembly clip +
SuitAssemblyVisibility lock ticks — retime only if proof
shows a defect): boots/legs -> body (core ignites on chest
lock, small blue glow pulse) -> arms/gauntlets -> helmet
last -> faceplate swings shut -> visor eyes light. Each
lock: servo click + tiny particle spread (NO impact flash,
owner rule). Player visible every frame, part hides only
when its plate locks (existing invariant, do not break).
First person during suit-up: gauntlets snap on when arm
plates lock (existing SuitHandRenderer gate), helmet frame
drops in at faceplate shut, then boot sequence above.
Fold-away reverses: faceplate opens first, HUD off, plates
leave, body reappears per part (existing fold ticks).

## Not taken / not changed

- No mechanism from the reference mod: no summon/recall
  rules, scan powers, AI assistant, glasses item, energy
  system or suit roster changes. Omni Workshop / Power /
  redstone / universal abilities / Y wheel unchanged.
- No new keybinds. No HUD in Normal mode beyond the small
  Normal pill. Faceplate-open HUD-off rule unchanged.
- Best-9 licence unknown = private dev only, no push.

## Acceptance proof (dev21)

- FP frame strip: faceplate open -> closing -> scan sweep
  -> panels in -> SUIT ONLINE -> live HUD; same at GUI 2/3.
- Third-person assembly frame strip front/side/back +
  fold-away; no invisible frame, eyes light last.
- HUD stills: grounded, hover (speed/altitude line),
  look-at target, low condition warning, slots hidden vs
  woken; no overlap with hearts/hotbar/effect icons.
- Clean proof video: NO F3 debug/pie chart on screen
  (owner called it out); FPS evidence as separate still.
- Tests + dedicated server clean; jar/version bumped;
  honest gaps listed (sounds = owner ears, multiplayer
  view, Epic Fight, Gradle).
