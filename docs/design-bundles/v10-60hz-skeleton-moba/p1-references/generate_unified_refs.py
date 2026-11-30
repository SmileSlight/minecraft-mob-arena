"""Unified Master Prompt Engine (v2) for MobArena 30 Heroes Reference Bible.

Enforces 100% identical layout geometry across every hero via 4 locked templates:
- T1_TURNAROUND : Left 62% [FRONT | SIDE | BACK aligned on one baseline] + Right 38% [Top Box A: Weapon & Hand Grip, Bottom Box B: Full-Bright Emissive & 17-Bone Rig]
- T2_MOTION     : 3 Locked Horizontal Rows:
                  Row 1 (Top 40%, full width): COMPLETE 6-FRAME 60Hz WALK/RUN CYCLE (F1->F2->F3->F4->F5->F6 sequential strip) + 1 Special Stride callout on right
                  Row 2 (Middle 30%, 50/50 split): [2A/2B Dual Idle: Relaxed vs Combat Ready] | [3A/3B/3C Basic Attack 3-Beat]
                  Row 3 (Bottom 30%, full width): [4. Seamless Pose Bridge & L3/L4 Mask: Move/AA -> 60ms Snapshot Blend -> Skill Windup]
- T3_VFX_QW     : Strict 3 rows x 3 columns equal bordered panel grid (NO left icon sidebar, NO title banner!):
                  Row 1: [P-1] -> [P-2] -> [P-3] (Passive)
                  Row 2: [Q-1 Indicator & Windup] -> [Q-2 Active/Flight] -> [Q-3 Impact/Dissipation]
                  Row 3: [W-1 Indicator & Windup] -> [W-2 Active VFX] -> [W-3 Secondary/Impact]
- T4_VFX_ER     : Strict 2 rows x 3 columns equal large bordered panel grid (NO left icon sidebar, NO title banner!):
                  Row 1: [E-1 Indicator & Windup] -> [E-2 Main Action VFX] -> [E-3 Bind/Reload/Return VFX]
                  Row 2: [R-1 Telegraph & Windup] -> [R-2 Ultimate Main VFX] -> [R-3 Impact & Dissipation]

Also stamps a pixel-identical 48px Chinese+English Studio Specification Header Bar at the top (1536x1072 final)
using Microsoft YaHei Bold so all 30 heroes share an identical art-bible frame with zero garbled text.
"""
import concurrent.futures
import shutil
import subprocess
import sys
import time
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

GEN_SCRIPT = r"C:\Users\Administrator\.gemini\config\skills\openai-gpt-image\scripts\generate_image.py"
BRAIN_DIR = Path(r"C:\Users\Administrator\.gemini\antigravity\brain\eaa5c0a1-bc65-4369-9d21-2c8be4171aea")
REPO_REF_DIR = Path(r"F:\chatgpt\minecraft-mob-arena\docs\design-bundles\v10-60hz-skeleton-moba\p1-references\batch1")
RAW_DIR = BRAIN_DIR / "scratch" / "p1b1_v2_raw"
REPO_REF_DIR.mkdir(parents=True, exist_ok=True)
RAW_DIR.mkdir(parents=True, exist_ok=True)

# =============================================================================
# LOCKED MASTER TEMPLATE WRAPPERS (CHARACTER-FOR-CHARACTER UNIFORM STRUCTURE)
# =============================================================================

VOXEL_CORE = (
    "Authentic blocky articulated Minecraft voxel character & VFX style (17-bone multi-jointed blocky limbs with clear elbow, knee, hip, waist, and neck joints, "
    "crisp 16x16 pixel-art textures, sharp voxel edges — STRICTLY keep the authentic Minecraft mob head/skull/face anatomy, NEVER draw human hair, human skin, beards, or League champion faces, NEVER smooth rounded human anatomy). "
    "Use ONLY short clean uppercase English panel tags (NO paragraphs, NO Chinese characters inside canvas, NO giant comic title banners, NO decorative logos). "
)


def tpl_t1_turnaround(hero_en: str, model_desc: str, weapon_callout: str, emissive_callout: str) -> str:
    return (
        "STRICT UNIFORM TECHNICAL TURNAROUND SHEET LAYOUT on a flat matte #12151C dark-slate blueprint canvas (1536x1024), "
        "NO top title banner, NO bottom texture-swatch clutter, divided strictly into TWO clean bordered zones: "
        "LEFT ZONE (62% width, single clean #181C26 panel with thin #2C3546 border): 3 equal-scale full-body orthographic views standing on ONE shared horizontal foot-grid line — "
        f"[FRONT] | [SIDE] | [BACK] of {hero_en}. {model_desc} "
        "RIGHT ZONE (38% width, 2 equal-height stacked #181C26 callout boxes with thin #2C3546 borders): "
        f"TOP-RIGHT BOX labeled '[A] WEAPON & HAND GRIP': {weapon_callout} "
        f"BOTTOM-RIGHT BOX labeled '[B] FULL-BRIGHT EMISSIVE & 17-BONE RIG': {emissive_callout} plus a clean mini 17-bone joint wireframe diagram. "
        + VOXEL_CORE
    )


def tpl_t2_motion(hero_en: str, lol_ref: str, gait_6frames: str, special_stride: str, idle_pair: str, basic_3beat: str, pose_bridge: str) -> str:
    return (
        "STRICT UNIFORM 3-ROW ANIMATION BLUEPRINT SHEET on a flat matte #12151C dark-slate canvas (1536x1024), "
        "NO giant title banner, NO decorative logos, divided strictly into THREE horizontal bordered rows (#181C26 fill, thin #2C3546 borders): "
        f"ROW 1 (TOP 40% HEIGHT, FULL WIDTH) labeled '[1] 60Hz LOCOMOTION CYCLE (6 SEQUENTIAL FRAMES: F1 -> F2 -> F3 -> F4 -> F5 -> F6) + SPECIAL GAIT' (referencing {lol_ref}): "
        f"Left 78% shows ALL SIX COMPLETE SEQUENTIAL WALK/RUN CYCLE KEYFRAMES evenly spaced left-to-right on a continuous ground line ({gait_6frames}); "
        f"Right 22% sub-box shows [{special_stride}]. "
        "ROW 2 (MIDDLE 30% HEIGHT, SPLIT 50% / 50% INTO TWO EQUAL BOXES): "
        f"Left Box labeled '[2] DUAL IDLE (2A RELAXED | 2B COMBAT READY)': {idle_pair} "
        f"Right Box labeled '[3] BASIC ATTACK (3A WINDUP -> 3B STRIKE -> 3C RECOVERY)': {basic_3beat} "
        "ROW 3 (BOTTOM 30% HEIGHT, FULL WIDTH) labeled '[4] SEAMLESS POSE BRIDGE (MOVE/AA -> 60ms SNAPSHOT BLEND -> SKILL)': "
        f"3-step horizontal sequence showing {pose_bridge} "
        + VOXEL_CORE
    )


