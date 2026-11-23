"""Textures for the single-player hero roster. One GUI pixel equals one atlas pixel."""
import json

from skill_hud import png


def fill(image, left, top, right, bottom, color):
    row = bytes(color) * (right-left)
    for y in range(top, bottom):
        image[y][left*4:right*4] = row


def roster_frame(grid):
    width, height = 176, 125
    image = [bytearray(width*4) for _ in range(height)]
    for y in range(height):
        for x in range(width):
            glow = int(8 * (1-abs(x-85)/96)) + max(0, 8-y//5)
            color = (13+glow, 26+glow, 33+glow, 255)
            image[y][4*x:4*x+4] = bytes(color)
    gold = (181,152,88,255)
    rim = (51,86,90,255)
    dark = (24,42,49,255)
    for top in (1,height-3):
        fill(image,3,top,width-3,top+1,rim)
    for left in (1,width-3):
        fill(image,left,3,left+1,height-2,rim)
    fill(image,7,14,width-7,15,rim)
    fill(image,7,14,52,15,gold)
    for x in (4,166):
        fill(image,x,3,x+6,4,gold)
    active = ({r*9+c for r in (1,2,3,4) for c in range(1,8)} | {45,53} if grid else
              {4,11,13,15,20,21,22,23,24,45,47,49,51,53} | set(range(28,44)))
    for slot in active:
        x, y = 7 + 18*(slot%9), 17 + 18*(slot//9)
        fill(image,x,y,x+18,y+18,dark)
        fill(image,x+1,y+1,x+17,y+17,(0,0,0,0))
        fill(image,x,y,x+4,y+1,gold if slot in (4,49) else rim)
        fill(image,x+14,y+17,x+18,y+18,gold if slot in (4,49) else rim)
    return png(image)


def icon(name):
    image = [bytearray(32*4) for _ in range(32)]
    dark, bronze, light = (18,39,45,255),(150,117,65,255),(244,215,144,255)
    teal = (103,200,183,255)
    def rect(x,y,w,h,c): fill(image,x,y,x+w,y+h,c)
    for y in range(3,29):
        inset=max(0,7-min(y-3,28-y))
        rect(3+inset,y,26-2*inset,1,bronze)
        if 4<y<27: rect(5+inset,y,22-2*inset,1,dark)
    if name in ('prev','next'):
        for i in range(7):
            x=(9+i if name=='prev' else 21-i)
            rect(x,15-i,3,3,light);rect(x,15+i,3,3,light)
        rect(12,15,10,3,teal)
    elif name=='book':
        rect(8,9,7,14,light);rect(17,9,7,14,light);rect(15,11,2,14,bronze)
        for y in (12,15,18):
            rect(9,y,5,1,bronze);rect(18,y,5,1,bronze)
    elif name=='choose':
        for i in range(5):rect(8+i,16+i,3,3,teal)
        for i in range(11):rect(12+i,20-i,3,3,light)
    elif name=='level':
        for i in range(7):rect(15-i,8+i,3,3,light);rect(15+i,8+i,3,3,light)
        rect(14,12,5,12,teal)
    elif name=='exit':
        rect(8,8,10,2,light);rect(8,8,2,16,light);rect(8,22,10,2,light);rect(13,15,12,3,teal)
        for i in range(4):rect(20+i,12+i,3,3,light);rect(20+i,18-i,3,3,light)
    else:
        rect(10,14,12,10,bronze);rect(12,8,8,2,light);rect(11,9,2,7,light);rect(19,9,2,7,light);rect(15,17,2,4,dark)
    return png(image)


def add_roster_gui(entries, encode, heroes):
    root = "assets/mobarena/"
    # Miniatures use the very same body/limb geometry as the player's outfit.
    for hero in heroes:
        parts = []
        bounds = []
        for limb in ("body", "left", "right"):
            key = f"item/outfit/{hero}/{limb}"
            source = entries.get(root + "models/" + key + ".json")
            if source:
                parts.append((limb, key))
                for elem in json.loads(source)["elements"]:
                    bounds.extend((elem["from"], elem["to"]))
        if not parts:
            continue
        low = [min(point[i] for point in bounds) for i in range(3)]
        high = [max(point[i] for point in bounds) for i in range(3)]
        scale = round(13.3 / max(high[i]-low[i] for i in range(3)), 4)
        height_offset = round((8-(low[1]+high[1])*.5)*scale, 4)
        models = []
        for limb, key in parts:
            portrait = f"item/roster/portrait/{hero}/{limb}"
            entries[root+"models/"+portrait+".json"] = encode({"parent":"mobarena:"+key,
                "display":{"gui":{"rotation":[8,157,0],"translation":[0,height_offset,0],"scale":[scale]*3}}})
            models.append({"type":"minecraft:model","model":"mobarena:"+portrait})
        entries[root+"items/roster/portrait/"+hero+".json"] = encode({"model":{"type":"minecraft:composite","models":models}})
    providers = [{"type":"space","advances":{"\ue000":-8,"\ue003":-169}}]
    for name, ch in (("index","\ue001"),("hero","\ue002")):
        tex = "gui/roster/"+name
        entries[root+"textures/"+tex+".png"] = roster_frame(name=="index")
        providers.append({"type":"bitmap","file":"mobarena:"+tex+".png","height":125,"ascent":13,"chars":[ch]})
    entries[root+"font/hero_roster.json"] = encode({"providers":providers})
    for name in ("prev","next","choose","locked","level","exit","book"):
        tex = "item/roster/"+name
        entries[root+"textures/"+tex+".png"] = icon(name)
        entries[root+"models/"+tex+".json"] = encode({"parent":"minecraft:item/generated","textures":{"layer0":"mobarena:"+tex}})
        entries[root+"items/roster/"+name+".json"] = encode({"model":{"type":"minecraft:model","model":"mobarena:"+tex}})
