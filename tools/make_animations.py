#!/usr/bin/env python3
"""Generate Blockbench-format animation JSON for every Omni clip.
Source of truth: AnimClips.java table (mirrored here).
Output: docs/animations/<move>.animation.json + omni_player.bbmodel
Open in Blockbench (File > Open) to edit keyframes visually."""
import json, os, re
src = open('src/main/java/com/omni/power/AnimClips.java').read()
clips = re.findall(r'add\("([^"]+)", CastType\.(\w+), ([\d.]+)f, (-?[\d.]+)f, ([\d.]+)f, (-?[\d.]+)f\)', src)
dur = {'RAISE':10,'BUFF':12,'CHARGE':20,'PUNCH':18,'POINT':12,'PUSH':16,'SLAM':18,'SPREAD':22,'PULL':18,'SPIN':14,'SKY':20,'ROAR':20,'GROW':24}
os.makedirs('docs/animations', exist_ok=True)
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
        "rightArm":{"keyframes":[kf(0,[0,0,0]),kf(d*0.35,[-90*amp,0,-15]),kf(d*0.6,[-150*amp,0,-30]),kf(d,[0,0,0])]},
        "leftArm":{"keyframes":[kf(0,[0,0,0]),kf(d*0.35,[-60*amp,0,20]),kf(d*0.6,[-120*amp,0,35]),kf(d,[0,0,0])]},
        "rightLeg":{"keyframes":[kf(0,[0,0,0]),kf(d*0.5,[-(20+crouch*60),0,-6]),kf(d,[0,0,0])]},
        "leftLeg":{"keyframes":[kf(0,[0,0,0]),kf(d*0.5,[(16+crouch*45),0,6]),kf(d,[0,0,0])]},
        "root":{"keyframes":[kf(0,pos=[0,0,0]),kf(d*0.5,pos=[0,-crouch*16,0]),kf(d,pos=[0,0,0])]},
      }}}}
    name=move.lower().replace(' ','_')+'.animation.json'
    json.dump(anim, open(f'docs/animations/{name}','w'), indent=1)
# Minimal bbmodel player rig (bones + cubes) for Blockbench editing
bones=[("root",None,[0,0,0]),("body","root",[0,12,0]),("head","body",[0,24,0]),
 ("rightArm","body",[-6,22,0]),("leftArm","body",[6,22,0]),
 ("rightLeg","root",[-2,12,0]),("leftLeg","root",[2,12,0])]
bb={"meta":{"format_version":"4.10","model_format":"free","box_uv":False},
 "name":"omni_player","model_identifier":"omni_player",
 "outliner":[{"name":n,"origin":o,"children":[]} for n,p,o in bones],
 "elements":[],"textures":[]}
json.dump(bb, open('docs/animations/omni_player.bbmodel','w'), indent=1)
print(f"{len(clips)} animation files + bbmodel rig")