def tpl_t3_vfx_qw(hero_en: str, row_p: tuple[str, str, str], row_q: tuple[str, str, str], row_w: tuple[str, str, str]) -> str:
    return (
        "STRICT UNIFORM 3x3 SKILL VFX STORYBOARD MATRIX on a flat matte #12151C dark-slate canvas (1536x1024), "
        "STRICTLY NO left-side skill-icon sidebar, NO top title banner, NO long text paragraphs — ONLY a clean 3 rows x 3 columns grid of 9 equal-sized rectangular 3/4 isometric dark-stone arena panels (thin #2C3546 borders, tiny crisp top-left tag in each panel): "
        f"Subject hero is {hero_en}. "
        f"ROW 1 (PASSIVE): Panel [P-1 TRIGGER] {row_p[0]} | Panel [P-2 ACTIVE MARK/AURA] {row_p[1]} | Panel [P-3 BUFF PAYOFF] {row_p[2]} "
        f"ROW 2 (SKILL Q): Panel [Q-1 WINDUP & INDICATOR] {row_q[0]} | Panel [Q-2 RELEASE / FLIGHT] {row_q[1]} | Panel [Q-3 IMPACT / DISSIPATION] {row_q[2]} "
        f"ROW 3 (SKILL W): Panel [W-1 WINDUP & INDICATOR] {row_w[0]} | Panel [W-2 ACTIVE MAIN VFX] {row_w[1]} | Panel [W-3 SECONDARY / IMPACT] {row_w[2]} "
        + VOXEL_CORE
    )


def tpl_t4_vfx_er(hero_en: str, row_e: tuple[str, str, str], row_r: tuple[str, str, str]) -> str:
    return (
        "STRICT UNIFORM 2x3 SKILL VFX STORYBOARD MATRIX on a flat matte #12151C dark-slate canvas (1536x1024), "
        "STRICTLY NO left-side skill-icon sidebar, NO top title banner, NO long text paragraphs — ONLY a clean 2 rows x 3 columns grid of 6 large equal-sized rectangular 3/4 isometric dark-stone arena panels (thin #2C3546 borders, tiny crisp top-left tag in each panel): "
        f"Subject hero is {hero_en}. "
        f"ROW 1 (SKILL E): Panel [E-1 WINDUP & INDICATOR] {row_e[0]} | Panel [E-2 ACTIVE MAIN VFX] {row_e[1]} | Panel [E-3 BIND / RELOAD / RETURN] {row_e[2]} "
        f"ROW 2 (ULTIMATE R): Panel [R-1 WINDUP & TELEGRAPH] {row_r[0]} | Panel [R-2 ULTIMATE CLIMAX VFX] {row_r[1]} | Panel [R-3 IMPACT & DISSIPATION] {row_r[2]} "
        + VOXEL_CORE
    )


# =============================================================================
# BATCH 1 HERO DEFINITIONS (INCORPORATING ALL 4 USER CORRECTIONS!)
# =============================================================================

