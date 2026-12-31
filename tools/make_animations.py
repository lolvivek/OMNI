#!/usr/bin/env python3
"""Generate Blockbench-format animation JSON for every Omni clip.
Source of truth: AnimClips.java table (mirrored here).
Output: docs/animations/<move>.animation.json + omni_player.bbmodel
Open in Blockbench (File > Open) to edit keyframes visually."""
import json, os, re
src = open('src/main/java/com/omni/power/AnimClips.java').read()
clips = re.findall(r'add\("([^"]+)", CastType\.(\w+), ([\d.]+)f, (-?[\d.]+)f, ([\d.]+)f, (-?[\d.]+)f(?:, 0x[0-9A-Fa-f]+)?\)', src)
dur = {'RAISE':10,'BUFF':12,'CHARGE':20,'PUNCH':18,'POINT':12,'PUSH':16,'SLAM':18,'SPREAD':22,'PULL':18,'SPIN':14,'SKY':20,'ROAR':20,'GROW':24,'THROW':16,'CATCH':12,'GRAPPLE':18}
os.makedirs('docs/animations', exist_ok=True)
bb_animations=[]
for move, typ, amp, twist, crouch, lean in clips:
    amp,twist,crouch,lean = map(float,(amp,twist,crouch,lean))
    d = dur[typ]/20.0
    def kf(t, rot=None, pos=None):
        k={"time":round(t,3),"interpolation":"catmullrom"}
        if rot: k["rotation"]=[round(x,2) for x in rot]
        if pos: k["position"]=[round(x,2) for x in pos]
        return k
    deg=57.2958
    anim={"format_version":"1.8.0","animations":{move.lower().replace(' ','_'):{
      "loop":False,"animation_length":round(d,3),
      "bones":{
        "body":{"keyframes":[kf(0,[0,0,0]),kf(d*0.2,[-lean*deg*0.4,-twist*deg*0.6,0]),kf(d*0.5,[lean*deg,twist*deg,0]),kf(d,[0,0,0])]},
        "head":{"keyframes":[kf(0,[0,0,0]),kf(d*0.5,[lean*deg*0.5,-twist*deg*0.65,0]),kf(d,[0,0,0])]},
        "rightArm":{"keyframes":[kf(0,[0,0,0]),kf(d*0.35,[-90*amp,0,15]),kf(d*0.6,[-150*amp,0,30]),kf(d,[0,0,0])]},
        "leftArm":{"keyframes":[kf(0,[0,0,0]),kf(d*0.35,[-60*amp,0,-20]),kf(d*0.6,[-120*amp,0,-35]),kf(d,[0,0,0])]},
        "rightLeg":{"keyframes":[kf(0,[0,0,0]),kf(d*0.5,[-(20+crouch*60),0,-6]),kf(d,[0,0,0])]},
        "leftLeg":{"keyframes":[kf(0,[0,0,0]),kf(d*0.5,[(16+crouch*45),0,6]),kf(d,[0,0,0])]},
        "root":{"keyframes":[kf(0,pos=[0,0,0]),kf(d*0.5,pos=[0,-crouch*16,0]),kf(d,pos=[0,0,0])]},
      }}}}
    name=move.lower().replace(' ','_')+'.animation.json'
    json.dump(anim, open(f'docs/animations/{name}','w'), indent=1)
    bb_animations.append((move.lower().replace(' ','_'), d,
        anim['animations'][move.lower().replace(' ','_')]['bones']))
# Blockbench player rig (dev34): real vanilla-proportion
# cubes + nested bone hierarchy + every cast clip embedded
# as bone animators, so File > Open in Blockbench shows a
# posable player with animations, not an empty outliner.
# Runtime cast poses stay procedural (CastPose.java); this
# file is the visual authoring/inspection source. Edit
# keyframes here to FIND a pose, then port the numbers to
# CastPose key tracks (degrees -> radians) and re-run this
# script so docs never drift from the AnimClips table.
import uuid as _uuid
def _u(name):
    return str(_uuid.uuid5(_uuid.NAMESPACE_URL, 'omni:' + name))
