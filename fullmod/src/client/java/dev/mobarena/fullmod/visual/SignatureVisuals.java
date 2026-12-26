package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Confirmed secondary effects. The wire payload is the actual segment or radius, never a predicted target. */
final class SignatureVisuals {
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    private SignatureVisuals() {}

    /** One-tick placement fields feed server mechanics only. The actual lamp, trap, bolt or pool
     * is drawn from a separate event, which may be private and may resolve much later. */
    static boolean placementOnly(String hero, String skill) {
        return switch (hero) {
            case "illusioner" -> skill.equals("q");
            case "bogged" -> skill.equals("w") || skill.equals("r");
            case "parched" -> skill.equals("w");
            case "ender_dragon" -> skill.equals("breath") || skill.equals("glide");
            default -> false;
        };
    }

    static String eventKey(Wire.Fx fx) {
        if (followsActor(fx.kind())) return fx.owner() + ":" + fx.kind();
        String key = fx.owner() + ":" + fx.kind() + ":" + Math.round(fx.x() * 32)
                + ":" + Math.round(fx.y() * 32) + ":" + Math.round(fx.z() * 32);
        // A coin can split into two bolts from the exact same origin in the same simulation step.
        // A stationary effect's removal packet, on the other hand, only contains its origin.
        return beam(fx.kind()) || fx.kind().equals("visual:v20_prism_cast") || fx.kind().equals("visual:v20_sun_cast")
                ? key + ":" + fx.dx() + ":" + fx.dy() + ":" + fx.dz() : key;
    }

    static boolean persistent(String kind) {
        if (kind.startsWith("visual:v23_")) return EngineV2Signatures.persistent(kind);
        if (kind.startsWith("visual:v20_")) return SixHeroSignatures.persistent(kind);
        return switch (kind) {
            case "visual:v19_coin", "visual:v19_tunnel", "visual:v19_duel",
                 "visual:v19_spore", "visual:v19_miasma", "visual:v19_lens",
                 "visual:v19_dragon_crystal", "visual:v19_dragon_pool",
                 "visual:v19_tnt_ground", "visual:v19_tnt_stuck", "visual:v19_pressure",
                 "visual:v19_mega", "visual:v19_martyr", "visual:v19_ion", "visual:v19_storm" -> true;
            default -> false;
        };
    }

    static boolean followsActor(String kind) {
        if (kind.startsWith("visual:v23_")) return EngineV2Signatures.followsActor(kind);
        if (kind.equals("visual:v20_crowstorm")) return true;
        return switch (kind) {
            case "visual:v19_abduct", "visual:v19_tnt_stuck", "visual:v19_pressure",
                 "visual:v19_mega", "visual:v19_martyr", "visual:v19_ion", "visual:v19_storm" -> true;
            default -> false;
        };
    }

    static boolean beam(String kind) {
        if (kind.startsWith("visual:v23_")) return EngineV2Signatures.beam(kind);
        if (kind.startsWith("visual:v20_")) return SixHeroSignatures.beam(kind);
        return switch (kind) {
            case "visual:v19_ricochet", "visual:v19_mirror_bolt", "visual:v19_mirror_ray",
                 "visual:v19_dragon_beam", "visual:v19_arc" -> true;
            default -> false;
        };
    }

    static boolean travels(String kind) {
        if (kind.equals("visual:v20_mirror_sentinel") || kind.equals("visual:v20_prism_cast")
                || kind.equals("visual:v20_sun_cast")) return true;
        return kind.equals("visual:v19_dragon_orb") || kind.equals("visual:v19_tnt_throw");
    }

    static boolean handles(String kind) {
        if (kind.startsWith("visual:v23_")) return EngineV2Signatures.handles(kind);
        if (kind.startsWith("visual:v20_")) return SixHeroSignatures.handles(kind);
        return switch (kind) {
            case "visual:v19_grit", "visual:v19_swap", "visual:v19_summon_blast", "visual:v19_abduct",
                    "visual:v19_ricochet", "visual:v19_reflect", "visual:v19_revive", "visual:v19_brew_acid",
                    "visual:v19_brew_frost", "visual:v19_brew_nectar", "visual:v19_mirror_army",
                    "visual:v19_mirror_ray", "visual:v19_mirror_bolt", "visual:v19_spore_blast",
                    "visual:v19_expunge", "visual:v19_flare", "visual:v19_shatter", "visual:v19_arc",
                    "visual:v19_dragon_orb", "visual:v19_dragon_beam", "visual:v19_dragon_shatter",
                    "visual:v19_dragon_shift", "visual:v19_tnt_throw", "visual:v19_blast",
                    "visual:v19_thunder" -> true;
            default -> persistent(kind);
        };
    }

