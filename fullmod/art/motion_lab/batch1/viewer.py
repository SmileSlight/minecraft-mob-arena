"""Pack one first-wave offline reviewer without altering the older viewers."""
from __future__ import annotations

import base64
import gzip
import json
from pathlib import Path

from compose import ASSETS, DATA, groups
from .roster import HEROES, LAB, OUT, ROOT

LIB = LAB.parents[2] / "target/motionlab"
TEXTURES = ASSETS / "textures"


def _encoded(blob):
    return base64.b64encode(blob).decode("ascii")


def _png(path):
    return "data:image/png;base64," + _encoded(path.read_bytes()) if path.is_file() else ""


def portrait(hero):
    return (_png(TEXTURES / "gui/costume_portrait" / f"{hero}.png")
            or _png(TEXTURES / "item/portrait" / f"{hero}.png"))


# weapon/*/attack.png is a model UV atlas, not a portrait. Use original
# line art only where there is no authored 2D basic attack artwork.
_GLYPHS = {
    "bow": "M6 7Q27 9 33 33L11 28ZM5 34L32 6M24 7L32 6L31 14M7 28L12 27L11 32",
    "axe": "M6 35L28 5M9 10Q16 15 18 21L29 11L34 14L30 18L26 17L18 26Q9 22 6 14Z",
    "sword": "M7 34L17 24M9 21L20 32M14 24L27 6L35 4L33 12L18 28M24 17L31 9",
    "fist": "M10 33L10 27L5 19L4 12L10 10L12 6L18 6L21 4L26 6L30 7L33 15L31 23L26 28L26 34ZM10 11L12 18M18 6L19 15M26 7L26 15M9 21L22 18L24 23L17 25M12 29L25 30",
    "fire": "M20 4Q25 13 18 18L13 12Q2 29 17 35Q13 29 22 22Q29 28 23 35Q39 29 29 14L27 19Q27 8 20 4Z",
    "trident": "M20 4V36M16 9L20 4L24 9M6 7L9 20L20 25L31 20L34 7M4 12L6 7L11 10M29 10L34 7L36 12",
    "bolt": "M20 3V31M16 8L20 3L24 8M4 11L11 15H29L36 11L35 17L20 26L5 17ZM16 17V33L14 36H26L24 33V17",
    "shift": "M12 5L5 20L12 35M28 5L35 20L28 35M13 19L20 10L27 19L20 29ZM18 19L20 16L22 19L20 22Z",
}
_WEAPONS = {
    "skeleton": ("bow", "#edcc94"), "piglin": ("bolt", "#f9bf54"),
    "piglin_brute": ("axe", "#ffb45c"), "wither_skeleton": ("sword", "#dcaaeb"),
    "zombified_piglin": ("sword", "#e9bd73"), "drowned": ("trident", "#6aeeef"),
    "enderman": ("shift", "#cb9efa"), "blaze": ("fire", "#ffac4a"),
    "warden": ("fist", "#5af2ed"), "zombie": ("fist", "#b9dd82"),
}


def _attack(hero):
    icon = _png(TEXTURES / "item/basic" / f"{hero}.png")
    if icon:
        return icon
    glyph, color = _WEAPONS.get(hero, ("fist", "#d4e5e8"))
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 40 40" width="128" height="128">'
           f'<rect x="1" y="1" width="38" height="38" fill="#12222e" rx="4" stroke="{color}" stroke-opacity=".6"/>'
           f'<path d="{_GLYPHS[glyph]}" fill="none" stroke="{color}" stroke-width="1.9" stroke-linecap="round" '
           'stroke-linejoin="round"/></svg>')
    return "data:image/svg+xml;base64," + _encoded(svg.encode())