# name, parent, pivot, cube from, cube to (vanilla 32u player)
parts = [
    ("root", None, [0, 0, 0], None, None),
    ("body", "root", [0, 12, 0], [-4, 12, -2], [4, 24, 2]),
    ("head", "body", [0, 24, 0], [-4, 24, -4], [4, 32, 4]),
    ("rightArm", "body", [-6, 22, 0], [-8, 12, -2], [-4, 24, 2]),
    ("leftArm", "body", [6, 22, 0], [4, 12, -2], [8, 24, 2]),
    ("rightLeg", "root", [-2, 12, 0], [-4, 0, -2], [0, 12, 2]),
    ("leftLeg", "root", [2, 12, 0], [0, 0, -2], [4, 12, 2]),
]
elements = []
groups = {}
for name, parent, pivot, frm, to in parts:
    children = []
    if frm is not None:
        eu = _u('cube:' + name)
        faces = {f: {"uv": [0, 0, 4, 4], "texture": None}
                 for f in ("north", "east", "south", "west",
                           "up", "down")}
        elements.append({"name": name + "_cube", "box_uv": False,
                         "rescale": False, "locked": False,
                         "render_order": "default",
                         "allow_mirror_modeling": True,
                         "from": frm, "to": to, "autouv": 0,
                         "color": 0, "origin": pivot, "faces": faces,
                         "type": "cube", "uuid": eu})
        children.append(eu)
    groups[name] = {"name": name, "origin": pivot,
                    "bedrock_binding": "", "color": 0,
                    "uuid": _u('bone:' + name),
                    "export": True, "mirror_uv": False,
                    "isOpen": True, "locked": False,
                    "visibility": True, "autouv": 0,
                    "selected": False, "children": children}
for name, parent, pivot, frm, to in parts:
    if parent:
        groups[parent]["children"].append(groups[name])
animations = []
for clip_name, length, bones in bb_animations:
    animators = {}
    for bone, track in bones.items():
        keyframes = []
        for k in track["keyframes"]:
            if "rotation" in k:
                x, y, z = k["rotation"]
                keyframes.append({
                    "channel": "rotation", "time": k["time"],
                    "color": -1, "interpolation": "catmullrom",
                    "bezier_linked": True,
                    "bezier_left_time": [-0.1, -0.1, -0.1],
                    "bezier_left_value": [0, 0, 0],
                    "bezier_right_time": [0.1, 0.1, 0.1],
                    "bezier_right_value": [0, 0, 0],
                    "data_points": [{"x": x, "y": y, "z": z}]})
            if "position" in k:
                x, y, z = k["position"]
                keyframes.append({
                    "channel": "position", "time": k["time"],
                    "color": -1, "interpolation": "catmullrom",
                    "bezier_linked": True,
                    "bezier_left_time": [-0.1, -0.1, -0.1],
                    "bezier_left_value": [0, 0, 0],
                    "bezier_right_time": [0.1, 0.1, 0.1],
                    "bezier_right_value": [0, 0, 0],
                    "data_points": [{"x": x, "y": y, "z": z}]})
        animators[_u('bone:' + bone)] = {
            "name": bone, "type": "bone", "keyframes": keyframes}
    animations.append({"name": clip_name, "loop": "once",
                       "override": False, "length": round(length, 3),
                       "snapping": 20, "selected": False,
                       "anim_time_update": "", "blend_weight": "",
                       "start_delay": "", "loop_delay": "",
                       "animators": animators})
bb = {"meta": {"format_version": "4.10", "model_format": "free",
               "box_uv": False},
      "name": "omni_player", "model_identifier": "omni_player",
      "parent": "", "ambientocclusion": True,
      "front_gui_light": False, "visible_box": [1, 1, 1],
      "variable_placeholders": "", "variable_placeholder_buttons": [],
      "timeline_setups": [], "unhandled_root_fields": {},
      "resolution": {"width": 64, "height": 64},
      "elements": elements, "outliner": [groups["root"]],
      "textures": [], "animations": animations}
json.dump(bb, open('docs/animations/omni_player.bbmodel', 'w'), indent=1)
print(f"{len(clips)} animation files + bbmodel rig "
      f"({len(elements)} cubes, {len(animations)} clips)")
