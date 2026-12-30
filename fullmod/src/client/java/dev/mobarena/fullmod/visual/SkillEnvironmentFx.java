package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.vfx.presets.AuthoredVfx;
import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Purely cosmetic client-side GPU ground-environment VFX layer.
 * Renders SEAMLESS, NON-BLOCKY continuous ground meshes conforming tightly to each
 * skill's exact footprint (cone, circle, ring, oriented line/box, oriented ellipse, 4-arm cross)
 * draped over solid ground heights, with distinct per-skill visual themes and strictly-interior
 * 3D decorative props (flowers, crimson poppies, bamboo shoots, prismarine scales, amethyst
 * crystals, upturned stone rubble, viscous honey ridges, basalt volcano caldera walls).
 *
 * Strict invariant: ZERO world block edits, ZERO collision, ZERO vanilla block side effects,
 * UNBREAKABLE by players, smooth natural fade-out, and clean overlap/layering across skills.
 */
final class SkillEnvironmentFx {
    enum Style {
        // Bee (3 distinct skills)
        POLLEN_MIST,          // Bee Q: translucent golden-lime pollen dust wash + nectar flecks
        FLOWER_MEADOW,        // Bee E: lush emerald-gold meadow + dense 3D blooming colorful flowers
        HONEYCOMB_SPILL,      // Bee R: thick amber honeycomb & golden honey puddle + hex wax cells
        // Blaze (4 distinct skills)
        EMBER_TRAIL,          // Blaze Q: crisp narrow fiery ash & ember runway
        STEAM_CONDENSE,       // Blaze W: damp pale-white misty steam condensation circle
        FURNACE_RUNE,         // Blaze E: compact glowing molten slag ring underfoot
        INFERNO_CHAR,         // Blaze R & Ghast R: deeply charred obsidian scorch + magma veins
        // Cave Spider (2 distinct skills; R is CaveWebSurface)
        VENOM_ACID_FAN,       // Cave Spider Q: dark toxic corrosive venom splatter fan
        TOXIC_MIRE,           // Cave Spider E: bubbling dark emerald poison bog puddle
        // Charged Creeper & Creeper
        ELECTRIC_SCORCH,      // Charged Creeper Q/W/R: dark fulgurite scorch + jagged blue static veins
        BLAST_CRATER,         // Creeper Q/R: gunpowder soot & gravel blast pit + upturned rubble
        // Drowned (4 distinct skills)
        DRAG_CHANNEL,         // Drowned Q: wet churned seafloor anchor-drag furrow
        FOAM_WAKE,            // Drowned W: frothy white seafoam surf wake
        TIDE_POOL,            // Drowned E: wide shimmering turquoise tide lagoon + emerald glint
        STORM_WATER_RING,     // Drowned R: electrified dark-navy storm-water shock pool
        // Elder Guardian & Guardian
        SCALDED_LANE,         // Elder Guardian Q: superheated boiling orange-char laser trench
        PRISMARINE_SCALES,    // Elder Guardian W & Guardian E: scattered 3D prismarine scales
        SEA_SANCTUARY,        // Elder Guardian E: serene aqua-white prismarine sanctuary circle
        ABYSSAL_VORTEX,       // Elder Guardian R: deep abyssal-teal sunken whirlpool floor
        // Ender Dragon & Enderman
        DRAGON_BREATH_POOL,   // Ender Dragon Q1: lingering purple-pink dragon-breath vapor fan
        CLAW_GOUGE,           // Ender Dragon Q2: jagged obsidian claw-torn ground gouge marks
        WING_GUST_RING,       // Ender Dragon W: subtle wind-swept violet dust swirl
        VOID_RIFT,            // Ender Dragon R & Enderman R: cracked dimensional rift + amethyst crystals
        ENDER_MARK,           // Enderman Q/W: compact dark-violet blink scorch
        // Ghast
        SOUL_SCORCH,          // Ghast W: eerie cyan-white spectral soul-flame scorched circle
        // Iron Golem (4 distinct skills)
        STEEL_CRATER,         // Iron Golem Q: shattered silver-gray seismic trench + upturned slabs
        POPPY_BLOOM,          // Iron Golem W: crimson poppy blossoms inside silver ally shield circle
        FORGE_CRACK_RING,     // Iron Golem E/R: heavy silver-steel radial impact cracks
        // Killer Rabbit
        BLOOD_SPLATTER,       // Killer Rabbit Q/W/R: organic arterial crimson blood splatters & streaks
        // Magma Cube (4 distinct skills)
        VOLCANIC_CRACKS,      // Magma Cube Q: dark basalt crust + glowing molten magma fissures
        MAGMA_SPLASH_RING,    // Magma Cube W: compact splashed molten lava drop ring
        LAVA_RIVER,           // Magma Cube E: glowing flowing molten lava river corridor
        LAVA_CALDERA,         // Magma Cube R: physical 18-crag dark basalt volcano crater + lava pool
        // Mutant Zombie (3 distinct skills)
        ROT_CRATER,           // Mutant Zombie Q: shattered decayed-olive & slate slam trench + slabs
        BOULDER_PIT,          // Mutant Zombie W: deep excavated dark stone boulder impact pit
        SEISMIC_ROT_CRATER,   // Mutant Zombie R: wide bruised-slate & olive earthquake crater
        // Panda (4 distinct skills)
        INK_BRUSH_LANE,       // Panda Q: crisp Black & White calligraphy ink skid trail
        WIND_INK_CONE,        // Panda W: swept cloud-white & black ink-dust fan
        TAI_CHI_INK,          // Panda E: smooth rotating Black & White Yin-Yang Tai Chi disc
        BAMBOO_GROVE,         // Panda R: lush moss meadow + sprouting 3D emerald bamboo shoots
        // Page 3 Heroes (Phantom through Skeleton Horse Rider)
        DREAM_MIST,           // Phantom W: Lillia/Nocturne starlight crescent dream-mist pool
        NIGHT_STRIKE_LANE,    // Phantom E/R: nocturnal shadow dive & starlight flyby lane
        BASTION_GOLD_SEAL,    // Piglin W/E/R: spinning gilded bullion octagon + 3D gold coins
        BRUTE_GILDED_CRATER,  // Piglin Brute W/R: obsidian-gold shattered cross-trench & war-roar
        POWDER_CROSSHAIR,     // Pillager Q/R: Jhin/Caitlyn crimson-gold sniper reticle & powder scorch
        SMOKESCREEN_POOL,     // Pillager W: dark black-powder smoke shroud & crimson trip-ring
        RAVAGER_STAMPEDE,     // Ravager Q/W/R: siege earth-shatter crater & upturned boulders
        MASONRY_SINKHOLE,     // Silverfish Q/W/E: shifting cracked stone-brick grid + mini silverfish
        FAULTLINE_FRACTURE,   // Silverfish R: subterranean elliptical faultline + mana-drain fissures
        BONE_PALISADE_RING,   // Skeleton R: necro-bone glyph ring + 3D matte ivory rib-stakes
        SPECTRAL_CAVALRY_WAKE,// Skeleton Horse Rider Q/E/R: ghostly teal-ivory hoof-flame & lance wake
        // Page 4-5 Heroes (Slime through Zombified Piglin)
        SLIME_GEL_POOL,       // Slime W/E/R: translucent elastic emerald gel puddle + baby slimes
        CRIMSON_WEB_TRAP,     // Spider Q/R & Spider Jockey W/E/R: crimson-bone orb-weaver silk trap
        FROST_CRYSTAL_TOMB,   // Stray W/E/R: 6-fold glacial ice-crystal star + 3D frost spires
        SCULK_SONAR_WELL,     // Warden P/Q/W/R: bioluminescent deep-dark sculk veins & acoustic sonar
        NECROTIC_WITHER_REALM,// Wither W/R & Wither Skeleton Q/E/R: obsidian soul-decay & chains
        GRAVE_SOIL_PIT,       // Zombie Q/W/R: churned burial soil + rising 3D undead hands & tombstones
        BLOOD_GRUDGE_ARENA    // Zombified Piglin Q/W/R: crimson-gold blood-feud chained battle ring
    }

    enum Shape { CONE, SPHERE, RING, LINE, STRIP, ELLIPSE, CROSS }

    private record CellQuad(Vec3 p0, float u0, float v0, float pu0, float pv0,
                            Vec3 p1, float u1, float v1, float pu1, float pv1,
                            Vec3 p2, float u2, float v2, float pu2, float pv2,
                            Vec3 p3, float u3, float v3, float pu3, float pv3,
                            float distNorm, float angNorm, float seed) {}
    private record PropSpot(Vec3 pos, float distNorm, float angle, float seed) {}

    private static final class Patch {
        final int actor;
        final int serial;
        final String hero;
        final String skill;
        final Style style;
        final Shape shape;
        final boolean followActor;
        Vec3 origin;
        final Vec3 forward;
        final Vec3 side;
        final double radius;
        final double innerRadius;
        final double length;
        final double halfWidth;
        final double halfAngleRad;
        final long startNanos;
        long windupUntilNanos;
        long activeUntilNanos;
        final long fadeTailNanos;
        final int layerSlot;
        List<CellQuad> surface;
        List<PropSpot> props;
        Vec3 lastSampleOrigin;

        Patch(int actor, int serial, String hero, String skill, Style style, Shape shape, boolean followActor,
              Vec3 origin, Vec3 forward, Vec3 side, double radius, double innerRadius,
              double length, double halfWidth, double halfAngleRad,
              long startNanos, long windupUntilNanos, long activeUntilNanos, long fadeTailNanos, int layerSlot,
              List<CellQuad> surface, List<PropSpot> props) {
            this.actor = actor;
            this.serial = serial;
            this.hero = hero;
            this.skill = skill;
            this.style = style;
            this.shape = shape;
            this.followActor = followActor;
            this.origin = origin;
            this.lastSampleOrigin = origin;
            this.forward = forward;
            this.side = side;
            this.radius = radius;
            this.innerRadius = innerRadius;
            this.length = length;
            this.halfWidth = halfWidth;
            this.halfAngleRad = halfAngleRad;
            this.startNanos = startNanos;
            this.windupUntilNanos = windupUntilNanos;
            this.activeUntilNanos = activeUntilNanos;
            this.fadeTailNanos = fadeTailNanos;
            this.layerSlot = layerSlot;
            this.surface = surface;
            this.props = props;
        }

        long endNanos() { return activeUntilNanos + fadeTailNanos; }
    }

    private static final int MAX_PATCHES = 40;
    private static final List<Patch> PATCHES = new ArrayList<>();
    private static ClientLevel world;
    private static int layerCounter = 0;

    private SkillEnvironmentFx() {}

    static void clear() {
        PATCHES.clear();
        world = Minecraft.getInstance().level;
        layerCounter = 0;
    }

    static void endActor(int actor) {
        long now = CombatVisualClock.now();
        for (Patch patch : PATCHES) {
            if (patch.actor == actor && patch.activeUntilNanos > now) {
                patch.activeUntilNanos = now;
            }
        }
    }

    static void retire(int actor, int serial) {
        long now = CombatVisualClock.now();
        for (Patch patch : PATCHES) {
            if (patch.actor == actor && patch.serial == serial && patch.activeUntilNanos > now) {
                patch.activeUntilNanos = now;
            }
        }
    }

    static boolean isLavaRiver(String hero, String skill) {
        return hero.equals("magma_cube") && skill.equals("vent");
    }

    static boolean waitsForField(String hero, String skill) {
        return isLavaRiver(hero, skill) || hero.equals("magma_cube") && skill.equals("spring")
                || hero.equals("wither_skeleton") && skill.equals("scabbard");
    }

    static void onCue(Wire.Cue cue, String hero, String skill, JsonObject definition, long now) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (world != mc.level) clear();
        boolean followWarrant = hero.equals("zombified_piglin") && skill.equals("warrant");
        if (cue.phase() == Wire.CUE_CANCEL) {
            if (followWarrant) {
                for (Patch existing : PATCHES) {
                    if (existing.actor == cue.actor() && existing.serial == cue.serial()
                            && existing.windupUntilNanos > 0 && existing.activeUntilNanos > now) {
                        existing.activeUntilNanos = now;
                    }
                }
            }
            return;
        }
        if (cue.phase() == Wire.CUE_FIELD_END || cue.phase() == Wire.CUE_IMPACT) return;
        if (cue.phase() == Wire.CUE_WINDUP && !followWarrant) return;
        if (followWarrant && cue.phase() == Wire.CUE_CAST) return;
        if (cue.skill() < 0) return;
        // A moving fuse may stop far from its starting point. Scorch only on the blast cue.
        if (Page1HeroVisuals.powderBurst(hero, skill) && cue.phase() == Wire.CUE_FIELD_START) return;
        if (hero.equals("cave_spider") && skill.equals("pinch") && cue.phase() == Wire.CUE_CAST) return;
        // Delay landing terrain patches until actual arrival (never stamp gel pool at leap/spit launch).
        if (hero.equals("slime") && (skill.equals("body_slam") || skill.equals("springboard") || skill.equals("quiver"))
                && cue.phase() == Wire.CUE_CAST && (cue.flags() & Wire.CUE_TERMINAL) == 0) return;
        if (hero.equals("zombie") && skill.equals("rend") && cue.phase() == Wire.CUE_CAST
                && (cue.flags() & Wire.CUE_TERMINAL) == 0) return;
        if (hero.equals("spider") && skill.equals("pounce") && cue.phase() == Wire.CUE_CAST
                && (cue.flags() & Wire.CUE_TERMINAL) == 0) return;
        if (hero.equals("spider") && skill.equals("snare") && cue.phase() == Wire.CUE_FIELD_START) return;
        if (hero.equals("spider_jockey") && (skill.equals("shove") || skill.equals("palisade"))
                && cue.phase() == Wire.CUE_CAST && (cue.flags() & Wire.CUE_TERMINAL) == 0) return;
        // Edge waits for the swing. Scabbard is already deferred until its landing field activates.
        if (hero.equals("wither_skeleton") && skill.equals("edge")
                && cue.phase() == Wire.CUE_FIELD_START) return;
        if (hero.equals("wither_skeleton") && skill.equals("sentence")
                && cue.phase() == Wire.CUE_CAST && (cue.flags() & Wire.CUE_TERMINAL) == 0) return;

        Style style = classify(hero, skill);
        if (style == null) return;

