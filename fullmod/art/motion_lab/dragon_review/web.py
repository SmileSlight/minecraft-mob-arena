"""Add the client's UV-mapped costume to an offline motion reviewer."""
from pathlib import Path


def enhance(page: str) -> str:
    marker = "const dragonTriangles="
    if marker in page:
        return page

    def replace(old, new):
        nonlocal page
        if page.count(old) != 1:
            raise ValueError(f"Missing or ambiguous motion viewer hook: {old!r}")
        page = page.replace(old, new, 1)

    # Decode before the load token is checked. A slow earlier decode must not
    # rebuild the scene after the user has already selected another costume.
    compare = "const actor=await readHero(id,i>=7);" in page
    if compare:
        load = "const actor=await readHero(id,i>=7);"
        replace(load, load + "await dragonTriangles.prepare(actor);")
    else:
        load = "const dt=await readHero(id);"
        replace(load, load + "await dragonTriangles.prepare(dt);")
        # Only authored body surfaces should affect the initial scale and
        # camera. Compare already excludes transient parts from both passes.
        replace(" else box.setFromObject(player,true);",
                " else if(data.triangleAtlas)player.traverse(o=>{if(o.userData.dragonSurface)box.expandByObject(o,true)});"
                "\n else box.setFromObject(player,true);")
        replace("if(!o.isMesh||projectile.test(o.parent.name))return;",
                "if(!o.isMesh||projectile.test(o.parent.name)||(data.triangleAtlas&&!o.userData.dragonSurface))return;")
    # Size the stage for the authored landing point and fit the long shots
    # to one camera for the whole clip. Keep hidden effect bones out.
    replace("base.scale.setScalar(Math.max(1,sy*size.x*.17,sy*size.z*.17));",
            "base.scale.setScalar(Math.max(data.triangleAtlas&&data.hover?6.7/3.34:1,sy*size.x*.17,sy*size.z*.17));")
    if compare:
        replace("if(!o.isMesh||o.parent.userData.transient)return;",
                "if(!o.isMesh||(o.parent.userData.transient&&!(data.triangleAtlas&&data.hover&&/^fx_(fireball|beam|acid_pool)$/.test(o.parent.name))))return;")
        replace(" focusX=focusZ=0;\n setCam();", " if(!data.triangleAtlas)focusX=focusZ=0;\n setCam();")
        replace("makeTranslation(0,-aim,0)", "makeTranslation(-focusX,-aim,-focusZ)")
    else:
        replace(" const times=[];\n for(const c of group||[clip])", """ if(data.triangleAtlas&&data.hover){
   const seen=new Set(meshes);
   player.traverse(o=>{
     if(!o.isMesh||seen.has(o)||!/^fx_(fireball|beam|acid_pool)$/.test(o.parent.name))return;
     if(!o.geometry.boundingBox)o.geometry.computeBoundingBox();
     meshes.push(o);
   });
 }
 const times=[];
 for(const c of group||[clip])""")
        replace("for(const o of meshes)bounds.union", "for(const o of meshes)if(!data.triangleAtlas||o.parent.visible)bounds.union")
        replace("     mat.multiplyMatrices(view,o.matrixWorld);",
                "     if(data.triangleAtlas&&!o.parent.visible)continue;\n     mat.multiplyMatrices(view,o.matrixWorld);")
    replace(" aim=(bounds.min.y+bounds.max.y)*.5;", """ aim=(bounds.min.y+bounds.max.y)*.5;
 if(data.triangleAtlas){
   focusX=(bounds.min.x+bounds.max.x)*.5;
   focusZ=(bounds.min.z+bounds.max.z)*.5;
 }""")
    hook = "function geometry(boxes,object){"
    replace(hook, Path(__file__).with_name("triangles.js").read_text(encoding="utf8") + "\n" + hook)
    replace("scene.remove(player,segments,dots);", "scene.remove(player,segments,dots);dragonTriangles.dispose();")
    replace("player.rotation.x=pi;", "player.rotation.x=pi;dragonTriangles.begin(data);")
    # The native rig includes its own flight height and a shared floor at
    # bind Y=24. Fitting its first frame to the floor would move every clip.
    replace("player.position.y=sy*(-box.min.y+(data.hover?.2*bodyHeight:0));",
            "player.position.y=sy*(data.triangleAtlas?24:-box.min.y+(data.hover?.2*bodyHeight:0));")
    replace("geometry(b.boxes,o)}", "geometry(b.boxes,o);dragonTriangles.attach(b,o)}")
    # Standalone apply() is used by the offline renderer. The live editor
    # waits for its overrides and the action blend before closing seams.
    replace("function apply(c,u){", "function apply(c,u,skinMode='full'){")
    replace("player.updateMatrixWorld(true);\n}\nfunction skeleton()",
            "player.updateMatrixWorld(true);\n if(skinMode!=='defer')dragonTriangles.stitch(skinMode==='bounds');\n}\nfunction skeleton()")
    replace("apply(clip,t);editor.apply(t);if(solo)studio.mixState();",
            "apply(clip,t,'defer');editor.apply(t);if(solo)studio.mixState();dragonTriangles.stitch();")
    page = page.replace("   apply(c,u);", "   apply(c,u,'bounds');")
    replace("if(o.isMesh&&!o.material.isMeshBasicMaterial)",
            "if(o.userData.dragonSurface)o.material=dragonTriangles.materials();"
            "else if(o.isMesh&&!o.material.isMeshBasicMaterial)")

    # A matching action ID permits carrying a text annotation forward, but
    # a bone transform is only meaningful in the same bind space.
    replace("try{motions=JSON.parse(localStorage.getItem(storage)||'{}')}catch{}",
            "const dragonPoses=dragonPoseStore(storage);\n try{motions=dragonPoses.read()}catch{}")
    replace("localStorage.setItem(storage,JSON.stringify(motions))", "dragonPoses.save(motions)")
    replace("if(e.key===storage&&!notSaved)", "if(dragonPoses.watches(e.key)&&!notSaved)")
    replace("motions=JSON.parse(e.newValue);", "motions=dragonPoses.read();")
    replace("else motions[motionId]={hero:key,", "else motions[motionId]={...dragonPoses.tag(motionId),hero:key,")
    replace("safe[id]={hero,heroName:", "safe[id]={...dragonPoses.tag(id),hero,heroName:")
    if not compare:
        replace("if(full)assert(solo?obj.studio===studioEdition:!obj.studio);",
                "if(full)assert(solo?obj.studio===studioEdition||obj.studio==='ender_dragon-v1':!obj.studio);")
    replace("const ids=new Set([...Object.keys(rows),...Object.keys(comments)]);",
            """const incomingPoses=dragonPoses.compatible(rows);
   const oldPoses=Object.keys(rows).length-Object.keys(incomingPoses).length;
   const ids=new Set([...Object.keys(incomingPoses),...Object.keys(comments)]);
   if(oldPoses&&!ids.size){toast('旧末影龙姿势与当前骨架不同，已跳过。');return}""")
    replace("if(Object.hasOwn(rows,id)){", "if(Object.hasOwn(incomingPoses,id)){")
    replace("const r=rows[id];", "const r=incomingPoses[id];")
    replace("+(notSaved?'，存储不足请另行导出':'')",
            "+(oldPoses?'，已跳过 '+oldPoses+' 项旧末影龙姿势':'')+(notSaved?'，存储不足请另行导出':'')")
    return page
