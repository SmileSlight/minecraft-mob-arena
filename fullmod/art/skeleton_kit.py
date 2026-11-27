"""Author the skeleton's bone recurve and its articulated equipment textures (Pillow)."""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena"
WEAPON = "item/weapon/skeleton"
CLOTH, SHADE, BONE, IVORY, GOLD, TEAL = "#283038", "#776f61", "#c6bea4", "#eee8ca", "#bc9053", "#639393"


def save_json(path, obj):
    file = ROOT / (path + ".json")
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")


def save_png(path, image):
    file = ROOT / ("textures/" + path + ".png")
    file.parent.mkdir(parents=True, exist_ok=True)
    image.save(file)


def bow_texture(charged):
    # Eight visible material swatches share one sprite; model UVs stay the same through every frame.
    img = Image.new("RGB", (32, 16))
    draw = ImageDraw.Draw(img)
    colors = ["#cdb99a", "#eee1c6", "#493929", "#836647", TEAL,
              "#f5d77b" if charged else "#a78c68",
              "#fff5ba" if charged else "#c7ba9f", "#c9f2e4" if charged else "#cec6b7"]
    for i, color in enumerate(colors):
        x, y = (i % 4) * 8, (i // 4) * 8
        draw.rectangle((x, y, x+7, y+7), fill=color)
        rgb = tuple(bytes.fromhex(color[1:]))
        for k in range(6):
            delta = 10 if k % 2 else -12
            shade = tuple(min(255, max(0, v + delta)) for v in rgb)
            px, py = x + (i*5+k*3) % 7, y + (k*3) % 8
            draw.line((px, py, px+1, py), fill=shade)
    return img


def bone_bow(draw, nocked, recoil):
    elements = []

    def box(center, size, material, angle=0):
        a = [round(c-s/2, 3) for c, s in zip(center, size)]
        b = [round(c+s/2, 3) for c, s in zip(center, size)]
        u, v = (material % 4)*4, (material // 4)*8
        face = {"texture":"#surface", "uv":[u, v, u+4, v+8]}
        elem = {"from":a,"to":b,"faces":dict.fromkeys(("down","up","north","south","west","east"),face)}
        if angle:
            elem["rotation"] = {"origin":[round(c,3) for c in center], "axis":"x", "angle":round(angle,3)}
        elements.append(elem)

    def spar(x, a, b, width, thickness, material):
        y, z = (a[0]+b[0])/2, (a[1]+b[1])/2
        dy, dz = b[0]-a[0], b[1]-a[1]
        box((x,y,z),(width,math.hypot(dy,dz)+.06,thickness),material,math.degrees(math.atan2(dz,dy)))

    # Item-local forward is -Z. Tension bends both recurved limbs, moving the nocks toward +Z.
    grip, arrow_y, arrow_x = 7.35, 8.65, 8.85
    box((8,8,grip),(1.4,4.6,1.65),2)
    for y in (6.15,6.85,7.55,8.25,8.95,9.65):
        box((8,y,grip),(1.49,.25,1.71),3 if 6.8 < y < 9.5 else 5,-7)
    nock_z = 12 + draw*6.6 + recoil
    for sign in (1,-1):
        limb = [(8+sign*1.85,grip), (8+sign*4,6.65+draw*.35),
                (8+sign*7.25,7.25+draw*1.05),(8+sign*(9.7-.5*draw),9.25+draw*1.6),
                (8+sign*(10.8-.83*draw),12+draw*1.7)]
        for i, (a,b) in enumerate(zip(limb,limb[1:])):
            spar(8,a,b,1.55-.17*i,1.65-.21*i,0 if i != 2 else 1)
            spar(8,(a[0],a[1]-.5),(b[0],b[1]-.5),1.03-.1*i,.53,2)
        tip = limb[-1]
        box((8,*tip),(1.15,.78,1.22),5)
        spar(8,tip,(arrow_y,nock_z),.19,.19,6)
        box((8,limb[2][0],limb[2][1]),(1.36,.65,1.60),5,-sign*14)
    if nocked:
        length=15.6
        box((arrow_x,arrow_y,nock_z-length/2),(.36,.36,length),3)
        for z in (nock_z-.65,nock_z-1.45):
            box((arrow_x,arrow_y,z),(.92,.78,.85),7)
        box((arrow_x,arrow_y,nock_z-length+.5),(1.12,.63,1.65),0)
        box((arrow_x,arrow_y,nock_z-length-.60),(.62,.42,.95),1)
        box((arrow_x,arrow_y,nock_z-length-1.20),(.26,.26,.55),1)
        box(((arrow_x+8)/2,arrow_y,nock_z),(.98,.28,.36),6)
    return elements


def bows():
    save_png(WEAPON+"/marrow",bow_texture(False))
    save_png(WEAPON+"/marrow_charged",bow_texture(True))
    def transform(rotation,translation,scale):
        return dict(rotation=rotation,translation=translation,scale=[scale]*3)
    display = {"gui":transform([8,72,-23],[0,0,0],.63),"ground":transform([0,0,85],[0,2,0],.53),
               "fixed":transform([0,78,-17],[0,0,0],.67)}
    for side, sign in (("righthand",1),("lefthand",-1)):
        display["thirdperson_"+side]=transform([0,0,-4*sign],[0,1,0],.80)
        display["firstperson_"+side]=transform([0,7*sign,-11*sign],[-.9,.95,.2],.65)
    for i,(draw,nocked,recoil) in enumerate([(0,False,0),(.05,True,0),(.38,True,0),(.72,True,0),
                                              (1,True,0),(0,False,-1.4),(.06,False,.7)]):
        name = "idle" if i==0 else f"attack_{i-1}"
        charged = "charged" if i==0 else f"charged_attack_{i-1}"
        save_json("models/"+WEAPON+"/"+name,{"ambientocclusion":False, "display":display,
                  "textures":{"surface":"mobarena:"+WEAPON+"/marrow","particle":"#surface"},
                  "elements":bone_bow(draw,nocked,recoil)})
        save_json("models/"+WEAPON+"/"+charged,{"parent":"mobarena:"+WEAPON+"/"+name,
                  "textures":{"surface":"mobarena:"+WEAPON+"/marrow_charged"}})


def armor():
    # Vanilla humanoid equipment has independent head, body, arm, and leg UV islands.
    # Transparent gaps between the plates expose the underlying player model.
    outer=Image.new("RGBA",(64,32))
    d=ImageDraw.Draw(outer)
    d.rectangle((8,0,23,7),fill=SHADE)
    d.rectangle((9,1,14,7),fill=BONE)
    d.rectangle((16,1,22,6),fill=CLOTH)
    d.rectangle((0,8,31,14),fill=BONE)
    d.rectangle((0,8,31,9),fill=IVORY)
    d.rectangle((0,11,3,14),fill=SHADE)
    d.rectangle((20,11,31,14),fill=SHADE)
    # Brow, shadowed double socket, nose and three jaw teeth on the eight-pixel front face.
    d.line((8,9,11,10), fill=SHADE); d.line((12,10,15,9),fill=SHADE)
    d.rectangle((8,11,10,12),fill=CLOTH); d.rectangle((13,11,15,12),fill=CLOTH)
    d.point((9,12),fill=TEAL); d.point((14,12),fill=GOLD); d.point((12,13),fill=CLOTH)
    d.line((9,14,14,14),fill=SHADE)
    for x in (9,11,13): d.point((x,15),fill=IVORY)
    d.line((0,9,7,12),fill=TEAL); d.line((16,12,23,9),fill=TEAL)
    # Chest ribs/cross-body leather sling, shoulder caps, open elbow and forearm wrappings.
    d.rectangle((20,16,35,19),fill=TEAL)
    d.rectangle((16,20,39,30),fill=CLOTH)
    for x in (20,32):
        d.line((x+3,20,x+3,28),fill=BONE)
        for y in (21,24,27):
            d.line((x,y,x+3,y+1),fill=IVORY); d.line((x+4,y+1,x+7,y),fill=BONE)
    d.line((20,20,27,28),fill=SHADE,width=2); d.point((24,24),fill=GOLD)
    d.rectangle((16,29,39,30),fill="#694f39"); d.rectangle((23,29,24,30),fill=GOLD)
    d.rectangle((44,16,51,19),fill=BONE); d.rectangle((40,20,55,22),fill=IVORY)
    d.line((40,22,55,22),fill=SHADE); d.rectangle((40,23,55,24),fill=TEAL)
    d.rectangle((40,27,55,30),fill=SHADE); d.line((40,28,55,28),fill=BONE)
    d.rectangle((0,28,15,31),fill="#473d36"); d.line((0,28,15,28),fill=GOLD)
    d.rectangle((5,30,7,31),fill=BONE); d.rectangle((4,16,11,19),fill=SHADE)
    inner=Image.new("RGBA",(64,32))
    leg=ImageDraw.Draw(inner)
    leg.rectangle((0,20,15,31),fill=CLOTH); leg.rectangle((4,16,11,19),fill=CLOTH)
    leg.rectangle((16,26,39,31),fill="#473d36");leg.line((16,27,39,27),fill=GOLD)
    leg.polygon([(4,20),(7,20),(7,22),(5,24),(4,23)],fill=BONE)
    leg.line((5,24,5,30),fill=IVORY); leg.line((6,25,6,30),fill=SHADE)
    leg.line((0,25,15,25),fill=TEAL);leg.line((0,29,15,29),fill="#695541")
    for kind,img in (("humanoid",outer),("humanoid_leggings",inner)):
        save_png("entity/equipment/"+kind+"/marrow_ranger",img)
    save_json("equipment/marrow_ranger",{"layers":{k:[{"texture":"mobarena:marrow_ranger"}]
              for k in ("humanoid","humanoid_leggings")}})
    icons = {
        "cowl":["  BBBB  "," BIIIIB ","BIISSIIB","BB..B..B"," BBB.BB ","  BIBI  "],
        "harness":["BB    BB","IBBBBBBI"," IBSSBI "," BBIBBB "," BSBBSB ","  GGGG  "],
        "greaves":[" GGGGGG "," BBBBBB "," BBBBBB "," BB  BB "," IB  BI "," SB  BS "],
        "boots":[" BB  BB "," BI  IB "," GG  GG "," BB  BB ","IBB  BBI","SSS  SSS"]}
    for name,rows in icons.items():
        icon=Image.new("RGBA",(16,16))
        painter=ImageDraw.Draw(icon)
        for y,row in enumerate(rows):
            for x,c in enumerate(row):
                if c!=' ': painter.rectangle((x*2,y*2+2,x*2+1,y*2+3),fill={
                    'B':BONE,'I':IVORY,'S':SHADE,'G':GOLD,'.':CLOTH}[c])
        key="item/costume/"+name
        save_png(key,icon)
        save_json("models/"+key,{"parent":"minecraft:item/generated","textures":{"layer0":"mobarena:"+key}})
        save_json("items/costume/"+name,{"model":{"type":"minecraft:model","model":"mobarena:"+key}})


if __name__ == "__main__":
    bows()
    armor()
