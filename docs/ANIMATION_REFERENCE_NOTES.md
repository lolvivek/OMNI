# Animation reference notes (dev24)

Public references studied (style/timing only, original
implementation, no copied assets/models/sounds/names):
repulsor palm-forward glow-build discharge with recoil and
off-arm counterbalance; palm stabilisers pointed down/out in
hover while boots provide lift; three-point landing (fist
down, opposite arm back/up, head down then snap up, dust
ring); suit-up boots/legs -> torso/core -> arms -> helmet
last, eyes light at faceplate shut; missile pods stagger
launches with smoke and body jolt per launch.

Implemented: suit_hover/takeoff/landing/slam/suitup clips
(tools/make_suit_body_animations.py), cast envelope recoil
settle, repulsor recoil kick + discharge/impact rings,
missile launch jolts + per-pod whoosh/smoke, landing dust
ring, suit-up body pose. Twin charge/spiral unchanged
(owner-approved concept). Idle stays pure Minecraft stance.
