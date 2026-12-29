# Omni — what changed since last push (v3.6.5 → 4.0.0-dev68)

Last public push/release: **v3.6.5** (2026-12-24, GitHub lolvivek/OMNI, protocol 15, no dependencies, 8 powers).
Current local build: **4.0.0-dev68** (protocol 31). Docs/media published
ahead of release; the v4 jar is held until the ARCHEART suit skins
(sourced from [NovaSkin](https://minecraft.novaskin.me/), credit to the
original skin creators) get licence clearance — suit textures are not
in this repository.

## Install (v4 line)
- Minecraft Forge 1.20.1 + **GeckoLib 4.8.6** + **playerAnimator 1.0.2-rc1+1.20**, client AND server, same Omni jar both sides. Dependencies not bundled.

## Headlines
- **9th power ARCHEART**: powered-armor suits (4 suits), Workshop, flight (double-jump start, hover/cruise/afterburner toggle, particle thrusters from boots/palms), Repulsor/missiles/Twin Beam + per-suit slot-4/ult, builder-locked suits (no sharing, even between ARCHEART users), redstone/thunder charging, faceplate, km/h speed HUD.
- **No mastery gating**: all abilities/passives/ult immediate on gaining a power. Stats simplified: Strength/Speed/Stamina/Power/HP. Level-up text exactly `Level up (lvl)`.
- **Awakening screen**: chat clean, origin-true-form pixel animation (phoenix, living storm, void being, huge rock, real Warden, snow on title, vines over title, soul spirit, armored suit), themed backdrop, coloured/textured OK, stays until OK.
- **K menu Origin page**: full dramatic origin story per power, then `Story ends..` + plain numbered passives with how to use, textured passive headings. ALL UNLOCKED text removed.
- **Icons**: all 9 power + 60 ability icons remade glossy pixel emblems, readable at HUD size.
- **Passives for every power** (cook/torch/light + aim+sneak extinguish, electric charge toggle, Enderman eye-safe, earth path, Warden sense, freeze immunity, forest healing, Soul Sword, Core Link).

## Per-power changes
- THE WARDEN: wiki-scale form ~200 HP, attack-button fist 30, Super Punch 30–44, shield disable 5s, sonic ignores armor, knockback immune; old black vision restored, mobs+players red glow vision-only to 60 blocks; slot 2 = Sculk Shockwave (10 blocks) replacing Carry.
- TITANFIST: Earth Wall 1s cooldown, Boulder 8s, path damage + small destruction.
- SOULFORGE: spectral hands anatomy/placement fixed, palms face look, ult level-aim fixed, villager pass-through damage fixed.
- UMBRA: Blink pitch-down teleport fixed. TEMPEST: unlimited Storm Fly, thunder hits feet.
- Yellow outline ult-only universal. PYREHEART fire visible with particles off; rest old effects.

## Fixes/audit
- Whole-mod audit + ECC double-activation hunt: ability attacker/PvP credit, lightning dedupe, packet/debounce guards, suit-switch Battle block, command-switch stow, dead suits/assets removed.
- 1038 unit tests pass (dev68); dedicated server booted exact dev68 jar both sides.

## Known gaps (honest)
Two-client multiplayer, Spectral Hands grab/throw live, Epic Fight/PvP balance, user-PC Gradle, notification sound by ear, Boulder centre-line retest — unproven. Modrinth v3.6.5 staff-unlisted (AI icon) — needs hand-made icon + resubmit.