SPECS = [
    # -------------------------------------------------------------------------
    # 01. SKELETON (骷髅 — 补齐完整6帧60Hz游侠步态序列！)
    # -------------------------------------------------------------------------
    (
        "p1b1-skeleton-01-turnaround.png",
        "01 · 骷髅 SKELETON", "A家族 · 17骨人形弓手", "图 1-1 · 模型三视图 / 左手持弓朝向 / 自发光亮块", "#7FFFD4",
        tpl_t1_turnaround(
            hero_en="Skeleton Bone-Ranger Marksman",
            model_desc=(
                "Bleached ancient ivory-bone articulated voxel skeleton wearing a dark charcoal-forest ranger brigandine vest, "
                "asymmetrical bone-plate left shoulder guard, quiver of serrated bone-fletched arrows angled across back, tattered waist sash and iron-strapped shin guards."
            ),
            weapon_callout=(
                "Close-up of LEFT HAND gripping ornate curved White-Bone Recurve Longbow in STRICTLY CORRECT ARCHERY ORIENTATION "
                "(bow stave facing outward toward enemy, glowing pale-jade spectral bowstring facing inward toward chest, RIGHT HAND fingers drawing serrated bone arrow)."
            ),
            emissive_callout=(
                "Glowing spectral pale-jade-white eye sockets (#B8FFE8) and subtle luminous bone-rune etchings along upper/lower bow limbs (controlled glow, no white blowout)."
            ),
        ),
    ),
    (
        "p1b1-skeleton-02-motion.png",
        "01 · 骷髅 SKELETON", "对标 LOL 韦鲁斯 / 艾希", "图 1-2 · 完整6帧60Hz游侠步态 / 双态待机 / L3走A与桥接", "#7FFFD4",
        tpl_t2_motion(
            hero_en="Skeleton Bone-Ranger Marksman",
            lol_ref="League of Legends Varus & Ashe agile archer locomotion",
            gait_6frames=(
                "COMPLETE 6-FRAME AGILE ARCHER RUN CYCLE with left hand carrying White-Bone Bow diagonally at 40 degrees across torso and torso leaning forward 10 degrees: "
                "F1 Right Heel Strike (left knee bent back 48 deg, right arm swung back) -> "
                "F2 Weight Cushion Sink (pelvis drops low, front knee flexed 35 deg absorbing impact, bow steady across chest) -> "
                "F3 Mid-Stride Passing (left leg swinging past right shin, crisp elbow bend) -> "
                "F4 Right Toe Push-Off (powerful rear ankle/knee extension driving forward, sash trailing) -> "
                "F5 Left Heel Strike (opposite stride wide open, zero stiff straight vanilla legs!) -> "
                "F6 Left Cushion & Cycle Loop"
            ),
            special_stride="BACKPEDAL KITING: crouched quick retreat steps while chest & bow stay aimed forward at target",
            idle_pair=(
                "2A Relaxed Idle: feet shoulder-width, knees bent 12 deg, bow held low diagonally across waist; "
                "2B Combat Ready: staggered archer stance, torso turned 30 deg sideways, bow raised ready."
            ),
            basic_3beat=(
                "L3 Upper-Body Moving Shot (legs keep running!): 3A Draw bowstring to jaw -> 3B Release serrated bone arrow with pale-jade slipstream -> 3C Crisp string recoil."
            ),
            pose_bridge=(
                "Step 1: Bow release end-pose (right hand at jaw) -> Step 2: 60ms inertial shoulder twist (no reset to idle) -> Step 3: Right hand hurling curved Boomerang Bone Dart (Skill Q)."
            ),
        ),
    ),
    (
        "p1b1-skeleton-03-vfx-qw.png",
        "01 · 骷髅 SKELETON", "被动 + Q + W 三阶段分镜", "图 1-3 · 百步游弦 / Q 回旋骨镖(直线折返指示) / W 反弦格挡", "#7FFFD4",
        tpl_t3_vfx_qw(
            hero_en="Skeleton Bone-Ranger Marksman",
            row_p=(
                "Bone arrow hits distant enemy (>7m away), sparking a bright pale-jade soul mote at impact.",
                "Glowing ivory-jade energy wisp arcs back into Skeleton's chest restoring energy.",
                "Swirling pale-jade wind-haste rings wrap Skeleton's boots (+15% movement speed).",
            ),
            row_q=(
                "Directional 8m straight rectangular lane-arrow ground indicator with a U-turn return chevron at tip (NOT a circle!) as Skeleton coils right arm.",
                "Large spinning twin-bladed white-bone boomerang flying out & curving back, trailing double spiraling ivory & pale-jade wind ribbons.",
                "Return-leg pierce burst scattering bone splinters and grey-jade slow shackles around hit enemies.",
            ),
            row_w=(
                "Skeleton braces bone bow diagonally across chest, conjuring a 1.25s translucent hexagonal rib-bone spectral shield in front.",
                "Incoming enemy projectile shatters against the rib-bone ward with bright ivory-jade sparks (100% damage blocked).",
                "Skeleton instantly snaps bow forward, firing a high-velocity glowing bone counter-arrow straight back at the attacker.",
            ),
        ),
    ),
    (
        "p1b1-skeleton-04-vfx-er.png",
        "01 · 骷髅 SKELETON", "E + R 终极技三阶段分镜", "图 1-4 · E 疾骨连珠 / R 森白骨牢(外环+中心柱双区无外框骨裂)", "#7FFFD4",
        tpl_t4_vfx_er(
            hero_en="Skeleton Bone-Ranger Marksman",
            row_e=(
                "Instant buff activation: bow limbs and back quiver ignite with crisp pale-jade & ivory spectral flames.",
                "3.5s rapid-fire barrage: phantom double-bowstring afterimages as Skeleton fires rapid bone arrows wrapped in spiral wind rings.",
                "Target pelted by consecutive bone-splinter impact bursts.",
            ),
            row_r=(
                "12m ground target dual-zone indicator: outer ring band (2.0-3.4m) + safe inner gap + central 0.65m bullseye spot, showing 0.6s jagged white bone-fissure ground cracks (NO generic magic circle rune!).",
                "Outer ring of towering curved ivory rib-spikes and a central colossal spine-bone obelisk violently erupt upward from the dark stone floor.",
                "Enemies in outer ring or center are impaled & rooted by spectral bone chains, then spikes shatter into fading bone dust.",
            ),
        ),
    ),

    # -------------------------------------------------------------------------
    # 02. ZOMBIE (僵尸 — 统一T1~T4版式)
    # -------------------------------------------------------------------------
    (
        "p1b1-zombie-01-turnaround.png",
        "02 · 僵尸 ZOMBIE", "A家族 · 17骨重装狂战", "图 2-1 · 模型三视图 / 腐皮重爪姿态(废除平举手) / 自发光亮块", "#8CFF4A",
        tpl_t1_turnaround(
            hero_en="Zombie Undying Rot-Juggernaut",
            model_desc=(
                "Broad-shouldered hulking articulated undead bruiser with weathered moss-green voxel skin, rusted dark-iron graveyard shoulder pauldrons, "
                "broken chain-link chest harness, tattered dark-indigo tunic and mud-stained trousers. Arms hang naturally bent at elbows at sides (NEVER stiffly outstretched forward!)."
            ),
            weapon_callout=(
                "Close-up of BOTH HANDS featuring heavy mutated voxel bone-tipped 'Rot-Hide Claws' wrapped in rusted iron wrist shackles, "
                "fingers curved in predatory mauling readiness with subtle necrotic green-crimson drip."
            ),
            emissive_callout=(
                "Feral glowing toxic-lime & blood-crimson eyes (#8CFF4A / #D92B38) and glowing necrotic bile-green veins pulsing inside cracked chest rib-armor."
            ),
        ),
    ),
    (
        "p1b1-zombie-02-motion.png",
        "02 · 僵尸 ZOMBIE", "对标 LOL 沃里克 / 蒙多", "图 2-2 · 完整6帧60Hz嗜血重步 / 双态待机 / 慢速重爪撕裂与桥接", "#8CFF4A",
        tpl_t2_motion(
            hero_en="Zombie Undying Rot-Juggernaut",
            lol_ref="League of Legends Warwick & Dr. Mundo heavy predatory bruiser locomotion",
            gait_6frames=(
                "COMPLETE 6-FRAME PREDATORY BRUISER STALKING RUN with torso hunched forward 18 degrees and bent elbows pumping powerfully (ZERO vanilla outstretched zombie arms!): "
                "F1 Heavy Right Boot Stomp (left claw swung forward, right claw cocked back) -> "
                "F2 Deep Knee & Pelvis Crush (heavy weight sink, shoulder pauldron dip) -> "
                "F3 Hunched Mid-Pass (powerful knee drive) -> "
                "F4 Explosive Rear-Boot Push -> "
                "F5 Heavy Left Boot Stomp (right claw sweeping forward, spine twisted) -> "
                "F6 Left Weight Sink & Loop"
            ),
            special_stride="LOW-HP (<40%) UNSTOPPABLE MARCH: shoulders glowing with green-iron +30% Tenacity runes",
            idle_pair=(
                "2A Relaxed Idle: hunched wide stance, elbows bent at sides with claws low near thighs, heavy chest heave; "
                "2B Combat Ready: low predatory crouch, both claws raised wide at rib-level ready to maul."
            ),
            basic_3beat=(
                "0.625 AS Heavy Claw Maul: 3A Slow torso coil raising right claw high -> 3B Savage diagonal claw rip with toxic-green & blood slash ribbon -> 3C Heavy planted settle."
            ),
            pose_bridge=(
                "Step 1: Right-claw downward cleave follow-through -> Step 2: 60ms waist recoil snapshot -> Step 3: Both claws & jaws lunging wide into Skill Q Barrier-Rending Bite."
            ),
        ),
    ),
    (
        "p1b1-zombie-03-vfx-qw.png",
        "02 · 僵尸 ZOMBIE", "被动 + Q + W 三阶段分镜", "图 2-3 · 不朽腐躯 / Q 破障尸噬(碎甲拆墙) / W 掘墓鬼爪(破土抓聚)", "#8CFF4A",
        tpl_t3_vfx_qw(
            hero_en="Zombie Undying Rot-Juggernaut",
            row_p=(
                "Heavy claw basic attack hits enemy, ripping crimson-green vitality wisps out of the wound.",
                "Vitality wisps spiral into Zombie's chest healing HP (scales with missing health).",
                "Below 40% HP: rusted dark-iron & glowing moss-emerald Tenacity rune plates lock onto Zombie's shoulders (+30% tenacity).",
            ),
            row_q=(
                "2.4m close-range circular maul indicator around Zombie + 4m forward wall-breaker chevron as Zombie opens jaws & twin claws wide.",
                "Ferocious X-shaped twin-claw necrotic-green & crimson slash + jaw-snap shockwave smashing an enemy temporary ice/bone wall in front to rubble.",
                "Hit enemy marked with cracked-shield armor-break icon (-14 armor) and green rot slow mire.",
            ),
            row_w=(
                "8m range, 1.8m radius circular ground indicator showing cracked graveyard earth & crimson blood-fissures (0.4s warning) as Zombie clenches bleeding fist.",
                "A colossal rotten skeletal-green zombie hand violently erupts straight up out of the cracked earth.",
                "Giant zombie fingers clench inward into a fist, yanking all enemies in the 1.8m circle tightly to the center with mud-crimson shockwave.",
            ),
        ),
    ),
    (
        "p1b1-zombie-04-vfx-er.png",
        "02 · 僵尸 ZOMBIE", "E + R 终极技三阶段分镜", "图 2-4 · E 腐甲奔袭 / R 不灭尸潮(矩形直线尸浪+双披甲僵尸破土)", "#8CFF4A",
        tpl_t4_vfx_er(
            hero_en="Zombie Undying Rot-Juggernaut",
            row_e=(
                "Zombie pounds chest as rusted iron & moss-bone spectral plates snap around torso.",
                "3.0s armored rush: translucent dark-iron & emerald-rot hexagonal shield shell around Zombie with green speed-mist trailing boots (+15% speed).",
                "Enemy blows deflect off the rot-iron shield with metallic green sparks.",
            ),
            row_r=(
                "Directional 6.5m x 1.6m rectangular lane-arrow ground indicator ahead while Zombie crouches in a 1.0s high-tenacity dark-green plague roar windup.",
                "A violent rectangular wave of tombstones, grasping undead hands, and necrotic green-black miasma surges 6.5m down the lane.",
                "Two armored Heavy Rotten Zombies claw their way up out of the scorched earth beside hit enemies to fight for 9 seconds.",
            ),
        ),
    ),

    # -------------------------------------------------------------------------
    # 03. DROWNED (溺尸 — 统一T1~T4版式 + 完整6帧60Hz持戟步态)
    # -------------------------------------------------------------------------
    (
        "p1b1-drowned-01-turnaround.png",
        "03 · 溺尸 DROWNED", "A家族 · 17骨长柄戟卫", "图 3-1 · 模型三视图 / 海晶三叉戟握法 / 荧光海晶自发光", "#1CE8FF",
        tpl_t1_turnaround(
            hero_en="Drowned Abyssal Tide-Warden",
            model_desc=(
                "Athletic ocean-undead spearman with deep sea-teal voxel skin, barnacle-crusted bronze & prismarine right shoulder pauldron, "
                "sunken iron anchor chain across chest, tattered dark kelp-draped naval coat hem and corroded greaves."
            ),
            weapon_callout=(
                "Close-up of RIGHT HAND gripping a long three-pronged 'Drowned Prismarine Trident' (three sharp glowing cyan-white prongs pointing forward-upward, barnacle-wrapped bronze shaft), "
                "LEFT HAND open with subtle swirling aqua water-current."
            ),
            emissive_callout=(
                "Bioluminescent cyan-aqua eyes (#1CE8FF), glowing sea-lantern cyan cracks along ribs & forearms, and luminous cyan-white trident prongs."
            ),
        ),
    ),
    (
        "p1b1-drowned-02-motion.png",
        "03 · 溺尸 DROWNED", "对标 LOL 潘森 / 派克", "图 3-2 · 完整6帧60Hz持戟阔步 / 双态待机 / 长戟刺扫与连招桥接", "#1CE8FF",
        tpl_t2_motion(
            hero_en="Drowned Abyssal Tide-Warden",
            lol_ref="League of Legends Pantheon & Pyke harpoon-spearman locomotion",
            gait_6frames=(
                "COMPLETE 6-FRAME SPEARMAN MARCH/RUN CYCLE with right hand couching Prismarine Trident diagonally forward-low and kelp coat trailing: "
                "F1 Right Boot Heel Plant (left arm forward guard, trident tip steady ahead) -> "
                "F2 Knee Flex Cushion (pelvis dips, pauldron settles) -> "
                "F3 Mid-Stride Leg Pass (kelp hem lagging behind) -> "
                "F4 Rear Toe Drive (torso leans 12 deg into stride) -> "
                "F5 Left Boot Plant (hip counter-rotation keeping trident aimed forward) -> "
                "F6 Left Settle & Loop"
            ),
            special_stride="TIDE-POOL HASTE GLIDE: +20% speed low hydro-glide with cyan sea-foam wake at heels",
            idle_pair=(
                "2A Relaxed Idle: upright guard with trident shaft planted vertically beside right boot; "
                "2B Combat Ready: wide low spearman crouch, trident couched horizontally under right arm aimed at foe."
            ),
            basic_3beat=(
                "3.6m Long-Reach Trident Strike: 3A Hip pull-back coil -> 3B Explosive forward thrust & crescent cyan sea-foam slash ribbon -> 3C Crisp shaft retract."
            ),
            pose_bridge=(
                "Step 1: Melee thrust retract end-pose -> Step 2: 60ms grip flip over right shoulder -> Step 3: Overhead harpoon windup for Skill Q Abyssal Anchor Throw."
            ),
        ),
    ),
    (
        "p1b1-drowned-03-vfx-qw.png",
        "03 · 溺尸 DROWNED", "被动 + Q + W 三阶段分镜", "图 3-3 · 暗潮巡游水涡 / Q 深海掷锚(V形激流尾迹) / W 激流破浪(4m/7m箭头)", "#1CE8FF",
        tpl_t3_vfx_qw(
            hero_en="Drowned Abyssal Tide-Warden",
            row_p=(
                "Natural 2.5m dark-ocean bioluminescent Tide Pool shimmering on stone floor with organic sea-foam rim (NO geometric magic circle!).",
                "Drowned stepping onto the Tide Pool triggers rising cyan mana-restore bubbles around torso.",
                "Aqua current streams wrap Drowned's legs granting +20% movement speed.",
            ),
            row_q=(
                "Directional 10.5m x 1.8m harpoon-lane arrow ground indicator (NO circle!) as Drowned cocks glowing trident above right shoulder.",
                "3D prismarine trident hurtles forward in mid-air trailing a turbulent V-shaped white sea-foam & cyan wake (NO ground box under flying trident!).",
                "Pierced enemy is yanked backward toward Drowned by spectral water-chains while a 4s Tide Pool forms at impact.",
            ),
            row_w=(
                "Directional dash arrow indicator showing 4m normal length (and extended 7m glowing cyan arrow when standing on a Tide Pool!).",
                "Drowned launches forward spinning horizontally in a high-speed corkscrew hydro-vortex wrapped in twin spiraling cyan water ribbons.",
                "Splash landing wave slows brushed enemies and grants Drowned water-foam haste.",
            ),
        ),
    ),
    (
        "p1b1-drowned-04-vfx-er.png",
        "03 · 溺尸 DROWNED", "E + R 终极技三阶段分镜", "图 3-4 · E 返潮圣盾(免控黑水盾) / R 召雷三叉戟(连锁海晶闪电)", "#1CE8FF",
        tpl_t4_vfx_er(
            hero_en="Drowned Abyssal Tide-Warden",
            row_e=(
                "Drowned slams trident butt into the ground with a 3.8m radial knockback indicator ring.",
                "Expanding 3.8m tidal surge blasts nearby enemies back while spreading a massive 5.0m bioluminescent Tide Pool underfoot.",
                "Deep abyssal teal-black spell-immunity water dome ('Black-Tide Shield') and emerald heal droplets wrap Drowned & nearby allies.",
            ),
            row_r=(
                "Drowned raises electrified prismarine trident skyward, gathering a swirling dark abyssal thundercloud halo overhead (3s channel).",
                "Every 0.75s a jagged cyan-violet sea-lightning bolt strikes from sky through the trident and chain-arcs across up to 3 nearby enemies.",
                "Hit enemies are slowed amid crackling ionized water puddles and prismarine electric sparks.",
            ),
        ),
    ),

    # -------------------------------------------------------------------------
    # 04. ZOMBIFIED PIGLIN (僵尸猪灵 — 修正点2：E索命金链捆住目标伸出合并的双手！)
    # -------------------------------------------------------------------------
    (
        "p1b1-zombified-piglin-01-turnaround.png",
        "04 · 僵尸猪灵 ZOMBIFIED PIGLIN", "A家族 · 17骨金链狂战", "图 4-1 · 模型三视图 / 右手旧金剑+左臂索命金链 / 赤金自发光", "#FFAE38",
        tpl_t1_turnaround(
            hero_en="Zombified Piglin Blood-Debt Berserker",
            model_desc=(
                "Battle-scarred Nether undead boar-warrior with half-charred rose-pink flesh & half-exposed green-bone skull face, single tusk, "
                "tattered crimson-black Nether legion waist sash, gold-trimmed dark-iron left shoulder pauldron, heavy golden chain coiled around left forearm."
            ),
            weapon_callout=(
                "Close-up of RIGHT HAND gripping heavy notched 'Ancient Blood-Gold Broadsword' with molten cracks, "
                "and LEFT FOREARM wrapped in glowing 'Soul-Reaping Gold Chain' with a heavy golden shackle clasp."
            ),
            emissive_callout=(
                "Blazing crimson-gold eye (#FFAE38) in skull socket, glowing molten-gold rune cracks along broadsword fuller, and amber-gold glow on left-arm chain links."
            ),
        ),
    ),
    (
        "p1b1-zombified-piglin-02-motion.png",
        "04 · 僵尸猪灵 ZOMBIFIED PIGLIN", "对标 LOL 德莱厄斯 / 塞拉斯", "图 4-2 · 完整6帧60Hz拖剑追猎步态 / 双态待机 / 捆手拉拽接重斩桥接", "#FFAE38",
        tpl_t2_motion(
            hero_en="Zombified Piglin Blood-Debt Berserker",
            lol_ref="League of Legends Darius & Sylas heavy bruiser locomotion",
            gait_6frames=(
                "COMPLETE 6-FRAME HEAVY BRUISER MARCH/RUN CYCLE with right hand dragging/carrying heavy Gold Broadsword low behind right hip and left chain-arm pumping: "
                "F1 Heavy Right Hoof-Boot Strike (left chain-arm forward, broadsword angled back) -> "
                "F2 Deep Hip & Knee Drop (heavy shoulder swagger) -> "
                "F3 Mid-Pass Drive -> "
                "F4 Rear Hoof Push-Off (tattered crimson sash whipping) -> "
                "F5 Left Hoof-Boot Strike (chest twisting powerfully) -> "
                "F6 Settle & Loop"
            ),
            special_stride="GRUDGE PURSUIT (+25% SPEED): deep forward sprint toward marked foe with blazing red-gold eye trail",
            idle_pair=(
                "2A Relaxed Idle: wide stance, gold broadsword resting over right shoulder/hip, left chain hanging loose; "
                "2B Combat Ready: crouched snarl, sword held diagonally across chest, left gold chain pulled taut."
            ),
            basic_3beat=(
                "0.625 AS Broadsword Slash: 3A Hip twist coiling sword back -> 3B Wide horizontal tarnished-gold & crimson cleave arc -> 3C Weighted follow-through."
            ),
            pose_bridge=(
                "Step 1: Left hand yanks gold chain binding enemy's outstretched joined wrists to 1.2m -> Step 2: 60ms waist torque -> Step 3: Right hand unleashes 80-deg Skill Q Heavy Gold Cleave."
            ),
        ),
    ),
    (
        "p1b1-zombified-piglin-03-vfx-qw.png",
        "04 · 僵尸猪灵 ZOMBIFIED PIGLIN", "被动 + Q + W 三阶段分镜", "图 4-3 · 血债金契印记 / Q 讨债重斩(80°扇形) / W 赤目怒嚎", "#FFAE38",
        tpl_t3_vfx_qw(
            hero_en="Zombified Piglin Blood-Debt Berserker",
            row_p=(
                "Enemy hits Piglin -> attacker is branded overhead with a bright floating Golden Coin & Crossed-Swords 'Grudge Mark'.",
                "Chasing toward the Grudge-marked foe ignites crimson-gold wind streaks (+25% speed, +30% attack speed).",
                "Killing a Grudge-marked foe erupts a golden coin shower and resets 50% of all skill cooldowns.",
            ),
            row_q=(
                "Directional 80-degree wide cone/fan ground indicator (3.6m radius) in front as Piglin coils gold broadsword behind hip.",
                "Savage 80-degree sweeping molten-gold & dark-crimson broadsword wave.",
                "Hitting a Grudge-marked foe triggers an extra golden armor-shatter burst (-16 armor).",
            ),
            row_w=(
                "4.5m circular AoE ground indicator centered on Piglin as he throws both arms wide.",
                "Expanding crimson-gold acoustic roar shockwave + blazing red eye-glare totem above Piglin's head.",
                "Nearby enemies are taunted & branded with Grudge Marks while bronze-gold 25% damage-reduction plating shimmers on Piglin.",
            ),
        ),
    ),
    (
        "p1b1-zombified-piglin-04-vfx-er.png",
        "04 · 僵尸猪灵 ZOMBIFIED PIGLIN", "E + R 终极技三阶段分镜", "图 4-4 · E 索命金链(捆缚目标伸出合并的双手!) / R 血债屠营阵", "#FFAE38",
        tpl_t4_vfx_er(
            hero_en="Zombified Piglin Blood-Debt Berserker",
            row_e=(
                "Directional 10m lock-on arrow/line indicator aimed at a Grudge-marked enemy as Piglin swings glowing left-hand gold chain.",
                "Heavy 3D molten-gold chain shoots out and WRAPS TIGHTLY AROUND THE ENEMY'S TWO HANDS/WRISTS (the enemy's both arms are pulled forward with wrists pressed together, bound tightly by glowing golden chain loops — NEVER around the feet!).",
                "Piglin yanks the taut chain by the enemy's bound outstretched hands, dragging them to 1.2m in front while their joined wrists remain shackled in glowing gold links (1.2s grounded).",
            ),
            row_r=(
                "Instant 4.0m mobile blood-gold Nether arena circle igniting beneath Piglin's feet.",
                "3-second mobile whirlwind slaughter: Piglin moves freely while unleashing 360-degree crimson-gold broadsword ring-slashes every 1s.",
                "Crimson lifesteal ribbons siphon from Grudge-marked enemies back into Piglin while refreshing all Grudge Marks.",
            ),
        ),
    ),

    # -------------------------------------------------------------------------
    # 05. ENDERMAN (末影人 — 修正点3：补齐完整6帧60Hz修长潜行步态序列！)
    # -------------------------------------------------------------------------
    (
        "p1b1-enderman-01-turnaround.png",
        "05 · 末影人 ENDERMAN", "A家族 · 3格修长多关节刺客", "图 5-1 · 模型三视图 / 虚空裂爪与抱持影砖 / 紫晶自发光", "#D56BFF",
        tpl_t1_turnaround(
            hero_en="Enderman Void-Rift Shadow Assassin",
            model_desc=(
                "Tall slender 3-block-high articulated obsidian-black void humanoid with elongated multi-jointed upper/forearms and long jointed legs "
                "(bent knees & elbows, NEVER stiff straight stick limbs!), tattered dark-violet void scarf, subtle floating obsidian-crystal shoulder shards."
            ),
            weapon_callout=(
                "Split weapon callout: 1) Default elongated 'Void Rift Claws' with floating Ender-Pearl orb above palm; "
                "2) W1 Carried 'Purple-Veined Obsidian Shadow Block' held in two long clawed hands at chest-side."
            ),
            emissive_callout=(
                "Intense glowing magenta-violet eyes (#E066FF), glowing violet dimensional rift-core in chest, and luminous purple claw tips."
            ),
        ),
    ),
    (
        "p1b1-enderman-02-motion.png",
        "05 · 末影人 ENDERMAN", "对标 LOL 劫 / 卡萨丁", "图 5-2 · 完整6帧60Hz修长虚空潜行步态 / 双态待机 / 折影背刺桥接", "#D56BFF",
        tpl_t2_motion(
            hero_en="Enderman Void-Rift Shadow Assassin",
            lol_ref="League of Legends Zed & Kassadin eerie predatory assassin locomotion",
            gait_6frames=(
                "COMPLETE 6-FRAME TALL PREDATORY VOID-STALK RUN CYCLE with 3-block slender torso hunched 22 degrees forward, deep mantis-like knee bends, and long jointed clawed arms trailing behind hips: "
                "F1 Long Right Leg Forward Reach (deep knee bend, left arm swept back) -> "
                "F2 Low Predatory Pelvis Drop (long shin absorbing stride, violet scarf trailing) -> "
                "F3 Gliding Mid-Stride Pass (knees bent 50 deg, eerie fluid stalk) -> "
                "F4 Long Rear-Leg Push-Off (powerful ankle & thigh extension) -> "
                "F5 Long Left Leg Forward Reach (opposite shoulder coil, zero stiff stick-walk!) -> "
                "F6 Coiled Assassin Settle & Loop"
            ),
            special_stride="W SHADOW-BLOCK CARRY GAIT: stalking forward while cradling glowing purple-veined obsidian block",
            idle_pair=(
                "2A Relaxed Idle: tall asymmetrical eerie poise, head tilted slightly, long bent arms hanging with violet claw sparks; "
                "2B Combat Ready: deep mantis crouch, right claw forward, left claw cocked back."
            ),
            basic_3beat=(
                "3.4m Long-Arm Void Rip: 3A Shoulder coil -> 3B Whip-like long-arm claw slash tearing a dark-purple magenta spatial slit -> 3C Fluid claw retract."
            ),
            pose_bridge=(
                "Step 1: Collapse into vertical violet spatial slit -> Step 2: Instant emerge behind enemy's back mid-twist -> Step 3: Twin-claw X-slash Skill Q Void Backstab."
            ),
        ),
    ),
    (
        "p1b1-enderman-03-vfx-qw.png",
        "05 · 末影人 ENDERMAN", "被动 + Q + W 三阶段分镜", "图 5-3 · 裂隙凝视竖瞳 / Q 虚空背刺 / W 虚空攫岩拆墙与裂影飞岩", "#D56BFF",
        tpl_t3_vfx_qw(
            hero_en="Enderman Void-Rift Shadow Assassin",
            row_p=(
                "Basic claw hit or nearby blink brands enemy overhead with a sharp glowing magenta-violet vertical 'Void Rift-Eye Mark'.",
                "Purple void energy motes siphon back into Enderman's chest.",
                "Takedown shatters the Rift Mark in a purple crystal burst, refunding 50% of Q and E cooldowns.",
            ),
            row_q=(
                "12m point-target lock indicator on Rift-marked enemy showing a translucent violet ghost silhouette preview directly behind the enemy's back.",
                "Enderman implodes into a thin vertical black-magenta spatial tear and emerges instantly behind the enemy.",
                "Twin-claw X-shaped dark-violet dimensional slash across enemy's back + purple slow ring.",
            ),
            row_w=(
                "W1: Enderman rips a glowing purple-veined obsidian block from the ground (shattering any enemy temporary wall in front!).",
                "W2: Directional straight projectile arrow indicator as Enderman hurls the spinning void-charged obsidian block forward.",
                "Obsidian block smashes into enemy with dark crystal shrapnel and purple stun ring overhead (0.6s stun).",
            ),
        ),
    ),
    (
        "p1b1-enderman-04-vfx-er.png",
        "05 · 末影人 ENDERMAN", "E + R 终极技三阶段分镜", "图 5-4 · E 紫雾留影(敌我双视角零碰撞假身+折影归位) / R 夜庭公审", "#D56BFF",
        tpl_t4_vfx_er(
            hero_en="Enderman Void-Rift Shadow Assassin",
            row_e=(
                "Directional 7m blink arrow indicator ahead of Enderman.",
                "Split Ally vs Enemy View: leaves decoy at origin (ALLY VIEW: translucent violet crystal husk + faint purple tether thread & zero ally collision; ENEMY VIEW: solid Enderman) while real Enderman blinks into 1.2s stealth.",
                "E2 Recast within 2.5s: Enderman snaps back along a jagged magenta dimensional lightning streak to the anchor spot.",
            ),
            row_r=(
                "Instant 7.0m radius domain expansion centered on Enderman.",
                "Deep dark-violet End-starfield floor with spectral obsidian pillar silhouettes around the 7m rim (no harsh white circle!), branding ALL enemies inside with Rift Marks.",
                "Enderman chains rapid low-cooldown 'Night-Court Step' violet blink-slashes across multiple marked victims.",
            ),
        ),
    ),

    # -------------------------------------------------------------------------
    # 06. PILLAGER (掠夺者 — 修正点4：E为贴地铲滑战术滑铲姿态；Q沿途仅留尾气、仅目标终点爆炸！)
    # -------------------------------------------------------------------------
    (
        "p1b1-pillager-01-turnaround.png",
        "06 · 掠夺者 PILLAGER", "A家族 · 17骨四膛重弩手", "图 6-1 · 模型三视图 / 四膛转轮重连弩与R礼炮架 / 自发光亮块", "#FF7849",
        tpl_t1_turnaround(
            hero_en="Pillager Four-Chamber Calamity Gunner",
            model_desc=(
                "Rugged Illager gunner with stone-grey voxel skin, stern brows, dark iron-studded plum-charcoal trenchcoat, "
                "brass chest bandolier holding 4 heavy explosive bolts, dark-steel left pauldron, and tattered Ominous Banner strapped to backpack."
            ),
            weapon_callout=(
                "Split callout: 1) Two-handed 'Four-Chamber Revolving Calamity Crossbow' (right hand on trigger grip, left hand under foregrip — NEVER vanilla zombie stiff arms); "
                "2) R-Deployed 'Calamity Siege Mortar Cannon' on heavy iron tripod beside planted Ominous War-Banner."
            ),
            emissive_callout=(
                "Glowing brass-amber 4-chamber revolving cylinder indicator, red-hot 4th chamber crit slug tip (#FF5733), and glowing crimson Ominous Banner skull rune."
            ),
        ),
    ),
    (
        "p1b1-pillager-02-motion.png",
        "06 · 掠夺者 PILLAGER", "对标 LOL 格雷福斯 / 烬", "图 6-2 · 完整6帧60Hz端弩步态 / 双态待机 / E真·贴地战术滑铲装填桥接!", "#FF7849",
        tpl_t2_motion(
            hero_en="Pillager Four-Chamber Calamity Gunner",
            lol_ref="League of Legends Graves & Jhin tactical marksman locomotion + Apex/baseball low ground slide",
            gait_6frames=(
                "COMPLETE 6-FRAME TACTICAL GUNNER RUN CYCLE with both hands holding heavy 4-Chamber Crossbow angled across chest (right hand grip, left hand foregrip) and trenchcoat tails flowing: "
                "F1 Right Boot Heel Strike (low athletic knee bend, crossbow steady across chest) -> "
                "F2 Tactical Weight Cushion -> "
                "F3 Mid-Run Leg Pass (compact elbows) -> "
                "F4 Strong Rear Boot Push-Off -> "
                "F5 Left Boot Strike -> "
                "F6 Moving L3 Crank-Reload Stride (left hand spinning 4-bolt cylinder while legs keep running)"
            ),
            special_stride="4TH-SHOT CRIT HASTE (+25% SPEED): surging stride with ember-gold wind wake at boots",
            idle_pair=(
                "2A Relaxed Idle: crossbow angled 35 deg downward in two-hand low-ready tactical carry; "
                "2B Combat Ready: shouldered gun-stance, cheek tucked near stock, foregrip aimed steady."
            ),
            basic_3beat=(
                "4-Chamber Fire: 3A Shots 1-3 fire 24-deg 3-bolt buckshot spread -> 3B Shot 4 fires glowing crimson-gold crit slug -> 3C Heavy shoulder recoil."
            ),
            pose_bridge=(
                "TRUE LOW BASEBALL/TACTICAL GROUND SLIDE (SKILL E — NEVER upright running!): "
                "Step 1: Drop hips right onto the ground, torso reclined backward 55 deg, right leg extended straight forward skidding along dirt while left knee tucks underneath -> "
                "Step 2: Low turf-skidding slide kicking up dust & sparks while slamming bolts into crossbow -> "
                "Step 3: Pop up onto front boot directly into shouldered aimed shot!"
            ),
        ),
    ),
    (
        "p1b1-pillager-03-vfx-qw.png",
        "06 · 掠夺者 PILLAGER", "被动 + Q + W 三阶段分镜", "图 6-3 · 四膛弹仓 / Q 爆裂火药矢(沿途仅留尾气·仅终点爆炸!) / W 黑硝烟幕弹", "#FF7849",
        tpl_t3_vfx_qw(
            hero_en="Pillager Four-Chamber Calamity Gunner",
            row_p=(
                "4-pip ammo bar under HP bar (3 brass pips + 4th glowing red-gold pip); Shots 1-3 fire a crisp 24-degree 3-bolt spread.",
                "4th Chamber fires an 11m glowing red-gold heavy crit slug with 2.2m splash ring on target.",
                "Hitting an Omen-marked target adds bonus crimson burst & extends +25% haste.",
            ),
            row_q=(
                "Directional 10m thin flight-line arrow + 2.0m explosion circle ONLY AT THE TARGET ENDPOINT (NOT exploding along the line!).",
                "Heavy piercing bolt flies fast to target, leaving ONLY a sleek grey-white & ember exhaust smoke wake trailing behind it along the path (NO explosion along the path, pure dissipating exhaust trail!).",
                "AT THE TARGET ENDPOINT ONLY (or wall impact point, shattering temporary walls!): a violent 2.0m spherical fiery gunpowder explosion erupts!",
            ),
            row_w=(
                "10m range, 3.0m radius circular ground indicator as Pillager lobs a brass smoke grenade.",
                "Canister bursts into a thick billowing 3.0m dark charcoal-crimson gunpowder smoke cloud lasting 3s.",
                "Enemies inside suffer darkened nearsight rim and receive a floating crimson Illager 'Ominous Omen' banner mark overhead.",
            ),
        ),
    ),
    (
        "p1b1-pillager-04-vfx-er.png",
        "06 · 掠夺者 PILLAGER", "E + R 终极技三阶段分镜", "图 6-4 · E 滑步快装(低姿贴地滑铲!) / R 灾厄谢幕礼炮(18m扇形架炮)", "#FF7849",
        tpl_t4_vfx_er(
            hero_en="Pillager Four-Chamber Calamity Gunner",
            row_e=(
                "Short directional 3.4m ground slide arrow indicator ahead of Pillager.",
                "TRUE TACTICAL GROUND SLIDE (NOT running!): Pillager reclines torso back 55 deg, one leg extended straight forward skidding flat across the arena floor kicking up dirt & brass sparks while left hand slams 1-2 glowing bolts into the crossbow and dark-iron 'Raider Plate' armor shimmers.",
                "Pillager plants front boot and pops smoothly back up to a crouched firing stance with glowing empowered barrel.",
            ),
            row_r=(
                "Pillager plants tall Ominous War-Banner & deploys heavy tripod siege cannon, projecting a 18m, 55-degree artillery cone sector on the floor.",
                "Manual aimed salvos 1-3 launch high-velocity red-orange artillery shells across the 18m cone trailing black smoke ribbons.",
                "4th Finale Crit Shell erupts in a massive golden-crimson mortar shockwave, stunning Omen-marked enemies!",
            ),
        ),
    ),
]


