# Universal iron abilities + hidden wheel (locked 2026-12-27 00:20 IST)

Every ARCHEART suit, regardless of build/features:
1. **Repulsor** — one hand, blue beam, white particles.
2. **Back Missiles** — small missiles launch from the back,
   destroy the aimed blocks (logical destruction, no bedrock).
3. **Twin Repulsor** — both hands, huge repulsor beam.
   **Hold-charge (dev21):** hold cast to charge (both arms
   locked horizontal forward and out so gauntlets clear the
   torso silhouette, SMALL blue-white star motes tightly at
   the wide palm origins - capped <=4/palm, size <=0.056,
   radius <=0.081, life <=10t, never white bubbles - body
   braces/leans, rising charge sound, stages at 14/27/40t),
   release to fire.
   Tap under 8t (0.4s) fizzles free — no fire, no cost, no
   cooldown. Hold 8-40t scales damage/beam/AoE up to full
   at 40t (2s, 1.3x damage, merged beam thickness 2.52,
   sheath diameter ~0.69, visible 26t from the release
   frame, helix strands + spiral motes wrapping outside
   the sheath toward the target, small palm/impact motes,
   no bubbles, no impact flash); holding full
   auto-fires at 100t. Cost + cooldown charged once, on
   release-fire only; death/logout/power switch/Battle
   off/slot switch cancels free. Repulsor stays instant.
   **FP near-camera (QA loop3):** beam width/alpha clamp+
   fade when the origin is near the camera (own first
   person only; TP beam unchanged huge), spiral/charge
   motes angular-size capped small, Repulsor palm/impact
   = small motes (no glow bursts) — no giant white orbs
   FP or TP. See docs/PARTICLES.md.
Flight: existing double-jump controls unchanged.
Later: 9 suits x 2 exclusive abilities each (not dev15 scope).

## Hidden abilities wheel
Radial wheel on a dedicated button, framework for all powers
later. ARCHEART wheel entries:
- **Leave Suit** — suit stays standing in the world as a placed
  suit; anyone sneak+right-click enters it.
- **Faceplate** — open/close toggle (visor HUD closed only).

## Implementation order
Hero suit-as-skin proof first; universal abilities + wheel in
dev scope after hero proof, clean increments, no redesign of
feature system until user approves slot layout.