        JsonObject area = ClientRoster.object(definition, "area");
        Vec3 at = new Vec3(cue.x(), cue.y(), cue.z());
        Vec3 rawDir = new Vec3(cue.dx(), 0, cue.dz());
        Vec3 fwd = rawDir.lengthSqr() > 1e-5 ? rawDir.normalize() : new Vec3(0, 0, 1);
        fwd = SkillShapeGeometry.footprintHeading(area, fwd);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);

        String rawShape = ClientRoster.string(area, "shape", "sphere");
        double radius = ClientRoster.number(area, "radius", 2.4);
        double length = ClientRoster.number(area, "length", 0);
        double width = ClientRoster.number(area, "width", radius * 2.0);
        double inner = ClientRoster.number(area, "innerRadius", 0);
        double angleDeg = ClientRoster.number(area, "angle", 70);

        if (area.isEmpty()) {
            rawShape = "sphere";
            radius = hero.equals("blaze") && skill.equals("stoke") ? 1.85 : 2.1;
        }
        if (hero.equals("magma_cube") && skill.equals("caldera")) {
            rawShape = "sphere";
            radius = Math.max(radius, 4.0);
            inner = 0.0;
        }
        if (hero.equals("panda") && skill.equals("grove")) radius = Math.max(radius, 3.8);
        if (hero.equals("bee") && skill.equals("flower")) radius = Math.max(radius, 3.8);
        if (hero.equals("bee") && skill.equals("sting")) {
            rawShape = "cone";
            length = ClientRoster.number(area, "length", 5.5);
            angleDeg = ClientRoster.number(area, "angle", 75);
        }

        Shape shape;
        double halfWidth = Math.clamp(width * 0.5, 0.65, 3.2);
        double effLength = Math.clamp(length, 1.5, 13.0);
        double effRadius = Math.clamp(radius, 1.35, 6.2);
        double halfAngleRad = Math.toRadians(Math.clamp(angleDeg, 25, 160) * 0.5);

        switch (rawShape) {
            case "cone" -> shape = Shape.CONE;
            case "line", "box" -> {
                shape = style == Style.LAVA_RIVER ? Shape.STRIP : Shape.LINE;
                if (shape == Shape.STRIP) {
                    halfWidth = radius;
                    effLength = length;
                }
            }
            case "cross" -> shape = Shape.CROSS;
            case "ellipse" -> {
                shape = Shape.ELLIPSE;
                effLength = Math.clamp(length > 0 ? length : radius * 2.4, 2.2, 8.0);
                halfWidth = Math.clamp(width > 0 ? width * 0.5 : radius, 0.9, 3.6);
            }
            case "ring" -> shape = inner > 0.4 && inner < effRadius - 0.4 ? Shape.RING : Shape.SPHERE;
            default -> shape = Shape.SPHERE;
        }

        long cueMs = Math.round(EngineClock.ticksToMs(cue.duration(), mc.level));
        long activeDurationMs = followWarrant && cue.phase() == Wire.CUE_WINDUP
                ? Math.max(150L, cueMs + 100L)
                : Math.clamp(cueMs, 700L, 6500L);
        long windupUntil = followWarrant && cue.phase() == Wire.CUE_WINDUP
                ? now + Math.max(50L, cueMs) : 0L;
        long activeUntil = now + activeDurationMs * 1_000_000L;
        for (Patch existing : PATCHES) {
            if (existing.actor == cue.actor() && existing.serial == cue.serial() && existing.style == style
                    && (followWarrant || existing.origin.distanceToSqr(at) < 1.2 * 1.2)) {
                existing.activeUntilNanos = Math.max(existing.activeUntilNanos, activeUntil);
                if (cue.phase() != Wire.CUE_WINDUP) existing.windupUntilNanos = 0L;
                return;
            }
        }

        int slot = (layerCounter++) % 16;
        double lift = 0.016 + slot * 0.0020;
        int baseY = (int) Math.floor(at.y + 0.45);
        double fallbackY = findSolidTop(mc.level, at.x, baseY, at.z);
        if (!Double.isFinite(fallbackY)) fallbackY = at.y;

        List<CellQuad> surface = buildSurfaceMesh(mc.level, shape, at, fwd, side,
                effRadius, inner, effLength, halfWidth, halfAngleRad, baseY, fallbackY, lift);
        if (surface.isEmpty()) return;

        List<PropSpot> props = samplePropSpots(mc.level, shape, at, fwd, side,
                effRadius, inner, effLength, halfWidth, halfAngleRad, baseY, fallbackY, lift, cue.serial());

        long fadeTailMs = switch (style) {
            case LAVA_CALDERA, VOLCANIC_CRACKS, INFERNO_CHAR, BLAST_CRATER, ROT_CRATER, BOULDER_PIT, SEISMIC_ROT_CRATER, STEEL_CRATER -> 3200L;
            case FLOWER_MEADOW, HONEYCOMB_SPILL, BAMBOO_GROVE, TIDE_POOL, VOID_RIFT, PRISMARINE_SCALES, POPPY_BLOOM -> 2600L;
            case LAVA_RIVER -> 400L;
            case BLOOD_SPLATTER, TOXIC_MIRE, VENOM_ACID_FAN, SOUL_SCORCH, TAI_CHI_INK, DRAGON_BREATH_POOL -> 2400L;
            case BLOOD_GRUDGE_ARENA -> followWarrant ? 1150L : 1900L;
            default -> 1900L;
        };

        if (PATCHES.size() >= MAX_PATCHES) PATCHES.removeFirst();
        PATCHES.add(new Patch(cue.actor(), cue.serial(), hero, skill, style, shape, followWarrant,
                new Vec3(at.x, fallbackY, at.z), fwd, side, effRadius, inner, effLength, halfWidth, halfAngleRad,
                now, windupUntil, activeUntil, fadeTailMs * 1_000_000L, slot, surface, props));
    }

    /** Every hero's Q/W/E/R gets a genuinely distinct ground-environment identity! */
    private static Style classify(String hero, String skill) {
        return switch (hero) {
            case "bee" -> switch (skill) {
                case "sting" -> Style.HONEYCOMB_SPILL;
                default -> null; // dust (Q) uses clean pollen/nectar stream; wingbeat (W) & flower (E) use bespoke V2 VFX
            };
            case "blaze" -> switch (skill) {
                case "salvo" -> Style.EMBER_TRAIL;
                case "updraft" -> Style.STEAM_CONDENSE;
                case "stoke" -> Style.FURNACE_RUNE;
                case "furnace" -> Style.INFERNO_CHAR;
                default -> null;
            };
            case "cave_spider" -> switch (skill) {
                case "pinch" -> Style.VENOM_ACID_FAN;
                case "sac" -> Style.TOXIC_MIRE;
                case "mine" -> Style.MASONRY_SINKHOLE;
                default -> null;
            };
            case "charged_creeper" -> switch (skill) {
                case "sky_splitter", "thunder_clap", "storm_surge" -> Style.ELECTRIC_SCORCH;
                default -> null;
            };
            case "creeper" -> skill.equals("detonate") || skill.equals("phosphor_reap") ? Style.BLAST_CRATER : null;
            case "creaking" -> Style.GRAVE_SOIL_PIT;
            case "bogged" -> Style.TOXIC_MIRE;
            case "breeze" -> Style.WING_GUST_RING;
            case "giant" -> switch (skill) {
                case "q", "e" -> Style.STEEL_CRATER;
                case "r" -> Style.SEISMIC_ROT_CRATER;
                default -> null;
            };
            case "husk", "camel_husk" -> Style.BOULDER_PIT;
            case "parched" -> Style.EMBER_TRAIL;
            case "hoglin" -> Style.RAVAGER_STAMPEDE;
            case "zoglin" -> Style.BLOOD_GRUDGE_ARENA;
            case "vindicator" -> Style.FORGE_CRACK_RING;
            case "zombie_horse" -> Style.SPECTRAL_CAVALRY_WAKE;
            case "zombie_nautilus" -> Style.TIDE_POOL;
            case "endermite", "shulker", "vex", "illusioner" -> Style.ENDER_MARK;
            case "evoker" -> Style.BASTION_GOLD_SEAL;
            case "witch" -> Style.TOXIC_MIRE;
            case "drowned" -> switch (skill) {
                case "riptide" -> Style.FOAM_WAKE;
                case "surge" -> Style.STORM_WATER_RING;
                default -> null; // Q (tines) & E (shore) share synchronized drowned_tide_v6 whirlpool decals in Page1HeroVisuals!
            };
            case "elder_guardian" -> switch (skill) {
                case "ray" -> Style.SCALDED_LANE;
                case "reef" -> Style.PRISMARINE_SCALES;
                case "warding_tide" -> Style.SEA_SANCTUARY;
                case "sanctum" -> Style.ABYSSAL_VORTEX;
                default -> null;
            };
            case "ender_dragon" -> switch (skill) {
                case "landed_jaws" -> Style.CLAW_GOUGE;
                case "seam" -> Style.WING_GUST_RING;
                case "cloud" -> Style.VOID_RIFT;
                default -> null;
            };
            case "enderman" -> switch (skill) {
                case "ambush", "hurl" -> Style.ENDER_MARK;
                default -> null; // court R uses a rimless End starfield rift + obsidian monoliths in Page2HeroVisuals!
            };
            case "ghast" -> switch (skill) {
                case "tear" -> Style.EMBER_TRAIL;
                case "feint" -> Style.SOUL_SCORCH;
                case "salvo" -> Style.INFERNO_CHAR;
                default -> null;
            };
            case "guardian" -> skill.equals("scale") ? Style.PRISMARINE_SCALES : null;
            case "iron_golem" -> switch (skill) {
                case "uppercut" -> Style.STEEL_CRATER;
                case "poppy" -> Style.POPPY_BLOOM;
                case "repair", "watch" -> Style.FORGE_CRACK_RING;
                default -> null;
            };
            case "killer_rabbit" -> (skill.equals("roll") || skill.equals("nap") || skill.equals("grove"))
                    ? Style.BLOOD_SPLATTER : null;
            case "magma_cube" -> switch (skill) {
                case "splash" -> Style.VOLCANIC_CRACKS;
                case "spring" -> Style.MAGMA_SPLASH_RING;
                case "vent" -> Style.LAVA_RIVER;
                case "caldera" -> Style.LAVA_CALDERA;
                default -> null;
            };
            case "mutant_zombie" -> switch (skill) {
                case "lunge" -> Style.ROT_CRATER;
                case "rend" -> Style.BOULDER_PIT;
                case "carrion" -> Style.SEISMIC_ROT_CRATER;
                default -> null;
            };
            case "panda" -> switch (skill) {
                case "roll" -> Style.INK_BRUSH_LANE;
                case "sneeze" -> Style.WIND_INK_CONE;
                case "nap" -> Style.TAI_CHI_INK;
                case "grove" -> Style.BAMBOO_GROVE;
                default -> null;
            };
            // --- Page 3 Heroes ---
            case "phantom" -> switch (skill) {
                case "bank" -> Style.DREAM_MIST;
                default -> null;
            };
            case "piglin" -> switch (skill) {
                case "barter", "warrant", "payout" -> Style.BASTION_GOLD_SEAL;
                default -> null;
            };
            case "piglin_brute" -> switch (skill) {
                case "stamp", "axe", "ragnarok" -> Style.BRUTE_GILDED_CRATER;
                default -> null;
            };
            case "pillager" -> switch (skill) {
                case "smokescreen" -> Style.SMOKESCREEN_POOL;
                case "magazine", "curtain_salvo" -> Style.POWDER_CROSSHAIR;
                default -> null;
            };
            case "ravager" -> switch (skill) {
                case "uppercut", "roar", "watch" -> Style.RAVAGER_STAMPEDE;
                default -> null;
            };
            case "silverfish" -> switch (skill) {
                case "gnaw", "sidetrack", "masonry" -> Style.MASONRY_SINKHOLE;
                case "fault" -> Style.FAULTLINE_FRACTURE;
                default -> null;
            };
            case "skeleton" -> skill.equals("palisade") ? Style.BONE_PALISADE_RING : null;
            case "skeleton_horse_rider" -> switch (skill) {
                case "edge", "sidestep", "trample", "watch" -> Style.SPECTRAL_CAVALRY_WAKE;
                default -> null;
            };
            // --- Page 4 & 5 Heroes ---
            case "slime" -> switch (skill) {
                case "body_slam", "springboard", "quiver", "quiver_fragment" -> Style.SLIME_GEL_POOL;
                default -> null;
            };
            case "spider" -> switch (skill) {
                case "pounce", "snare" -> Style.CRIMSON_WEB_TRAP;
                default -> null;
            };
            case "spider_jockey" -> switch (skill) {
                case "shove", "draw", "palisade" -> Style.CRIMSON_WEB_TRAP;
                default -> null;
            };
            case "stray" -> switch (skill) {
                case "icicle_hail", "permafrost_chain" -> Style.FROST_CRYSTAL_TOMB;
                default -> null;
            };
            case "warden" -> switch (skill) {
                case "tap", "listen", "sonic" -> Style.SCULK_SONAR_WELL;
                default -> null;
            };
            case "wither" -> switch (skill) {
                case "brand", "storm" -> Style.NECROTIC_WITHER_REALM;
                default -> null;
            };
            case "wither_skeleton" -> switch (skill) {
                case "scabbard", "sentence" -> Style.NECROTIC_WITHER_REALM;
                default -> null;
            };
            case "zombie" -> switch (skill) {
                case "lunge", "rend", "carrion" -> Style.GRAVE_SOIL_PIT;
                default -> null;
            };
            case "zombified_piglin" -> switch (skill) {
                case "sword", "rally", "warrant" -> Style.BLOOD_GRUDGE_ARENA;
                default -> null;
            };
            default -> null;
        };
    }

    /** Builds seamless exact-footprint ground meshes with BOTH radial and seamless planar [0,1]^2 UVs (ZERO angular seams, pointed LOL arrowheads!). */
    private static List<CellQuad> buildSurfaceMesh(ClientLevel level, Shape shape, Vec3 origin, Vec3 fwd, Vec3 side,
                                                   double radius, double innerR, double length, double halfW,
                                                   double halfAngle, int baseY, double fallbackY, double lift) {
        List<CellQuad> out = new ArrayList<>();
        switch (shape) {
            case CONE -> {
                int angSegs = 14;
                int radSegs = 6;
                double rMin = 0.20;
                Vec3[][] pts = new Vec3[radSegs + 1][angSegs + 1];
                float[][] uEdge = new float[radSegs + 1][angSegs + 1];
                float[][] vAlong = new float[radSegs + 1][angSegs + 1];
                float[][] pu = new float[radSegs + 1][angSegs + 1];
                float[][] pv = new float[radSegs + 1][angSegs + 1];
                for (int ri = 0; ri <= radSegs; ri++) {
                    float rf = ri / (float) radSegs;
                    double r = rMin + (length - rMin) * rf;
                    for (int ai = 0; ai <= angSegs; ai++) {
                        float af = ai / (float) angSegs;
                        double a = -halfAngle + (2.0 * halfAngle) * af;
                        Vec3 dir = fwd.scale(Math.cos(a)).add(side.scale(Math.sin(a)));
                        double x = origin.x + dir.x * r;
                        double z = origin.z + dir.z * r;
                        pts[ri][ai] = new Vec3(x, sampleY(level, x, baseY, z, fallbackY) + lift, z);
                        float sideEdge = Math.abs(af * 2f - 1f);
                        float tipEdge = Math.max(0f, (rf - 0.15f) / 0.85f);
                        uEdge[ri][ai] = Math.max(sideEdge * 0.92f, tipEdge * 0.96f);
                        vAlong[ri][ai] = rf * 0.7f + af * 0.3f;
                        // Seamless planar [0,1]^2 mapped over the cone footprint
                        pu[ri][ai] = Math.clamp(0.5f + (float) (Math.sin(a) / Math.max(0.35, Math.sin(halfAngle))) * rf * 0.48f, 0.01f, 0.99f);
                        pv[ri][ai] = Math.clamp(rf * 0.96f + 0.02f, 0.01f, 0.99f);
                    }
                }
                for (int ri = 0; ri < radSegs; ri++) {
                    float distNorm = (ri + 0.5f) / radSegs;
                    for (int ai = 0; ai < angSegs; ai++) {
                        float angNorm = (ai + 0.5f) / angSegs;
                        float seed = hash01(ri * 37 + ai * 13 + (int) (origin.x * 7));
                        out.add(new CellQuad(
                                pts[ri][ai], uEdge[ri][ai], vAlong[ri][ai], pu[ri][ai], pv[ri][ai],
                                pts[ri + 1][ai], uEdge[ri + 1][ai], vAlong[ri + 1][ai], pu[ri + 1][ai], pv[ri + 1][ai],
                                pts[ri + 1][ai + 1], uEdge[ri + 1][ai + 1], vAlong[ri + 1][ai + 1], pu[ri + 1][ai + 1], pv[ri + 1][ai + 1],
                                pts[ri][ai + 1], uEdge[ri][ai + 1], vAlong[ri][ai + 1], pu[ri][ai + 1], pv[ri][ai + 1],
                                distNorm, angNorm, seed));
                    }
                }
            }
            case LINE, STRIP -> addOrientedLane(level, out, origin, fwd, side, length, halfW, baseY, fallbackY, lift, 0, shape == Shape.STRIP);
            case CROSS -> {
                for (int arm = 0; arm < 4; arm++) {
                    double ang = arm * Math.PI * 0.5;
                    Vec3 armDir = fwd.scale(Math.cos(ang)).add(side.scale(Math.sin(ang)));
                    Vec3 armSide = new Vec3(-armDir.z, 0, armDir.x);
                    addOrientedLane(level, out, origin, armDir, armSide, length, halfW, baseY, fallbackY, lift, arm * 19, false);
                }
            }
            case ELLIPSE -> {
                int angSegs = 22;
                int radSegs = 3;
                double halfL = length * 0.5;
                Vec3[][] pts = new Vec3[radSegs + 1][angSegs + 1];
                float[][] pu = new float[radSegs + 1][angSegs + 1];
                float[][] pv = new float[radSegs + 1][angSegs + 1];
                for (int ri = 0; ri <= radSegs; ri++) {
                    double frac = ri / (double) radSegs;
                    for (int ai = 0; ai <= angSegs; ai++) {
                        double a = (ai / (double) angSegs) * Math.PI * 2.0;
                        double x = origin.x + (side.x * Math.cos(a) * halfW + fwd.x * Math.sin(a) * halfL) * frac;
                        double z = origin.z + (side.z * Math.cos(a) * halfW + fwd.z * Math.sin(a) * halfL) * frac;
                        pts[ri][ai] = new Vec3(x, sampleY(level, x, baseY, z, fallbackY) + lift, z);
                        pu[ri][ai] = Math.clamp((float) (0.5 + 0.5 * Math.cos(a) * frac), 0.002f, 0.998f);
                        pv[ri][ai] = Math.clamp((float) (0.5 + 0.5 * Math.sin(a) * frac), 0.002f, 0.998f);
                    }
                }
                for (int ri = 0; ri < radSegs; ri++) {
                    float u0 = ri / (float) radSegs, u1 = (ri + 1) / (float) radSegs;
                    float distNorm = (ri + 0.5f) / radSegs;
                    for (int ai = 0; ai < angSegs; ai++) {
                        float v0 = ai / (float) angSegs, v1 = (ai + 1) / (float) angSegs;
                        float seed = hash01(ri * 29 + ai * 17);
                        out.add(new CellQuad(
                                pts[ri][ai], u0, v0, pu[ri][ai], pv[ri][ai],
                                pts[ri + 1][ai], u1, v0, pu[ri + 1][ai], pv[ri + 1][ai],
                                pts[ri + 1][ai + 1], u1, v1, pu[ri + 1][ai + 1], pv[ri + 1][ai + 1],
                                pts[ri][ai + 1], u0, v1, pu[ri][ai + 1], pv[ri][ai + 1],
                                distNorm, (ai + 0.5f) / angSegs, seed));
                    }
                }
            }
            case SPHERE, RING -> {
                int angSegs = 24;
                int radSegs = shape == Shape.RING ? 3 : 4;
                double r0 = shape == Shape.RING ? innerR : 0.0;
                Vec3[][] pts = new Vec3[radSegs + 1][angSegs + 1];
                float[][] pu = new float[radSegs + 1][angSegs + 1];
                float[][] pv = new float[radSegs + 1][angSegs + 1];
                for (int ri = 0; ri <= radSegs; ri++) {
                    double r = r0 + (radius - r0) * (ri / (double) radSegs);
                    double frac = r / Math.max(0.01, radius);
                    for (int ai = 0; ai <= angSegs; ai++) {
                        double a = (ai / (double) angSegs) * Math.PI * 2.0;
                        double x = origin.x + Math.cos(a) * r;
                        double z = origin.z + Math.sin(a) * r;
                        pts[ri][ai] = new Vec3(x, sampleY(level, x, baseY, z, fallbackY) + lift, z);
                        // Seamless planar [0,1]^2 coordinates -> 100% ZERO polar seam & ZERO bright wedge!
                        pu[ri][ai] = Math.clamp((float) (0.5 + 0.5 * Math.cos(a) * frac), 0.002f, 0.998f);
                        pv[ri][ai] = Math.clamp((float) (0.5 + 0.5 * Math.sin(a) * frac), 0.002f, 0.998f);
                    }
                }
                for (int ri = 0; ri < radSegs; ri++) {
                    float u0 = shape == Shape.RING ? Math.abs((ri / (float) radSegs) * 2f - 1f) : (ri / (float) radSegs);
                    float u1 = shape == Shape.RING ? Math.abs(((ri + 1) / (float) radSegs) * 2f - 1f) : ((ri + 1) / (float) radSegs);
                    float distNorm = (ri + 0.5f) / radSegs;
                    for (int ai = 0; ai < angSegs; ai++) {
                        float v0 = ai / (float) angSegs, v1 = (ai + 1) / (float) angSegs;
                        float seed = hash01(ri * 31 + ai * 13);
                        out.add(new CellQuad(
                                pts[ri][ai], u0, v0, pu[ri][ai], pv[ri][ai],
                                pts[ri + 1][ai], u1, v0, pu[ri + 1][ai], pv[ri + 1][ai],
                                pts[ri + 1][ai + 1], u1, v1, pu[ri + 1][ai + 1], pv[ri + 1][ai + 1],
                                pts[ri][ai + 1], u0, v1, pu[ri][ai + 1], pv[ri][ai + 1],
                                distNorm, (ai + 0.5f) / angSegs, seed));
                    }
                }
            }
        }
        return out;
    }

    /** Sustained lava keeps its full width, while directional bursts have a tapered tip. */
    private static void addOrientedLane(ClientLevel level, List<CellQuad> out, Vec3 origin, Vec3 fwd, Vec3 side,
                                         double length, double halfW, int baseY, double fallbackY, double lift,
                                         int seedOff, boolean uniform) {
        int lenSegs = Math.clamp((int) Math.ceil(length / 1.15), 5, 11);
        int widSegs = 4;
        Vec3[][] pts = new Vec3[lenSegs + 1][widSegs + 1];
        float[][] uCross = new float[lenSegs + 1][widSegs + 1];
        float[][] vAlong = new float[lenSegs + 1][widSegs + 1];
        float[][] pu = new float[lenSegs + 1][widSegs + 1];
        float[][] pv = new float[lenSegs + 1][widSegs + 1];
        for (int li = 0; li <= lenSegs; li++) {
            float lf = li / (float) lenSegs;
            double along = length * lf;
            // Organic flame/wake taper (NO rectangular box corners or artificial chevron arrowhead flare!)
            double profileW;
            if (uniform) profileW = Math.sin(Math.clamp(lf, 0.02, 0.98) * Math.PI);
            else profileW = Math.pow(Math.sin(Math.clamp(lf, 0.01, 0.99) * Math.PI), 0.45);
            profileW = Math.max(0.06, profileW * (0.85 + 0.15 * Math.sin(lf * 9.0 + seedOff)));
            float endFade = Math.max(0f, Math.abs(lf * 2f - 1f) - 0.72f) / 0.28f;
            for (int wi = 0; wi <= widSegs; wi++) {
                float wf = wi / (float) widSegs;
                double across = (-halfW + (2.0 * halfW) * wf) * profileW;
                double x = origin.x + fwd.x * along + side.x * across;
                double z = origin.z + fwd.z * along + side.z * across;
                pts[li][wi] = new Vec3(x, sampleY(level, x, baseY, z, fallbackY) + lift, z);
                uCross[li][wi] = Math.max(Math.abs(wf * 2f - 1f), endFade * 0.92f);
                vAlong[li][wi] = lf;
                pu[li][wi] = Math.clamp(0.5f + (wf - 0.5f) * (float) Math.min(1.0, profileW) * 0.96f, 0.01f, 0.99f);
                pv[li][wi] = Math.clamp(lf * 0.96f + 0.02f, 0.01f, 0.99f);
            }
        }
        for (int li = 0; li < lenSegs; li++) {
            for (int wi = 0; wi < widSegs; wi++) {
                float acrossNorm = Math.abs(((wi + 0.5f) / widSegs) * 2f - 1f);
                float alongNorm = (li + 0.5f) / lenSegs;
                float distNorm = Math.max(acrossNorm, Math.abs(alongNorm * 2f - 1f) * 0.72f);
                float seed = hash01(seedOff + li * 41 + wi * 19 + (int) (origin.z * 11));
                out.add(new CellQuad(
                        pts[li][wi], uCross[li][wi], vAlong[li][wi], pu[li][wi], pv[li][wi],
                        pts[li + 1][wi], uCross[li + 1][wi], vAlong[li + 1][wi], pu[li + 1][wi], pv[li + 1][wi],
                        pts[li + 1][wi + 1], uCross[li + 1][wi + 1], vAlong[li + 1][wi + 1], pu[li + 1][wi + 1], pv[li + 1][wi + 1],
                        pts[li][wi + 1], uCross[li][wi + 1], vAlong[li][wi + 1], pu[li][wi + 1], pv[li][wi + 1],
                        distNorm, (wi + 0.5f) / widSegs, seed));
            }
        }
    }

    /** Generates organic, strictly-interior prop positions inside the exact skill footprint! */
    private static List<PropSpot> samplePropSpots(ClientLevel level, Shape shape, Vec3 origin, Vec3 fwd, Vec3 side,
                                                  double radius, double innerR, double length, double halfW,
                                                  double halfAngle, int baseY, double fallbackY, double lift, int serial) {
        List<PropSpot> out = new ArrayList<>();
        int count = switch (shape) {
            case CONE -> 14;
            case LINE, STRIP -> 10;
            case CROSS -> 16;
            case ELLIPSE -> 12;
            case SPHERE, RING -> 16;
        };
        double golden = 2.399963229728653;
        for (int i = 0; i < count; i++) {
            float seed = hash01(serial * 97 + i * 53 + 17);
            float u = (i + 0.5f) / count;
            double x, z;
            float distNorm, angle;
            switch (shape) {
                case CONE -> {
                    double rFrac = 0.22 + 0.66 * Math.sqrt(u);
                    double aFrac = (hash01(serial * 31 + i * 71) * 2.0 - 1.0) * 0.78;
                    double a = aFrac * halfAngle;
                    double r = length * rFrac;
                    Vec3 dir = fwd.scale(Math.cos(a)).add(side.scale(Math.sin(a)));
                    x = origin.x + dir.x * r;
                    z = origin.z + dir.z * r;
                    distNorm = (float) rFrac;
                    angle = (float) Math.atan2(dir.z, dir.x);
                }
                case LINE, STRIP -> {
                    double along = length * (0.12 + 0.78 * u);
                    double across = (hash01(serial * 43 + i * 67) * 2.0 - 1.0) * halfW * 0.68;
                    x = origin.x + fwd.x * along + side.x * across;
                    z = origin.z + fwd.z * along + side.z * across;
                    distNorm = (float) Math.abs(across / Math.max(0.5, halfW));
                    angle = (float) Math.atan2(fwd.z, fwd.x);
                }
                case CROSS -> {
                    int arm = i % 4;
                    double ang = arm * Math.PI * 0.5;
                    Vec3 armDir = fwd.scale(Math.cos(ang)).add(side.scale(Math.sin(ang)));
                    Vec3 armSide = new Vec3(-armDir.z, 0, armDir.x);
                    double along = length * (0.20 + 0.70 * ((i / 4 + 0.5) / 4.0));
                    double across = (hash01(serial * 29 + i * 61) * 2.0 - 1.0) * halfW * 0.60;
                    x = origin.x + armDir.x * along + armSide.x * across;
                    z = origin.z + armDir.z * along + armSide.z * across;
                    distNorm = (float) (along / Math.max(1.0, length));
                    angle = (float) Math.atan2(armDir.z, armDir.x);
                }
                case ELLIPSE -> {
                    double a = i * golden + serial * 0.37;
                    double rf = 0.26 + 0.58 * Math.sqrt(u);
                    x = origin.x + (side.x * Math.cos(a) * halfW + fwd.x * Math.sin(a) * (length * 0.5)) * rf;
                    z = origin.z + (side.z * Math.cos(a) * halfW + fwd.z * Math.sin(a) * (length * 0.5)) * rf;
                    distNorm = (float) rf;
                    angle = (float) a;
                }
                default -> {
                    double a = i * golden + serial * 0.41;
                    double rLow = shape == Shape.RING ? innerR + 0.25 : 0.32;
                    double rHigh = Math.max(rLow + 0.2, radius * 0.84);
                    double r = rLow + (rHigh - rLow) * Math.sqrt(u);
                    x = origin.x + Math.cos(a) * r;
                    z = origin.z + Math.sin(a) * r;
                    distNorm = (float) (r / Math.max(0.5, radius));
                    angle = (float) a;
                }
            }
            double y = sampleY(level, x, baseY, z, fallbackY) + lift;
            out.add(new PropSpot(new Vec3(x, y, z), distNorm, angle, seed));
        }
        return out;
    }

    private static double sampleY(ClientLevel level, double wx, int baseY, double wz, double fallbackY) {
        double y = findSolidTop(level, wx, baseY, wz);
        if (!Double.isFinite(y) || Math.abs(y - fallbackY) > 1.6) return fallbackY;
        return y;
    }

    private static double findSolidTop(ClientLevel level, double wx, int baseY, double wz) {
        int bx = (int) Math.floor(wx);
        int bz = (int) Math.floor(wz);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 2; dy >= -3; dy--) {
            pos.set(bx, baseY + dy, bz);
            if (!level.hasChunkAt(pos)) return Double.NaN;
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            var shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            BlockState above = level.getBlockState(pos.above());
            if (!above.isAir() && !above.getCollisionShape(level, pos.above()).isEmpty()) continue;
            return pos.getY() + shape.max(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    private static float hash01(int n) {
        int h = n * 73428767 ^ (n >>> 13) * 912931;
        h ^= (h >>> 15);
        return (h & 0xFFFF) / 65535.0f;
    }

    static void extract(GpuSkillFx.Geometry g, long now, Vec3 cameraPos) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (world != mc.level) { clear(); return; }

        float partial = MatchClient.paused() ? 0 : mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Iterator<Patch> it = PATCHES.iterator();
        while (it.hasNext()) {
            Patch p = it.next();
            if (now >= p.endNanos()) {
                it.remove();
                continue;
            }
            if (p.followActor && now <= p.activeUntilNanos) {
                var actor = mc.level.getEntity(p.actor);
                if (!(actor instanceof net.minecraft.world.entity.LivingEntity living)
                        || !CombatVisibility.entity(mc, living)) continue;
                updateFollowPatch(mc.level, p, actor.getPosition(partial));
            }
            if (p.origin.distanceToSqr(cameraPos) > 64 * 64) continue;
            if (!CombatVisibility.region(mc, p.origin)) continue;
            if (g.quads.size() >= g.limit) break;

            float ageSec = (float) ((now - p.startNanos) / 1_000_000_000.0);
            float intro = Math.clamp(ageSec / 0.22f, 0f, 1f);
            intro = intro * intro * (3f - 2f * intro);
            float fade = 1f;
            if (now > p.activeUntilNanos) {
                float tail = (float) (now - p.activeUntilNanos) / Math.max(1f, (float) p.fadeTailNanos);
                fade = 1f - Math.clamp(tail, 0f, 1f);
                fade = fade * fade;
                if (p.style == Style.LAVA_RIVER) fade *= .32f;
            }
            float alpha = intro * fade;
            if (alpha <= 0.015f) continue;

            float expand = 1f;
            if (p.windupUntilNanos > 0 && now < p.windupUntilNanos) {
                float u = Math.clamp((float) (now - p.startNanos) / Math.max(1f, (float) (p.windupUntilNanos - p.startNanos)), 0f, 1f);
                expand = 1f - (1f - u) * (1f - u);
            }
            SkinEffects.detached(now < p.windupUntilNanos ? -1 : p.actor);
            renderPatch(g, p, ageSec, intro, alpha, expand);
        }
        SkinEffects.clear();
    }

    private static void updateFollowPatch(ClientLevel level, Patch p, Vec3 livePos) {
        double dx = livePos.x - p.origin.x, dy = livePos.y - p.origin.y, dz = livePos.z - p.origin.z;
        if (dx * dx + dz * dz < 0.0001 && Math.abs(dy) < 0.01) return;
        double sampleDistSq = (livePos.x - p.lastSampleOrigin.x) * (livePos.x - p.lastSampleOrigin.x)
                + (livePos.z - p.lastSampleOrigin.z) * (livePos.z - p.lastSampleOrigin.z);
        if (sampleDistSq > 0.09 || Math.abs(livePos.y - p.lastSampleOrigin.y) > 0.15) {
            double lift = 0.016 + p.layerSlot * 0.0020;
            int baseY = (int) Math.floor(livePos.y + 0.45);
            double fallbackY = findSolidTop(level, livePos.x, baseY, livePos.z);
            if (!Double.isFinite(fallbackY)) fallbackY = livePos.y;
            List<CellQuad> rebuilt = buildSurfaceMesh(level, p.shape, livePos, p.forward, p.side,
                    p.radius, p.innerRadius, p.length, p.halfWidth, p.halfAngleRad, baseY, fallbackY, lift);
            if (!rebuilt.isEmpty()) {
                p.surface = rebuilt;
                p.props = samplePropSpots(level, p.shape, livePos, p.forward, p.side,
                        p.radius, p.innerRadius, p.length, p.halfWidth, p.halfAngleRad, baseY, fallbackY, lift, p.serial);
                p.origin = new Vec3(livePos.x, fallbackY, livePos.z);
                p.lastSampleOrigin = livePos;
                return;
            }
        }
        Vec3 shift = new Vec3(dx, dy, dz);
        List<CellQuad> shiftedSurface = new ArrayList<>(p.surface.size());
        for (CellQuad q : p.surface) {
            shiftedSurface.add(new CellQuad(
                    q.p0.add(shift), q.u0, q.v0, q.pu0, q.pv0,
                    q.p1.add(shift), q.u1, q.v1, q.pu1, q.pv1,
                    q.p2.add(shift), q.u2, q.v2, q.pu2, q.pv2,
                    q.p3.add(shift), q.u3, q.v3, q.pu3, q.pv3,
                    q.distNorm, q.angNorm, q.seed));
        }
        List<PropSpot> shiftedProps = new ArrayList<>(p.props.size());
        for (PropSpot s : p.props) {
            shiftedProps.add(new PropSpot(s.pos.add(shift), s.distNorm, s.angle, s.seed));
        }
        p.surface = shiftedSurface;
        p.props = shiftedProps;
        p.origin = livePos;
    }

    private static void renderPatch(GpuSkillFx.Geometry g, Patch p, float ageSec, float intro, float alpha, float expand) {
        float pulse = 0.80f + 0.20f * (float) Math.sin(ageSec * 5.0f);
        switch (p.style) {
            // --- BEE (Q pollen fog, E lush bioluminescent flower brush + fireflies + mini bees, R golden honeycomb spill) ---
            case POLLEN_MIST -> {
                renderLolTerrain(g, p, 0xE8D858, alpha * 0.56f, 3);
                drawMiniCritters(g, p, ageSec, alpha, 0); // Tiny buzzing golden worker bees!
            }
            case FLOWER_MEADOW -> {
                // LOL Image 4 Panel 4 style: lush organic bioluminescent grass meadow + 3D grass tufts + blooming flowers + fireflies + mini bees!
                renderLolTerrain(g, p, 0x2F9E44, alpha * 0.74f, 3);
                for (PropSpot s : p.props) {
                    float edge = 1f - s.distNorm * 0.24f;
                    float sway = (float) Math.sin(ageSec * 3.1f + s.seed * 19f) * 0.055f;
                    float h = (0.34f + s.seed * 0.46f) * intro * (0.4f + 0.6f * alpha);
                    if (s.distNorm > 0.52f) {
                        grassTuftProp(g, s.pos.x, s.pos.y, s.pos.z, h * 1.08f, sway, 0x278538, 0x5CE676, alpha * edge * 0.92f);
                    }
                    int petalRgb = s.seed < 0.28f ? 0xFFE63B : (s.seed < 0.56f ? 0xFF5C8A : (s.seed < 0.80f ? 0xFFF8E6 : 0xD285FF));
                    flowerProp(g, s.pos.x, s.pos.y, s.pos.z, h, sway, petalRgb, alpha * edge * 0.96f);
                    if (s.seed > 0.68f) {
                        fireflyProp(g, s.pos.x, s.pos.y + 0.35 + 0.35 * Math.sin(ageSec * 2.6 + s.seed * 14), s.pos.z,
                                ageSec, s.seed, 0xA8FFE0, alpha * edge);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 0);
            }
            case HONEYCOMB_SPILL -> {
                renderLolTerrain(g, p, 0xE89B14, alpha * 0.84f, 2);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.65f) {
                        float edge = 1f - s.distNorm * 0.32f;
                        hexCap(g, s.pos.x, s.pos.y + 0.009, s.pos.z, 0.26, 0xFFD94A, alpha * edge * 0.52f, 2);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 0);
            }

            // --- BLAZE (3D dancing flame tongues + smoldering coal beds + blaze-rod embers!) ---
            case EMBER_TRAIL -> {
                if (p.shape != Shape.LINE) renderLolTerrain(g, p, 0xFF7B1C, alpha * 0.72f, 11);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.78f) {
                        flameTongueProp(g, s.pos.x, s.pos.y, s.pos.z, (0.36f + s.seed * 0.44f) * intro, ageSec, s.seed, 0xFF6A14, 0xFFF27A, alpha * 0.92f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }
            case STEAM_CONDENSE -> renderLolTerrain(g, p, 0xDCF2FF, alpha * 0.58f, 3);
            case FURNACE_RUNE -> {
                renderLolTerrain(g, p, 0xFF9E24, alpha * 0.68f, 12);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.72f) {
                        flameTongueProp(g, s.pos.x, s.pos.y, s.pos.z, (0.42f + s.seed * 0.48f) * intro, ageSec, s.seed, 0xFF5A10, 0xFFEE88, alpha * 0.94f);
                    }
                }
            }
            case INFERNO_CHAR -> {
                renderLolTerrain(g, p, 0xFF5212, alpha * 0.74f, 12);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.80f) {
                        flameTongueProp(g, s.pos.x, s.pos.y, s.pos.z, (0.48f + s.seed * 0.55f) * intro, ageSec, s.seed, 0xE83C0C, 0xFFF278, alpha * 0.95f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }

            // --- CAVE SPIDER (lolMode 8 bubbling popping acid bog — ZERO Voronoi cracks!) ---
            case VENOM_ACID_FAN -> renderLolTerrain(g, p, 0x16802A, alpha * 0.82f, 8);
            case TOXIC_MIRE -> {
                renderLolTerrain(g, p, 0x116B22, alpha * 0.86f, 8);
                drawMiniCritters(g, p, ageSec, alpha, 1);
            }

            // --- CHARGED CREEPER & CREEPER ---
            case ELECTRIC_SCORCH -> {
                renderLolTerrain(g, p, 0x1E82FF, alpha * 0.82f, 9);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.50f) {
                        stormArcProp(g, s.pos.x, s.pos.y, s.pos.z, 0.55f + s.seed * 0.55f, ageSec, s.seed, 0x36A8FF, 0xE6F8FF, alpha * 0.90f);
                    }
                }
            }
            case BLAST_CRATER -> {
                renderLolTerrain(g, p, 0x383430, alpha * 0.68f, 7);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.68f) {
                        rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.26f, (0.20f + s.seed * 0.34f) * intro,
                                s.angle, 0x2C2E32, 0x16181A, alpha * 0.92f);
                    }
                }
            }

            // --- DROWNED (sea-wave crests, storm arcs & seamless aqua caustics) ---
            case DRAG_CHANNEL -> {
                for (PropSpot s : p.props) {
                    if (s.seed < 0.72f) {
                        waterCrestProp(g, s.pos.x, s.pos.y, s.pos.z, (0.28f + s.seed * 0.34f) * intro, s.angle, ageSec, alpha * 0.88f);
                    }
                }
            }
            case FOAM_WAKE -> {
                renderLolTerrain(g, p, 0x22C8DE, alpha * 0.66f, 2);
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }
            case TIDE_POOL -> {
                renderLolTerrain(g, p, 0x14C8D8, alpha * 0.78f, 6);
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }
            case STORM_WATER_RING -> {
                renderLolTerrain(g, p, 0x1298BA, alpha * 0.68f, 6);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.52f) {
                        waterCrestProp(g, s.pos.x, s.pos.y, s.pos.z, (0.36f + s.seed * 0.42f) * intro, s.angle, ageSec, alpha * 0.90f);
                    } else if (s.seed < 0.78f) {
                        stormArcProp(g, s.pos.x, s.pos.y, s.pos.z, 0.75f + s.seed * 0.65f, ageSec, s.seed, 0x3CE8FF, 0xECFFFF, alpha * 0.92f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }

            // --- ELDER GUARDIAN & GUARDIAN (faceted prismarine crystal clusters + sea-caustic ripples, ZERO wavy circles!) ---
            case SCALDED_LANE -> {
                for (PropSpot s : p.props) {
                    if (s.seed < 0.75f) {
                        flameTongueProp(g, s.pos.x, s.pos.y, s.pos.z, (0.32f + s.seed * 0.38f) * intro, ageSec, s.seed, 0xFF6820, 0xFFF0B4, alpha * 0.90f);
                    }
                }
            }
            case PRISMARINE_SCALES -> {
                renderLolTerrain(g, p, 0x1AA8A0, alpha * 0.62f, 13);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.76f) {
                        float h = (0.28f + s.seed * 0.44f) * intro;
                        scaleProp(g, s.pos.x, s.pos.y, s.pos.z, h, s.angle, 0x1F8F8A, 0x9EFFF8, alpha * 0.94f);
                    }
                }
            }
            case SEA_SANCTUARY -> {
                renderLolTerrain(g, p, 0x22C4BE, alpha * 0.64f, 13);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.48f && s.seed < 0.62f) {
                        crystalShardProp(g, s.pos.x, s.pos.y, s.pos.z, (0.32f + s.seed * 0.42f) * intro,
                                s.angle, 0x167A7C, 0xA8FFF8, alpha * 0.90f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }
            case ABYSSAL_VORTEX -> {
                renderLolTerrain(g, p, 0x14B8B4, alpha * 0.80f, 6);
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }

            // --- ENDER DRAGON (3 parallel glowing dragon-claw trenches!) & ENDERMAN (floating dimensional shatter shards!) ---
            case DRAGON_BREATH_POOL -> renderLolTerrain(g, p, 0x9C2EE0, alpha * 0.74f, 3);
            case CLAW_GOUGE -> {
                // 3 dramatic parallel curved dragon-claw slash rifts carved into the ground with void magma inside!
                dragonClawTrenchesProp(g, p, intro, alpha);
            }
            case WING_GUST_RING -> renderLolTerrain(g, p, 0x7A24B8, alpha * 0.56f, 3);
            case VOID_RIFT -> {
                boolean isEnderman = p.hero.equals("enderman");
                renderLolTerrain(g, p, isEnderman ? 0x9A2EFF : 0x8C38FF, alpha * 0.84f, isEnderman ? 14 : 5);
                for (PropSpot s : p.props) {
                    float bob = (float) Math.sin(ageSec * 2.8f + s.seed * 12f) * 0.04f;
                    int crystalCol = isEnderman ? (s.seed < 0.5f ? 0x62FF9E : 0xB84BFF) : (s.seed < 0.5f ? 0x4896FF : 0xD66BFF);
                    crystalShardProp(g, s.pos.x, s.pos.y + bob, s.pos.z, (0.34f + s.seed * 0.52f) * intro,
                            s.seed * 6.28f, 0x2A1A68, crystalCol, alpha * 0.94f);
                }
                drawMiniCritters(g, p, ageSec, alpha, 4);
            }
            case ENDER_MARK -> {
                renderLolTerrain(g, p, 0x9C2EFF, alpha * 0.70f, 14);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.72f) {
                        double hover = 0.16 + 0.36 * s.seed + 0.06 * Math.sin(ageSec * 4.2 + s.seed * 15.0);
                        crystalShardProp(g, s.pos.x, s.pos.y + hover, s.pos.z, (0.24f + s.seed * 0.32f) * intro,
                                s.angle + ageSec * 0.8f, 0x1C0A30, s.seed < 0.45f ? 0x64FFAA : 0xC85AFF, alpha * 0.92f);
                    }
                }
            }

            // --- GHAST ---
            case SOUL_SCORCH -> {
                renderLolTerrain(g, p, 0x62E2FF, alpha * 0.72f, 12);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.68f) {
                        flameTongueProp(g, s.pos.x, s.pos.y, s.pos.z, (0.38f + s.seed * 0.42f) * intro, ageSec, s.seed, 0x24A8D8, 0xD8FFFF, alpha * 0.90f);
                    }
                }
            }

            // --- IRON GOLEM (tilted 3D forged silver-iron armor plates + incandescent forge sparks — ZERO starburst!) ---
            case STEEL_CRATER, FORGE_CRACK_RING -> {
                if (p.shape != Shape.LINE) renderLolTerrain(g, p, 0x8C9BA8, alpha * 0.46f, 7);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.76f) {
                        ironPlateProp(g, s.pos.x, s.pos.y, s.pos.z, (0.30f + s.seed * 0.38f) * intro, s.angle, alpha * 0.95f);
                    } else {
                        fireflyProp(g, s.pos.x, s.pos.y + 0.25 + 0.35 * Math.sin(ageSec * 6.0 + s.seed * 18), s.pos.z,
                                ageSec, s.seed, 0xE8F6FF, alpha * 0.95f);
                    }
                }
            }
            case POPPY_BLOOM -> {
                renderLolTerrain(g, p, 0xA8BAC8, alpha * 0.48f, 3);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.70f) {
                        float sway = (float) Math.sin(ageSec * 2.8f + s.seed * 17f) * 0.05f;
                        float h = (0.34f + s.seed * 0.44f) * intro;
                        flowerProp(g, s.pos.x, s.pos.y, s.pos.z, h, sway, 0xE82038, alpha * 0.95f);
                    }
                }
            }

            // --- KILLER RABBIT (#2a: Realistic wet glossy arterial blood splatter + bright crimson-gold slash glints!) ---
            case BLOOD_SPLATTER -> {
                renderLolTerrain(g, p, 0xB80E22, alpha * 0.92f, 25);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.68f) {
                        double len = (0.42 + s.seed * 0.62) * intro;
                        Vec3 d = new Vec3(Math.cos(s.angle), 0, Math.sin(s.angle));
                        Vec3 p0 = s.pos.add(0, 0.025, 0);
                        Vec3 mid = p0.add(d.scale(len * 0.5)).add(0, 0.16 * Math.max(0f, 1f - ageSec * 1.3f), 0);
                        Vec3 p1 = p0.add(d.scale(len));
                        int col = s.seed < 0.35f ? 0x7A0614 : 0xD8142C;
                        g.line(p0, mid, 0.068 * (1.0 - 0.3 * s.seed), argb(col, alpha * 0.92f));
                        g.line(mid, p1, 0.036, argb(0xFF4254, alpha * 0.90f));
                        if (s.seed > 0.42f) {
                            // Crisp radiant rose-gold vital slash gleam & glowing floating blood-light mote
                            g.line(p0.add(0, 0.05, 0), p1.add(0, 0.10, 0), 0.028, argb(0xFFE4B8, alpha * 0.85f * Math.max(0.2f, 1f - ageSec * 0.9f)));
                            starCrystalProp(g, mid.x, mid.y + 0.12 + 0.14 * Math.sin(ageSec * 5.0 + s.seed * 12), mid.z,
                                    0.10 * intro, ageSec * 3.0 + s.seed * 6.0, 0xFF7888, alpha * 0.88f);
                        }
                    }
                }
            }

            // --- MAGMA CUBE (Image 3 Magma Eruption: lolMode 0 tectonic lava chasm + jagged raised dark basalt plates!) ---
            case VOLCANIC_CRACKS -> {
                renderLolTerrain(g, p, 0xFF3A08, alpha * 0.92f, 0);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.44f && s.seed < 0.65f) {
                        rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.32f, (0.28f + s.seed * 0.42f) * intro,
                                s.angle, 0x2A2224, 0x161214, alpha * 0.95f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }
            case MAGMA_SPLASH_RING -> {
                renderLolTerrain(g, p, 0xFF5A10, alpha * 0.86f, 0);
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }
            case LAVA_RIVER -> {
                renderLolTerrain(g, p, 0xFF420A, alpha * 0.92f, 0);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.55f) {
                        rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.28f, (0.24f + s.seed * 0.34f) * intro,
                                s.angle, 0x261E20, 0x141012, alpha * 0.94f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }
            case LAVA_CALDERA -> {
                renderLavaCaldera(g, p, ageSec, intro, alpha);
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }

            // --- MUTANT ZOMBIE (heaved 3D mossy cobblestone earth-slabs + dark plague mud boils — ZERO starburst rectangle!) ---
            case ROT_CRATER, BOULDER_PIT, SEISMIC_ROT_CRATER -> {
                if (p.shape != Shape.LINE) renderLolTerrain(g, p, 0x4E5C2E, alpha * 0.52f, 7);
                boolean boulderHeavy = p.style == Style.BOULDER_PIT;
                for (PropSpot s : p.props) {
                    if (s.seed < 0.72f) {
                        float scale = boulderHeavy ? 1.25f : 1.0f;
                        rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.32f * scale, (0.28f + s.seed * 0.44f) * intro * scale,
                                s.angle, s.seed < 0.42f ? 0x5A6E34 : 0x4A4C46, 0x262A22, alpha * 0.95f);
                    } else {
                        // Glistening green-olive plague mud pustule boil
                        double pulseR = (0.18 + 0.08 * Math.sin(ageSec * 5.0 + s.seed * 12.0)) * intro;
                        hexCap(g, s.pos.x, s.pos.y + 0.015, s.pos.z, pulseR, 0x6AA838, alpha * 0.86f, 2);
                    }
                }
                if (!boulderHeavy) drawMiniCritters(g, p, ageSec, alpha, 5);
            }

            // --- PANDA (lolMode 10 mathematically exact rotating Yin-Yang Koi Fish!) ---
            case INK_BRUSH_LANE -> {
                for (CellQuad q : p.surface) {
                    boolean yang = q.angNorm >= 0.5f;
                    g.lolQuad(q.p0, q.u0, q.v0, q.p1, q.u1, q.v1, q.p2, q.u2, q.v2, q.p3, q.u3, q.v3,
                            argb(yang ? 0xF5F7FB : 0x101318, alpha * (yang ? 0.72f : 0.86f)), 3);
                }
            }
            case WIND_INK_CONE -> renderLolTerrain(g, p, 0xD8DEE8, alpha * 0.64f, 3);
            case TAI_CHI_INK -> renderLolTerrain(g, p, 0xF5F7FB, alpha * 0.96f, 10);
            case BAMBOO_GROVE -> {
                renderLolTerrain(g, p, 0x2D8834, alpha * 0.74f, 3);
                for (PropSpot s : p.props) {
                    float sway = (float) Math.sin(ageSec * 2.4f + s.seed * 14f) * 0.05f;
                    if (s.distNorm > 0.56f) {
                        grassTuftProp(g, s.pos.x, s.pos.y, s.pos.z, (0.42f + s.seed * 0.35f) * intro, sway, 0x1E6E28, 0x52D65E, alpha * 0.92f);
                    }
                    if (s.seed < 0.65f) {
                        float h = (0.55f + s.seed * 0.92f) * intro;
                        bambooShootProp(g, s.pos.x, s.pos.y, s.pos.z, h, sway, alpha * 0.94f);
                    } else {
                        fireflyProp(g, s.pos.x, s.pos.y + 0.4 + 0.35 * Math.sin(ageSec * 2.3 + s.seed * 11), s.pos.z,
                                ageSec, s.seed, 0x9EFFA8, alpha * 0.9f);
                    }
                }
            }

            // --- PAGE 3 HEROES (100% distinct 3D ground signatures — ZERO dashed circle/octagon/spoke stencils!) ---
            case DREAM_MIST -> {
                renderLolTerrain(g, p, 0x6278F0, alpha * 0.72f, 15);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.66f) {
                        double hy = 0.28 + 0.36 * Math.sin(ageSec * 2.2 + s.seed * 14.0);
                        starCrystalProp(g, s.pos.x, s.pos.y + hy, s.pos.z, 0.16 * intro, ageSec * 2.0 + s.seed * 6.0,
                                s.seed < 0.35f ? 0xFFE888 : 0xA8C0FF, alpha * 0.94f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 6);
            }
            case NIGHT_STRIKE_LANE -> {
                for (PropSpot s : p.props) {
                    if (s.seed < 0.72f) {
                        starCrystalProp(g, s.pos.x, s.pos.y + 0.32 + 0.20 * s.seed, s.pos.z, 0.14 * intro,
                                ageSec * 3.0 + s.seed * 6.0, 0x8CA4FF, alpha * 0.90f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 6);
            }
            case BASTION_GOLD_SEAL -> {
                renderLolTerrain(g, p, 0xE8A824, alpha * 0.56f, 16);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.44f) {
                        double bob = 0.18 + 0.12 * Math.sin(ageSec * 4.2 + s.seed * 16);
                        goldCoinProp(g, s.pos.x, s.pos.y + bob, s.pos.z, 0.15 * intro, ageSec * 3.8 + s.seed * 6.28, alpha * 0.95f);
                    } else if (s.seed < 0.78f) {
                        goldIngotProp(g, s.pos.x, s.pos.y + 0.04, s.pos.z, s.angle, alpha * 0.95f);
                    }
                }
            }
            case BRUTE_GILDED_CRATER -> {
                if (p.shape != Shape.LINE && p.shape != Shape.CROSS) renderLolTerrain(g, p, 0xF09C22, alpha * 0.68f, 16);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.68f) {
                        // Split dark Nether blackstone wedges glowing with molten gold along the fracture edge!
                        rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.30f, (0.26f + s.seed * 0.40f) * intro,
                                s.angle, 0x261E22, 0x140E12, alpha * 0.96f);
                        g.line(s.pos.add(0, 0.04, 0), s.pos.add(Math.cos(s.angle) * 0.45, 0.06, Math.sin(s.angle) * 0.45),
                                0.065, argb(0xFFC43A, alpha * 0.92f));
                    } else {
                        goldIngotProp(g, s.pos.x, s.pos.y + 0.05, s.pos.z, s.angle, alpha * 0.92f);
                    }
                }
            }
            case POWDER_CROSSHAIR -> renderLolTerrain(g, p, 0xE63848, alpha * 0.72f, 17);
            case SMOKESCREEN_POOL -> {
                for (PropSpot s : p.props) {
                    if (s.seed < 0.72f) {
                        double drift = 0.08 + 0.07 * Math.sin(ageSec * 1.8 + s.seed * 11.0);
                        int tone = s.seed < 0.36f ? 0x1A1820 : 0x2B2933;
                        hexCap(g, s.pos.x, s.pos.y + drift, s.pos.z,
                                (0.45 + s.seed * 0.45) * intro, tone, alpha * 0.44f, 0);
                    }
                }
            }
            case RAVAGER_STAMPEDE -> {
                // Twin parallel plowed beast-hoof furrows + kicked-out siege gravel boulders (ZERO starburst!)
                ravagerFurrowsProp(g, p, intro, alpha);
            }
            case MASONRY_SINKHOLE, FAULTLINE_FRACTURE -> {
                if (p.shape != Shape.LINE) renderLolTerrain(g, p, 0x70D8FF, alpha * 0.62f, 18);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.72f) {
                        stoneBrickProp(g, s.pos.x, s.pos.y, s.pos.z, (0.22f + s.seed * 0.34f) * intro, s.angle, alpha * 0.95f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 7);
            }
            case BONE_PALISADE_RING -> {
                renderLolTerrain(g, p, 0xC8D8D0, alpha * 0.56f, 19);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.48f && s.seed < 0.68f) {
                        boneStakeProp(g, s.pos.x, s.pos.y, s.pos.z, (0.65f + s.seed * 0.45f) * intro, s.angle, alpha * 0.95f);
                    }
                }
            }
            case SPECTRAL_CAVALRY_WAKE -> {
                // Paired flaming jade-teal horseshoe prints + drifting ghostly wisps (ZERO dashed circle!)
                for (PropSpot s : p.props) {
                    if (s.seed < 0.76f) {
                        horseshoeProp(g, s.pos.x, s.pos.y + 0.025, s.pos.z, s.angle, 0x4CF2D4, 0xE4FFF8, alpha * 0.92f);
                    } else {
                        fireflyProp(g, s.pos.x, s.pos.y + 0.35 + 0.30 * Math.sin(ageSec * 4.5 + s.seed * 14), s.pos.z,
                                ageSec, s.seed, 0x80FFE8, alpha * 0.92f);
                    }
                }
            }

            // --- PAGE 4 & 5 HEROES ---
            case SLIME_GEL_POOL -> {
                renderLolTerrain(g, p, 0x52E848, alpha * 0.78f, 20);
                drawMiniCritters(g, p, ageSec, alpha, 8);
            }
            case CRIMSON_WEB_TRAP -> {
                // 3D taut criss-crossing spider-silk cables stretched across tilted ground pegs (no clipped disc!)
                int silkRgb = p.hero.equals("spider") ? 0xE8324C : 0xECE8DC;
                renderLolTerrain(g, p, silkRgb, alpha * 0.52f, 21);
                spiderWebCablesProp(g, p, silkRgb, intro, alpha);
                drawMiniCritters(g, p, ageSec, alpha, 9);
            }
            case FROST_CRYSTAL_TOMB -> {
                renderLolTerrain(g, p, 0x66D8FF, alpha * 0.76f, 22);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.44f && s.seed < 0.68f) {
                        crystalShardProp(g, s.pos.x, s.pos.y, s.pos.z, (0.42f + s.seed * 0.62f) * intro,
                                s.angle, 0x246C9E, 0xB8F4FF, alpha * 0.92f);
                    }
                }
            }
            case SCULK_SONAR_WELL -> {
                renderLolTerrain(g, p, 0x18E2D8, alpha * 0.84f, 23);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.42f && s.seed < 0.56f) {
                        crystalShardProp(g, s.pos.x, s.pos.y, s.pos.z, (0.34f + s.seed * 0.44f) * intro,
                                s.angle, 0x052830, 0x2CECE6, alpha * 0.92f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 10);
            }
            case NECROTIC_WITHER_REALM -> {
                // Wither Skeleton Q/E: rimless charred obsidian soot + jagged dark charcoal shards + glowing orange embers
                // (ZERO dashed outer circle, ZERO wavy 4-petal blob, ZERO beige paper triangles!)
                renderLolTerrain(g, p, 0xFF6A28, alpha * 0.52f, 24);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.56f) {
                        charcoalShardProp(g, s.pos.x, s.pos.y, s.pos.z, (0.28f + s.seed * 0.36f) * intro, s.angle, 0x18131C, 0xFF6B28, alpha * 0.94f);
                    } else {
                        fireflyProp(g, s.pos.x, s.pos.y + 0.18 + 0.48 * ((ageSec * 0.65f + s.seed) % 1.0f), s.pos.z,
                                ageSec, s.seed, 0xFFA248, alpha * 0.92f);
                    }
                }
            }
            case GRAVE_SOIL_PIT -> {
                // Zombie Q/W/R: churned burial dirt mounds + rising 3D undead skeletal hands + crooked mossy gravestones!
                boolean bloodRitual = p.hero.equals("zombie") && p.skill.equals("rend");
                if (p.shape != Shape.LINE) renderLolTerrain(g, p, bloodRitual ? 0x8A1822 : 0x3F4F28, alpha * 0.46f, 7);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.42f) {
                        zombieHandProp(g, s.pos.x, s.pos.y, s.pos.z, (0.42f + s.seed * 0.34f) * intro, s.angle,
                                bloodRitual ? 0xB83238 : 0x628A54, alpha * 0.95f);
                    } else if (s.seed < 0.72f) {
                        gravestoneProp(g, s.pos.x, s.pos.y, s.pos.z, (0.38f + s.seed * 0.32f) * intro, s.angle,
                                bloodRitual ? 0x4A2226 : 0x485046, alpha * 0.94f);
                    } else {
                        rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.24f, 0.16f * intro, s.angle, 0x3C3024, 0x241C14, alpha * 0.90f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 5);
            }
            case BLOOD_GRUDGE_ARENA -> {
                // Zombified Piglin Q/W/R: Nether-gold berserker chains + jagged gilded blackstone + crimson slash sparks
                // (ZERO dashed circle + wavy 4-petal symbol!)
                if (p.shape != Shape.LINE) renderLolTerrain(g, p, 0xD83828, alpha * 0.42f, 16);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.42f && s.seed < 0.45f) {
                        double bob = 0.22 + 0.16 * Math.sin(ageSec * 5.0 + s.seed * 14.0);
                        goldChainLinkProp(g, s.pos.x, s.pos.y + bob, s.pos.z, s.angle + ageSec * 2.4f, 0xF5B82E, 0xFF4238, alpha * 0.94f);
                    } else if (s.seed < 0.76f) {
                        charcoalShardProp(g, s.pos.x, s.pos.y, s.pos.z, (0.24f + s.seed * 0.28f) * intro, s.angle, 0x241818, 0xF2B230, alpha * 0.90f);
                    } else {
                        fireflyProp(g, s.pos.x, s.pos.y + 0.25 + 0.45 * ((ageSec * 0.8f + s.seed) % 1.0f), s.pos.z,
                                ageSec, s.seed, 0xFFD864, alpha * 0.94f);
                    }
                }
            }
        }
    }

    /** Renders the entire terrain mesh through our LOL/Dota2 procedural GLSL shaders (planar UVs for modes 5..11 = ZERO seams!). */
    private static void renderLolTerrain(GpuSkillFx.Geometry g, Patch p, int rgb, float alpha, int lolMode) {
        int col = argb(rgb, alpha);
        boolean planar = lolMode >= 5;
        for (CellQuad q : p.surface) {
            if (g.quads.size() >= g.limit) break;
            if (planar) {
                g.lolQuad(q.p0, q.pu0, q.pv0, q.p1, q.pu1, q.pv1, q.p2, q.pu2, q.pv2, q.p3, q.pu3, q.pv3, col, lolMode);
            } else {
                g.lolQuad(q.p0, q.u0, q.v0, q.p1, q.u1, q.v1, q.p2, q.u2, q.v2, q.p3, q.u3, q.v3, col, lolMode);
            }
        }
    }

    private static void renderCrater(GpuSkillFx.Geometry g, Patch p, float alpha,
                                     int crackRgb, int rubbleTopRgb, int rubbleSideRgb, boolean rubble) {
        // lolMode 7: radial shatter fracture rays + pulverized blast pit (distinct from magma Voronoi!)
        renderLolTerrain(g, p, crackRgb, alpha * 0.94f, 7);
        if (!rubble) return;
        for (PropSpot s : p.props) {
            if (s.distNorm > 0.48f && s.seed < 0.66f) {
                float h = 0.22f + s.seed * 0.36f;
                rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.26f, h, s.angle, rubbleTopRgb, rubbleSideRgb, alpha * 0.92f);
            }
        }
    }

    /**
     * Spawns, animates, and fades tiny 3D miniature creature critters strictly inside each skill's footprint:
     * 0=mini worker bees, 1=mini 8-legged cave spiders, 2=mini hopping magma/ember slimes,
     * 3=mini darting aqua reef fish, 4=mini skittering purple endermites, 5=mini crawling rot mites.
     */
    private static void drawMiniCritters(GpuSkillFx.Geometry g, Patch p, float ageSec, float alpha, int kind) {
        if (alpha < 0.05f || p.props.isEmpty() || g.quads.size() >= g.limit) return;
        int count = Math.min(7, p.props.size());
        for (int i = 0; i < count && g.quads.size() < g.limit; i++) {
            PropSpot anchor = p.props.get((i * 2) % p.props.size());
            // Repeating 1.8s local life cycle: spawn (0->0.2), travel (0.2->0.8), fade out (0.8->1.0)
            float cycle = (ageSec * (0.48f + anchor.seed * 0.24f) + anchor.seed * 3.7f) % 1.0f;
            float lifeAlpha = alpha * Math.min(1f, cycle / 0.18f) * Math.min(1f, (1f - cycle) / 0.24f);
            if (lifeAlpha < 0.04f) continue;

            float yaw = anchor.angle + (float) Math.sin(cycle * Math.PI * 2.0 + anchor.seed * 9.0) * 0.75f;
            double travel = (cycle - 0.5) * 0.85;
            double cx = anchor.pos.x + Math.cos(yaw) * travel;
            double cz = anchor.pos.z + Math.sin(yaw) * travel;
            double cy = anchor.pos.y + 0.04;
            switch (kind) {
                case 0 -> drawMiniBee(g, cx, cy + 0.28 + Math.sin(ageSec * 8.0 + i) * 0.12, cz, yaw, ageSec, lifeAlpha);
                case 1 -> drawMiniSpider(g, cx, cy, cz, yaw, ageSec, lifeAlpha, 0x0B3814, 0x45FF64);
                case 2 -> {
                    double hop = Math.abs(Math.sin(cycle * Math.PI * 3.0)) * 0.28;
                    drawMiniCubeCritter(g, cx, cy + hop, cz, 0.085, 0x241414, 0xFF6B14, lifeAlpha);
                }
                case 3 -> drawMiniFish(g, cx, cy + 0.06, cz, yaw, ageSec, lifeAlpha);
                case 4 -> drawMiniEndermite(g, cx, cy, cz, yaw, ageSec, lifeAlpha);
                case 6 -> drawMiniPhantom(g, cx, cy + 0.55 + Math.sin(ageSec * 5.0 + i) * 0.22, cz, yaw, ageSec, lifeAlpha);
                case 7 -> drawMiniSilverfish(g, cx, cy, cz, yaw, ageSec, lifeAlpha);
                case 8 -> {
                    double hop = Math.abs(Math.sin(cycle * Math.PI * 3.0)) * 0.36;
                    drawMiniCubeCritter(g, cx, cy + hop, cz, 0.095, 0x3CC838, 0x92FF7A, lifeAlpha * 0.92f);
                }
                case 9 -> drawMiniSpider(g, cx, cy, cz, yaw, ageSec, lifeAlpha, 0x240A10, 0xFF2848);
                case 10 -> fireflyProp(g, cx, cy + 0.28 + Math.sin(ageSec * 3.5 + i) * 0.20, cz, ageSec, anchor.seed, 0x42FFF4, lifeAlpha);
                default -> drawMiniCubeCritter(g, cx, cy + 0.02, cz, 0.070, 0x333B22, 0x7E9644, lifeAlpha);
            }
        }
    }

    /** Tiny 3D animated 8-legged cave spiderling (shared with CaveWebSurface for R creeping web!). */
    static void drawMiniSpider(GpuSkillFx.Geometry g, double x, double y, double z,
                               float yaw, float ageSec, float alpha, int bodyRgb, int eyeRgb) {
        if (alpha < 0.04f || g.quads.size() >= g.limit) return;
        double ca = Math.cos(yaw), sa = Math.sin(yaw);
        Vec3 fwd = new Vec3(ca, 0, sa);
        Vec3 side = new Vec3(-sa, 0, ca);
        Vec3 c = new Vec3(x, y + 0.055, z);
        // Abdomen (rear) + cephalothorax (front)
        miniBox(g, c.subtract(fwd.scale(0.065)), fwd, side, 0.075, 0.058, 0.055, bodyRgb, alpha);
        miniBox(g, c.add(fwd.scale(0.055)), fwd, side, 0.052, 0.046, 0.044, 0x0D4D1A, alpha);
        // Tiny glowing venomous eyes
        Vec3 eyeL = c.add(fwd.scale(0.105)).add(side.scale(-0.022)).add(0, 0.014, 0);
        Vec3 eyeR = c.add(fwd.scale(0.105)).add(side.scale(0.022)).add(0, 0.014, 0);
        g.line(eyeL, eyeL.add(0, 0.016, 0), 0.016, argb(eyeRgb, alpha));
        g.line(eyeR, eyeR.add(0, 0.016, 0), 0.016, argb(eyeRgb, alpha));
        // 4 pairs of rapidly skittering arachnid legs!
        int legCol = argb(0x166824, alpha * 0.95f);
        for (int s : new int[]{-1, 1}) {
            for (int l = 0; l < 4; l++) {
                float step = (float) Math.sin(ageSec * 22f + l * 1.6f + (s > 0 ? 0f : 3.14f)) * 0.032f;
                double fb = (l - 1.5) * 0.045;
                Vec3 root = c.add(fwd.scale(fb)).add(side.scale(s * 0.042));
                Vec3 knee = root.add(side.scale(s * 0.068)).add(fwd.scale(fb * 0.35 + step)).add(0, 0.042, 0);
                Vec3 foot = root.add(side.scale(s * 0.115)).add(fwd.scale(fb * 0.65 + step * 1.4)).add(0, -0.045, 0);
                g.line(root, knee, 0.014, legCol);
                g.line(knee, foot, 0.012, legCol);
            }
        }
    }

    private static void drawMiniBee(GpuSkillFx.Geometry g, double x, double y, double z, float yaw, float ageSec, float alpha) {
        double ca = Math.cos(yaw), sa = Math.sin(yaw);
        Vec3 fwd = new Vec3(ca, 0, sa);
        Vec3 side = new Vec3(-sa, 0, ca);
        Vec3 c = new Vec3(x, y, z);
        miniBox(g, c.add(fwd.scale(0.03)), fwd, side, 0.055, 0.045, 0.045, 0xFFD438, alpha);
        miniBox(g, c.subtract(fwd.scale(0.04)), fwd, side, 0.045, 0.044, 0.044, 0x261A0E, alpha);
        float flap = (float) Math.sin(ageSec * 36f) * 0.065f;
        for (int s : new int[]{-1, 1}) {
            Vec3 root = c.add(0, 0.048, 0).add(side.scale(s * 0.03));
            Vec3 tip = root.add(side.scale(s * 0.085)).add(0, 0.035 + flap, 0);
            quadDouble(g, root.subtract(fwd.scale(0.03)), root.add(fwd.scale(0.03)),
                    tip.add(fwd.scale(0.025)), tip.subtract(fwd.scale(0.025)), 0xF5FFFF, alpha * 0.78f, 2);
        }
    }

    private static void drawMiniCubeCritter(GpuSkillFx.Geometry g, double x, double y, double z,
                                            double r, int shellRgb, int coreRgb, float alpha) {
        Vec3 fwd = new Vec3(1, 0, 0), side = new Vec3(0, 0, 1);
        miniBox(g, new Vec3(x, y + r, z), fwd, side, r, r, r, shellRgb, alpha);
        miniBox(g, new Vec3(x, y + r * 0.9, z), fwd, side, r * 0.65, r * 0.35, r * 0.65, coreRgb, alpha * 0.95f);
    }

    private static void drawMiniFish(GpuSkillFx.Geometry g, double x, double y, double z, float yaw, float ageSec, float alpha) {
        double ca = Math.cos(yaw), sa = Math.sin(yaw);
        Vec3 fwd = new Vec3(ca, 0, sa);
        Vec3 side = new Vec3(-sa, 0, ca);
        Vec3 c = new Vec3(x, y, z);
        float wag = (float) Math.sin(ageSec * 18f) * 0.045f;
        miniBox(g, c, fwd, side, 0.085, 0.038, 0.034, 0x2CE8FF, alpha);
        Vec3 tailBase = c.subtract(fwd.scale(0.085));
        Vec3 tailTip = tailBase.subtract(fwd.scale(0.075)).add(side.scale(wag));
        g.line(tailBase, tailTip, 0.032, argb(0xD8FFFF, alpha * 0.9f));
    }

    private static void drawMiniEndermite(GpuSkillFx.Geometry g, double x, double y, double z, float yaw, float ageSec, float alpha) {
        double ca = Math.cos(yaw), sa = Math.sin(yaw);
        Vec3 fwd = new Vec3(ca, 0, sa);
        Vec3 side = new Vec3(-sa, 0, ca);
        Vec3 c = new Vec3(x, y + 0.045, z);
        float wiggle = (float) Math.sin(ageSec * 20f) * 0.025f;
        miniBox(g, c.add(fwd.scale(0.055)), fwd, side, 0.048, 0.042, 0.045, 0x3A165E, alpha);
        miniBox(g, c.subtract(fwd.scale(0.035)).add(side.scale(wiggle)), fwd, side, 0.062, 0.036, 0.040, 0x240B3B, alpha);
        g.line(c.add(fwd.scale(0.095)), c.add(fwd.scale(0.115)), 0.020, argb(0xFF66FF, alpha));
    }

    private static void drawMiniPhantom(GpuSkillFx.Geometry g, double x, double y, double z, float yaw, float ageSec, float alpha) {
        double ca = Math.cos(yaw), sa = Math.sin(yaw);
        Vec3 fwd = new Vec3(ca, 0, sa), side = new Vec3(-sa, 0, ca);
        Vec3 c = new Vec3(x, y, z);
        float flap = (float) Math.sin(ageSec * 14f) * 0.09f;
        miniBox(g, c, fwd, side, 0.085, 0.025, 0.035, 0x283668, alpha);
        for (int s : new int[]{-1, 1}) {
            Vec3 root = c.add(side.scale(s * 0.035));
            Vec3 tip = root.add(side.scale(s * 0.16)).subtract(fwd.scale(0.04)).add(0, flap, 0);
            quadDouble(g, root.add(fwd.scale(0.045)), root.subtract(fwd.scale(0.045)),
                    tip.subtract(fwd.scale(0.025)), tip.add(fwd.scale(0.025)), 0x4256A2, alpha * 0.88f, 0);
        }
        g.line(c.add(fwd.scale(0.08)), c.add(fwd.scale(0.10)), 0.018, argb(0x76FF7A, alpha));
    }

    private static void drawMiniSilverfish(GpuSkillFx.Geometry g, double x, double y, double z, float yaw, float ageSec, float alpha) {
        double ca = Math.cos(yaw), sa = Math.sin(yaw);
        Vec3 fwd = new Vec3(ca, 0, sa), side = new Vec3(-sa, 0, ca);
        Vec3 c = new Vec3(x, y + 0.035, z);
        for (int seg = 0; seg < 3; seg++) {
            float wig = (float) Math.sin(ageSec * 24f - seg * 1.4f) * 0.024f;
            double s = 1.0 - seg * 0.24;
            miniBox(g, c.subtract(fwd.scale(seg * 0.068)).add(side.scale(wig)), fwd, side,
                    0.042 * s, 0.028 * s, 0.036 * s, seg == 0 ? 0x8C969E : 0x5E666E, alpha);
        }
    }

    private static void goldCoinProp(GpuSkillFx.Geometry g, double x, double y, double z, double r, double spin, float alpha) {
        Vec3 d = new Vec3(Math.cos(spin) * r, 0, Math.sin(spin) * r);
        Vec3 u = new Vec3(0, r, 0);
        Vec3 c = new Vec3(x, y, z);
        quadDouble(g, c.subtract(d).subtract(u), c.add(d).subtract(u), c.add(d).add(u), c.subtract(d).add(u), 0xE6A818, alpha, 0);
        g.line(c.add(u.scale(0.85)), c.subtract(u.scale(0.85)), r * 0.35, argb(0xFFF08A, alpha * 0.9f));
    }

    private static void boneStakeProp(GpuSkillFx.Geometry g, double x, double y, double z, float h, float yaw, float alpha) {
        Vec3 base = new Vec3(x, y, z);
        Vec3 d = new Vec3(Math.cos(yaw), 0, Math.sin(yaw)).scale(0.11);
        Vec3 s = new Vec3(-d.z, 0, d.x);
        Vec3 tip = base.add(d.scale(1.2)).add(0, h, 0);
        quadDouble(g, base.subtract(s), base.add(s), tip, tip, 0xDDD8C4, alpha, 0);
        quadDouble(g, base.subtract(d), base.add(d), tip, tip, 0xB8B29C, alpha, 0);
    }

    private static void miniBox(GpuSkillFx.Geometry g, Vec3 c, Vec3 fwd, Vec3 side,
                                double hl, double hh, double hw, int rgb, float alpha) {
        Vec3 fx = fwd.scale(hl), sx = side.scale(hw), uy = new Vec3(0, hh, 0);
        Vec3 t0 = c.subtract(fx).subtract(sx).add(uy);
        Vec3 t1 = c.add(fx).subtract(sx).add(uy);
        Vec3 t2 = c.add(fx).add(sx).add(uy);
        Vec3 t3 = c.subtract(fx).add(sx).add(uy);
        Vec3 b0 = t0.subtract(uy.scale(2)), b1 = t1.subtract(uy.scale(2));
        Vec3 b2 = t2.subtract(uy.scale(2)), b3 = t3.subtract(uy.scale(2));
        quadDouble(g, t0, t1, t2, t3, rgb, alpha, 0);
        quadDouble(g, b0, b1, t1, t0, rgb, alpha * 0.9f, 0);
        quadDouble(g, b2, b3, t3, t2, rgb, alpha * 0.9f, 0);
    }

    private static void grassTuftProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                      float h, float sway, int darkRgb, int tipRgb, float alpha) {
        Vec3 base = new Vec3(x, y, z);
        for (int b = 0; b < 3; b++) {
            double ang = b * 2.094 + x * 1.7;
            double lean = 0.16 + b * 0.05;
            Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 side = new Vec3(-d.z, 0, d.x).scale(0.065);
            Vec3 tip = base.add(d.scale(lean + sway)).add(0, h * (0.85 + 0.15 * b), 0);
            quadDouble(g, base.subtract(side), base.add(side), tip, tip, b == 2 ? tipRgb : darkRgb, alpha, 0);
        }
    }

    private static void fireflyProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                    float ageSec, float seed, int rgb, float alpha) {
        float glow = 0.55f + 0.45f * (float) Math.sin(ageSec * 6.5f + seed * 23f);
        Vec3 p = new Vec3(x + Math.sin(ageSec * 2.2 + seed * 13) * 0.18, y, z + Math.cos(ageSec * 1.9 + seed * 17) * 0.18);
        g.line(p, p.add(0, 0.045, 0), 0.045, argb(rgb, alpha * glow));
    }

    private static void renderLavaCaldera(GpuSkillFx.Geometry g, Patch p, float ageSec, float intro, float alpha) {
        float pulse = 0.84f + 0.16f * (float) Math.sin(ageSec * 5.5f);
        renderLolTerrain(g, p, 0xFF5510, alpha * 0.96f, 0);
        // Superheated blazing molten core at volcano center (visually telegraphing higher DPS near center!)
        double coreR = p.radius * 0.42 * intro;
        hexCap(g, p.origin.x, p.origin.y + 0.012, p.origin.z, coreR, 0xFF7B18, alpha * pulse * 0.72f, 2);
        hexCap(g, p.origin.x, p.origin.y + 0.015, p.origin.z, coreR * 0.52, 0xFFE668, alpha * pulse * 0.88f, 2);
        for (PropSpot s : p.props) {
            if (s.distNorm < 0.72f) {
                double r = (0.28 + s.seed * 0.22) * (0.85 + 0.15 * Math.sin(ageSec * 4.5 + s.seed * 12));
                int spotCol = s.distNorm < 0.35f ? 0xFFF078 : (s.seed < 0.45f ? 0xFFE052 : 0xFF6B14);
                hexCap(g, s.pos.x, s.pos.y + 0.010, s.pos.z, r, spotCol, alpha * pulse * 0.84f, 2);
            }
        }
        double rimR = p.radius * 0.84;
        double baseY = p.origin.y + 0.018;
        int crags = 18;
        for (int i = 0; i < crags; i++) {
            double a0 = (i / (double) crags) * Math.PI * 2.0;
            double a1 = ((i + 1) / (double) crags) * Math.PI * 2.0;
            double am = (a0 + a1) * 0.5;
            double var = 0.82 + 0.36 * Math.abs(Math.sin(i * 2.17 + 0.4));
            double cragH = (0.95 + 0.55 * var) * intro;
            double innerR = rimR - 0.56;
            double outerR = rimR + 0.48;
            double ridgeR = rimR + 0.05;

            Vec3 in0 = new Vec3(p.origin.x + Math.cos(a0) * innerR, baseY, p.origin.z + Math.sin(a0) * innerR);
            Vec3 in1 = new Vec3(p.origin.x + Math.cos(a1) * innerR, baseY, p.origin.z + Math.sin(a1) * innerR);
            Vec3 out0 = new Vec3(p.origin.x + Math.cos(a0) * outerR, baseY, p.origin.z + Math.sin(a0) * outerR);
            Vec3 out1 = new Vec3(p.origin.x + Math.cos(a1) * outerR, baseY, p.origin.z + Math.sin(a1) * outerR);
            Vec3 peak0 = new Vec3(p.origin.x + Math.cos(a0) * ridgeR, baseY + cragH * 0.86, p.origin.z + Math.sin(a0) * ridgeR);
            Vec3 peak1 = new Vec3(p.origin.x + Math.cos(a1) * ridgeR, baseY + cragH * 0.86, p.origin.z + Math.sin(a1) * ridgeR);
            Vec3 crest = new Vec3(p.origin.x + Math.cos(am) * ridgeR, baseY + cragH * 1.15, p.origin.z + Math.sin(am) * ridgeR);

            int darkRock = (i & 1) == 0 ? 0x261E21 : 0x32272B;
            quadDouble(g, out0, out1, peak1, peak0, darkRock, alpha * 0.95f, 0);
            quadDouble(g, peak0, peak1, crest, crest, 0x3D3136, alpha * 0.95f, 0);
            quadDouble(g, in1, in0, peak0, peak1, 0x5A2316, alpha * 0.94f, 0);
            if ((i & 1) == 0) {
                Vec3 veinBot = in0.lerp(in1, 0.5).add(0, 0.04, 0);
                Vec3 veinTop = peak0.lerp(peak1, 0.5).add(0, -0.08, 0);
                Vec3 tan = new Vec3(-Math.sin(am), 0, Math.cos(am)).scale(0.08);
                quadDouble(g, veinBot.subtract(tan), veinBot.add(tan), veinTop.add(tan.scale(0.5)), veinTop.subtract(tan.scale(0.5)),
                        0xFF6E1A, alpha * pulse * 0.88f, 2);
            }
        }
    }

    // --- Clean Shader-Matched Surface & 3D Prop Helpers (ZERO pinwheel ribbon artifacts!) ---

    private static void emitQuad(GpuSkillFx.Geometry g, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int col, int material) {
        g.surface(a, b, c, d, col, material);
    }

    private static void hexCap(GpuSkillFx.Geometry g, double x, double y, double z, double r, int rgb, float alpha, int material) {
        int col = argb(rgb, alpha);
        Vec3 c = new Vec3(x, y, z);
        for (int i = 0; i < 6; i++) {
            double a0 = i * Math.PI / 3.0;
            double a1 = (i + 1) * Math.PI / 3.0;
            Vec3 p0 = new Vec3(x + Math.cos(a0) * r, y, z + Math.sin(a0) * r);
            Vec3 p1 = new Vec3(x + Math.cos(a1) * r, y, z + Math.sin(a1) * r);
            emitQuad(g, c, p0, p1, c, col, material);
        }
    }

    private static void quadDouble(GpuSkillFx.Geometry g, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int rgb, float alpha, int material) {
        int col = argb(rgb, alpha);
        emitQuad(g, p0, p1, p2, p3, col, material);
        emitQuad(g, p3, p2, p1, p0, col, material);
    }

    private static void flowerProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                   float h, float sway, int petalRgb, float alpha) {
        Vec3 base = new Vec3(x, y, z);
        Vec3 top = new Vec3(x + sway, y + h, z + sway * 0.5);
        Vec3 sx = new Vec3(0.055, 0, 0), sz = new Vec3(0, 0, 0.055);
        quadDouble(g, base.subtract(sx), base.add(sx), top.add(sx), top.subtract(sx), 0x2F8C36, alpha, 0);
        quadDouble(g, base.subtract(sz), base.add(sz), top.add(sz), top.subtract(sz), 0x2F8C36, alpha, 0);
        hexCap(g, top.x, top.y + 0.01, top.z, 0.17, petalRgb, alpha, 0);
        hexCap(g, top.x, top.y + 0.025, top.z, 0.08, 0xFFF280, alpha * 0.9f, 2);
    }

    private static void bambooShootProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                        float h, float sway, float alpha) {
        double w = 0.085;
        Vec3 base = new Vec3(x, y, z);
        Vec3 top = new Vec3(x + sway, y + h, z - sway * 0.4);
        Vec3 sx = new Vec3(w, 0, 0), sz = new Vec3(0, 0, w);
        quadDouble(g, base.subtract(sx), base.add(sx), top.add(sx.scale(0.65)), top.subtract(sx.scale(0.65)), 0x4EA832, alpha, 0);
        quadDouble(g, base.subtract(sz), base.add(sz), top.add(sz.scale(0.65)), top.subtract(sz.scale(0.65)), 0x3D8C27, alpha, 0);
        Vec3 leafBase = top.add(0, -h * 0.18, 0);
        Vec3 leafTip1 = leafBase.add(0.28, 0.10, 0.12);
        Vec3 leafTip2 = leafBase.add(-0.24, 0.14, -0.14);
        quadDouble(g, leafBase, leafTip1, leafTip1.add(0, 0.05, 0), leafBase.add(0, 0.06, 0), 0x7CE650, alpha * 0.85f, 0);
        quadDouble(g, leafBase, leafTip2, leafTip2.add(0, 0.05, 0), leafBase.add(0, 0.06, 0), 0x7CE650, alpha * 0.85f, 0);
    }

    private static void scaleProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                  float h, float angle, int bodyRgb, int edgeRgb, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 fwd = new Vec3(ca * 0.22, 0, sa * 0.22);
        Vec3 side = new Vec3(-sa * 0.16, 0, ca * 0.16);
        Vec3 b0 = new Vec3(x, y, z).subtract(side);
        Vec3 b1 = new Vec3(x, y, z).add(side);
        Vec3 tip = new Vec3(x, y + h, z).add(fwd);
        quadDouble(g, b0, b1, tip, tip, bodyRgb, alpha, 0);
        quadDouble(g, b0.add(0, 0.02, 0), b1.add(0, 0.02, 0), tip.add(0, 0.02, 0), tip.add(0, 0.02, 0), edgeRgb, alpha * 0.5f, 2);
    }

    private static void crystalShardProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                         float h, float angle, int coreRgb, int glowRgb, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 sx = new Vec3(ca * 0.11, 0, sa * 0.11);
        Vec3 sz = new Vec3(-sa * 0.11, 0, ca * 0.11);
        Vec3 base = new Vec3(x, y, z);
        Vec3 tip = new Vec3(x + ca * 0.08, y + h, z + sa * 0.08);
        quadDouble(g, base.subtract(sx), base.add(sx), tip, tip, coreRgb, alpha, 0);
        quadDouble(g, base.subtract(sz), base.add(sz), tip, tip, glowRgb, alpha * 0.85f, 2);
    }

    private static void rubbleChunkProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                        float half, float h, float angle, int topRgb, int sideRgb, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 fx = new Vec3(ca * half, 0, sa * half);
        Vec3 fz = new Vec3(-sa * half, 0, ca * half);
        Vec3 b0 = new Vec3(x, y, z).subtract(fx).subtract(fz);
        Vec3 b1 = new Vec3(x, y, z).add(fx).subtract(fz);
        Vec3 b2 = new Vec3(x, y, z).add(fx).add(fz);
        Vec3 b3 = new Vec3(x, y, z).subtract(fx).add(fz);
        Vec3 t0 = b0.add(0, h * 0.45, 0);
        Vec3 t1 = b1.add(0, h, 0);
        Vec3 t2 = b2.add(0, h * 0.92, 0);
        Vec3 t3 = b3.add(0, h * 0.42, 0);
        quadDouble(g, t0, t1, t2, t3, topRgb, alpha, 0);
        quadDouble(g, b1, b2, t2, t1, sideRgb, alpha, 0);
        quadDouble(g, b0, b1, t1, t0, sideRgb, alpha, 0);
    }

    // ==================== Hero-Unique 3D Ground Language Props ====================

    /** Blaze / Ghast / Elder Guardian: flickering 3D sculpted twin-blade flame tongue. */
    private static void flameTongueProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                        float h, float ageSec, float seed, int outerRgb, int coreRgb, float alpha) {
        double sway = Math.sin(ageSec * 9.5 + seed * 21.0) * 0.08;
        double fh = h * (0.82 + 0.24 * Math.sin(ageSec * 12.0 + seed * 13.0));
        Vec3 base = new Vec3(x, y, z);
        Vec3 tip = new Vec3(x + sway, y + fh, z - sway * 0.6);
        Vec3 sx = new Vec3(0.11, 0, 0), sz = new Vec3(0, 0, 0.11);
        quadDouble(g, base.subtract(sx), base.add(sx), tip, tip, outerRgb, alpha * 0.85f, 2);
        quadDouble(g, base.subtract(sz), base.add(sz), tip, tip, outerRgb, alpha * 0.85f, 2);
        Vec3 innerTip = new Vec3(x + sway * 0.5, y + fh * 0.64, z - sway * 0.3);
        quadDouble(g, base.subtract(sx.scale(0.55)), base.add(sx.scale(0.55)), innerTip, innerTip, coreRgb, alpha, 2);
    }

    /** Charged Creeper / Drowned Storm: jagged vertical 3D micro-lightning arc jumping off the floor. */
    private static void stormArcProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                     float h, float ageSec, float seed, int outerRgb, int coreRgb, float alpha) {
        float flicker = 0.65f + 0.35f * (float) Math.sin(ageSec * 28.0 + seed * 19.0);
        double j1 = Math.sin(Math.floor(ageSec * 14.0) + seed * 17.0) * 0.16;
        double j2 = Math.cos(Math.floor(ageSec * 14.0) + seed * 29.0) * 0.14;
        Vec3 p0 = new Vec3(x, y + 0.02, z);
        Vec3 p1 = new Vec3(x + j1, y + h * 0.45, z + j2);
        Vec3 p2 = new Vec3(x - j2 * 0.8, y + h, z + j1 * 0.8);
        g.line(p0, p1, 0.048, argb(outerRgb, alpha * flicker));
        g.line(p1, p2, 0.036, argb(outerRgb, alpha * flicker));
        g.line(p0, p1, 0.018, argb(coreRgb, alpha * flicker));
        g.line(p1, p2, 0.014, argb(coreRgb, alpha * flicker));
    }

    /** Drowned: curved 3D aqua sea-wave fin rising & curling forward with frothy white crest. */
    private static void waterCrestProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                       float h, float angle, float ageSec, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 fwd = new Vec3(ca, 0, sa), side = new Vec3(-sa, 0, ca).scale(0.24);
        double surge = 0.06 * Math.sin(ageSec * 7.0 + angle * 3.0);
        Vec3 base = new Vec3(x, y, z);
        Vec3 lip = base.add(fwd.scale(0.26)).add(0, h + surge, 0);
        quadDouble(g, base.subtract(side), base.add(side), lip.add(side.scale(0.65)), lip.subtract(side.scale(0.65)), 0x168EA0, alpha * 0.86f, 2);
        g.line(lip.subtract(side.scale(0.7)), lip.add(side.scale(0.7)), 0.055, argb(0xDCFFFF, alpha * 0.94f));
    }

    /** Ender Dragon Q2: 3 parallel curved dragon-claw trenches glowing with amethyst-magenta void magma! */
    private static void dragonClawTrenchesProp(GpuSkillFx.Geometry g, Patch p, float intro, float alpha) {
        double len = Math.clamp(p.length > 0.5 ? p.length : p.radius * 1.8, 2.5, 6.5) * intro;
        double span = Math.clamp(p.halfWidth > 0.3 ? p.halfWidth * 0.62 : 0.72, 0.45, 1.15);
        for (int claw = -1; claw <= 1; claw++) {
            double lat = claw * span;
            int segs = 7;
            Vec3 prev = null;
            for (int i = 0; i <= segs; i++) {
                double f = i / (double) segs;
                double curve = Math.sin(f * Math.PI) * 0.28 * (claw == 0 ? 0.4 : Math.signum(claw));
                Vec3 pt = p.origin.add(p.forward.scale(f * len)).add(p.side.scale(lat + curve)).add(0, 0.035, 0);
                if (prev != null) {
                    double w = (0.14 - 0.07 * Math.abs(f - 0.45)) * (claw == 0 ? 1.25 : 0.95);
                    g.line(prev, pt, w * 1.65, argb(0x200830, alpha * 0.88f));
                    g.line(prev.add(0, 0.015, 0), pt.add(0, 0.015, 0), w, argb(0xD83CFF, alpha * 0.94f));
                    g.line(prev.add(0, 0.025, 0), pt.add(0, 0.025, 0), w * 0.42, argb(0xFFE0FF, alpha));
                }
                if (i == 3 || i == 5) {
                    rubbleChunkProp(g, pt.x + p.side.x * 0.22, pt.y - 0.02, pt.z + p.side.z * 0.22,
                            0.14f, 0.16f * intro, (float) (claw + i), 0x261438, 0x100818, alpha * 0.90f);
                }
                prev = pt;
            }
        }
    }

    /** Iron Golem: shattered 3D tilted hammered silver-iron armor plate with bright beveled metallic rim. */
    private static void ironPlateProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                      float h, float angle, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 fwd = new Vec3(ca * 0.26, 0, sa * 0.26), side = new Vec3(-sa * 0.22, 0, ca * 0.22);
        Vec3 base = new Vec3(x, y, z);
        Vec3 top = base.add(fwd).add(0, h, 0);
        quadDouble(g, base.subtract(side), base.add(side), top.add(side.scale(0.85)), top.subtract(side.scale(0.85)), 0xB8C6D2, alpha, 0);
        quadDouble(g, base.subtract(side).add(0, -0.02, 0), base.add(side).add(0, -0.02, 0),
                top.add(side.scale(0.85)).add(0, -0.05, 0), top.subtract(side.scale(0.85)).add(0, -0.05, 0), 0x4E5A66, alpha, 0);
        g.line(top.subtract(side.scale(0.85)), top.add(side.scale(0.85)), 0.036, argb(0xF4FAFF, alpha * 0.92f));
    }

    /** Piglin: sculpted 3D beveled gleaming Nether Gold Ingot lying at an angle. */
    private static void goldIngotProp(GpuSkillFx.Geometry g, double x, double y, double z, float angle, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 fwd = new Vec3(ca, 0, sa), side = new Vec3(-sa, 0, ca);
        miniBox(g, new Vec3(x, y + 0.055, z), fwd, side, 0.16, 0.055, 0.085, 0xF5C230, alpha);
        g.line(new Vec3(x, y + 0.115, z).subtract(fwd.scale(0.12)), new Vec3(x, y + 0.115, z).add(fwd.scale(0.12)),
                0.032, argb(0xFFF6AE, alpha * 0.94f));
    }

    /** Phantom: floating 3D 4-point starlight crystal spinning gently in the dream fog. */
    private static void starCrystalProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                        double r, double spin, int rgb, float alpha) {
        Vec3 c = new Vec3(x, y, z);
        Vec3 d1 = new Vec3(Math.cos(spin) * r, 0, Math.sin(spin) * r);
        Vec3 d2 = new Vec3(-Math.sin(spin) * r, 0, Math.cos(spin) * r);
        Vec3 u = new Vec3(0, r * 1.35, 0);
        g.line(c.subtract(u), c.add(u), r * 0.28, argb(rgb, alpha));
        g.line(c.subtract(d1), c.add(d1), r * 0.24, argb(rgb, alpha * 0.92f));
        g.line(c.subtract(d2), c.add(d2), r * 0.24, argb(rgb, alpha * 0.92f));
    }

    /** Ravager: twin parallel plowed heavy beast-hoof trenches + kicked-out dusty siege boulders. */
    private static void ravagerFurrowsProp(GpuSkillFx.Geometry g, Patch p, float intro, float alpha) {
        double len = Math.clamp(p.length > 0.5 ? p.length : p.radius * 1.8, 2.5, 9.0) * intro;
        double latOff = Math.clamp(p.halfWidth * 0.45, 0.42, 0.85);
        for (int s : new int[]{-1, 1}) {
            Vec3 a = p.origin.add(p.side.scale(s * latOff)).add(0, 0.03, 0);
            Vec3 b = a.add(p.forward.scale(len));
            g.line(a, b, 0.22, argb(0x363A3E, alpha * 0.82f));
            g.line(a.add(0, 0.015, 0), b.add(0, 0.015, 0), 0.08, argb(0x8C9298, alpha * 0.72f));
        }
        for (PropSpot sp : p.props) {
            if (sp.seed < 0.72f) {
                rubbleChunkProp(g, sp.pos.x, sp.pos.y, sp.pos.z, 0.30f, (0.24f + sp.seed * 0.38f) * intro,
                        sp.angle, 0x62686E, 0x34383C, alpha * 0.94f);
            }
        }
    }

    /** Silverfish: popped tilted 3D Minecraft stone-brick block jutting out of cracked floor. */
    private static void stoneBrickProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                       float h, float angle, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 fwd = new Vec3(ca, 0, sa), side = new Vec3(-sa, 0, ca);
        miniBox(g, new Vec3(x, y + h * 0.45, z), fwd, side, 0.22, h * 0.45, 0.16, 0x6A727A, alpha);
        g.line(new Vec3(x, y + h * 0.90, z).subtract(fwd.scale(0.18)), new Vec3(x, y + h * 0.90, z).add(fwd.scale(0.18)),
                0.028, argb(0x88E4FF, alpha * 0.82f));
    }

    /** Skeleton Horse Rider: glowing jade-teal flaming horseshoe print stamped onto the ground. */
    private static void horseshoeProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                      float angle, int outerRgb, int coreRgb, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 fwd = new Vec3(ca, 0, sa), side = new Vec3(-sa, 0, ca);
        Vec3 c = new Vec3(x, y, z);
        Vec3 prev = null;
        for (int i = 0; i <= 6; i++) {
            double a = -2.1 + 4.2 * (i / 6.0);
            Vec3 pt = c.add(fwd.scale(Math.cos(a) * 0.24)).add(side.scale(Math.sin(a) * 0.20));
            if (prev != null) {
                g.line(prev, pt, 0.075, argb(outerRgb, alpha * 0.86f));
                g.line(prev.add(0, 0.01, 0), pt.add(0, 0.01, 0), 0.030, argb(coreRgb, alpha));
            }
            prev = pt;
        }
    }

    /** Spider / Spider Jockey: taut 3D spider-silk cables anchored across the trap footprint! */
    private static void spiderWebCablesProp(GpuSkillFx.Geometry g, Patch p, int silkRgb, float intro, float alpha) {
        if (p.props.size() < 4) return;
        int pairs = Math.min(10, p.props.size() - 1);
        for (int i = 0; i < pairs && g.quads.size() < g.limit; i++) {
            PropSpot a = p.props.get(i);
            PropSpot b = p.props.get((i + 3) % p.props.size());
            Vec3 p0 = a.pos.add(0, 0.06 + a.seed * 0.24 * intro, 0);
            Vec3 p1 = b.pos.add(0, 0.06 + b.seed * 0.24 * intro, 0);
            g.line(p0, p1, 0.028, argb(silkRgb, alpha * 0.86f));
            if (i % 3 == 0) {
                g.line(a.pos, p0, 0.024, argb(0xF6F2EC, alpha * 0.72f));
            }
        }
    }

    /** Wither Skeleton: dark obsidian charcoal shard with glowing hot ember tip (ZERO beige triangles!). */
    private static void charcoalShardProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                          float h, float angle, int rockRgb, int emberRgb, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 d = new Vec3(ca * 0.14, 0, sa * 0.14), s = new Vec3(-sa * 0.12, 0, ca * 0.12);
        Vec3 base = new Vec3(x, y, z);
        Vec3 tip = base.add(d.scale(0.9)).add(0, h, 0);
        quadDouble(g, base.subtract(s), base.add(s), tip, tip, rockRgb, alpha, 0);
        quadDouble(g, base.subtract(d), base.add(d), tip, tip, 0x261E2B, alpha, 0);
        g.line(base.lerp(tip, 0.45), tip, 0.036, argb(emberRgb, alpha * 0.95f));
    }

    /** Zombie: pale-green 3D undead hand reaching out of upturned grave soil (wrist + 4 gnarled fingers!). */
    private static void zombieHandProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                       float h, float angle, int skinRgb, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 fwd = new Vec3(ca, 0, sa), side = new Vec3(-sa, 0, ca);
        Vec3 wrist = new Vec3(x, y, z);
        Vec3 palm = wrist.add(fwd.scale(0.08)).add(0, h * 0.62, 0);
        g.line(wrist, palm, 0.075, argb(skinRgb, alpha));
        for (int f = 0; f < 4; f++) {
            double off = (f - 1.5) * 0.055;
            Vec3 knuckle = palm.add(side.scale(off));
            Vec3 fingerTip = knuckle.add(fwd.scale(0.10 + (f == 1 || f == 2 ? 0.05 : 0))).add(0, h * 0.38, 0);
            g.line(knuckle, fingerTip, 0.028, argb(skinRgb, alpha * 0.96f));
        }
    }

    /** Zombie: crooked cracked 3D mossy gravestone jutting out of grave dirt. */
    private static void gravestoneProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                       float h, float angle, int stoneRgb, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 fwd = new Vec3(ca, 0, sa), side = new Vec3(-sa, 0, ca);
        miniBox(g, new Vec3(x, y + h * 0.48, z), fwd, side, 0.065, h * 0.48, 0.19, stoneRgb, alpha);
        Vec3 crest = new Vec3(x, y + h * 0.96, z);
        g.line(crest.subtract(side.scale(0.14)), crest.add(side.scale(0.14)), 0.042, argb(0x6C7868, alpha * 0.90f));
    }

    /** Zombified Piglin: angled 3D glowing crimson-gold Nether chain link floating & spinning. */
    private static void goldChainLinkProp(GpuSkillFx.Geometry g, double x, double y, double z,
                                          float angle, int goldRgb, int crimsonRgb, float alpha) {
        double ca = Math.cos(angle), sa = Math.sin(angle);
        Vec3 d = new Vec3(ca * 0.18, 0, sa * 0.18);
        Vec3 u = new Vec3(0, 0.14, 0);
        Vec3 c = new Vec3(x, y, z);
        Vec3 a = c.subtract(d).subtract(u), b = c.add(d).subtract(u), c2 = c.add(d).add(u), d2 = c.subtract(d).add(u);
        g.line(a, b, 0.042, argb(goldRgb, alpha));
        g.line(b, c2, 0.042, argb(goldRgb, alpha));
        g.line(c2, d2, 0.042, argb(crimsonRgb, alpha));
        g.line(d2, a, 0.042, argb(goldRgb, alpha));
    }

    static void onSignatureFx(Wire.Fx fx, long now) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || fx == null || fx.duration() <= 0) return;
        if (world != mc.level) clear();
        String kind = fx.kind();
        Style style = switch (kind) {
            case "visual:v23_silverfish_unburrow", "visual:v19_tunnel", "visual:v23_silverfish_mana_void" -> Style.MASONRY_SINKHOLE;
            case "visual:v23_silverfish_fault" -> Style.FAULTLINE_FRACTURE;
            case "visual:v23_cave_bite_cone" -> Style.VENOM_ACID_FAN;
            case "visual:v23_cave_venom_box_pop", "visual:v23_witch_puddle_toxic" -> Style.TOXIC_MIRE;
            case "visual:v23_cave_petrify_cone", "visual:v23_cave_petrify" -> Style.MASONRY_SINKHOLE;
            case "visual:v23_giant_ridge", "visual:v23_giant_clap", "visual:v23_golem_drop_boom" -> Style.STEEL_CRATER;
            case "visual:v23_giant_quake", "visual:v23_mutant_slam" -> Style.SEISMIC_ROT_CRATER;
            case "visual:v23_camel_dune_slam", "visual:v23_husk_quicksand" -> Style.BOULDER_PIT;
            case "visual:v23_hoglin_rush" -> Style.RAVAGER_STAMPEDE;
            case "visual:v23_zoglin_roar", "visual:v23_brute_ragnarok" -> Style.BRUTE_GILDED_CRATER;
            case "visual:v23_blaze_carpet", "visual:v23_ghast_mortar_boom" -> Style.INFERNO_CHAR;
            case "visual:v23_nautilus_geyser", "visual:v23_drowned_x_execute" -> Style.STORM_WATER_RING;
            case "visual:v23_phantom_sleep_mist", "visual:v23_phantom_powder_wake" -> Style.DREAM_MIST;
            case "visual:v23_rabbit_leap" -> Style.BLOOD_SPLATTER;
            default -> null;
        };
        if (style == null) return;
        Vec3 at = new Vec3(fx.x(), fx.y(), fx.z());
        Vec3 raw = new Vec3(fx.dx(), 0, fx.dz());
        double rawLen = raw.length();
        boolean directional = kind.endsWith("_cone") || kind.endsWith("_fault") || kind.endsWith("_ridge")
                || kind.endsWith("_rush") || kind.endsWith("_wake");
        Shape shape = kind.endsWith("_cone") ? Shape.CONE : (directional ? Shape.LINE : Shape.SPHERE);
        Vec3 fwd = directional && rawLen > 1e-4 ? raw.scale(1.0 / rawLen) : new Vec3(0, 0, 1);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        double effRadius = Math.clamp(directional ? 1.8 : (rawLen > 0.3 ? rawLen : 2.6), 1.35, 6.2);
        double effLength = Math.clamp(directional ? Math.max(2.6, rawLen) : effRadius, 1.8, 12.5);
        double halfW = kind.endsWith("_wake") ? 1.85 : 1.35;
        double halfAng = Math.toRadians(42.0);
        int slot = (layerCounter++) % 16;
        double lift = 0.016 + slot * 0.0020;
        int baseY = (int) Math.floor(at.y + 0.45);
        double fallbackY = findSolidTop(mc.level, at.x, baseY, at.z);
        if (!Double.isFinite(fallbackY)) fallbackY = at.y;
        List<CellQuad> surface = buildSurfaceMesh(mc.level, shape, at, fwd, side,
                effRadius, 0.0, effLength, halfW, halfAng, baseY, fallbackY, lift);
        if (surface.isEmpty()) return;
        List<PropSpot> props = samplePropSpots(mc.level, shape, at, fwd, side,
                effRadius, 0.0, effLength, halfW, halfAng, baseY, fallbackY, lift, fx.owner() * 31 + kind.hashCode());
        long activeMs = Math.clamp(Math.round(EngineClock.ticksToMs(fx.duration(), mc.level)), 950L, 4500L);
        long fadeMs = 2600L;
        if (PATCHES.size() >= MAX_PATCHES) PATCHES.removeFirst();
        PATCHES.add(new Patch(fx.owner(), kind.hashCode(), "sig", kind, style, shape, false,
                new Vec3(at.x, fallbackY, at.z), fwd, side, effRadius, 0.0, effLength, halfW, halfAng,
                now, 0L, now + activeMs * 1_000_000L, fadeMs * 1_000_000L, slot, surface, props));
    }

    private static int argb(int rgb, float alpha) {
        int a = Math.clamp((int) (alpha * 255f), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