    static int particles(ClientLevel level, String kind, Vec3 at, Vec3 data, int budget) {
        ParticleOptions type = kind.startsWith("visual:v23_") ? EngineV2Signatures.particleType(kind) : switch (kind) {
            case "visual:v20_frost_chain", "visual:v20_frost_pop" -> ParticleTypes.SNOWFLAKE;
            case "visual:v20_toxic_dart", "visual:v20_toxic_pop" -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case "visual:v20_solar_wave", "visual:v20_sun_cast", "visual:v20_ricochet" -> ParticleTypes.SMALL_FLAME;
            case "visual:v20_mirror_hop", "visual:v20_prism_cast", "visual:v20_prism_transfer", "visual:v20_box_throw", "visual:v20_box_burst",
                    "visual:v20_phantom_rend", "visual:v20_mirror_sentinel" -> ParticleTypes.ENCHANTED_HIT;
            case "visual:v20_crowstorm", "visual:v20_effigy", "visual:v20_siphon" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "visual:v19_tunnel" -> ParticleTypes.SMOKE;
            case "visual:v19_brew_acid" -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case "visual:v19_brew_frost" -> ParticleTypes.SNOWFLAKE;
            case "visual:v19_brew_nectar" -> ParticleTypes.HAPPY_VILLAGER;
            case "visual:v19_swap" -> data.y > .5 ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.CRIT;
            case "visual:v19_summon_blast" -> data.y > .5 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.ASH;
            case "visual:v19_duel" -> ParticleTypes.SMALL_FLAME;
            case "visual:v19_abduct" -> ParticleTypes.SCULK_SOUL;
            case "visual:v19_reflect" -> ParticleTypes.CLOUD;
            case "visual:v19_revive" -> ParticleTypes.SMALL_FLAME;
            case "visual:v19_mirror_ray", "visual:v19_mirror_bolt", "visual:v19_mirror_army" -> ParticleTypes.ENCHANTED_HIT;
            case "visual:v19_spore", "visual:v19_spore_blast", "visual:v19_expunge", "visual:v19_miasma" -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case "visual:v19_shatter" -> ParticleTypes.SNOWFLAKE;
            case "visual:v19_lens", "visual:v19_flare" -> ParticleTypes.SMALL_FLAME;
            case "visual:v19_tnt_throw", "visual:v19_tnt_ground", "visual:v19_tnt_stuck",
                    "visual:v19_pressure", "visual:v19_mega", "visual:v19_martyr" -> ParticleTypes.SMOKE;
            case "visual:v19_blast" -> ParticleTypes.FLAME;
            case "visual:v19_dragon_orb", "visual:v19_dragon_pool", "visual:v19_dragon_crystal",
                    "visual:v19_dragon_shift", "visual:v19_dragon_shatter", "visual:v19_dragon_beam" -> ParticleTypes.REVERSE_PORTAL;
            default -> ParticleTypes.ELECTRIC_SPARK;
        };
        int n = Math.min(budget, persistent(kind) ? 3 : 6);
        for (int i = 0; i < n; ++i) {
            double x = Math.cos(i * 2.39996), z = Math.sin(i * 2.39996);
            level.addParticle(type, at.x + x * .21, at.y + .24, at.z + z * .21, x * .078, .08 + .025 * (i % 3), z * .078);
        }
        return n;
    }

