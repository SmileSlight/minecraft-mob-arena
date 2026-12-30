package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.vfx.presets.AuthoredVfx;
import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.HeroSkins;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

/**
 * Hero-specific vanilla and tinted particles, paced independently of render FPS and engine tick rate.
 */
public final class HeroVfxParticles {
    private static final ParticleOptions DRAGON_BREATH = PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 0.85f);
    private static final ParticleOptions GRAVEL = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GRAVEL.defaultBlockState());
    private static final ParticleOptions STONE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
    private static final ParticleOptions COBBLE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState());
    private static final ParticleOptions DIRT = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState());
    private static final ParticleOptions BLOOD_BLOCK = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());
    private static final ParticleOptions VENOM_SWIRL = ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF0E5C1E);
    private static final ParticleOptions VENOM_BRIGHT = ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF44FF66);
    private static long lastAmbientTick = Long.MIN_VALUE;
    private static long emissionTick = Long.MIN_VALUE;
    private static int frameRemaining, burstRemaining;

    private HeroVfxParticles() {}

    static void reset() {
        lastAmbientTick = emissionTick = Long.MIN_VALUE;
        frameRemaining = burstRemaining = 0;
    }

    private static void accent(ClientLevel level, ParticleOptions particle, double x, double y, double z,
                               double dx, double dy, double dz) {
        if (frameRemaining <= 0 || burstRemaining <= 0) return;
        if (!CombatVisibility.region(Minecraft.getInstance(), new Vec3(x, y, z))) return;
        frameRemaining--;
        burstRemaining--;
        level.addParticle(particle, x, y, z, dx, dy, dz);
    }

    private static DustParticleOptions dust(int rgb, float scale) {
        return new DustParticleOptions(SkinEffects.tint(rgb) & 0xFFFFFF, scale);
    }

    /** Restrained on-body family particles for active debuffs/statuses, replacing oversized ground rings. */
    static void statusBodyParticle(ClientLevel level, Entity entity, String statusKey, String mechanic, String hexColor) {
        if (level == null || entity == null || !entity.isAlive()) return;
        var client = Minecraft.getInstance();
        if (client.player == null || entity.distanceToSqr(client.player) > 48 * 48) return;
        var rng = ThreadLocalRandom.current();
        double halfW = Math.clamp(entity.getBbWidth() * 0.44, 0.22, 0.72);
        double h = Math.max(0.5, entity.getBbHeight());
        double ang = rng.nextDouble() * Math.PI * 2;
        double rx = Math.cos(ang) * halfW, rz = Math.sin(ang) * halfW;
        double py = entity.getY() + h * (0.25 + rng.nextDouble() * 0.55);
        String key = (statusKey == null ? "" : statusKey) + ":" + (mechanic == null ? "" : mechanic);
        if (key.contains("poison") || key.contains("venom") || key.contains("acid") || key.contains("toxin")) {
            level.addParticle(VENOM_BRIGHT, entity.getX() + rx, py, entity.getZ() + rz, 0, 0.03, 0);
        } else if (key.contains("burn") || key.contains("fire") || key.contains("scorch") || key.contains("hot")) {
            level.addParticle(ParticleTypes.FLAME, entity.getX() + rx, py, entity.getZ() + rz, 0, 0.025, 0);
        } else if (key.contains("slow") || key.contains("chill") || key.contains("frost") || key.contains("freeze")) {
            level.addParticle(ParticleTypes.SNOWFLAKE, entity.getX() + rx, py, entity.getZ() + rz, 0, -0.015, 0);
        } else if (key.contains("bleed") || key.contains("rend") || key.contains("wound")) {
            level.addParticle(dust(0xB81D24, 0.72f), entity.getX() + rx, py, entity.getZ() + rz, 0, -0.02, 0);
        } else if (key.contains("wither") || key.contains("decay") || key.contains("curse") || key.contains("blind")) {
            // Subtle dark-purple & charcoal rising scorched smoke around targets affected by Wither passive/debuff
            level.addParticle(dust(0x1A0E0E, 0.78f), entity.getX() + rx, py, entity.getZ() + rz, 0, 0.032, 0);
            double ang2 = ang + 2.1;
            level.addParticle(dust(0x461556, 0.72f),
                    entity.getX() + Math.cos(ang2) * halfW, py + 0.12, entity.getZ() + Math.sin(ang2) * halfW,
                    0, 0.038, 0);
            if (rng.nextInt(3) == 0) {
                level.addParticle(ParticleTypes.SMOKE, entity.getX() + rx * 0.7, py + 0.18, entity.getZ() + rz * 0.7,
                        0, 0.030, 0);
            }
        } else if (key.contains("stun") || key.contains("silence") || key.contains("sleep")) {
            level.addParticle(dust(0xF5D25E, 0.68f), entity.getX() + rx, entity.getY() + h + 0.15, entity.getZ() + rz, 0, 0.015, 0);
        } else {
            int rgb = 0xB2DADE;
            if (hexColor != null && !hexColor.isEmpty()) {
                try { rgb = Integer.parseUnsignedInt(hexColor.replace("#", ""), 16) & 0xFFFFFF; } catch (NumberFormatException ignored) {}
            }
            level.addParticle(dust(rgb, 0.68f), entity.getX() + rx, py, entity.getZ() + rz, 0, 0.02, 0);
        }
    }

    /** Ambient idle & moving body particles (Blaze furnace flames/sparks/smoke, subtle Bee nectar). */
    static void tickAmbient(ClientLevel level) {
        if (MatchClient.paused() || level == null) return;
        long tick = MatchClient.gameTime(level.getGameTime()) / EngineClock.scale(level);
        if (tick == lastAmbientTick) return;
        lastAmbientTick = tick;
        var client = Minecraft.getInstance();
        if (client.player == null || client.options.particles().get() == net.minecraft.server.level.ParticleStatus.MINIMAL) return;
        var rng = ThreadLocalRandom.current();
        for (var entry : HeroAppearance.all().entrySet()) {
            String hero = entry.getValue();
            if (!hero.equals("blaze") && !hero.equals("bee") && !hero.equals("warden")
                    && !hero.equals("wither") && !hero.equals("stray") && !hero.equals("phantom")) continue;
            Entity entity = level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()
                    || living.isInvisible() || !CombatVisibility.entity(client, living)) continue;
            if (living.distanceToSqr(client.player) > 48 * 48) continue;
            Vec3 pos = living.position();
            boolean moving = living.getDeltaMovement().horizontalDistanceSqr() > 0.0025;
            if (hero.equals("blaze")) {
                // Vanilla-inspired Blaze fiery sparks, flames, and warm smoke on body during idle & movement!
                if (tick % 2 == 0 || moving) {
                    double ang = tick * 0.25 + rng.nextDouble() * Math.PI * 2;
                    double rad = 0.35 + rng.nextDouble() * 0.42;
                    double y = pos.y + 0.35 + rng.nextDouble() * 1.25;
                    level.addParticle(ParticleTypes.FLAME,
                            pos.x + Math.cos(ang) * rad, y, pos.z + Math.sin(ang) * rad,
                            (rng.nextDouble() - 0.5) * 0.02, 0.03 + rng.nextDouble() * 0.03, (rng.nextDouble() - 0.5) * 0.02);
                    if (rng.nextInt(3) == 0) {
                        level.addParticle(ParticleTypes.LARGE_SMOKE,
                                pos.x + (rng.nextDouble() - 0.5) * 0.55, pos.y + 0.5 + rng.nextDouble() * 0.9,
                                pos.z + (rng.nextDouble() - 0.5) * 0.55, 0, 0.04, 0);
                    }
                    if (moving || rng.nextInt(3) == 0) {
                        int ember = HeroSkins.effect(living.getId(), rng.nextBoolean() ? 0xFF6E1A : 0xFFD84A);
                        level.addParticle(dust(ember, 1.05f),
                                pos.x + (rng.nextDouble() - 0.5) * 0.75, pos.y + 0.3 + rng.nextDouble() * 1.1,
                                pos.z + (rng.nextDouble() - 0.5) * 0.75, 0, 0.03, 0);
                    }
                    if (rng.nextInt(5) == 0) {
                        level.addParticle(ParticleTypes.LAVA, pos.x, pos.y + 0.95, pos.z, 0, 0.02, 0);
                    }
                }
            } else if (hero.equals("bee") && tick % 7 == 0) {
                level.addParticle(ParticleTypes.FALLING_NECTAR,
                        pos.x + (rng.nextDouble() - 0.5) * 0.6, pos.y + 0.55, pos.z + (rng.nextDouble() - 0.5) * 0.6,
                        0, -0.01, 0);
            } else if (hero.equals("warden") && tick % 5 == 0) {
                level.addParticle(ParticleTypes.SCULK_SOUL,
                        pos.x + (rng.nextDouble() - 0.5) * 0.9, pos.y + 0.8 + rng.nextDouble() * 1.0,
                        pos.z + (rng.nextDouble() - 0.5) * 0.9, 0, 0.03, 0);
            } else if (hero.equals("wither") && tick % 4 == 0) {
                level.addParticle(ParticleTypes.SMOKE,
                        pos.x + (rng.nextDouble() - 0.5) * 0.8, pos.y + 0.7 + rng.nextDouble() * 1.1,
                        pos.z + (rng.nextDouble() - 0.5) * 0.8, 0, 0.03, 0);
            } else if (hero.equals("stray") && tick % 3 == 0 && SkeletonVisuals.hasStatus(living.getId(), "stray_tempo_v20")) {
                Vec3 velocity = pos.subtract(living.getPosition(0));
                Vec3 heading = HeroVfxPrimitives.flatDir(velocity.horizontalDistanceSqr() > .0001 ? velocity : living.getLookAngle());
                Vec3 heel = pos.subtract(heading.scale(.36)).add(HeroVfxPrimitives.rightOf(heading).scale(tick % 2 == 0 ? .32 : -.32));
                level.addParticle(ParticleTypes.SNOWFLAKE, heel.x, heel.y + .14, heel.z,
                        -.052 * heading.x, .045, -.052 * heading.z);
            } else if (hero.equals("stray") && tick % 6 == 0) {
                level.addParticle(ParticleTypes.SNOWFLAKE,
                        pos.x + (rng.nextDouble() - 0.5) * 0.8, pos.y + 0.9 + rng.nextDouble() * 0.9,
                        pos.z + (rng.nextDouble() - 0.5) * 0.8, 0, -0.015, 0);
            } else if (hero.equals("phantom") && tick % 5 == 0) {
                level.addParticle(dust(HeroSkins.effect(living.getId(), 0x4A62C8), 0.95f),
                        pos.x + (rng.nextDouble() - 0.5) * 0.9, pos.y + 0.5 + rng.nextDouble() * 0.6,
                        pos.z + (rng.nextDouble() - 0.5) * 0.9, 0, -0.01, 0);
            }
        }
    }

    /**
     * Samples the actual arena floor block beneath a skill impact/cast to kick up authentic
     * world-matched block chips, floor-tinted shock dust, and elemental environmental reactions.
     */
    static void emitEnvironmentImpact(ClientLevel level, String hero, String skill, JsonObject definition,
                                      int phase, Vec3 at, Vec3 dir) {
        var client = Minecraft.getInstance();
        if (MatchClient.paused() || level == null || client.player == null || at == null) return;
        if (at.distanceToSqr(client.player.position()) > 52 * 52 || !CombatVisibility.region(client, at)) return;
        if (client.options.particles().get() == net.minecraft.server.level.ParticleStatus.MINIMAL) return;

        net.minecraft.core.BlockPos probe = net.minecraft.core.BlockPos.containing(at.x, at.y + 0.55, at.z);
        net.minecraft.core.BlockPos floorPos = null;
        net.minecraft.world.level.block.state.BlockState floorState = null;
        for (int dy = 0; dy <= 3; dy++) {
            var p = probe.below(dy);
            var st = level.getBlockState(p);
            if (!st.isAir() && !st.getCollisionShape(level, p).isEmpty()) {
                floorPos = p;
                floorState = st;
                break;
            }
        }
        if (floorState == null || floorPos == null) return;

        JsonObject area = definition == null ? new JsonObject() : ClientRoster.object(definition, "area");
        double radius = Math.clamp(ClientRoster.number(area, "radius", 1.8), 0.75, 5.2);
        boolean heavy = radius >= 2.2 || phase == Wire.CUE_FIELD_START
                || skill.contains("slam") || skill.contains("quake") || skill.contains("fault")
                || skill.contains("stamp") || skill.contains("uppercut") || skill.contains("masonry")
                || skill.contains("caldera") || skill.contains("watch") || skill.contains("storm");

        int mapCol = floorState.getMapColor(level, floorPos).col & 0xFFFFFF;
        int tintCol = client.getBlockColors().getColor(floorState, level, floorPos, 0);
        int floorRgb = (tintCol > 0 && tintCol != 0xFFFFFF) ? (tintCol & 0xFFFFFF)
                : (mapCol != 0 ? mapCol : 0x7A7D82);

        ParticleOptions blockChips = new BlockParticleOption(ParticleTypes.BLOCK, floorState);
        DustParticleOptions floorDust = new DustParticleOptions(floorRgb, heavy ? 1.25f : 0.92f);
        var rng = ThreadLocalRandom.current();
        double groundY = floorPos.getY() + 1.04;
        int chipCount = phase == Wire.CUE_IMPACT ? 5 : (heavy ? 14 : 8);
        if (client.options.particles().get() == net.minecraft.server.level.ParticleStatus.DECREASED) {
            chipCount = Math.max(3, chipCount / 2);
        }

        for (int i = 0; i < chipCount; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double dist = (0.25 + 0.75 * Math.sqrt(rng.nextDouble())) * Math.min(radius, 3.6);
            double px = at.x + Math.cos(ang) * dist;
            double pz = at.z + Math.sin(ang) * dist;
            double vx = Math.cos(ang) * (heavy ? 0.16 : 0.08);
            double vz = Math.sin(ang) * (heavy ? 0.16 : 0.08);
            level.addParticle(blockChips, px, groundY + 0.04, pz, vx, heavy ? 0.22 : 0.12, vz);
            if ((i & 1) == 0) {
                level.addParticle(floorDust, px, groundY + 0.08, pz, vx * 0.65, 0.045, vz * 0.65);
            }
        }
        // Elemental atmospheric interaction with the floor
        if (hero.equals("blaze") || hero.equals("magma_cube") || hero.equals("ghast") || hero.equals("parched")) {
            for (int i = 0; i < 4; i++) {
                Vec3 p = sampleDisk(new Vec3(at.x, groundY, at.z), Math.min(radius, 2.8), rng);
                level.addParticle(i % 2 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.LAVA,
                        p.x, groundY + 0.06, p.z, 0, 0.045, 0);
            }
        } else if (hero.equals("stray")) {
            for (int i = 0; i < 5; i++) {
                Vec3 p = sampleDisk(new Vec3(at.x, groundY, at.z), Math.min(radius, 2.8), rng);
                level.addParticle(ParticleTypes.SNOWFLAKE, p.x, groundY + 0.12, p.z, 0, 0.03, 0);
            }
        } else if (hero.equals("drowned") || hero.equals("guardian") || hero.equals("elder_guardian") || hero.equals("zombie_nautilus")) {
            for (int i = 0; i < 6; i++) {
                Vec3 p = sampleDisk(new Vec3(at.x, groundY, at.z), Math.min(radius, 2.8), rng);
                level.addParticle(ParticleTypes.SPLASH, p.x, groundY + 0.08, p.z, 0, 0.14, 0);
            }
        }
    }

    static void onSignatureFx(Wire.Fx fx) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || fx == null || fx.duration() <= 0) return;
        String k = fx.kind();
        if ("visual:v23_phantom_powder_wake".equals(k)) {
            // #18a Emit rich drifting iridescent wing-scale powder particles behind Phantom and across both 2.5m wingtips!
            var rng = ThreadLocalRandom.current();
            Vec3 start = new Vec3(fx.x(), fx.y(), fx.z());
            Vec3 span = new Vec3(fx.dx(), 0, fx.dz());
            Vec3 fwd = span.lengthSqr() > 1e-4 ? span.normalize() : new Vec3(0, 0, 1);
            Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
            double len = Math.clamp(span.length(), 2.0, 8.0);
            DustParticleOptions scaleBone = new DustParticleOptions(0xE4ECE8, 0.95f);
            DustParticleOptions scaleEmerald = new DustParticleOptions(0x28EA7C, 0.88f);
            DustParticleOptions scaleIndigo = new DustParticleOptions(0x3B6EB4, 1.10f);
            for (int i = 0; i < 36; i++) {
                double along = rng.nextDouble() * len;
                double lat = (rng.nextDouble() * 2.0 - 1.0) * 2.45;
                Vec3 pt = start.add(fwd.scale(along)).add(side.scale(lat))
                        .add(0, 0.15 + rng.nextDouble() * 0.85, 0);
                double vx = side.x * (lat >= 0 ? 0.045 : -0.045) + (rng.nextDouble() - 0.5) * 0.02;
                double vz = side.z * (lat >= 0 ? 0.045 : -0.045) + (rng.nextDouble() - 0.5) * 0.02;
                ParticleOptions opt = (i % 4 == 0) ? ParticleTypes.END_ROD
                        : (i % 3 == 0 ? scaleEmerald : (i % 2 == 0 ? scaleBone : scaleIndigo));
                mc.level.addParticle(opt, pt.x, pt.y, pt.z, vx, -0.025, vz);
            }
            return;
        }
        if (k.contains("trail") || k.contains("stealth") || k.contains("tether") || k.contains("mark")) return;
        JsonObject def = new JsonObject();
        JsonObject area = new JsonObject();
        double mag = Math.hypot(fx.dx(), fx.dz());
        area.addProperty("radius", Math.clamp(mag > 0.25 ? mag : 2.2, 1.1, 4.8));
        def.add("area", area);
        String hero = k.contains("blaze") ? "blaze" : k.contains("drowned") || k.contains("nautilus") ? "drowned"
                : k.contains("stray") ? "stray" : "earth";
        emitEnvironmentImpact(mc.level, hero, k, def, Wire.CUE_FIELD_START,
                new Vec3(fx.x(), fx.y(), fx.z()), new Vec3(fx.dx(), fx.dy(), fx.dz()));
    }

    /** Emit hero-specific vanilla + RGB dust particles shaped to the actual skill footprint. */
    static void emitSkill(String hero, String skill, JsonObject area, int phase, Vec3 at, Vec3 heading, boolean sustained) {
        var client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (MatchClient.paused() || level == null || client.player == null || at == null) return;
        if (at.distanceToSqr(client.player.position()) > 52 * 52 || !CombatVisibility.region(client, at)) return;
        if (client.options.particles().get() == net.minecraft.server.level.ParticleStatus.MINIMAL) return;
        boolean reduced = client.options.particles().get() == net.minecraft.server.level.ParticleStatus.DECREASED;
        long tick = MatchClient.gameTime(level.getGameTime()) / EngineClock.scale(level);
        if (tick != emissionTick) {
            emissionTick = tick;
            frameRemaining = reduced ? 48 : 96;
        }
        // Reserve part of the allowance for a fresh release or impact during overlapping fields.
        if (frameRemaining <= 0 || sustained && frameRemaining <= (reduced ? 14 : 28)) return;
        burstRemaining = sustained ? 6 : phase == Wire.CUE_WINDUP ? 5 : 18;
        if (phase == Wire.CUE_IMPACT && area.has("shape")
                && (Page1HeroVisuals.handles(hero, skill) || Page2HeroVisuals.handles(hero))) burstRemaining = 4;
        if (reduced || at.distanceToSqr(client.player.position()) > 24 * 24) burstRemaining /= 2;

        Vec3 flat = new Vec3(heading.x, 0, heading.z);
        Vec3 fwd = SkillShapeGeometry.footprintHeading(area, flat.lengthSqr() > 1e-5 ? flat.normalize() : new Vec3(0, 0, 1));
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        var rng = ThreadLocalRandom.current();
        int mult = sustained ? 1 : 2;

        if (SixHeroVisuals.handles(hero, skill)) {
            var colors = SixHeroVisuals.colors(hero);
            ParticleOptions grain = switch (hero) {
                case "stray" -> ParticleTypes.SNOWFLAKE;
                case "bogged" -> ParticleTypes.SPORE_BLOSSOM_AIR;
                case "parched" -> ParticleTypes.SMALL_FLAME;
                case "illusioner" -> ParticleTypes.ENCHANTED_HIT;
                case "creeper" -> ParticleTypes.SOUL_FIRE_FLAME;
                default -> ParticleTypes.ELECTRIC_SPARK;
            };
            boolean field = phase == Wire.CUE_FIELD_START && "ground".equals(ClientRoster.string(area, "anchor", ""));
            boolean falling = field && (skill.equals("icicle_hail") || skill.equals("vitrified_rain"));
            double reach = field ? ClientRoster.number(area, "radius", 1) * .85 : .25;
            for (int i = 0; i < (sustained ? 4 : field ? 12 : 6) && burstRemaining > 0; ++i) {
                Vec3 p = sampleDisk(at, reach, rng);
                accent(level, i % 3 == 0 ? dust(colors.light(), .91f) : grain, p.x,
                        at.y + (falling ? 1.4 + rng.nextDouble() : phase == Wire.CUE_IMPACT ? .03 : field ? .14 : .79), p.z,
                        (p.x - at.x) * .068, falling ? -.30 : .058, (p.z - at.z) * .068);
            }
            return;
        }

        if (ExpansionScenes.handles(hero)) {
            emitExpansion(level, hero, skill, area, phase, at, fwd, side, sustained, rng);
            return;
        }

        // A contact cue is already located on the individual. Do not emit a second full area per victim.
        if (phase == Wire.CUE_IMPACT && Page3HeroVisuals.handles(hero)) {
            int rgb = switch (hero) {
                case "phantom" -> 0xA4ABFF;
                case "piglin", "piglin_brute" -> 0xFFBF4D;
                case "pillager" -> 0xFF8B44;
                case "ravager" -> 0xCC9E70;
                case "silverfish" -> skill.equals("sidetrack") ? 0xE7FAFF : 0x84BEFF;
                default -> 0xB0F6E8;
            };
            for (int i = 0; i < 4 && burstRemaining > 0; i++) {
                Vec3 p = sampleDisk(at, .38, rng);
                ParticleOptions grain = i % 2 == 0 ? dust(rgb, .93f) : switch (hero) {
                    case "silverfish", "ravager" -> GRAVEL;
                    case "piglin_brute", "pillager" -> ParticleTypes.CRIT;
                    case "piglin" -> ParticleTypes.WAX_ON;
                    default -> ParticleTypes.END_ROD;
                };
                accent(level, grain, p.x, at.y + (skill.equals("sidetrack") ? .74 : .04), p.z,
                        (p.x - at.x) * .32, .07, (p.z - at.z) * .32);
            }
            return;
        }

        if (phase == Wire.CUE_IMPACT && Page4HeroVisuals.handles(hero)) {
            ParticleOptions flakes = switch (hero) {
                case "warden" -> ParticleTypes.SCULK_CHARGE_POP;
                case "wither" -> skill.equals("brand") ? dust(0x78E4FF, 1f) : ParticleTypes.SMOKE;
                case "zombie" -> skill.equals("rend") ? dust(0xCB2638, 1f)
                        : skill.equals("ironhide") ? dust(0xA3DA40, 1.12f) : DIRT;
                case "slime" -> ParticleTypes.ITEM_SLIME;
                case "stray" -> ParticleTypes.SNOWFLAKE;
                case "zombified_piglin" -> ParticleTypes.CRIT;
                default -> dust(0xF2E8EC, .88f);
            };
            for (int i = 0; i < 4 && burstRemaining > 0; i++) {
                Vec3 p = sampleDisk(at, .38, rng);
                accent(level, flakes, p.x, p.y + .18, p.z, (p.x - at.x) * .25, .08, (p.z - at.z) * .25);
            }
            return;
        }
        switch (hero) {
            case "bee" -> emitBee(level, skill, area, phase, at, fwd, side, mult, rng);
            case "blaze" -> emitBlaze(level, skill, area, phase, at, fwd, side, mult, rng);
            case "cave_spider" -> emitCaveSpider(level, skill, area, phase, at, fwd, side, mult, rng);
            case "charged_creeper" -> emitChargedCreeper(level, skill, area, phase, at, fwd, side, mult, rng);
            case "creeper" -> emitCreeper(level, skill, area, phase, at, fwd, side, mult, rng);
            case "drowned" -> emitDrowned(level, skill, area, phase, at, fwd, side, mult, rng);
            case "elder_guardian" -> emitElderGuardian(level, skill, area, phase, at, fwd, side, mult, rng);
            case "ender_dragon" -> emitEnderDragon(level, skill, area, phase, at, fwd, side, mult, rng);
            case "enderman" -> emitEnderman(level, skill, area, phase, at, fwd, side, mult, rng);
            case "ghast" -> emitGhast(level, skill, area, phase, at, fwd, side, mult, rng);
            case "guardian" -> emitGuardian(level, skill, area, phase, at, fwd, side, mult, rng);
            case "iron_golem" -> emitIronGolem(level, skill, area, phase, at, fwd, side, mult, rng);
            case "killer_rabbit" -> emitKillerRabbit(level, skill, area, phase, at, fwd, side, mult, rng);
            case "magma_cube" -> emitMagmaCube(level, skill, area, phase, at, fwd, side, mult, rng);
            case "mutant_zombie" -> emitMutantZombie(level, skill, area, phase, at, fwd, side, mult, rng);
            case "panda" -> emitPanda(level, skill, area, phase, at, fwd, side, mult, rng);
            // --- Page 3 Heroes ---
            case "phantom" -> emitPhantom(level, skill, area, at, fwd, side, mult, rng);
            case "piglin", "piglin_brute" -> emitPiglinFamily(level, hero, skill, area, at, fwd, side, mult, rng);
            case "pillager" -> emitPillager(level, skill, area, phase, at, fwd, side, mult, rng);
            case "ravager" -> emitRavager(level, skill, area, at, fwd, side, mult, rng);
            case "silverfish" -> emitSilverfish(level, skill, area, at, fwd, side, mult, rng);
            case "skeleton", "skeleton_horse_rider" -> emitSkeletonFamily(level, hero, skill, area, at, fwd, side, mult, rng);
            // --- Page 4 & 5 Heroes ---
            case "slime" -> emitSlime(level, skill, area, at, mult, rng);
            case "spider", "spider_jockey" -> emitSpiderFamily(level, hero, skill, area, at, fwd, side, mult, rng);
            case "stray" -> emitStray(level, skill, area, at, fwd, side, mult, rng);
            case "warden" -> emitWarden(level, skill, area, at, fwd, side, mult, rng);
            case "wither" -> emitWither(level, skill, area, at, fwd, mult, rng);
            case "zombie" -> emitZombie(level, skill, area, at, fwd, side, mult, rng);
            case "zombified_piglin" -> emitZombifiedPiglin(level, skill, area, at, fwd, side, mult, rng);
        }
    }

    /** Living fields shed material over their actual footprint. A confirmed contact never repeats it. */
    private static void emitExpansion(ClientLevel level, String hero, String skill, JsonObject area, int phase,
                                      Vec3 at, Vec3 fwd, Vec3 side, boolean sustained, ThreadLocalRandom rng) {
        JsonObject style = NativeSkillScenes.groundStyle(NativeSkillScenes.profile(hero, skill));
        String role = ClientRoster.string(style, "role", "attack");
        int rgb = PageSkillMaterials.roleColor(style, role, 0xDBE5EC);
        boolean field = phase == Wire.CUE_FIELD_START;
        boolean contact = phase == Wire.CUE_IMPACT;
        boolean projectile = ProjectilePresentation.flight(phase, area, false);
        boolean ultimate = "r".equals(skill);
        int count = sustained ? (projectile ? 1 : 3) : contact ? 3 : !field || projectile ? 4 : ultimate ? 14 : 9;
        ParticleOptions grain = switch (hero) {
            case "shulker" -> ParticleTypes.END_ROD;
            case "endermite" -> ParticleTypes.REVERSE_PORTAL;
            case "breeze" -> ParticleTypes.CLOUD;
            case "creaking" -> skill.equals("w") ? ParticleTypes.SMALL_FLAME : DIRT;
            case "evoker" -> skill.equals("w") ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.ENCHANTED_HIT;
            case "vex" -> ParticleTypes.SCULK_SOUL;
            case "illusioner" -> ParticleTypes.ELECTRIC_SPARK;
            case "witch" -> skill.equals("q") || skill.equals("e") ? ParticleTypes.ELECTRIC_SPARK
                    : role.equals("benefit") ? ParticleTypes.HAPPY_VILLAGER : VENOM_BRIGHT;
            case "bogged" -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case "parched" -> ParticleTypes.SMALL_FLAME;
            case "vindicator" -> ParticleTypes.CRIT;
            case "husk", "camel_husk" -> role.equals("benefit") ? ParticleTypes.WAX_ON : DIRT;
            case "hoglin" -> GRAVEL;
            case "zoglin" -> BLOOD_BLOCK;
            case "giant" -> STONE;
            case "zombie_villager" -> role.equals("benefit") ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.WAX_ON;
            case "zombie_horse" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "zombie_nautilus" -> projectile ? ParticleTypes.BUBBLE_POP : ParticleTypes.SPLASH;
            default -> ParticleTypes.CRIT;
        };
        if (hero.equals("witch") && (skill.equals("q") || skill.equals("e"))) rgb = 0xD6F7FF;
        ParticleOptions sparkle = dust(rgb, sustained ? .68f : ultimate ? 1.03f : .82f);
        int samplePhase = ExpansionScenes.gallop(hero, skill) ? Wire.CUE_IMPACT : phase;
        double inward = field && ultimate && (hero.equals("shulker") || hero.equals("evoker")
                || hero.equals("breeze") || hero.equals("zombie_nautilus")) ? -.12 : .065;
        for (int i = 0; i < count && burstRemaining > 0 && frameRemaining > 0; i++) {
            Vec3 p = Footprint.point(area, samplePhase, at, fwd, side, rng);
            Vec3 drift = projectile ? fwd.scale(-.075) : p.subtract(at).normalize().scale(inward);
            double height = contact ? .4 : field && !projectile ? .065 : .015;
            accent(level, i % 3 == 0 ? grain : sparkle, p.x, p.y + height + rng.nextDouble(.12), p.z,
                    drift.x, projectile ? .005 : rng.nextDouble(.027, .095), drift.z);
        }
    }

    private static Vec3 sampleCone(Vec3 at, Vec3 fwd, Vec3 side, double len, double angleDeg, ThreadLocalRandom rng) {
        double half = Math.toRadians(angleDeg * 0.5);
        double a = (rng.nextDouble() * 2 - 1) * half;
        double d = Math.sqrt(rng.nextDouble()) * len;
        Vec3 dir = fwd.scale(Math.cos(a)).add(side.scale(Math.sin(a)));
        return at.add(dir.scale(d));
    }

    private static Vec3 sampleLine(Vec3 at, Vec3 fwd, Vec3 side, double len, double halfW, ThreadLocalRandom rng) {
        double d = rng.nextDouble() * len;
        double w = (rng.nextDouble() * 2 - 1) * halfW;
        return at.add(fwd.scale(d)).add(side.scale(w));
    }

    private static Vec3 sampleDisk(Vec3 at, double radius, ThreadLocalRandom rng) {
        return Footprint.disk(at, radius, rng.nextDouble(), rng.nextDouble());
    }

    /** FIELD_START carries a resolved footprint. CAST is a socket and IMPACT is one contact. */
    static final class Footprint {
        private Footprint() {}

        static Vec3 point(JsonObject area, int phase, Vec3 at, Vec3 fwd, Vec3 side, RandomGenerator rng) {
            double u = rng.nextDouble(), v = rng.nextDouble();
            if (phase != Wire.CUE_FIELD_START) return disk(at, .38, u, v);
            // Reserve part of the burst for the close sweep. A forward oval's origin is its center.
            double sweep = ClientRoster.number(area, "startSweepRadius", 0);
            if (sweep > 0 && rng.nextDouble() < .18)
                return disk(at.subtract(fwd.scale(ClientRoster.number(area, "forwardOffset", 0))), sweep, u, v);
            double length = ClientRoster.number(area, "length", 0);
            double radius = ClientRoster.number(area, "radius", .38);
            return switch (ClientRoster.string(area, "shape", "sphere")) {
                case "line" -> at.add(fwd.scale(length * u)).add(side.scale(radius * (2 * v - 1)));
                case "ring" -> {
                    double inner = Math.clamp(ClientRoster.number(area, "innerRadius", 0), 0, radius);
                    double r = Math.sqrt(inner * inner + v * (radius * radius - inner * inner));
                    yield at.add(Math.cos(Math.TAU * u) * r, 0, Math.sin(Math.TAU * u) * r);
                }
                case "line_fan" -> {
                    double reach = ClientRoster.number(area, "endLength", 4);
                    double arc = Math.toRadians(ClientRoster.number(area, "endAngle", 110));
                    double width = ClientRoster.number(area, "width", 2 * radius);
                    double fan = .5 * reach * reach * arc, lane = length * width;
                    if (rng.nextDouble() * (fan + lane) < fan) {
                        double a = arc * (u - .5), r = reach * Math.sqrt(v);
                        yield at.add(fwd.scale(length + Math.cos(a) * r)).add(side.scale(Math.sin(a) * r));
                    }
                    yield at.add(fwd.scale(length * u)).add(side.scale(width * (v - .5)));
                }
                case "box" -> at.add(fwd.scale(length * u))
                        .add(side.scale(ClientRoster.number(area, "width", 2 * radius) * (v - .5)));
                case "cone" -> {
                    double a = Math.toRadians(ClientRoster.number(area, "angle", 70)) * (u - .5);
                    yield at.add(fwd.scale(Math.cos(a)).add(side.scale(Math.sin(a))).scale(length * Math.sqrt(v)));
                }
                case "ellipse" -> {
                    double a = u * Math.TAU, r = .5 * Math.sqrt(v);
                    yield at.add(fwd.scale(length * r * Math.sin(a)))
                            .add(side.scale(ClientRoster.number(area, "width", 2 * radius) * r * Math.cos(a)));
                }
                case "cross" -> {
                    // The heading already includes any diagonal rotation.
                    double along = (2 * u - 1) * length, across = (2 * v - 1) * radius;
                    yield rng.nextBoolean() ? at.add(fwd.scale(along)).add(side.scale(across))
                            : at.add(side.scale(along)).add(fwd.scale(across));
                }
                default -> disk(at, radius, u, v);
            };
        }

        private static Vec3 disk(Vec3 at, double radius, double u, double v) {
            double a = u * Math.TAU, r = Math.sqrt(v) * radius;
            return at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
        }
    }

    private static void emitBee(ClientLevel lvl, String skill, JsonObject area, int phase,
                                Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        int n = 6 * mult;
        // BeeStingVisuals consumes CAST as the release and suppresses the separate field cue.
        int samplePhase = phase == Wire.CUE_CAST && skill.equals("sting") ? Wire.CUE_FIELD_START : phase;
        for (int i = 0; i < n; i++) {
            Vec3 p = Footprint.point(area, samplePhase, at, fwd, side, rng);
            double y = p.y + 0.2 + rng.nextDouble() * 0.9;
            if (i % 3 == 0) accent(lvl, ParticleTypes.FALLING_NECTAR, p.x, y + 0.4, p.z, 0, 0.02, 0);
            else if (i % 3 == 1) accent(lvl, skill.equals("wingbeat") || skill.equals("sting") ? ParticleTypes.FALLING_HONEY : ParticleTypes.WAX_ON,
                    p.x, y, p.z, 0, 0.03, 0);
            else accent(lvl, dust(i % 2 == 0 ? 0xFFD447 : 0x4DFF73, 1.15f), p.x, y, p.z, 0, 0.02, 0);
        }
        if (phase == Wire.CUE_FIELD_START && (skill.equals("flower") || skill.equals("dust"))) {
            for (int i = 0; i < 3 * mult; i++) {
                Vec3 p = Footprint.point(area, phase, at, fwd, side, rng);
                accent(lvl, ParticleTypes.SPORE_BLOSSOM_AIR, p.x, p.y + 0.5 + rng.nextDouble(), p.z, 0, 0.03, 0);
            }
        }
    }

    private static void emitBlaze(ClientLevel lvl, String skill, JsonObject area, int phase,
                                  Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        if (skill.equals("updraft")) {
            // Pressurized billowing white steam clouds!
            double r = phase == Wire.CUE_FIELD_START ? ClientRoster.number(area, "radius", 3.4) : .38;
            for (int i = 0; i < 12 * mult; i++) {
                double ang = rng.nextDouble() * Math.PI * 2;
                double dist = Math.sqrt(rng.nextDouble()) * r;
                double vx = Math.cos(ang) * 0.14, vz = Math.sin(ang) * 0.14;
                accent(lvl, i % 3 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.CLOUD,
                        at.x + Math.cos(ang) * dist * 0.45, at.y + 0.35 + rng.nextDouble() * 0.7,
                        at.z + Math.sin(ang) * dist * 0.45, vx, 0.04 + rng.nextDouble() * 0.05, vz);
                if (i % 2 == 0) {
                    accent(lvl, dust(0xE8F8FF, 1.45f),
                            at.x + Math.cos(ang) * dist, at.y + 0.3 + rng.nextDouble() * 0.8,
                            at.z + Math.sin(ang) * dist, vx * 0.4, 0.04, vz * 0.4);
                }
            }
            return;
        }
        int n = (skill.equals("furnace") ? 12 : 8) * mult;
        for (int i = 0; i < n; i++) {
            Vec3 p = Footprint.point(area, phase, at, fwd, side, rng);
            double y = p.y + 0.25 + rng.nextDouble() * 1.1;
            accent(lvl, i % 4 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME,
                    p.x, y, p.z, fwd.x * 0.09, 0.04 + rng.nextDouble() * 0.04, fwd.z * 0.09);
            if (i % 2 == 0) {
                accent(lvl, dust(i % 4 == 0 ? 0xFFD84A : 0xFF5514, 1.35f), p.x, y, p.z, 0, 0.03, 0);
            }
            if (i % 5 == 0) {
                accent(lvl, ParticleTypes.LARGE_SMOKE, p.x, y + 0.3, p.z, 0, 0.05, 0);
            }
        }
    }

    private static void emitCaveSpider(ClientLevel lvl, String skill, JsonObject area, int phase,
                                       Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        // Reduce Cave Spider R (mine) vanilla particles by ~65% so web & crawling mini spiders shine cleanly!
        int n = skill.equals("mine") ? Math.max(2, 3 * mult) : 8 * mult;
        for (int i = 0; i < n; i++) {
            Vec3 p = Footprint.point(area, phase, at, fwd, side, rng);
            double y = p.y + 0.15 + rng.nextDouble() * 0.75;
            // Vanilla green @ potion swirl particles + deep dark-green RGB dust + bright green rim accent!
            if (i % 3 == 0) accent(lvl, VENOM_SWIRL, p.x, y, p.z, 0, 0.03, 0);
            else if (i % 3 == 1) accent(lvl, dust(0x0D4F1B, 1.45f), p.x, y, p.z, 0, 0.02, 0);
            else accent(lvl, i % 6 == 2 ? ParticleTypes.ITEM_SLIME : (i % 2 == 0 ? VENOM_BRIGHT : dust(0x45FF64, 1.05f)),
                    p.x, y, p.z, 0, 0.04, 0);
        }
    }

    private static void emitChargedCreeper(ClientLevel lvl, String skill, JsonObject area, int phase,
                                           Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        if (skill.equals("anger_hit") && phase != Wire.CUE_IMPACT) return;
        int n = 7 * mult;
        for (int i = 0; i < n; i++) {
            Vec3 p = Footprint.point(area, phase, at, fwd, side, rng);
            double y = p.y + 0.25 + rng.nextDouble() * 1.3;
            accent(lvl, i % 2 == 0 ? ParticleTypes.ELECTRIC_SPARK : dust(i % 4 == 1 ? 0x1D68FF : 0xB8E6FF, 1.3f),
                    p.x, y, p.z, (rng.nextDouble() - 0.5) * 0.14, 0.06, (rng.nextDouble() - 0.5) * 0.14);
        }
    }

    private static void emitCreeper(ClientLevel lvl, String skill, JsonObject area, int phase,
                                    Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        if (skill.equals("leap")) {
            boolean contact = phase == Wire.CUE_IMPACT;
            double radius = contact ? .26 : phase == Wire.CUE_FIELD_START
                    ? ClientRoster.number(area, "radius", 2.2) * .82 : .42;
            if (contact && net.minecraft.client.Minecraft.getInstance().player.getEyePosition().distanceToSqr(at) < .81) return;
            for (int i = 0; i < 4 && burstRemaining > 0; i++) {
                Vec3 p = sampleDisk(at, radius, rng);
                ParticleOptions grit = i == 0 ? ParticleTypes.SMOKE : i == 1 ? dust(0xFAAE53, .74f) : GRAVEL;
                accent(lvl, grit, p.x, p.y + (contact ? .02 : .22), p.z,
                        (p.x - at.x) * .055, .03 + .015 * i, (p.z - at.z) * .055);
            }
            return;
        }
        // Vanilla gravel debris + flame sparks + gunpowder RGB dust!
        int n = 8 * mult;
        for (int i = 0; i < n; i++) {
            Vec3 p = Footprint.point(area, phase, at, fwd, side, rng);
            double y = p.y + 0.2 + rng.nextDouble() * 0.9;
            if (i % 3 == 0) accent(lvl, GRAVEL, p.x, y, p.z, (rng.nextDouble() - 0.5) * 0.2, 0.16, (rng.nextDouble() - 0.5) * 0.2);
            else if (i % 3 == 1) accent(lvl, ParticleTypes.FLAME, p.x, y, p.z, (rng.nextDouble() - 0.5) * 0.12, 0.08, (rng.nextDouble() - 0.5) * 0.12);
            else accent(lvl, dust(i % 2 == 0 ? 0x7CFF3B : 0xFF9B26, 1.35f), p.x, y, p.z, 0, 0.04, 0);
        }
    }

    private static void emitDrowned(ClientLevel lvl, String skill, JsonObject area, int phase,
                                    Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        // Server-confirmed first arcs draw their own bolt. Keep each secondary contact local.
        boolean contact = phase == Wire.CUE_IMPACT;
        int n = contact ? 4 : 8 * mult;
        for (int i = 0; i < n; i++) {
            Vec3 p = contact ? sampleDisk(at,.36,rng)
                    : skill.equals("tines") ? sampleLine(at, fwd, side, ClientRoster.number(area,"length",10.5),
                            ClientRoster.number(area,"radius",.9),rng)
                    : sampleDisk(at, ClientRoster.number(area, "radius", skill.equals("surge") ? .65 : 3.2), rng);
            double y = p.y + 0.15 + rng.nextDouble() * 0.9;
            accent(lvl, skill.equals("surge") && i % 2 == 0 ? ParticleTypes.ELECTRIC_SPARK
                    : (skill.equals("shore") && i % 3 == 0 ? dust(0x18E878, 1.35f)
                    : (i % 3 == 0 ? ParticleTypes.SPLASH : (i % 3 == 1 ? ParticleTypes.BUBBLE_POP : dust(0x1CE8FF, 1.25f)))),
                    p.x, y, p.z, 0, 0.06, 0);
        }
    }

    private static void emitElderGuardian(ClientLevel lvl, String skill, JsonObject area, int phase,
                                          Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        int n = 6 * mult;
        for (int i = 0; i < n; i++) {
            Vec3 p;
            if (phase == Wire.CUE_IMPACT) p = sampleDisk(at,.4,rng);
            else if (skill.equals("reef")) {
                double edge = i%4 < 2 ? 2 : -2, along = rng.nextDouble(-2.2,2.2);
                p = new Vec3(Math.floor(at.x)+.5+((i&1)==0 ? edge : along), at.y,
                        Math.floor(at.z)+.5+((i&1)==0 ? along : edge));
            } else if (skill.equals("ray")) p = sampleLine(at, fwd, side, ClientRoster.number(area,"length",12),
                    ClientRoster.number(area,"radius",1), rng);
            else p = sampleDisk(at, ClientRoster.number(area,"radius",4),rng);
            double y = p.y + 0.2 + rng.nextDouble() * 1.1;
            Vec3 drift = skill.equals("sanctum") ? at.subtract(p).scale(.065) : Vec3.ZERO;
            accent(lvl, i % 3 == 0 ? ParticleTypes.BUBBLE_POP
                    : (i % 3 == 1 ? ParticleTypes.ENCHANTED_HIT : dust(skill.equals("ray") ? 0xFF6B2B : 0x2DE2D0, 1.25f)),
                    p.x, y, p.z, drift.x, .04, drift.z);
        }
    }

    private static void emitEnderDragon(ClientLevel lvl, String skill, JsonObject area, int phase,
                                        Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        int n = (skill.equals("breath") || skill.equals("cloud") ? 11 : 7) * mult;
        for (int i = 0; i < n; i++) {
            Vec3 p = phase == Wire.CUE_IMPACT ? sampleDisk(at,.46,rng) : switch (skill) {
                case "breath" -> sampleDisk(at, .22, rng);
                case "landed_jaws" -> Footprint.point(area, phase, at, fwd, side, rng);
                case "cloud" -> sampleLine(at, fwd, side, ClientRoster.number(area,"length",13),ClientRoster.number(area,"radius",.7),rng);
                case "glide" -> at.add(side.scale((i%2==0?1:-1)*rng.nextDouble(.66,2.2))).add(fwd.scale(rng.nextDouble(-.8,.5)));
                // No hit region is sent for this movement. Keep the cast motes on the wings.
                case "sweep" -> at.add(side.scale(rng.nextDouble(-1.1, 1.1))).add(fwd.scale(rng.nextDouble(-.6, .2)));
                default -> sampleDisk(at, ClientRoster.number(area,"radius",1.1), rng);
            };
            double y = p.y + 0.25 + rng.nextDouble() * 1.4;
            if (i % 3 == 0) accent(lvl, DRAGON_BREATH, p.x, y, p.z, fwd.x * 0.06, 0.03, fwd.z * 0.06);
            else if (i % 3 == 1) accent(lvl, ParticleTypes.PORTAL, p.x, y + 0.3, p.z, (rng.nextDouble() - 0.5) * 0.2, 0.1, (rng.nextDouble() - 0.5) * 0.2);
            else accent(lvl, dust(i % 2 == 0 ? 0xC838FF : 0xFF9EFF, 1.45f), p.x, y, p.z, 0, 0.03, 0);
        }
    }

    private static void emitEnderman(ClientLevel lvl, String skill, JsonObject area, int phase,
                                     Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        for (int i = 0; i < 7 * mult; i++) {
            double radius = switch (skill) {
                case "court" -> ClientRoster.number(area, "radius", 7) * .94;
                case "hurl" -> .58;
                case "ambush", "frenzy_step" -> 1.24;
                default -> .96;
            };
            Vec3 p = sampleDisk(at, phase == Wire.CUE_IMPACT ? .38 : radius, rng);
            accent(lvl, i % 2 == 0 ? ParticleTypes.REVERSE_PORTAL : dust(0xC838FF, 1.3f),
                    p.x, p.y + 0.2 + rng.nextDouble() * 1.6, p.z, (rng.nextDouble() - 0.5) * 0.1, 0.04, (rng.nextDouble() - 0.5) * 0.1);
        }
    }

    private static void emitGhast(ClientLevel lvl, String skill, JsonObject area, int phase,
                                  Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        for (int i = 0; i < 8 * mult; i++) {
            Vec3 p = sampleDisk(at, phase == Wire.CUE_IMPACT && area.has("shape") ? .38 : skill.equals("updraft") ? 1.22 :
                    ClientRoster.number(area, "radius", skill.equals("feint") ? 2.75 : 2.2), rng);
            if (skill.equals("feint")) {
                accent(lvl, i % 2 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : dust(0x78E6FF, 1.4f),
                        p.x, p.y + 0.25 + rng.nextDouble() * 1.2, p.z, (rng.nextDouble() - 0.5) * 0.08, 0.06, (rng.nextDouble() - 0.5) * 0.08);
            } else if (skill.equals("updraft")) {
                accent(lvl, i % 2 == 0 ? ParticleTypes.CLOUD : dust(0xBCE8FF, 1.35f),
                        p.x, p.y + 0.4 + rng.nextDouble() * 1.5, p.z, 0, 0.05, 0);
            } else {
                accent(lvl, i % 3 == 0 ? ParticleTypes.FLAME : (i % 3 == 1 ? ParticleTypes.LARGE_SMOKE : dust(0xFF5A1F, 1.35f)),
                        p.x, p.y + 0.4 + rng.nextDouble() * 1.2, p.z, 0, 0.04, 0);
            }
        }
    }

    private static void emitGuardian(ClientLevel lvl, String skill, JsonObject area, int phase,
                                     Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        for (int i = 0; i < 6 * mult; i++) {
            Vec3 p = skill.equals("prism") && phase == Wire.CUE_FIELD_START
                    ? sampleLine(at, fwd, side, ClientRoster.number(area, "length", 0), .35, rng)
                    : sampleDisk(at, phase == Wire.CUE_IMPACT ? .38 : ClientRoster.number(area, "radius", .78), rng);
            accent(lvl, skill.equals("prism") && i % 2 == 0 ? ParticleTypes.ENCHANTED_HIT
                    : (i % 2 == 0 ? ParticleTypes.BUBBLE_POP : dust(i % 4 == 1 ? 0x6EF2FF : 0xE6FFFF, 1.15f)),
                    p.x, p.y + 0.35 + rng.nextDouble() * 0.9, p.z, 0, 0.04, 0);
        }
    }

    private static void emitIronGolem(ClientLevel lvl, String skill, JsonObject area, int phase,
                                      Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        // Cool silver-gray steel sparks & stone debris (crimson poppy only on W poppy!)
        for (int i = 0; i < 7 * mult; i++) {
            Vec3 p = Footprint.point(area, phase, at, fwd, side, rng);
            int tint = skill.equals("poppy") && i % 3 == 2 ? 0xFF334B : (i % 2 == 0 ? 0xCBD6E0 : 0x8C9AA6);
            accent(lvl, i % 3 == 0 ? STONE : (i % 3 == 1 ? ParticleTypes.CRIT : dust(tint, 1.3f)),
                    p.x, p.y + 0.2 + rng.nextDouble() * 0.9, p.z, (rng.nextDouble() - 0.5) * 0.15, 0.12, (rng.nextDouble() - 0.5) * 0.15);
        }
    }

    private static void emitKillerRabbit(ClientLevel lvl, String skill, JsonObject area, int phase,
                                         Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        // Vivid blood-red splatter droplets & crimson arterial mist across all Killer Rabbit skills!
        for (int i = 0; i < 10 * mult; i++) {
            Vec3 p = Footprint.point(area, phase, at, fwd, side, rng);
            double vx = (rng.nextDouble() - 0.5) * 0.22 + fwd.x * 0.10;
            double vy = 0.08 + rng.nextDouble() * 0.14;
            double vz = (rng.nextDouble() - 0.5) * 0.22 + fwd.z * 0.10;
            if (i % 3 == 0) {
                accent(lvl, BLOOD_BLOCK, p.x, p.y + 0.35 + rng.nextDouble() * 0.65, p.z, vx, vy, vz);
            } else if (i % 3 == 1) {
                accent(lvl, dust(0xB30B1A, 1.45f), p.x, p.y + 0.25 + rng.nextDouble() * 0.75, p.z, vx * 0.5, vy * 0.5, vz * 0.5);
            } else {
                accent(lvl, dust(0xE81C30, 1.15f), p.x, p.y + 0.3 + rng.nextDouble() * 0.8, p.z, vx * 0.6, vy * 0.6, vz * 0.6);
            }
        }
    }

    private static void emitMagmaCube(ClientLevel lvl, String skill, JsonObject area, int phase,
                                      Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        boolean river = phase == Wire.CUE_FIELD_START && skill.equals("vent");
        for (int i = 0; i < 8 * mult && burstRemaining > 0; i++) {
            Vec3 p = Footprint.point(area, phase, at, fwd, side, rng);
            if (river) {
                ParticleOptions ember = switch (i % 4) {
                    case 0 -> ParticleTypes.LAVA;
                    case 1 -> ParticleTypes.SMALL_FLAME;
                    case 2 -> ParticleTypes.SMOKE;
                    default -> dust(0xFF9F24, 1.05f);
                };
                accent(lvl, ember, p.x, p.y + .13 + rng.nextDouble() * .22, p.z,
                        fwd.x * .018, .07 + rng.nextDouble() * .05, fwd.z * .018);
                continue;
            }
            accent(lvl, i % 3 == 0 ? ParticleTypes.LAVA : (i % 3 == 1 ? ParticleTypes.FLAME : dust(0xFF5E14, 1.4f)),
                    p.x, p.y + 0.2 + rng.nextDouble() * 0.9, p.z, 0, 0.06, 0);
        }
    }

    private static void emitMutantZombie(ClientLevel lvl, String skill, JsonObject area, int phase,
                                         Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        // Dark, gritty decayed olive-ochre & earthen stone chunks (distinctly darker than Cave Spider!)
        for (int i = 0; i < 8 * mult; i++) {
            Vec3 p = Footprint.point(area, phase, at, fwd, side, rng);
            accent(lvl, i % 3 == 0 ? COBBLE : (i % 3 == 1 ? DIRT : dust(i % 2 == 0 ? 0x4A5732 : 0x6B5A3C, 1.45f)),
                    p.x, p.y + 0.2 + rng.nextDouble() * 0.9, p.z, (rng.nextDouble() - 0.5) * 0.16, 0.14, (rng.nextDouble() - 0.5) * 0.16);
        }
    }

    private static void emitPanda(ClientLevel lvl, String skill, JsonObject area, int phase,
                                  Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        // High-contrast Black & White Tai Chi Yin-Yang particles (keep emerald bamboo on R grove!)
        for (int i = 0; i < 8 * mult; i++) {
            Vec3 p = skill.equals("roll") && phase == Wire.CUE_FIELD_START
                    ? sampleDisk(at, ClientRoster.number(area, "radius", 1.5), rng)
                    : Footprint.point(area, phase, at, fwd, side, rng);
            if (skill.equals("grove")) {
                accent(lvl, i % 2 == 0 ? ParticleTypes.HAPPY_VILLAGER : dust(0x4EE856, 1.3f),
                        p.x, p.y + 0.25 + rng.nextDouble() * 1.2, p.z, 0, 0.05, 0);
            } else {
                int yinYang = (i % 5 == 4) ? 0xE6C667 : (i % 2 == 0 ? 0x101318 : 0xFAFBFD);
                accent(lvl, skill.equals("sneeze") && i % 4 == 0 ? ParticleTypes.CLOUD : dust(yinYang, 1.4f),
                        p.x, p.y + 0.25 + rng.nextDouble() * 1.1, p.z, fwd.x * 0.08, 0.04, fwd.z * 0.08);
            }
        }
    }

    // --- Page 3, 4 & 5 Ecological + RGB Particle Emitters (strictly bounded inside <= 0.85R!) ---

    private static void emitPhantom(ClientLevel lvl, String skill, JsonObject area,
                                    Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        double r = Math.min(3.5, ClientRoster.number(area, "radius", 2.2)) * 0.82;
        if (skill.equals("bank")) {
            // Sparkling lavender-gold sleep dust drifting gently down from phantom's wing-shake
            for (int i = 0; i < 8 * mult; i++) {
                Vec3 p = sampleDisk(at, r, rng);
                accent(lvl, i % 3 == 0 ? ParticleTypes.END_ROD : dust(i % 2 == 0 ? 0xB8C6FF : 0xFFF2AE, 1.05f),
                        p.x, p.y + 0.9 + rng.nextDouble() * 1.1, p.z,
                        (rng.nextDouble() - 0.5) * 0.03, -0.045, (rng.nextDouble() - 0.5) * 0.03);
            }
            return;
        }
        if (skill.equals("climb") || skill.equals("dive") || skill.equals("flyby")) {
            for (int i = 0; i < 4 * mult; i++) {
                Vec3 p = sampleDisk(at, Math.min(r, 1.1), rng);
                accent(lvl, i % 2 == 0 ? ParticleTypes.END_ROD : dust(0x7A94FF, 0.95f),
                        p.x, p.y + 0.45 + rng.nextDouble() * 0.65, p.z, -fwd.x * 0.05, 0.02, -fwd.z * 0.05);
            }
            return;
        }
        for (int i = 0; i < 6 * mult; i++) {
            Vec3 p = sampleDisk(at, r, rng);
            accent(lvl, i % 3 == 0 ? ParticleTypes.END_ROD : dust(i % 2 == 0 ? 0x7A94FF : 0xFFF2AE, 1.1f),
                    p.x, p.y + 0.25 + rng.nextDouble() * 0.9, p.z, 0, 0.03, 0);
        }
    }

    private static void emitPiglinFamily(ClientLevel lvl, String hero, String skill, JsonObject area,
                                         Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        boolean brute = hero.equals("piglin_brute");
        double r = Math.min(3.2, ClientRoster.number(area, "radius", 2.2)) * 0.82;
        if (brute) {
            switch (skill) {
                case "axe" -> {
                    for (int i = 0; i < 6 * mult; i++) {
                        Vec3 p = sampleCone(at, fwd, side, ClientRoster.number(area, "length", 3.8),
                                ClientRoster.number(area, "angle", 75), rng);
                        accent(lvl, i % 3 == 0 ? ParticleTypes.CRIT : dust(i % 2 == 0 ? 0xFFE890 : 0x9EE8FF, 1.1f),
                                p.x, p.y + 0.7 + rng.nextDouble() * 0.6, p.z, fwd.x * 0.09, 0.04, fwd.z * 0.09);
                    }
                }
                case "stamp" -> {
                    for (int i = 0; i < 7 * mult; i++) {
                        Vec3 d = switch (i % 4) { case 0 -> fwd; case 1 -> fwd.scale(-1); case 2 -> side; default -> side.scale(-1); };
                        Vec3 p = at.add(d.scale(rng.nextDouble() * ClientRoster.number(area, "length", 3.5)));
                        accent(lvl, i % 2 == 0 ? GRAVEL : ParticleTypes.LAVA,
                                p.x, p.y + 0.15 + rng.nextDouble() * 0.35, p.z, 0, 0.09, 0);
                    }
                }
                case "stride" -> {
                    for (int i = 0; i < 5 * mult; i++) {
                        Vec3 p = sampleDisk(at, 0.85, rng);
                        accent(lvl, i % 2 == 0 ? ParticleTypes.CRIT : dust(0xFF5618, 1.0f),
                                p.x, p.y + 0.4 + rng.nextDouble() * 0.8, p.z, -fwd.x * 0.10, 0.03, -fwd.z * 0.10);
                    }
                }
                case "fervor" -> {
                    for (int i = 0; i < 8 * mult; i++) {
                        Vec3 p = sampleDisk(at, r, rng);
                        accent(lvl, i % 3 == 0 ? ParticleTypes.FLAME : dust(i % 2 == 0 ? 0xFF5618 : 0xFFE890, 1.3f),
                                p.x, p.y + 0.25 + rng.nextDouble() * 1.2, p.z, 0, 0.07, 0);
                    }
                }
                default -> {
                    for (int i = 0; i < 4 * mult; i++) {
                        Vec3 p = sampleDisk(at, r, rng);
                        accent(lvl, dust(0xF5A824, 1.0f), p.x, p.y + 0.5, p.z, 0, 0.03, 0);
                    }
                }
            }
            return;
        }
        if (skill.equals("bolt") || skill.equals("bargain_bolt")) {
            for (int i = 0; i < 3 * mult; i++) {
                Vec3 p = sampleDisk(at, 0.30, rng);
                accent(lvl, dust(skill.equals("bargain_bolt") ? 0xD83838 : 0xF5B82E, 0.90f),
                        p.x, p.y, p.z, -fwd.x * 0.04, 0.008, -fwd.z * 0.04);
            }
            return;
        }
        for (int i = 0; i < 6 * mult; i++) {
            Vec3 p = sampleDisk(at, r, rng);
            accent(lvl, i % 3 == 0 ? ParticleTypes.WAX_ON : dust(i % 2 == 0 ? 0xF5B82E : 0xFFF39C, 1.15f),
                    p.x, p.y + 0.25 + rng.nextDouble() * 0.9, p.z, 0, 0.04, 0);
        }
    }

    private static void emitPillager(ClientLevel lvl, String skill, JsonObject area, int phase,
                                     Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        double r = Math.min(3.0, ClientRoster.number(area, "radius", 2.4)) * 0.80;
        if (skill.equals("magazine")) {
            for (int i = 0; i < 2 * mult; i++) {
                Vec3 p = at.subtract(fwd.scale(0.15 + rng.nextDouble() * 0.35)).add(side.scale((rng.nextDouble() - 0.5) * 0.18));
                ParticleOptions opt = i % 2 == 0 ? ParticleTypes.SMOKE : dust(0xFFCC58, 0.85f);
                accent(lvl, opt, p.x, p.y, p.z, -fwd.x * 0.04, 0.01, -fwd.z * 0.04);
            }
            return;
        }
        if (skill.equals("smokescreen")) {
            // Do not spawn ground smoke clouds during the canister throw windup!
            if (phase == Wire.CUE_WINDUP) return;
            for (int i = 0; i < 10 * mult; i++) {
                Vec3 p = sampleDisk(at, r, rng);
                ParticleOptions opt = i % 3 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE
                        : (i % 3 == 1 ? ParticleTypes.LARGE_SMOKE : dust(0x2E2C36, 1.55f));
                accent(lvl, opt, p.x, p.y + 0.25 + rng.nextDouble() * 1.35, p.z,
                        (rng.nextDouble() - 0.5) * 0.03, 0.025 + rng.nextDouble() * 0.025, (rng.nextDouble() - 0.5) * 0.03);
            }
            return;
        }
        if (skill.equals("quick_slide")) {
            for (int i = 0; i < 5 * mult; i++) {
                Vec3 p = sampleDisk(at, 0.85, rng);
                accent(lvl, i % 2 == 0 ? GRAVEL : dust(0xB8A890, 0.85f),
                        p.x, p.y + 0.12 + rng.nextDouble() * 0.25, p.z, -fwd.x * 0.08, 0.04, -fwd.z * 0.08);
            }
            return;
        }
        if (skill.equals("powder_bolt")) {
            for (int i = 0; i < 5 * mult; i++) {
                Vec3 p = sampleDisk(at, Math.min(r, 1.4), rng);
                ParticleOptions opt = i % 2 == 0 ? ParticleTypes.SMOKE : dust(i % 4 == 1 ? 0xFF8C32 : 0xE63848, 0.95f);
                accent(lvl, opt, p.x, p.y + 0.22 + rng.nextDouble() * 0.65, p.z,
                        (rng.nextDouble() - 0.5) * 0.05, 0.04, (rng.nextDouble() - 0.5) * 0.05);
            }
            return;
        }
        if (skill.equals("curtain_salvo")) {
            boolean proj = ProjectilePresentation.flight(phase, area, false);
            for (int i = 0; i < 3 * mult; i++) {
                if (proj) {
                    Vec3 p = at.subtract(fwd.scale(0.35 + rng.nextDouble() * 0.45)).add(side.scale((rng.nextDouble() - 0.5) * 0.22));
                    ParticleOptions opt = i % 2 == 0 ? ParticleTypes.SMOKE : dust(0xFFAA3C, 0.90f);
                    accent(lvl, opt, p.x, p.y, p.z, -fwd.x * 0.05, 0.01, -fwd.z * 0.05);
                } else {
                    Vec3 p = at.add(fwd.scale(0.6 + rng.nextDouble() * 1.2)).add(side.scale((rng.nextDouble() - 0.5) * 0.6));
                    ParticleOptions opt = i % 2 == 0 ? ParticleTypes.SMOKE : dust(0xFFCC58, 0.95f);
                    accent(lvl, opt, p.x, p.y + 0.9 + rng.nextDouble() * 0.4, p.z,
                            fwd.x * 0.08, 0.02, fwd.z * 0.08);
                }
            }
        }
    }

    private static void emitRavager(ClientLevel lvl, String skill, JsonObject area,
                                    Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        for (int i = 0; i < 7 * mult; i++) {
            Vec3 p = skill.equals("watch") || skill.equals("repair")
                    ? sampleLine(at, fwd, side, ClientRoster.number(area, "length", skill.equals("watch") ? 12 : 6.5),
                            ClientRoster.number(area, "radius", .9), rng)
                    : skill.equals("uppercut") ? sampleCone(at, fwd, side, ClientRoster.number(area, "length", 3.6),
                            ClientRoster.number(area, "angle", 80), rng)
                    : sampleDisk(at, ClientRoster.number(area, "radius", 5), rng);
            accent(lvl, i % 3 == 0 ? COBBLE : (i % 3 == 1 ? GRAVEL : dust(0xC8D2D8, 1.35f)),
                    p.x, p.y + 0.2 + rng.nextDouble() * 0.8, p.z, (rng.nextDouble() - 0.5) * 0.14, 0.12, (rng.nextDouble() - 0.5) * 0.14);
        }
    }

    private static void emitSilverfish(ClientLevel lvl, String skill, JsonObject area,
                                       Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        switch (skill) {
            case "gnaw" -> {
                // Arcane mana-siphon motes + chitin sparks pulling inward
                double r = ClientRoster.number(area, "radius", 2.4) * 0.80;
                for (int i = 0; i < 7 * mult; i++) {
                    Vec3 p = sampleDisk(at, r, rng);
                    Vec3 toCenter = at.subtract(p).scale(0.08);
                    ParticleOptions opt = i % 3 == 0 ? ParticleTypes.ENCHANT
                            : (i % 3 == 1 ? dust(0x3CC8FF, 1.05f) : dust(0x7B68EE, 0.95f));
                    accent(lvl, opt, p.x, p.y + 0.25 + rng.nextDouble() * 0.55, p.z, toCenter.x, 0.04, toCenter.z);
                }
            }
            case "sidetrack" -> {
                // Burrow excavation cobble/gravel spray + silvery chitin glints from twin holes
                for (int i = 0; i < 7 * mult; i++) {
                    double s = (i % 2 == 0) ? 0.68 : -0.68;
                    Vec3 hole = at.add(fwd.scale(1.15)).add(side.scale(s));
                    Vec3 p = sampleDisk(hole, 0.55, rng);
                    ParticleOptions opt = i % 3 == 0 ? COBBLE : (i % 3 == 1 ? GRAVEL : ParticleTypes.CRIT);
                    accent(lvl, opt, p.x, p.y + 0.14 + rng.nextDouble() * 0.35, p.z,
                            fwd.x * 0.07 + (rng.nextDouble() - 0.5) * 0.08, 0.10, fwd.z * 0.07 + (rng.nextDouble() - 0.5) * 0.08);
                }
            }
            case "masonry" -> {
                // Heavy stone-brick chunks + earthy dust erupting upward
                double r = ClientRoster.number(area, "radius", 2.4) * 0.82;
                for (int i = 0; i < 8 * mult; i++) {
                    Vec3 p = sampleDisk(at, r, rng);
                    ParticleOptions opt = i % 3 == 0 ? STONE : (i % 3 == 1 ? COBBLE : dust(0xA8A092, 1.30f));
                    accent(lvl, opt, p.x, p.y + 0.15 + rng.nextDouble() * 0.45, p.z,
                            (at.x - p.x) * 0.06, 0.16 + rng.nextDouble() * 0.08, (at.z - p.z) * 0.06);
                }
            }
            case "fault" -> {
                // Oriented 12-block elliptical fissure: stone debris + rising leyline mana flames
                double len = ClientRoster.number(area, "length", 12.0);
                double halfW = ClientRoster.number(area, "width", 2.2) * 0.45;
                for (int i = 0; i < 9 * mult; i++) {
                    double u = (rng.nextDouble() * 2.0 - 1.0) * 0.92;
                    double env = Math.sqrt(Math.max(0.05, 1.0 - u * u));
                    Vec3 p = at.add(fwd.scale(u * len * 0.5)).add(side.scale((rng.nextDouble() * 2.0 - 1.0) * halfW * env));
                    ParticleOptions opt = i % 3 == 0 ? STONE
                            : (i % 3 == 1 ? ParticleTypes.SOUL_FIRE_FLAME : dust(i % 2 == 0 ? 0x3CC8FF : 0x7B68EE, 1.20f));
                    accent(lvl, opt, p.x, p.y + 0.14 + rng.nextDouble() * 0.60, p.z, 0, 0.09, 0);
                }
            }
        }
    }

    private static void emitSkeletonFamily(ClientLevel lvl, String hero, String skill, JsonObject area,
                                           Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        boolean horse = hero.equals("skeleton_horse_rider");
        double r = Math.min(3.4, ClientRoster.number(area, "radius", 2.4)) * 0.82;
        for (int i = 0; i < 6 * mult; i++) {
            Vec3 p;
            if (horse && skill.equals("edge")) {
                double inner = ClientRoster.number(area, "innerRadius", 1);
                double distance = inner + rng.nextDouble() * Math.max(0, ClientRoster.number(area, "radius", 3.6) - inner);
                p = at.add(HeroVfxPrimitives.sweep(fwd, side, rng.nextDouble() * Math.PI * 2).scale(distance));
            } else if (horse && skill.equals("sentence")) {
                p = sampleLine(at, fwd, side, ClientRoster.number(area, "length", 4), ClientRoster.number(area, "radius", .9), rng);
            } else if (!horse && skill.equals("palisade")) {
                p = Footprint.point(area, Wire.CUE_FIELD_START, at, fwd, side, rng);
            } else p = sampleDisk(at, r, rng);
            accent(lvl, i % 3 == 0 ? (horse ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.CRIT)
                            : dust(horse ? 0x4CEEC8 : 0xEBE8D4, 1.15f),
                    p.x, p.y + 0.25 + rng.nextDouble() * 0.9, p.z, 0, 0.04, 0);
        }
    }

    private static void emitSlime(ClientLevel lvl, String skill, JsonObject area,
                                  Vec3 at, int mult, ThreadLocalRandom rng) {
        boolean split = skill.equals("quiver") || skill.equals("quiver_fragment");
        double r = Math.min(3.2, ClientRoster.number(area, "radius", skill.equals("molt") ? .7 : 2.2)) * .82;
        for (int i = 0; i < 7 * mult; i++) {
            Vec3 p = sampleDisk(at, r, rng);
            accent(lvl, i % 2 == 0 ? ParticleTypes.ITEM_SLIME : dust(split ? 0x1CE88A : 0x52E848, 1.25f),
                    p.x, p.y + 0.2 + rng.nextDouble() * 0.8, p.z, (rng.nextDouble() - 0.5) * 0.10, 0.10, (rng.nextDouble() - 0.5) * 0.10);
        }
    }

    private static void emitSpiderFamily(ClientLevel lvl, String hero, String skill, JsonObject area,
                                         Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        boolean crimson = hero.equals("spider") && !skill.equals("spool");
        double r = Math.min(4.8, ClientRoster.number(area, "radius", 2.0)) * 0.80;
        int count = skill.equals("spool") ? 3 * mult : 5 * mult;
        for (int i = 0; i < count; i++) {
            Vec3 p = skill.equals("palisade") ? sampleLine(at, fwd, side, ClientRoster.number(area, "length", 12),
                    ClientRoster.number(area, "width", 2.6) * .5, rng)
                    : skill.equals("spool") ? at.add((rng.nextDouble() - 0.5) * 0.35, 0.35 + rng.nextDouble() * 0.3, (rng.nextDouble() - 0.5) * 0.35)
                    : sampleDisk(at, r, rng);
            int rgb = skill.equals("spool") ? (i % 2 == 0 ? 0xF5F6FA : 0xD4DCE6)
                    : (i % 2 == 0 ? (crimson ? 0xD8263C : 0xEAE4D0) : 0xF2E8EC);
            accent(lvl, dust(rgb, skill.equals("spool") ? 0.78f : 1.05f),
                    p.x, p.y + 0.2 + rng.nextDouble() * 0.65, p.z, 0, 0.02, 0);
        }
    }

    private static void emitStray(ClientLevel lvl, String skill, JsonObject area,
                                  Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        double r = Math.min(4, ClientRoster.number(area, "radius", 2.6)) * .94;
        for (int i = 0; i < 7 * mult; i++) {
            boolean skating = skill.equals("snowshoe");
            Vec3 p = skating ? at.add(side.scale(i % 2 == 0 ? .31 : -.31)).subtract(fwd.scale(rng.nextDouble(.08, .76)))
                    : sampleDisk(at, skill.equals("thaw") && i % 3 == 0 ? r * .35 : r, rng);
            accent(lvl, i % 2 == 0 ? ParticleTypes.SNOWFLAKE : dust(i % 3 == 0 ? 0xE6FDFF : 0x5CE0FF, 1.2f),
                    p.x, p.y + (skating ? .08 + rng.nextDouble() * .11 : .25 + rng.nextDouble()), p.z,
                    fwd.x * (skating ? -.04 : .08), .03, fwd.z * (skating ? -.04 : .08));
        }
    }

    private static void emitWarden(ClientLevel lvl, String skill, JsonObject area,
                                   Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        double r = Math.min(4.2, ClientRoster.number(area, "radius", 3.0)) * 0.82;
        for (int i = 0; i < 7 * mult; i++) {
            Vec3 p = skill.equals("sonic") ? sampleCone(at, fwd, side, ClientRoster.number(area, "length", 12),
                    ClientRoster.number(area, "angle", 55), rng) : sampleDisk(at, r, rng);
            accent(lvl, i % 3 == 0 ? ParticleTypes.SCULK_SOUL : (i % 3 == 1 ? ParticleTypes.SCULK_CHARGE_POP : dust(0x16E8DC, 1.25f)),
                    p.x, p.y + 0.25 + rng.nextDouble() * 1.0, p.z, 0, 0.04, 0);
        }
    }

    private static void emitWither(ClientLevel lvl, String skill, JsonObject area,
                                   Vec3 at, Vec3 fwd, int mult, ThreadLocalRandom rng) {
        if (skill.equals("skull") || skill.equals("chorus_skull")) {
            boolean blue = skill.equals("chorus_skull");
            for (int i = 0; i < 3 * mult; i++) {
                Vec3 p = at.add((rng.nextDouble() - 0.5) * 0.24, (rng.nextDouble() - 0.5) * 0.16, (rng.nextDouble() - 0.5) * 0.24);
                accent(lvl, i == 0 ? ParticleTypes.SMOKE : dust(blue ? 0x78E4FF : 0x9C62F2, 0.95f),
                        p.x, p.y, p.z, -fwd.x * 0.04, 0.01, -fwd.z * 0.04);
            }
            return;
        }
        double r = Math.min(4.2, ClientRoster.number(area, "radius", 2.6)) * .9;
        for (int i = 0; i < 6 * mult; i++) {
            Vec3 p = sampleDisk(at, r, rng);
            accent(lvl, i % 3 == 0 ? ParticleTypes.SMOKE : dust(i % 2 == 0 ? 0x9C62F2 : 0x26202C, 1.25f),
                    p.x, p.y + 0.25 + rng.nextDouble() * 1.0, p.z, 0, 0.04, 0);
        }
    }

    private static void emitZombie(ClientLevel lvl, String skill, JsonObject area,
                                   Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        if (skill.equals("ironhide")) {
            for (int i = 0; i < 5 * mult; i++) {
                Vec3 p = at.add(side.scale((i % 2 == 0 ? 1 : -1) * rng.nextDouble(.23, .51)));
                accent(lvl, i % 2 == 0 ? DIRT : dust(0x99D13F, .95f), p.x, p.y + .14, p.z,
                        -fwd.x * .16, .04, -fwd.z * .16);
            }
            return;
        }
        if (skill.equals("rend")) {
            double r = Math.min(2.0, ClientRoster.number(area, "radius", 1.8)) * 0.82;
            for (int i = 0; i < 7 * mult; i++) {
                Vec3 p = sampleDisk(at, r, rng);
                accent(lvl, i % 3 == 0 ? dust(0x6E0A10, 1.35f) : dust(0xD4222A, 1.15f),
                        p.x, p.y + 0.18 + rng.nextDouble() * 0.9, p.z, 0, 0.06, 0);
            }
            return;
        }
        for (int i = 0; i < 6 * mult; i++) {
            Vec3 p = skill.equals("carrion") ? sampleLine(at, fwd, side, ClientRoster.number(area, "length", 6.5),
                    ClientRoster.number(area, "radius", 1.1), rng) : sampleDisk(at, 2.0, rng);
            accent(lvl, i % 2 == 0 ? DIRT : dust(0x5E8A38, 1.25f),
                    p.x, p.y + 0.2 + rng.nextDouble() * 0.8, p.z, 0, 0.08, 0);
        }
    }

    private static void emitZombifiedPiglin(ClientLevel lvl, String skill, JsonObject area,
                                            Vec3 at, Vec3 fwd, Vec3 side, int mult, ThreadLocalRandom rng) {
        double r = Math.min(3.8, ClientRoster.number(area, "radius", 3.5)) * 0.82;
        for (int i = 0; i < 7 * mult; i++) {
            Vec3 p = skill.equals("sword") ? sampleCone(at, fwd, side, ClientRoster.number(area, "length", 3.8),
                    ClientRoster.number(area, "angle", 85), rng)
                    : sampleDisk(at, skill.equals("drag") ? .58 : r, rng);
            accent(lvl, i % 3 == 0 ? ParticleTypes.CRIT : dust(i % 2 == 0 ? 0xE83238 : 0xF5B82E, 1.2f),
                    p.x, p.y + 0.25 + rng.nextDouble() * 0.9, p.z, 0, 0.04, 0);
        }
    }
}
