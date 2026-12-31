# Move identity table (dev12)

Every move has its OWN input type, pose clip and
particle/effect signature. No generic same-effect moves:
shared pose *families* (CastType / AnimCategory) are
varied per move by AnimClips (amp/twist/crouch/lean/
charge colour) or per feature (geo part clip + recoil/
hold behaviour), and the server effect/Fx is authored
per move. New moves must add a row here + a clip.

## Timing language (all powers)

Gameplay is instant on the server; the visual catches
up, never delays input.

- **Click**: 2-3t anticipation coil (small, opposite),
  2-3t action snap (easeOutExpo) to an overshoot peak
  at tick 4-6, follow-through settle, eased recover.
- **Charge** (ults whose server effect is scheduled
  ~8t behind gather FX): pose coils while shake + glow
  particles grow (capped, deterministic), release snap
  at tick 8-11. Charge colour = the power's colour.
- **Hold**: clip freezes on its locked tension frame
  (CastPose.holdFrame / suit brace plateau) with capped
  breathing/tremble for exactly the server hold length,
  then the recover tail resumes. `CastAnimPacket.
  holdTicks` / `SuitCastAnimPacket.holdTicks`
  (-1 = until the next cast packet replaces it).
- **Channel**: like hold, but the effect ticks during
  it (beam brace, grapple pull, turret volley, shield
  bubble, heal). Suit geo part clips loop during it.
- **Use**: attack/right-click driven (throw/catch/grab
  of summoned weapons and hands).

Arm sign convention (vanilla): right arm outward
zRot **positive**, left outward **negative**. Arms
never render backwards (clamp +31deg behind torso)
from front/side/back; leg spread right +, left -.

## Powers (40 moves)

### PYREHEART (emberheart, charge 0xFF6A00)
| Move | Input | Pose | Effect identity |
|---|---|---|---|
| Fireball | click | PUSH two-palm thrust | big fireball projectile, explosion + ignites flammables |
| Ember Dash | click | SPIN wings-back | forward dash, ember burst trail |
| Meteor Call | click (sneak = bigger) | SKY call-down | ground target ring, falling meteor, burning crater |
| Magma Eruption | click | PUSH ground-shove | lava pillars erupt around target |
| Inferno Nova | charge ult | SPREAD cross-gather -> explode wide | flame nova, triple rings, vortex, scorch bowl |

### TEMPEST (stormborn, charge 0x4DA6FF, electric blue + small purple accent)
| Move | Input | Pose | Effect identity |
|---|---|---|---|
| Lightning Strike | click | SKY | bolt strikes aim point |
| Thunder Weapon Throw | click throw / click recall / auto catch | THROW / PULL / CATCH (right arm only) | held weapon flies tip-first, smashes, returns to hand |
| Chain Lightning | click | PUSH | arcs jump enemy to enemy |
| Storm Fly | click launch / click end | SPIN launch + held hover pose | thunder launch to ~8-block hover, 12s flight, Sprint surge toward aim, Sneak descend, banked storm-rider pose, low arcs, no jet flames |
| Tempest | charge ult | SKY held call | storm of strikes around a point, strike-point craters |

### UMBRA (voidwalker, charge 0x9B30FF)
| Move | Input | Pose | Effect identity |
|---|---|---|---|
| Blink | click (sneak+aim = mark) | SPIN | teleport to aim; marked target dragged along |
| Shadow Veil | click | BUFF | vanish 12s, mobs lose you |
| Phase Strike | click | SPIN slash-dash | dash through enemies, void slash |
| Void Rift | click | PULL | rift vortex drags enemies in, shreds |
| Void Grasp | click grab + hold state, click throw (sneak = mass) | PULL grip hold -> PUSH throw | void tendrils hold targets, throw impact destroys blocks |

### TITANFIST (stonefist, charge 0xC98A4B)
| Move | Input | Pose | Effect identity |
|---|---|---|---|
| Seismic Slam | click | SLAM overhead crash | ground shockwave around caster |
| Stone Skin | click | BUFF | resistance + absorption, stone shell |
| Earth Wall | click | PUSH | temporary stone wall rises in front |
| Boulder Throw | click rip + hold, attack throw, click drop (sneak = 2x2) | PULL grip hold -> PUNCH throw | real ripped block floats by hand, thrown at crosshair |
| Meteor Fist | click ult | SLAM leap-crash | leap + meteor landing, deepest crater + fissures |

### THE WARDEN (warden, charge 0x2EE6C8)
| Move | Input | Pose | Effect identity |
|---|---|---|---|
| Super Punch | click | PUNCH windup-strike | heavy fist, big knockback |
| Carry | click grab, click throw | PULL | carry a mob/player, throw it |
| Sculk Dive | click (sneak on patch = burrow/emerge) | SLAM | sculk patch + underground dive |
| Darkness Roar | click | ROAR claws-open | darkness + fear around caster |
| Sonic Boom | click ult | PUSH brace | sonic beam tunnel through terrain |