    static void draw(GpuSkillFx.Geometry g, String kind, Vec3 at, Vec3 data, double age, double progress) {
        if (g.quads.size() >= g.limit || progress >= 1 || !handles(kind)) return;
        double a = unit((1 - progress) * (persistent(kind) || travels(kind) ? 11 : 2.65));
        if (kind.startsWith("visual:v23_")) {
            EngineV2Signatures.draw(g, kind, at, data, age, progress, a);
            return;
        }
        if (kind.startsWith("visual:v20_")) {
            SixHeroSignatures.draw(g, kind, at, data, age, progress, a);
            return;
        }
        Vec3 dir = switch (kind) {
            case "visual:v19_grit", "visual:v19_abduct", "visual:v19_reflect", "visual:v19_ricochet",
                    "visual:v19_mirror_bolt", "visual:v19_mirror_ray", "visual:v19_dragon_shift",
                    "visual:v19_tnt_throw", "visual:v19_arc", "visual:v19_dragon_orb", "visual:v19_dragon_beam" -> flatDir(data);
            default -> SOUTH;
        };
        var s = new Shot(g, at, dir, age, progress, a, Math.clamp(data.x, .1, 12));
        double u = s.rise(4.5);
        switch (kind) {
            case "visual:v19_mirror_ray", "visual:v19_mirror_bolt", "visual:v19_mirror_army" ->
                    Hexwork.signature(s, kind.substring(11), data);
            case "visual:v19_spore", "visual:v19_spore_blast", "visual:v19_expunge", "visual:v19_miasma",
                    "visual:v19_lens", "visual:v19_flare", "visual:v19_shatter" ->
                    SporeAndSun.signature(s, kind.substring(11), data);
            case "visual:v19_tnt_throw", "visual:v19_tnt_ground", "visual:v19_tnt_stuck", "visual:v19_pressure",
                    "visual:v19_mega", "visual:v19_martyr", "visual:v19_ion", "visual:v19_storm",
                    "visual:v19_blast", "visual:v19_arc", "visual:v19_thunder",
                    "visual:v19_dragon_orb", "visual:v19_dragon_pool", "visual:v19_dragon_crystal", "visual:v19_dragon_beam",
                    "visual:v19_dragon_shatter", "visual:v19_dragon_shift" ->
                    Page1HeroVisuals.signature(s, kind.substring(11), data);
            case "visual:v19_tunnel" -> burrow(s);
            case "visual:v19_coin" -> {
                Vec3 coin = at.add(0, .09 * Math.sin(s.age * .25), 0);
                goldCoin(g, coin, .35, s.age * .17, a);
                for (int i = 0; i < 3; i++) {
                    double k = (s.age * .045 + i / 3d) % 1;
                    Vec3 mote = at.add(s.dir(s.age * .21 + i * 2.09).scale(.48)).add(0, k - .5, 0);
                    crystal(g, mote, .047, .11, 0xFFDE6D, Math.sin(k * Math.PI) * a, 2);
                }
            }
            case "visual:v19_ricochet" -> {
                Vec3 end = at.add(data), head = at.lerp(end, s.rise(2.4));
                g.line(at, end, .087, tint(0xFF9932, a * .55));
                g.line(at, end, .028, tint(0xFFFCBE, a));
                goldCoin(g, head, .17, s.age, a);
                if (s.age >= 1) s.chips(end, 7, .83, 0xCC7320, 0xFFE770);
            }
            case "visual:v19_swap" -> {
                if (data.y > .5) {
                    mirrorShards(g, s.floor.add(0, .78, 0), s.age, a);
                    for (int i = 0; i < 8; ++i) {
                        Vec3 d = s.dir(i * Math.TAU / 8 + s.t * .46);
                        Vec3 base = s.floor.add(d.scale(.85 * u * s.r));
                        s.leaf(base, base.add(0, 1.68 * (1 - s.t), 0), rightOf(d),
                                .17, 0x533983, 0xA19EFC, 0xA6F3FF, a);
                    }
                } else orbWeaverWeb3D(g, s.floor, s.r, 8, 2, .26 + .74 * u, age, 0xB03954, 0xFFC4B8, true, a);
            }
            case "visual:v19_summon_blast" -> blast(s, data.y > .5);
            case "visual:v19_grit" -> haymaker(s, data);
            case "visual:v19_abduct" -> {
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 talon = s.point(.04, sign * (.74 - .22 * u), 1.03);
                    for (int i = -1; i <= 1; ++i) {
                        Vec3 joint = talon.add(s.f.scale(.23 * i));
                        Vec3 root = s.point(-.36, sign * .84, 1.65);
                        s.spine(root, joint, .106, .087, 0x292B59, 0x5868AB, 0xAFFCF8, a);
                        s.spine(joint, joint.subtract(s.side.scale(.34 * sign)).add(0, -.28, 0),
                                .094, 0, 0x54769B, 0x9CDEC8, 0xF6FADD, a);
                        s.leaf(root, root.subtract(dir.scale(1.13 + .29 * i)), UP, .14,
                                0x283568, 0x706BA3, 0x7FECC9, a * .83);
                    }
                }
            }
            case "visual:v19_brew_acid", "visual:v19_brew_frost", "visual:v19_brew_nectar" -> Hexwork.splash(s, kind);
            case "visual:v19_duel" -> drawDuelArena(g, at, s.r, age, 0.0);
            case "visual:v19_reflect" -> {
                Vec3 crest = at.add(dir.scale(.14 + .93 * u));
                for (int i = 0; i < 6; i++) {
                    Vec3 ray = sweep(UP, s.side, i * Math.TAU / 6).scale(.56 + .25 * u);
                    Vec3 root = at.add(ray);
                    s.leaf(root, crest, dir.cross(ray).normalize(), .17, 0x498CD7, 0x92F6EA, 0xEBFFFF, a);
                    g.line(root, crest, .023, tint(0xB2F8FF, a));
                }
                s.chips(crest, 5, .56, 0x7CD9EF, 0xECFFFF);
            }
            case "visual:v19_revive" -> {
                Vec3 core = s.floor.add(0, .65 + .32 * u, 0);
                crystal(g, core, .26 + .36 * u, .3 + .43 * u, 0xFF9529, a, 2);
                for (int i = 0; i < 8; i++) {
                    Vec3 d = s.dir(i * Math.TAU / 8 + s.t);
                    Vec3 shard = core.add(d.scale(1.76 - u * 1.29)).add(0, -.38 + .45 * (i % 3), 0);
                    fistBox(g, shard, d, rightOf(d), UP, .17, .22, .17, 0x371E24, 0x992D15, 0xFFB536, a);
                    g.line(shard, core, .056, tint(0xFF6828, a));
                    Vec3 edge = s.floor.add(d.scale(s.r * (.22 + .78 * u)));
                    Vec3 crack = s.floor.lerp(edge, .62).add(rightOf(d).scale(.25));
                    g.line(s.floor, crack, .055, tint(0xD13E18, a));
                    g.line(crack, edge, .033, tint(0xFFCF68, a));
                    s.leaf(crack, edge, rightOf(d), .23, 0x771D19, 0xFF6A19, 0xFFE785, a * .74);
                }
            }
        }
    }

    private static void burrow(Shot s) {
        SculptedVfxProps.sculptedBurrowMaw(s.g, s.floor, s.age, s.a);
        if (s.age < 10) s.chips(s.floor, 9, 1.15, 0x3C424C, 0xB8AE9E);
    }

    private static void blast(Shot s, boolean arcane) {
        int dark = arcane ? 0x313667 : 0x442E35;
        int body = arcane ? 0x589CEC : 0x7B9750;
        int glint = arcane ? 0xA9FFFF : 0xDAF96F;
        double wave = s.rise(5);
        Vec3 core = s.floor.add(0, .81 * (1 - wave), 0);
        crystal(s.g, core, .37, .57, glint, s.a, 2);
        for (int i = 0; i < 12 && !s.full(); ++i) {
            Vec3 d = s.dir(i * Math.TAU / 12);
            Vec3 edge = s.floor.add(d.scale(s.r * (.12 + .87 * wave)));
            Vec3 rib = edge.add(0, (.34 + .29 * (i % 3)) * (1 - s.t), 0).subtract(d.scale(.24));
            s.leaf(core, edge, rightOf(d), s.r * .116, dark, body, glint, s.a * .72);
            s.spine(edge, rib, .097, arcane ? 0 : .05, dark, body, glint, s.a);
        }
        s.chips(core, 7, s.r * .62, body, glint);
    }

    private static void haymaker(Shot s, Vec3 data) {
        double length = data.horizontalDistance() >= 2.5 ? Math.min(8.0, data.horizontalDistance()) : 4.8;
        double width = data.y >= 1.4 ? Math.min(5, data.y) : 2.8;
        double spine = width * .24;
        double u = s.rise(3.6), x = length * (.29 + .71 * u);
        Vec3 begin = s.floor, end = s.point(x, 0, 0);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 mid = s.side.scale(sign * spine), edge = s.side.scale(sign * width * .5);
            s.g.surface(begin, begin.add(mid), end.add(mid), end, tint(0xFFF2AA, s.a * .54), 2);
            s.g.surface(begin.add(mid), begin.add(edge), end.add(edge), end.add(mid), tint(0x4BAD8C, s.a * .37), 0);
            s.g.line(begin.add(mid), end.add(mid), .039, tint(0xFFE280, s.a));
            s.g.line(begin.add(edge), end.add(edge), .028, tint(0x8FF5BA, s.a));
            for (int i = 0; i < 3; i++) {
                Vec3 from = s.point(.1 + i * .16, sign * (.52 + .32 * i), .37 + i * .15);
                s.leaf(from, s.point(x - .29 * i, sign * (.54 + .33 * i), .78), UP, .18,
                        0x1E5843, 0x81E7A6, 0xFBFFD9, s.a);
            }
        }
        Vec3 palm = s.point(x - .66, 0, .91);
        fistBox(s.g, palm, s.f, s.side, UP, .34, .53, .37, 0x252027, 0x74615A, 0xFFD36F, s.a);
        for (int i = 0; i < 4; i++)
            fistBox(s.g, palm.add(s.f.scale(.42)).add(s.side.scale(.265 * (i - 1.5))),
                    s.f, s.side, UP, .19, .124, .28, 0x443631, 0xDFB162, 0xFFF3B3, s.a);
    }

    /**
     * Skill 4 (画地死斗) Duel Arena:
     * <ul>
     *   <li>Clean, uncluttered interior floor (ZERO interior radial red lines / umbrella spokes!)</li>
     *   <li>Soft low-alpha dark-red ground mist band hugging only the inner perimeter edge of the fence</li>
     *   <li>12 charred obsidian-molten posts & glowing chains with continuous UV-scrolling dark-fire/chain ripples</li>
     *   <li>Unmistakable {@code 0.35s} downward height collapse + Perlin dissolve & alpha fade-out on {@code collapseFrac in (0, 1]}</li>
     * </ul>
     */
    static void drawDuelArena(GpuSkillFx.Geometry g, Vec3 center, double radius, double age, double collapseFrac) {
        double c = Math.clamp(collapseFrac, 0.0, 1.0);
        double collapseHeight = Math.pow(1.0 - c, 1.65);
        double fade = Math.pow(1.0 - c, 1.15);
        if (fade <= 0.01 || collapseHeight <= 0.008) return;

        Vec3 floor = center.add(0, 0.06, 0);
        double rise = c > 0.0 ? 1.0 : easeOut(unit(age / 5.0));
        double h = (0.36 + 0.88 * rise + 0.04 * Math.sin(age * 0.28)) * collapseHeight;
        double alpha = fade * Math.min(1.0, age / 2.2 + 0.28);
        float dissolve = (float) Math.clamp(c * 1.08, 0.0, 1.0);
        var vfx = dev.mobarena.fullmod.vfx.core.VfxManager.getInstance();

        // Duel Fence: 12 charred obsidian posts + molten chains + UV-scrolling dark-fire curtain + inner ground border mist
        int segs = 12;
        double curtainTop = Math.max(0.03, h * 1.14);
        double mistTop = Math.max(0.02, 0.46 * collapseHeight);
        Shot s = new Shot(g, center, SOUTH, age, c, alpha, radius);
        for (int i = 0; i < segs && !s.full(); i++) {
            double a0 = i * Math.TAU / segs;
            double a1 = (i + 1) * Math.TAU / segs;
            Vec3 d0 = new Vec3(Math.cos(a0), 0, Math.sin(a0));
            Vec3 d1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
            Vec3 base0 = floor.add(d0.scale(radius));
            Vec3 base1 = floor.add(d1.scale(radius));
            Vec3 cap0 = base0.add(0, h, 0);
            Vec3 cap1 = base1.add(0, h, 0);

            // Charred obsidian & dark-crimson fence post sinking cleanly into ground during collapse
            s.spine(base0, cap0, 0.135, 0.095 * collapseHeight, 0x1A0E0E, 0x5C1108, 0xFF4500, alpha);
            // Interlocking charcoal & molten-orange chain links sinking with posts
            chainLinkLine(g, cap0, cap1, 5, 0.058 * (0.4 + 0.6 * collapseHeight), 0x1A0E0E, 0xFF4500, alpha * 0.90);
            if (h > 0.26) {
                Vec3 mid0 = base0.add(0, h * 0.52, 0);
                Vec3 mid1 = base1.add(0, h * 0.52, 0);
                chainLinkLine(g, mid0, mid1, 5, 0.036 * (0.4 + 0.6 * collapseHeight), 0x5C1108, 0xFF7B00, alpha * 0.65);
            }
            if (collapseHeight > 0.12) {
                crystal(g, cap0.add(0, 0.10 * collapseHeight, 0), 0.075 * collapseHeight, 0.15 * collapseHeight,
                        0xFF7B00, alpha * 0.95, 2);
            }

            // Continuous UV-scrolling dark-fire / chain ripple wall between posts
            Vec3 wTop0 = base0.add(0, curtainTop, 0);
            Vec3 wTop1 = base1.add(0, curtainTop, 0);
            float u0 = (float) i;
            float u1 = (float) (i + 1);
            // Dark-fire Alpha Blend wall backing
            vfx.submitExternalQuad(new dev.mobarena.fullmod.vfx.render.VfxRenderer.StylizedQuad(
                    dev.mobarena.fullmod.vfx.render.VfxTextures.FIRE_CHAIN_CURTAIN,
                    dev.mobarena.fullmod.vfx.render.VfxTextures.NOISE_PERLIN,
                    dev.mobarena.fullmod.vfx.core.VfxBlendMode.ALPHA_BLEND,
                    base0, base1, wTop1, wTop0,
                    u0, 0.0F, u1, 1.0F,
                    tint(0x1A0E0E, alpha * 0.54), dissolve, 1.0F,
                    0.38F, -0.28F, 0.0F, 0.10F, false));
            // Molten orange-red scrolling fire & chain ripple (ADDITIVE)
            vfx.submitExternalQuad(new dev.mobarena.fullmod.vfx.render.VfxRenderer.StylizedQuad(
                    dev.mobarena.fullmod.vfx.render.VfxTextures.FIRE_CHAIN_CURTAIN,
                    dev.mobarena.fullmod.vfx.render.VfxTextures.NOISE_PERLIN,
                    dev.mobarena.fullmod.vfx.core.VfxBlendMode.ADDITIVE,
                    base0, base1, wTop1, wTop0,
                    u0, 0.0F, u1, 1.0F,
                    tint(0xFF4500, alpha * 0.68), dissolve, 1.24F,
                    0.52F, -0.36F, 0.0F, 0.12F, false));

            // Soft low-alpha dark-red ground mist band hugging ONLY the inner fence perimeter (clean arena center!)
            Vec3 mistIn0 = floor.add(d0.scale(Math.max(0.5, radius - 1.12))).add(0, 0.012, 0);
            Vec3 mistIn1 = floor.add(d1.scale(Math.max(0.5, radius - 1.12))).add(0, 0.012, 0);
            Vec3 mistOut0 = floor.add(d0.scale(radius + 0.16)).add(0, 0.012, 0);
            Vec3 mistOut1 = floor.add(d1.scale(radius + 0.16)).add(0, 0.012, 0);
            vfx.submitExternalQuad(new dev.mobarena.fullmod.vfx.render.VfxRenderer.StylizedQuad(
                    dev.mobarena.fullmod.vfx.render.VfxTextures.NOISE_PERLIN,
                    dev.mobarena.fullmod.vfx.render.VfxTextures.NOISE_PERLIN,
                    dev.mobarena.fullmod.vfx.core.VfxBlendMode.ALPHA_BLEND,
                    mistIn0, mistIn1, mistOut1, mistOut0,
                    u0 * 0.65F, 0.0F, u1 * 0.65F, 1.0F,
                    tint(0x5C1108, alpha * 0.42), dissolve, 1.0F,
                    -0.22F, -0.18F, 0.0F, 0.36F, false));
            vfx.submitExternalQuad(new dev.mobarena.fullmod.vfx.render.VfxRenderer.StylizedQuad(
                    dev.mobarena.fullmod.vfx.render.VfxTextures.NOISE_PERLIN,
                    dev.mobarena.fullmod.vfx.render.VfxTextures.NOISE_PERLIN,
                    dev.mobarena.fullmod.vfx.core.VfxBlendMode.ALPHA_BLEND,
                    base0, base1, base1.add(0, mistTop, 0), base0.add(0, mistTop, 0),
                    u0 * 0.7F, 0.0F, u1 * 0.7F, 1.0F,
                    tint(0x5C1108, alpha * 0.30), dissolve, 1.0F,
                    -0.26F, -0.34F, 0.0F, 0.30F, false));
        }
    }
}
