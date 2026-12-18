package dev.mobarena.fullmod.visual;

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
        if ((hero.equals("creeper") || hero.equals("charged_creeper")) && skill.equals("overload")) {
            rawShape = "cross";
            length = Math.max(length, 5.0);
            width = Math.max(radius * 2.0, 1.8);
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
                case "dust" -> Style.POLLEN_MIST;
                case "flower" -> Style.FLOWER_MEADOW;
                case "sting" -> Style.HONEYCOMB_SPILL;
                default -> null; // wingbeat is a clean aerial dash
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
                default -> null; // sac owns its exact post-impact bubbling acid pool in Page1HeroVisuals; mine uses CaveWebSurface!
            };
            case "charged_creeper" -> switch (skill) {
                case "spark", "leap", "overload" -> Style.ELECTRIC_SCORCH;
                default -> null;
            };
            case "creeper" -> switch (skill) {
                case "spark", "overload" -> Style.BLAST_CRATER;
                default -> null;
            };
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
                case "breath" -> Style.DRAGON_BREATH_POOL;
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
                case "stamp" -> Style.BRUTE_GILDED_CRATER;
                default -> null;
            };
            case "pillager" -> switch (skill) {
                case "smokescreen" -> Style.SMOKESCREEN_POOL;
                default -> null;
            };
            case "ravager" -> switch (skill) {
                case "uppercut" -> Style.RAVAGER_STAMPEDE;
                default -> null;
            };
            case "silverfish" -> switch (skill) {
                case "masonry" -> Style.MASONRY_SINKHOLE;
                case "fault" -> Style.FAULTLINE_FRACTURE;
                default -> null;
            };
            case "skeleton" -> null; // palisade R uses rimless jagged white bone ground-fissures + curved rib-stakes in Page3HeroVisuals!
            case "skeleton_horse_rider" -> switch (skill) {
                case "sidestep" -> Style.SPECTRAL_CAVALRY_WAKE;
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
            case "stray" -> null; // Stray W/E/R use dedicated rimless snowflake & glacier pillar scenes in Page4HeroVisuals/NativeSkillScenes!
            case "warden" -> switch (skill) {
                case "tap", "listen" -> Style.SCULK_SONAR_WELL;
                default -> null;
            };
            case "wither" -> null; // Wither R (storm) is body-following (no split static ground circle); W (brand) uses 3D rib clamp!
            case "wither_skeleton" -> switch (skill) {
                case "edge", "scabbard", "sentence", "parry_counter" -> Style.NECROTIC_WITHER_REALM;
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
            // Organic tapered width: softly rounded start, full body, slight chevron flare at 0.72, sharp spear point at 1.0!
            double profileW;
            if (uniform) profileW = 1;
            else if (lf < 0.10f) profileW = 0.62 + 3.8 * lf;
            else if (lf < 0.72f) profileW = 1.0 + 0.10 * Math.sin((lf - 0.10f) / 0.62f * Math.PI);
            else if (lf < 0.80f) profileW = 1.14;
            else profileW = Math.max(0.03, 1.14 * (1.0 - (lf - 0.80) / 0.20));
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

            // --- BLAZE (lolMode 11 dancing cinder embers / lolMode 3 white steam — distinct from Magma Cube!) ---
            case EMBER_TRAIL -> {
                renderLolTerrain(g, p, 0xFF7B1C, alpha * 0.90f, 11);
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }
            case STEAM_CONDENSE -> renderLolTerrain(g, p, 0xDCF2FF, alpha * 0.64f, 3);
            case FURNACE_RUNE -> renderLolTerrain(g, p, 0xFFBB32, alpha * 0.88f, 12);
            case INFERNO_CHAR -> {
                renderLolTerrain(g, p, 0xFF5212, alpha * 0.94f, 11);
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }

            // --- CAVE SPIDER (lolMode 8 bubbling popping acid bog — ZERO Voronoi cracks!) ---
            case VENOM_ACID_FAN -> renderLolTerrain(g, p, 0x16802A, alpha * 0.86f, 8);
            case TOXIC_MIRE -> {
                renderLolTerrain(g, p, 0x116B22, alpha * 0.90f, 8);
                drawMiniCritters(g, p, ageSec, alpha, 1);
            }

            // --- CHARGED CREEPER & CREEPER (lolMode 9 jagged lightning vs lolMode 7 radial blast crater!) ---
            case ELECTRIC_SCORCH -> renderLolTerrain(g, p, 0x1E82FF, alpha * 0.94f, 9);
            case BLAST_CRATER -> renderCrater(g, p, alpha, 0xFF8824, 0x484E57, 0x26292E, true);

            // --- DROWNED (lolMode 6 seamless water caustics / lolMode 9 storm lightning — ZERO polar seam!) ---
            case DRAG_CHANNEL -> renderLolTerrain(g, p, 0x1596A8, alpha * 0.80f, 6);
            case FOAM_WAKE -> {
                renderLolTerrain(g, p, 0x22C8DE, alpha * 0.76f, 2);
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }
            case TIDE_POOL -> {
                renderLolTerrain(g, p, 0x14C8D8, alpha * 0.86f, 6);
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }
            case STORM_WATER_RING -> {
                renderLolTerrain(g, p, 0x1892FF, alpha * 0.92f, 9);
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }

            // --- ELDER GUARDIAN & GUARDIAN (lolMode 11 laser burn / lolMode 13 prismarine mandala / lolMode 6 seamless whirlpool!) ---
            case SCALDED_LANE -> renderLolTerrain(g, p, 0xFF7828, alpha * 0.94f, 11);
            case PRISMARINE_SCALES -> {
                renderLolTerrain(g, p, 0x1AA8A0, alpha * 0.78f, 13);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.72f) {
                        float h = (0.24f + s.seed * 0.36f) * intro;
                        scaleProp(g, s.pos.x, s.pos.y, s.pos.z, h, s.angle, 0x249E98, 0x8CFDF5, alpha * 0.90f);
                    }
                }
            }
            case SEA_SANCTUARY -> {
                renderLolTerrain(g, p, 0x22C4BE, alpha * 0.78f, 13);
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }
            case ABYSSAL_VORTEX -> {
                // Seamless 360-degree periodic whirlpool — ZERO angular seam, ZERO bright wedge!
                renderLolTerrain(g, p, 0x14B8B4, alpha * 0.88f, 6);
                drawMiniCritters(g, p, ageSec, alpha, 3);
            }

            // --- ENDER DRAGON (lolMode 5 draconic wing-rift) & ENDERMAN (lolMode 14 Ender Eye glitch rift!) ---
            case DRAGON_BREATH_POOL -> renderLolTerrain(g, p, 0x9C2EE0, alpha * 0.78f, 3);
            case CLAW_GOUGE -> renderLolTerrain(g, p, 0xD946FF, alpha * 0.92f, 7);
            case WING_GUST_RING -> renderLolTerrain(g, p, 0x7A24B8, alpha * 0.58f, 3);
            case VOID_RIFT -> {
                boolean isEnderman = p.hero.equals("enderman");
                renderLolTerrain(g, p, isEnderman ? 0x9A2EFF : 0x8C38FF, alpha * 0.96f, isEnderman ? 14 : 5);
                for (PropSpot s : p.props) {
                    float bob = (float) Math.sin(ageSec * 2.8f + s.seed * 12f) * 0.04f;
                    int crystalCol = isEnderman ? (s.seed < 0.5f ? 0x62FF9E : 0xB84BFF) : (s.seed < 0.5f ? 0x4896FF : 0xD66BFF);
                    crystalShardProp(g, s.pos.x, s.pos.y + bob, s.pos.z, (0.34f + s.seed * 0.52f) * intro,
                            s.seed * 6.28f, 0x2A1A68, crystalCol, alpha * 0.94f);
                }
                drawMiniCritters(g, p, ageSec, alpha, 4);
            }
            case ENDER_MARK -> renderLolTerrain(g, p, 0xB832FF, alpha * 0.86f, 14);

            // --- GHAST ---
            case SOUL_SCORCH -> renderLolTerrain(g, p, 0x62E2FF, alpha * 0.92f, 11);

            // --- IRON GOLEM (lolMode 7 radial shatter crater + rubble / W crimson poppy meadow!) ---
            case STEEL_CRATER -> renderCrater(g, p, alpha, 0xD8E6F2, 0x8C9BA8, 0x424D57, true);
            case POPPY_BLOOM -> {
                renderLolTerrain(g, p, 0xA8BAC8, alpha * 0.54f, 3);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.70f) {
                        float sway = (float) Math.sin(ageSec * 2.8f + s.seed * 17f) * 0.05f;
                        float h = (0.34f + s.seed * 0.44f) * intro;
                        flowerProp(g, s.pos.x, s.pos.y, s.pos.z, h, sway, 0xE82038, alpha * 0.95f);
                    }
                }
            }
            case FORGE_CRACK_RING -> renderCrater(g, p, alpha * 0.92f, 0xCBD8E4, 0x7A8996, 0x3A444E, true);

            // --- KILLER RABBIT (lolMode 8 arterial blood pool splatter) ---
            case BLOOD_SPLATTER -> renderLolTerrain(g, p, 0xCC0C20, alpha * 0.88f, 7);

            // --- MAGMA CUBE (Image 3 Magma Eruption: lolMode 0 tectonic lava chasm + jagged raised dark basalt plates!) ---
            case VOLCANIC_CRACKS -> {
                renderLolTerrain(g, p, 0xFF3A08, alpha * 0.96f, 0);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.44f && s.seed < 0.65f) {
                        rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.32f, (0.28f + s.seed * 0.42f) * intro,
                                s.angle, 0x2A2224, 0x161214, alpha * 0.95f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }
            case MAGMA_SPLASH_RING -> {
                renderLolTerrain(g, p, 0xFF5A10, alpha * 0.88f, 0);
                drawMiniCritters(g, p, ageSec, alpha, 2);
            }
            case LAVA_RIVER -> {
                renderLolTerrain(g, p, 0xFF420A, alpha * 0.94f, 0);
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

            // --- MUTANT ZOMBIE (lolMode 7 radial shatter craters + upturned boulders) ---
            case ROT_CRATER -> {
                renderCrater(g, p, alpha, 0x7E9644, 0x4E4A36, 0x282B1E, true);
                drawMiniCritters(g, p, ageSec, alpha, 5);
            }
            case BOULDER_PIT -> renderCrater(g, p, alpha * 1.05f, 0x726444, 0x464438, 0x20221C, true);
            case SEISMIC_ROT_CRATER -> {
                renderCrater(g, p, alpha, 0x829A48, 0x4A4C34, 0x262820, true);
                drawMiniCritters(g, p, ageSec, alpha, 5);
            }

            // --- PANDA (lolMode 10 mathematically exact rotating Yin-Yang Koi Fish!) ---
            case INK_BRUSH_LANE -> {
                for (CellQuad q : p.surface) {
                    boolean yang = q.angNorm >= 0.5f;
                    g.lolQuad(q.p0, q.u0, q.v0, q.p1, q.u1, q.v1, q.p2, q.u2, q.v2, q.p3, q.u3, q.v3,
                            argb(yang ? 0xF5F7FB : 0x101318, alpha * (yang ? 0.72f : 0.86f)), 3);
                }
            }
            case WIND_INK_CONE -> renderLolTerrain(g, p, 0xD8DEE8, alpha * 0.68f, 3);
            case TAI_CHI_INK -> {
                // Exact interlocking Black & White Yin-Yang Koi Fish (太极阴阳鱼) rotating smoothly!
                renderLolTerrain(g, p, 0xF5F7FB, alpha * 0.96f, 10);
            }
            case BAMBOO_GROVE -> {
                // LOL Image 4 Panel 4 style: lush emerald brush meadow + 3D grass tufts + sprouting bamboo + fireflies!
                renderLolTerrain(g, p, 0x2D8834, alpha * 0.78f, 3);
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
            // --- PAGE 3 HEROES (lolMode 15..19) ---
            case DREAM_MIST -> {
                renderLolTerrain(g, p, 0x7A8CFF, alpha * 0.90f, 15);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.60f) {
                        fireflyProp(g, s.pos.x, s.pos.y + 0.35 + 0.42 * Math.sin(ageSec * 2.1 + s.seed * 14), s.pos.z,
                                ageSec, s.seed, s.seed < 0.3f ? 0xFFE888 : 0xB8C6FF, alpha * 0.92f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 6);
            }
            case NIGHT_STRIKE_LANE -> {
                renderLolTerrain(g, p, 0x5872E8, alpha * 0.88f, 15);
                drawMiniCritters(g, p, ageSec, alpha, 6);
            }
            case BASTION_GOLD_SEAL -> {
                renderLolTerrain(g, p, 0xF5B82E, alpha * 0.92f, 16);
                for (PropSpot s : p.props) {
                    if (s.seed < 0.58f) {
                        double bob = 0.22 + 0.14 * Math.sin(ageSec * 4.2 + s.seed * 16);
                        goldCoinProp(g, s.pos.x, s.pos.y + bob, s.pos.z, 0.16 * intro, ageSec * 3.5 + s.seed * 6.28, alpha * 0.95f);
                    }
                }
            }
            case BRUTE_GILDED_CRATER -> {
                renderLolTerrain(g, p, 0xE89C24, alpha * 0.94f, 16);
                renderCrater(g, p, alpha * 0.65f, 0xFFAE34, 0x3C3028, 0x1D1714, true);
            }
            case POWDER_CROSSHAIR -> renderLolTerrain(g, p, 0xE63848, alpha * 0.92f, 17);
            case SMOKESCREEN_POOL -> {
                // Soft charcoal soot ground veil (no reticle shader, no white squares)
                for (PropSpot s : p.props) {
                    if (s.seed < 0.72f) {
                        double drift = 0.08 + 0.07 * Math.sin(ageSec * 1.8 + s.seed * 11.0);
                        int tone = s.seed < 0.36f ? 0x1A1820 : 0x2B2933;
                        hexCap(g, s.pos.x, s.pos.y + drift, s.pos.z,
                                (0.45 + s.seed * 0.45) * intro, tone, alpha * 0.44f, 0);
                    }
                }
            }
            case RAVAGER_STAMPEDE -> renderCrater(g, p, alpha * 0.98f, 0xC8D2D8, 0x585E64, 0x2D3136, true);
            case MASONRY_SINKHOLE -> {
                renderLolTerrain(g, p, 0x7CE0FF, alpha * 0.94f, 18);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.35f && s.seed < 0.62f) {
                        rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.30f, (0.24f + s.seed * 0.34f) * intro,
                                s.angle, 0x7A828A, 0x4A5056, alpha * 0.94f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 7);
            }
            case FAULTLINE_FRACTURE -> {
                renderLolTerrain(g, p, 0x5EC8FF, alpha * 0.96f, 18);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.42f && s.seed < 0.58f) {
                        rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.28f, (0.28f + s.seed * 0.38f) * intro,
                                s.angle, 0x6E767E, 0x3A4046, alpha * 0.95f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 7);
            }
            case BONE_PALISADE_RING -> {
                renderLolTerrain(g, p, 0xE6E4D0, alpha * 0.90f, 19);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.52f && s.seed < 0.65f) {
                        boneStakeProp(g, s.pos.x, s.pos.y, s.pos.z, (0.65f + s.seed * 0.45f) * intro, s.angle, alpha * 0.95f);
                    }
                }
            }
            case SPECTRAL_CAVALRY_WAKE -> renderLolTerrain(g, p, 0x58E8C8, alpha * 0.92f, 19);
            // --- PAGE 4 & 5 HEROES (lolMode 20..24) ---
            case SLIME_GEL_POOL -> {
                renderLolTerrain(g, p, 0x52E848, alpha * 0.88f, 20);
                drawMiniCritters(g, p, ageSec, alpha, 8);
            }
            case CRIMSON_WEB_TRAP -> {
                renderLolTerrain(g, p, p.hero.equals("spider") ? 0xD8263C : 0xDCD8CC, alpha * 0.94f, 21);
                drawMiniCritters(g, p, ageSec, alpha, 9);
            }
            case FROST_CRYSTAL_TOMB -> {
                renderLolTerrain(g, p, 0x66D8FF, alpha * 0.94f, 22);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.44f && s.seed < 0.68f) {
                        crystalShardProp(g, s.pos.x, s.pos.y, s.pos.z, (0.42f + s.seed * 0.62f) * intro,
                                s.angle, 0x246C9E, 0xB8F4FF, alpha * 0.92f);
                    }
                }
            }
            case SCULK_SONAR_WELL -> {
                renderLolTerrain(g, p, 0x18E2D8, alpha * 0.96f, 23);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.42f && s.seed < 0.56f) {
                        crystalShardProp(g, s.pos.x, s.pos.y, s.pos.z, (0.34f + s.seed * 0.44f) * intro,
                                s.angle, 0x052830, 0x2CECE6, alpha * 0.92f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 10);
            }
            case NECROTIC_WITHER_REALM -> {
                renderLolTerrain(g, p, p.hero.equals("wither") ? 0x9462E8 : 0xE85E32, alpha * 0.94f, 24);
                for (PropSpot s : p.props) {
                    if (s.distNorm > 0.46f && s.seed < 0.52f) {
                        boneStakeProp(g, s.pos.x, s.pos.y, s.pos.z, (0.45f + s.seed * 0.45f) * intro, s.angle, alpha * 0.88f);
                    }
                }
                drawMiniCritters(g, p, ageSec, alpha, 10);
            }
            case GRAVE_SOIL_PIT -> {
                if (p.hero.equals("zombie") && p.skill.equals("rend")) {
                    // Blood-soaked ritual pit for Zombie W (rend): deep crimson cracks & dark blood-stained stone chunks
                    renderCrater(g, p, alpha * 0.92f, 0xB81822, 0x42181C, 0x220A0C, true);
                } else if (p.shape == Shape.LINE) {
                    // Never stretch radial crater shader (lolMode 7) onto a long narrow lane (carrion)!
                    // Render unstretched churned grave rubble chunks + rising bone stakes along the march corridor.
                    for (PropSpot s : p.props) {
                        if (s.seed < 0.55f) {
                            rubbleChunkProp(g, s.pos.x, s.pos.y, s.pos.z, 0.24f, 0.18f + s.seed * 0.24f, s.angle, 0x484434, 0x24261E, alpha * 0.88f);
                        } else if (s.seed < 0.82f) {
                            boneStakeProp(g, s.pos.x, s.pos.y, s.pos.z, (0.32f + (s.seed - 0.55f) * 0.8f) * intro, s.angle, alpha * 0.86f);
                        }
                    }
                    drawMiniCritters(g, p, ageSec, alpha, 5);
                } else {
                    renderCrater(g, p, alpha * 0.92f, 0x628A3C, 0x484434, 0x24261E, true);
                    for (PropSpot s : p.props) {
                        if (s.seed < 0.50f) {
                            boneStakeProp(g, s.pos.x, s.pos.y, s.pos.z, (0.36f + s.seed * 0.34f) * intro, s.angle, alpha * 0.88f);
                        }
                    }
                    drawMiniCritters(g, p, ageSec, alpha, 5);
                }
            }
            case BLOOD_GRUDGE_ARENA -> {
                if (expand < 0.999f) {
                    int col = argb(0xE83A3A, alpha * 0.92f);
                    for (CellQuad q : p.surface) {
                        if (g.quads.size() >= g.limit) break;
                        Vec3 q0 = p.origin.add(q.p0.subtract(p.origin).multiply(expand, 1, expand));
                        Vec3 q1 = p.origin.add(q.p1.subtract(p.origin).multiply(expand, 1, expand));
                        Vec3 q2 = p.origin.add(q.p2.subtract(p.origin).multiply(expand, 1, expand));
                        Vec3 q3 = p.origin.add(q.p3.subtract(p.origin).multiply(expand, 1, expand));
                        g.lolQuad(q0, q.pu0, q.pv0, q1, q.pu1, q.pv1, q2, q.pu2, q.pv2, q3, q.pu3, q.pv3, col, 24);
                    }
                } else {
                    renderLolTerrain(g, p, 0xE83A3A, alpha * 0.92f, 24);
                    for (PropSpot s : p.props) {
                        if (s.distNorm > 0.52f && s.seed < 0.55f) {
                            double bob = 0.20 + 0.12 * Math.sin(ageSec * 4.5 + s.seed * 14);
                            goldCoinProp(g, s.pos.x, s.pos.y + bob, s.pos.z, 0.14 * intro, ageSec * 4.0 + s.seed * 6.28, alpha * 0.92f);
                        }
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

    private static int argb(int rgb, float alpha) {
        int a = Math.clamp((int) (alpha * 255f), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