def load_font(size: int, bold: bool = True):
    candidates = [
        r"C:\Windows\Fonts\msyhbd.ttc" if bold else r"C:\Windows\Fonts\msyh.ttc",
        r"C:\Windows\Fonts\simhei.ttf",
        r"C:\Windows\Fonts\arial.ttf",
    ]
    for c in candidates:
        if Path(c).is_file():
            return ImageFont.truetype(c, size)
    return ImageFont.load_default()


FONT_TITLE = load_font(22, bold=True)
FONT_SUB = load_font(17, bold=False)
FONT_BADGE = load_font(16, bold=True)


def stamp_uniform_header(raw_png: Path, final_png: Path, hero_tag: str, family_tag: str, sheet_tag: str, accent_hex: str):
    """Stamps a pixel-identical 52px studio specification header bar + clean outer frame onto 1536x1024 raw sheet."""
    im = Image.open(raw_png).convert("RGBA")
    if im.size != (1536, 1024):
        im = im.resize((1536, 1024), Image.Resampling.LANCZOS)

    header_h = 52
    out = Image.new("RGBA", (1536, 1024 + header_h), (13, 16, 23, 255))
    out.paste(im, (0, header_h))

    draw = ImageDraw.Draw(out)
    acc = tuple(int(accent_hex.lstrip("#")[i:i + 2], 16) for i in (0, 2, 4)) + (255,)
    # Top header background & accent bar
    draw.rectangle([0, 0, 1536, header_h - 1], fill=(13, 16, 23, 255))
    draw.rectangle([0, 0, 8, header_h - 1], fill=acc)
    draw.line([(0, header_h - 1), (1536, header_h - 1)], fill=acc, width=2)
    # Outer 2px border around entire blueprint
    draw.rectangle([0, 0, 1535, 1024 + header_h - 1], outline=(44, 53, 70, 255), width=2)

    # Left: Hero Tag
    draw.text((22, 12), hero_tag, font=FONT_TITLE, fill=(245, 248, 255, 255))
    # Middle Pill: Family / LOL Reference
    w_hero = int(draw.textlength(hero_tag, font=FONT_TITLE))
    px = 22 + w_hero + 18
    w_fam = int(draw.textlength(family_tag, font=FONT_BADGE)) + 24
    draw.rounded_rectangle([px, 11, px + w_fam, 40], radius=6, fill=(26, 33, 46, 255), outline=acc, width=1)
    draw.text((px + 12, 14), family_tag, font=FONT_BADGE, fill=acc)

    # Right: Sheet Specification Title
    w_sheet = int(draw.textlength(sheet_tag, font=FONT_SUB))
    draw.text((1536 - w_sheet - 20, 15), sheet_tag, font=FONT_SUB, fill=(210, 220, 238, 255))

    out.convert("RGB").save(final_png, "PNG", optimize=True)