### WINTERFALL (frost, charge 0x9BE7FF)
| Move | Input | Pose | Effect identity |
|---|---|---|---|
| Frost Shard | click | POINT snap-aim | ice crystal shard projectile |
| Ice Dash | click | SPIN | dash leaving ice trail |
| Glacial Prison | click | PUSH | ice cage traps target |
| Ice Spikes | click | SLAM | spike eruption under targets |
| Absolute Zero | charge ult | CHARGE overhead gather -> thrust | blizzard freeze-shatter field |

### HEARTWOOD (wood, charge 0x6FE06F)
| Move | Input | Pose | Effect identity |
|---|---|---|---|
| Wood Whip | **hold** grab, release throw; sneak+**hold** grapple channel | PULL grip hold / GRAPPLE arms-locked-on-vine -> PUSH throw | vine grab/carry/throw; taut vine pulls caster to anchor, W/S/A/D steer |
| Root Trap | click (sneak = mass) | SLAM palms-to-earth | roots burst and trap |
| Poison Bloom | click | BUFF | flower blooms, poison gas bells |
| Wood Build | click place, **hold** repeat-place, double-sneak cycle piece | POINT place | permanent build pieces (wall/ramp/floor/...) |
| Giant Tree | charge ult, click again collapse | GROW crouch -> rise -> branches | 20s tree domain: roots, heal, golden fruit |

### SOULFORGE (spectral, charge 0xC9A7FF lilac)
| Move | Input | Pose | Effect identity |
|---|---|---|---|
| Spectral Spear | click summon, attack throw | PULL summon / THROW | lilac spear in hand, thrown + returns |
| Chakrams | click summon, use shoot (sneak+use both) | SPIN orbit | orbiting chakrams, shot one/both, catch |
| Spectral Hands | click summon, attack punch, **use-hold** grab, release throw | SPREAD summon | giant spectral hands punch/grab/throw chunks |
| Spectral Crossbow | click | POINT aim | crossbow bolt where you aim |
| Spectral Hammer | charge ult | SKY overhead | giant hammer slam, ground-snap crater |

### Shared
| Move | Input | Pose | Effect identity |
|---|---|---|---|
| Heal (H) | **hold** channel | **none** (owner rule: arms stay idle) | low white+gold rising motes only |
| Battle transform (B) | click | ROAR in / BUFF out | form change burst |

## ARCHEART suit features (20 castable)

Pose = Java body clip (SuitPoseMath envelope) + geo
part clip (SuitAnimations cast controller: pods/palms/
shield/visor/core/wings/thrusters). Hold = brace/guard/
lock plateau + looping part clip for the channel.

| Feature | Input | Pose + part clip | Hold | Effect identity |
|---|---|---|---|---|
| Pulse Blast | click | PALM_BLAST + palm_blast | - | hand beam hitscan, cyan line |
| Blink Dash | click | BLINK + blink | - | teleport dash, core collapse-expand |
| Micro Missiles | click | SHOULDER_LAUNCH + shoulder_launch (pods pop) | 16t pods open | lock-on missile burst (+swarm follow-ups) |
| Shield Bubble | click | SHIELD_RAISE + shield_raise (shield plate swings front) | bubble ticks (100/140 x scale) guard held | energy bubble + resistance |
| Heat Beam | click channel-brace | BEAM_BRACE + beam_brace | 12t recoil tremble | orange heat beam, burn + splash |
| Freeze Shots | click | PALM_BLAST + palm_blast | - | travelling freeze shot, slow + freeze |
| Sonic Pulse | click | PALM_BLAST + palm_blast | - | expanding ring knockback |
| Grapple Web | click channel | GRAPPLE + grapple | 20t tension lock | web latch, controlled pull to anchor |
| Boost Burst | click | BLINK + blink | - | thruster dash along aim |
| Rapid Bolts | click channel | PALM_BLAST + palm_blast, recoil pulse per bolt | 18t | 4 re-aimed bolts, 6t apart |
| Lightning Call | click | BEAM_BRACE + beam_brace | 8t till strike | bolt at aim point |
| Energy Spear | click | PALM_BLAST + palm_blast | - | spear flies out and back |
| Wrist Crossbow | click | PALM_BLAST + palm_blast | - | wrist bolt, no arrows used |
| Auto Turret | click channel | SHOULDER_LAUNCH + shoulder_launch loop | 96t pods open | shoulder volley 8 shots / 12t |
| Smoke Bomb | click | BLINK + blink | - | smoke cloud + speed escape |
| Overdrive (ult) | click | OVERDRIVE + overdrive loop | 40t power pose | speed/resistance/strength + heal, gold ring |
| Orbital Strike (ult) | charge channel | SLAM overhead charge, shake grows -> crash at release | 24t telegraph | orbital blast at aim |
| Core Beam (ult) | click channel-brace | BEAM_BRACE + beam_brace | 16t | chest core beam |
| Siege Slam (ult) | charge | SLAM overhead -> crash | 6t dive | ground slam explosion |
| Phase Storm (ult) | click channel | BLINK + blink loop | 60t | 6 phase pulses around caster |

Passives (28) have no cast input: identity is the
always-on effect + visor/HUD readout. Visor/sensor
passives share the SCAN clip (faceplate lift + core
pulse) and heal/chemistry passives the INJECTOR clip
(palm pulse + faceplate dip) if a trigger ever plays
one; always-on passives stay NONE.