def _json(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"), allow_nan=False).replace("</", "<\\/")


def _patch(text, before, after):
    if text.count(before) != 1:
        raise ValueError(f"Changed motion studio template hook: {before}")
    return text.replace(before, after)


def _controls():
    script = (LAB / "skeleton_view.js").read_text("utf8")
    insert = (ROOT / "viewer_filter.js").read_text("utf8")
    for before, after in (
        (" function makeList(){", insert + "\n function makeList(){"),
        ("   if(source!==data)makeList();", "   if(source!==data){makeList();prepareFilter()}"),
        ("   if(rows[which])rows[which].prepend", "   applyFilter();\n   if(rows[which])rows[which].prepend"),
        ("if(editor.active||!rows[which]||!list.clientHeight)", "if(editor.active||!rows[which]||rows[which].hidden||!list.clientHeight)"),
        ("open(order[(order.indexOf(which)+by+order.length)%order.length])",
         "const at=order.indexOf(which);open(at<0?order[by>0?0:order.length-1]:order[(at+by+order.length)%order.length])"),
        ("if(cycling){t=0;play(true);aside.classList.remove('show')}",
         "if(cycling){if(!order.includes(which))open(order[0]);t=0;play(true);aside.classList.remove('show')}else applyFilter()"),
        ("if(!gunner&&name==='技能')items.sort((a,b)=>rank(a)-rank(b));", ""),
        ("(gunner?'弩手':'弓手')", "CATALOG[key].weapon"),
        ("if(gunner&&which>=7&&clip.effect)", "if(which>=7&&clip.effect)"),
        ("c=>c.skillId===clip.skillId", "c=>c.id===clip.skill||c.skillId===clip.skillId"),
        ("if(!next||next.id==='respawn'", "if(!next||next.id==='revive'||next.id==='respawn'"),
    ):
        script = _patch(script, before, after)
    return script


def _page(hero):
    back = (f'<a id="switchStudio" class="studioLink" href="../MobArena-Motion.html#{hero}">'
            f'<img data-hero="{hero}" alt="">切换英雄<span>{len(HEROES)} 位</span></a>'
            '<div id="motionFilter"><select id="motionGroup" aria-label="分类筛选"><option value="">全部动作</option></select>'
            '<input type="search" id="motionSearch" placeholder="搜索动作" aria-label="搜索动作或技能键" autocomplete="off">'
            '<button id="clearFilter" title="清除筛选" aria-label="清除筛选" disabled>×</button></div>')
    page = (LAB / "review.html").read_text("utf8")
    for before, after in (
        ("<!--STUDIO_LINK-->", back),
        (" build();select(i,true);", " const chosen=data.clips.findIndex(c=>c.id===requested);"
         "if(route==='action'&&chosen>=0)i=chosen;build();select(i,true);"),
        ("const studioEdition=solo?(studioHero==='skeleton'?'skeleton-v2':studioHero+'-v1'):null;",
         "const studioEdition='batch1-'+studioHero+'-v1';"),
        ("(nodes[b.parent]||player).add(o);nodes[name]=o;",
         "(nodes[b.parent]||player).add(o);o.userData.transient=projectile.test(name)||!!o.parent.userData.transient;nodes[name]=o;"),
        ("if(studioHero==='pillager')player.traverse", "if(solo)player.traverse"),
        ("o.isMesh&&!projectile.test(o.parent.name)", "o.isMesh&&!o.parent.userData.transient"),
        ("!o.isMesh||projectile.test(o.parent.name)", "!o.isMesh||o.parent.userData.transient"),
        ("if(studioHero==='pillager'&&projectile.test(bone.name))", "if(bone.userData.transient)"),
        ("|^fx_|^bolt_", "|^fx_|^bottle$|^coin$|^shadow_brick$|^bolt_"),
        ("v.when+' · 无独立动作'", "v.when||''"),
        ("例如：弓弦松开后，肩膀回得太快。", "例如：出手后，肩膀回得太快。"),
        ("查找骨骼，如手、弓、手腕", "按名称查找骨骼"),
    ):
        page = _patch(page, before, after)
    return page


def publish(hero, directory):
    """Build the offline editor from final Blender readback in batch1/."""
    if hero not in HEROES:
        raise ValueError(f"Not in batch one: {hero}")
    directory = Path(directory)
    src = json.loads((OUT / "final" / f"{hero}.json").read_text("utf8"))
    if src["id"] != hero or [c["id"] for c in src["clips"][:7]] != ["idle","move","attack","q","w","e","r"]:
        raise ValueError(f"Invalid hero or shortcut order: {hero}")
    src.setdefault("name", DATA[hero]["name"])
    src.setdefault("hover", groups[hero] in ("flight", "spirits"))
    for i, clip in enumerate(src["clips"]):
        for name, samples in clip["tracks"].items():
            if samples and all(v == samples[0] for v in samples):
                clip["tracks"][name] = samples[:1]
        if i == 2:
            clip["icon"] = _attack(hero)
        elif i in range(3, 7):
            skill = clip.get("skillId") or clip["effect"]["id"]
            clip["icon"] = _png(TEXTURES / "item/skill" / hero / f"{skill}.png")
            if not clip["icon"]:
                raise ValueError(f"Missing active skill icon: {hero}/{skill}")
    portrait_url = portrait(hero)
    if not portrait_url:
        raise ValueError(f"Missing hero portrait: {hero}")
    catalog = {hero: dict(name=src["name"], style=groups[hero], batch=0, portrait=portrait_url,
                          weapon=DATA[hero]["weapon"]["name"])}
    bundles = {hero: _encoded(gzip.compress(_json(src).encode(), compresslevel=5, mtime=0))}
    blend = _encoded((OUT / "blend" / f"{hero}.blend").read_bytes())
    data = (f"const SKELETON_STUDIO=true,STUDIO_HERO={_json(hero)},CATALOG={_json(catalog)},"
            f"LIST={_json([[hero]])},BUNDLES={_json(bundles)};\nconst SKELETON_BLEND=\"{blend}\";")
    sources = {
        "LIB": '/*'+(LIB / "three.LICENSE").read_text("utf8")+'*/\n'+(LIB / "three.min.js").read_text("utf8"),
        "DATA": data,
        "EDITOR_CSS": (LAB / "pose_editor.css").read_text("utf8"),
        "SKELETON_CSS": (LAB / "skeleton_view.css").read_text("utf8")+'\n'+(ROOT / "viewer_filter.css").read_text("utf8"),
        "POSE_EDITOR": "\n".join(((LAB / "bone_labels.js").read_text("utf8"),
                                    (ROOT / "viewer_labels.js").read_text("utf8"),
                                    (LAB / "pose_ik.js").read_text("utf8"),
                                    _patch((LAB / "pose_editor.js").read_text("utf8"),
                                           "label=b=>boneLabel(b,key)", "label=b=>batchLabel(b,key)"))),
        "SKELETON_JS": _controls()+'\n'+(LAB / "skeleton_export.js").read_text("utf8"),
    }
    page = _page(hero)
    for key, value in sources.items():
        page = _patch(page, f"/*{key}*/", value)
    directory.mkdir(parents=True, exist_ok=True)
    target = directory / "MobArena-Motion.html"
    target.write_text(page, "utf8", newline="\n")
    return target