def run_one(idx_total, spec):
    idx, total = idx_total
    filename, hero_tag, family_tag, sheet_tag, accent_hex, prompt = spec
    raw_out = RAW_DIR / filename
    repo_out = REPO_REF_DIR / filename
    brain_out = BRAIN_DIR / filename

    for attempt in range(1, 4):
        cmd = [
            sys.executable, "-B", GEN_SCRIPT,
            "--prompt", prompt,
            "--out", str(raw_out),
            "--size", "1536x1024",
            "--quality", "medium",
            "--background", "opaque",
        ]
        res = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
        if res.returncode == 0 and raw_out.is_file() and raw_out.stat().st_size > 30_000:
            stamp_uniform_header(raw_out, repo_out, hero_tag, family_tag, sheet_tag, accent_hex)
            shutil.copyfile(repo_out, brain_out)
            print(f"[{idx}/{total}] OK: {filename} ({repo_out.stat().st_size // 1024} KB)", flush=True)
            return filename, True, ""
        err = (res.stderr or res.stdout or "").strip()[-240:]
        print(f"[{idx}/{total}] RETRY {attempt}/3 for {filename}: {err}", flush=True)
        time.sleep(3 * attempt)
    return filename, False, err


def main():
    total = len(SPECS)
    print(f"Generating {total} UNIFIED v2 Batch-1 reference sheets (T1-T4 locked layouts)...", flush=True)
    failures = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        futs = [pool.submit(run_one, (i + 1, total), s) for i, s in enumerate(SPECS)]
        for fut in concurrent.futures.as_completed(futs):
            fname, ok, err = fut.result()
            if not ok:
                failures.append((fname, err))
    if failures:
        print("FAILURES:", failures, flush=True)
        sys.exit(1)
    print(f"ALL {total} UNIFIED V2 BATCH-1 SHEETS GENERATED & STAMPED!", flush=True)


if __name__ == "__main__":
    main()
