package dev.mobarena.fullmod.vfx.presets;

import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import dev.mobarena.fullmod.visual.NativeSkillScenes;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Draw confirmed mechanics from the latest visible wire sample. A beam carries an endpoint
 * delta, an area carries its radius in X, while actor payloads can carry counts or state. */
public final class RosterSignatures {
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    private static final Vec3 DOWN = new Vec3(0, -1, 0);
    private static final double PULSE = .42;
    private static final double COLLAPSE = .32;
    private static final int MAX_LIVE = 256;
    private static final int MAX_TAILS = 48;
    private static final LinkedHashMap<Key, Sample> LIVE = new LinkedHashMap<>();
    private static final LinkedHashMap<Key, Sample> TAILS = new LinkedHashMap<>();

    private RosterSignatures() {}

    private record Key(String kind, int actor, Vec3 anchor) {}
    record Sample(RosterVfx.Route route, Vec3 at, Vec3 data, double age, double remaining,
                  long sampledAt) {
        double elapsed(long now) { return Math.max(0, now - sampledAt) * 1e-9; }

        Sample interrupted(long now) {
            double elapsed = elapsed(now);
            double life = Math.min(COLLAPSE, remaining - elapsed);
            if (life <= 0 || elapsed > .2) return null;
            return new Sample(route, at, data, age + elapsed, life, now);
        }
    }

    /** Called only for non-persistent events. Never extend a projectile's lease or a removal. */
    public static double signatureDuration(String kind, double seconds) {
        var route = RosterVfx.route(kind);
        if (seconds <= 0 || route == null || route.mode().equals("bolt")
                || id(kind).equals("v23_guardian_refract")) return seconds;
        return Math.max(PULSE, seconds);
    }

    /** Head visibility is tested after integrating speed. A hidden endpoint may be far ahead. */
    public static boolean bolt(String kind) {
        var route = RosterVfx.route(kind);
        return route != null && route.mode().equals("bolt");
    }

    private static boolean attached(String event, String mode) {
        if (mode.equals("self")) return true;
        return switch (event) {
            case "v23_guardian_laser", "v23_guardian_fusion", "v23_villager_tether",
                    "v23_horse_hook", "v23_nautilus_hook" -> true;
            default -> NativeSkillScenes.signatureFollowsActor("visual:" + event);
        };
    }

    private static String id(String kind) {
        return kind.startsWith("visual:") ? kind.substring(7) : kind;
    }

    /** The server reuses the refraction event for three distinct routes. Only the five-tick
     * fusion chain is a sweeping damage strip. The others are visual point-to-point links. */
    static String refraction(boolean persistent, double lifetime) {
        if (persistent) return "v23_guardian_refract";
        return lifetime < .45 ? "v23_guardian_prism_link" : "v23_guardian_laser";
    }

    static double lease(String event, double remaining) {
        // These are heartbeat packets. Their timeout prevents stale geometry, not the end
        // of a spell. Explicit removal or a missed heartbeat starts a single collapse.
        return switch (event) {
            case "v23_guardian_fusion", "v23_guardian_refract", "v23_guardian_prism_link",
                    "v23_nautilus_hook_flight" -> Math.max(remaining, COLLAPSE + .2);
            default -> remaining;
        };
    }

    private static boolean visibleOwner(int actor) {
        Minecraft client = Minecraft.getInstance();
        return client.level != null && client.level.getEntity(actor) instanceof LivingEntity owner
                && CombatVisibility.entity(client, owner);
    }

    public static boolean signature(String kind, int actor, Vec3 at, Vec3 data, double ageSeconds,
                                    double remainingSeconds, boolean beam, boolean travels, boolean persistent) {
        var route = RosterVfx.route(kind);
        if (route == null) return false;
        String event = id(kind);
        // BlazeOrbit already owns the continuous base / expanded / overheated passive.
        if (event.equals("v23_blaze_overheat") || event.equals("v23_blaze_orbit_expand")) return true;
        // Breeze W is a 3.6m directional arched wind-curtain wall (matching its rectangular guide), not a circle.
        if (event.equals("v23_breeze_windwall")) return false;
        if (event.equals("v23_drowned_phantom_return")) return true;
        if (event.equals("v23_feud_drag")) {
            if (ageSeconds <= 0.12) {
                dev.mobarena.fullmod.visual.ArmChainHookVisuals.onSignatureLatch("visual:" + event, actor, at, data, remainingSeconds);
            }
            return true;
        }
        if (ageSeconds < 0 || remainingSeconds <= 0 || !Double.isFinite(data.lengthSqr())) return true;
        // The shorter ricochet originates from the equipment subsystem, without a hero palette.
        if (event.equals("v19_ricochet") && ageSeconds+remainingSeconds<.46) return false;
        if (event.equals("v23_guardian_refract")) {
            route = RosterVfx.route(refraction(persistent, ageSeconds + remainingSeconds));
            if (route == null) return true;
        }
        if ((event.equals("v23_drowned_swim") || event.equals("v23_drowned_waterway")) && !visibleOwner(actor))
            return true;
        // Two resonance strips share a packet name. Their physical widths differ.
        if (event.equals("v23_shulker_resonance") && ageSeconds+remainingSeconds>1)
            route = new RosterVfx.Route(route.hero(),"r","line",1.35f);
        if (event.equals("v23_mutant_slam") && data.x>3)
            route = new RosterVfx.Route(route.hero(),"carrion","area",route.size());
        if (event.equals("v19_dragon_pool") && data.y>.5)
            route = new RosterVfx.Route(route.hero(),"perch_cataclysm","area",route.size());
        if (event.equals("v23_jockey_net") && Math.abs(data.x-1.6)<.001 && data.y==0 && data.z==0)
            route=new RosterVfx.Route(route.hero(),route.skill(),"point",route.size());
        if (event.equals("v23_bogged_spore_plant") && data.x<1.6)
            route=new RosterVfx.Route(route.hero(),"toxic_expunge","point",(float)data.x);
        if (event.equals("v23_bogged_shroom_burst") && ageSeconds+remainingSeconds>.85)
            route=new RosterVfx.Route(route.hero(),"piercing_barrage","area",route.size());
        if (event.equals("v23_cave_mire_lob") && ageSeconds+remainingSeconds<.275)
            route=new RosterVfx.Route(route.hero(),"sac","bolt",route.size());
        if (route.mode().equals("bolt") || travels) {
            drawBolt(event, actor, route, at, data, ageSeconds, remainingSeconds);
            return true;
        }
        if (persistent) {
            remainingSeconds = lease(event, remainingSeconds);
            var key = new Key(event, actor, attached(event, route.mode()) ? Vec3.ZERO : at);
            TAILS.remove(key);
            LIVE.put(key, new Sample(route, at, data, ageSeconds, remainingSeconds, GpuSkillFx.visualTimeNanos()));
            if (LIVE.size() > MAX_LIVE) LIVE.pollFirstEntry();
        }
        draw(event, actor, route, at, data, ageSeconds, remainingSeconds, persistent, false);
        return true;
    }

    /** EngineV2Projectile and tickGhast integrate distance in legacy ticks, not packet lifetime.
     * The server can shorten the path at a wall. Never leave a spent bolt parked at the endpoint. */
    static double flight(String event, double distance, double age, double remaining) {
        double speed = switch (event) {
            case "v23_bogged_spore_dart" -> 1.65 * 20;
            case "v23_bee_sting" -> 1.35 * 20;
            case "v23_evoker_charge" -> 1.45 * 20;
            case "v23_wither_blue_skull" -> .85 * 20;
            case "v23_bee_berserk_cloud" -> .95 * 20;
            case "v23_blaze_salvo" -> 1.35 * 20;
            case "v23_ghast_fireball" -> .78 * 20;
            case "v23_ghast_double_volley" -> 1.5 * 20;
            case "v20_sun_cast" -> 1.55 * 20;
            case "v23_guardian_tsplit_bolt" -> 1.05 * 20;
            case "v23_drowned_harpoon" -> 1.25 * 20;
            default -> 0;
        };
        if (speed > 0) return speed * age;
        double progress = Math.clamp(age / Math.max(.001, age + remaining), 0, 1);
        // The ascending mortar is cosmetic, unlike a constant-velocity collision projectile.
        if (event.equals("v23_ghast_mortar_launch")) progress = 1 - Math.pow(1 - progress, 3);
        return progress * distance;
    }

    private static void drawBolt(String event, int actor, RosterVfx.Route route, Vec3 at,
                                 Vec3 delta, double age, double remaining) {
        double length = delta.length();
        double flown = flight(event, length, age, remaining);
        if (event.equals("v23_bee_berserk_cloud") && length>0) {
            // The cloud is a moving circle, not the entire flight corridor. Once the
            // leading edge stops, only a fading imprint remains at the final contact.
            double left=length/19 + COLLAPSE-age;
            Vec3 dir=delta.normalize();
            Vec3 center=at.add(dir.scale(Math.min(length,flown))).add(0,-.8,0);
            if (left>0 && CombatVisibility.region(Minecraft.getInstance(),center))
                RosterVfx.field(route.hero(),route.skill(),actor,new CombatFootprint("round",
                        center,dir,route.size(),route.size(),360,0),age,left,true,true);
            return;
        }
        if (length < 1e-5 || flown >= length) return;
        Vec3 direction = delta.scale(1 / length);
        Vec3 head = at.add(direction.scale(flown));
        if (event.equals("v23_drowned_harpoon")) {
            // Anchor the textured water wake strictly to the rear butt of the 3D trident shaft (pos - 1.25*dir)!
            if (flown <= 1.38) return;
            head = head.subtract(direction.scale(1.25));
            flown -= 1.25;
        }
        if (event.equals("v23_husk_sand_lob") || event.equals("v23_horse_saddle_lob") || event.equals("v23_phantom_sleep_lob") || event.startsWith("v23_witch_vial_") || event.equals("v23_cave_mire_lob")
                || event.equals("v23_bogged_spore_lob") || event.equals("v20_box_throw") || event.equals("v23_bee_hive_lob")) {
            // Cosmetic lob, with the exact arrival point and flight time from the server.
            double t=flown/length, arc=Math.min(1.85,length*.24);
            head=head.add(0,4*arc*t*(1-t),0);
            direction=direction.add(0,4*arc*(1-2*t)/length,0).normalize();
        }
        if (!CombatVisibility.region(Minecraft.getInstance(), head)) return;
        RosterVfx.bolt(route.hero(), route.skill(), actor, head, direction, (float) flown, (float) age, route.size());
    }

    public static Vec3 travelled(Vec3 expected, Vec3 displacement) {
        Vec3 direction = expected.multiply(1,0,1).normalize();
        return direction.scale(Math.clamp(displacement.dot(direction), 0, expected.horizontalDistance()));
    }

    static boolean solarTap(String event, Vec3 data) {
        // SunPrismRework.tap and castParchedQ share an event. The passive is a 3.6-block
        // strip behind the victim, not the 11.5-block refracted skill shot.
        return event.equals("v20_ricochet") && Math.abs(data.horizontalDistance() - 3.6) < .001;
    }

    static CombatFootprint footprint(String event, String mode, float size, Vec3 at, Vec3 data) {
        if (mode.equals("area")) {
            // Only a real deployment carries the obelisk's one-time pop in Y.
            float radius = switch (event) {
                case "v23_parched_obelisk" -> (float) data.y;
                case "v19_dragon_shift" -> (float) data.horizontalDistance();
                default -> (float) data.x;
            };
            if (!(radius > 0)) return null;
            if (event.equals("v23_zombie_grave_pull"))
                return new CombatFootprint("ring",at.add(0,.09,0),SOUTH,radius,radius,360,1.3f/radius);
            if (event.equals("v23_ghast_bell") || event.equals("v23_ghast_bell_boom")) at = at.add(0, -.8, 0);
            if (event.equals("v23_guardian_prism")) at = at.add(0, -1.1, 0);
            return new CombatFootprint("round", at, SOUTH, radius, radius, 360, 0);
        }
        if (mode.equals("line") && data.y != 0 && !solarTap(event, data) && size > 0) {
            // Tethers and siphons join the resolved points, even directly above one another.
            if (data.lengthSqr() < 1e-8) return null;
            return new CombatFootprint("line", at, data.normalize(), size, (float) data.length(), 360, 0);
        }
        float length = (float) data.horizontalDistance();
        if (!(length > 1e-5 && size > 0)) return null;
        Vec3 forward = data.multiply(1, 0, 1).normalize();
        if (mode.equals("cone")) return new CombatFootprint("cone", at, forward, length, length, size, 0);
        if (solarTap(event, data)) size = 1.65f;
        if (event.equals("v19_grit")) size=(float)data.y*.5f;
        // Remove presentation height from floor-bound terrain packets exactly once.
        double lift = switch (event) {
            case "v23_horse_highway", "v23_evoker_jaw_warn" -> .2;
            case "v23_evoker_jaw" -> .3;
            case "v23_creaking_roots" -> .4;
            case "v23_jockey_hunt_field", "v23_breeze_corridor" -> .15;
            case "v23_blaze_wire" -> .5;
            case "v23_blaze_carpet" -> .12;
            case "v23_parched_glass_trench" -> .08;
            case "v20_solar_wave" -> 1;
            default -> 0;
        };
        Vec3 base = at.add(0, -lift, 0);
        return switch (mode) {
            case "wall", "line" -> new CombatFootprint("line", base, forward, size, length, 360, 0);
            case "box" -> new CombatFootprint("box", base.add(forward.scale(length * .5)), forward,
                    size, length * .5f, 360, 0);
            default -> null;
        };
    }

    private static void draw(String event, int actor, RosterVfx.Route route, Vec3 at, Vec3 data,
                             double age, double remaining, boolean persistent, boolean ending) {
        String hero = route.hero();
        String skill = solarTap(event, data) ? "solar_tap" : route.skill();
        if (!persistent) remaining = Math.min(remaining, PULSE - age);
        if (remaining <= 0) return;
        if (event.equals("pillager_scatter_hit")) return; // Damage cue already owns the .12s cross.
        if (event.equals("v23_ghast_artillery_orbs")) {
            int total = Math.clamp(Math.round(data.y), 1, 5);
            int left = Math.clamp(Math.round(data.x), 0, total);
            for (int i = 0; i < left; i++) {
                double angle = age * 2.8 + Math.TAU * i / total;
                Vec3 orb = at.add(Math.cos(angle) * route.size(), 2.65 + .14 * Math.sin(age * 5.6 + i * 1.3),
                        Math.sin(angle) * route.size());
                RosterVfx.aura(hero, skill, actor, orb, .35f, age, remaining, true);
            }
            return;
        }
        if (event.equals("v23_parched_obelisk") || event.equals("v23_ghast_bell")) {
            if (!ending && age < PULSE) {
                var area = footprint(event, "area", route.size(), at, data);
                if (area != null) RosterVfx.field(hero, skill, actor, area, age, PULSE - age, false, false);
            }
            RosterVfx.aura(hero, skill, actor, at, (float) data.x, age, remaining, true);
            return;
        }
        if (event.equals("v23_ghast_mortar_warn") && !ending) {
            double progress = age / Math.max(.001, age + remaining);
            double descent = 11.5 * progress * progress;
            RosterVfx.bolt(hero, skill, actor, at.add(0, 11.5 - descent, 0), DOWN,
                    (float) descent, (float) age, .55f);
        }
        if (route.mode().equals("point") || route.mode().equals("self") || event.equals("v23_ghast_ritual_stance")) {
            RosterVfx.aura(hero, skill, actor, at, route.size(), age, remaining, persistent);
            return;
        }
        if (event.equals("v23_husk_quicksand")) {
            // The server itself grows its damage boundary from 2.2 to 3.6 in three
            // seconds. Only the rim's entrance and erosion use the artist's curves.
            data=new Vec3(2.2+(data.x-2.2)*Math.clamp(age/3,0,1),0,0);
            RosterVfx.field(hero,skill,actor,new CombatFootprint("round",at.add(0,.1,0),SOUTH,1.4f,1.4f,360,0),
                    age,remaining,persistent,false);
        }
        float dynamicSize = route.size();
        if (event.equals("v23_warden_sonic")) {
            // Smoothly scale Warden's sustained 2.5s Sonic Cataclysm in both length (6.2m -> maxLen) and half-width (0.75m -> 2.55m)!
            double frac = Math.clamp(age / Math.max(0.45, age + remaining - 0.15), 0.0, 1.0);
            double smooth = 1.0 - Math.pow(1.0 - frac, 1.45);
            double maxLen = Math.max(6.2, data.horizontalDistance());
            double curLen = 6.2 + (maxLen - 6.2) * smooth;
            Vec3 flat = data.multiply(1, 0, 1);
            if (flat.lengthSqr() > 1e-6) {
                Vec3 dir = flat.normalize();
                data = new Vec3(dir.x * curLen, data.y, dir.z * curLen);
            }
            dynamicSize = (float) (0.75 + (2.55 - 0.75) * smooth);
        }
        var part = footprint(event, route.mode(), dynamicSize, at, data);
        if (part == null) return;
        RosterVfx.field(hero, skill, actor, part, age, remaining, persistent, event.equals("v23_nautilus_roll"));
        // Buff corridors use point-to-segment distance, including both round end caps.
        if (event.equals("v23_horse_highway") || event.equals("v23_breeze_corridor")) {
            for (int side : new int[]{-1,1}) {
                Vec3 origin=side==1 ? part.origin().add(part.direction().scale(part.length())) : part.origin();
                if (CombatVisibility.region(Minecraft.getInstance(),origin))
                    RosterVfx.field(hero,skill,actor,new CombatFootprint("cone",origin,part.direction().scale(side),
                            part.radius(),part.radius(),180,0),age,remaining,persistent,false);
            }
        }
        if (event.equals("v23_breeze_corridor") && !ending) {
            double left=part.length()/18.0+COLLAPSE-age;
            Vec3 head=part.origin().add(part.direction().scale(Math.min(part.length(),age*18)));
            if (left>0 && CombatVisibility.region(Minecraft.getInstance(),head))
                RosterVfx.field(hero,skill,actor,new CombatFootprint("round",head,part.direction(),2,2,360,0),age,left,true,true);
        }
        if (event.equals("v20_sky_strike"))
            RosterVfx.lightning(at,age,remaining);
        if (event.equals("v19_grit")) {
            float width=(float)data.y*.24f;
            RosterVfx.field(hero,skill,actor,new CombatFootprint("line",at.add(0,.14,0),
                    part.direction(),width,part.length()*2,0,0),age,remaining,persistent,false);
        }
    }

    /** Natural expiry already dissolves in the field renderer. On interruption only, snapshot
     * the last visible sample and keep its original age so expanding fronts never replay. */
    public static void signatureEnd(String kind, int actor, Vec3 at) {
        if (LIVE.isEmpty()) return;
        String event = id(kind);
        long now = GpuSkillFx.visualTimeNanos();
        for (var it = LIVE.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            Key key = entry.getKey();
            if (key.actor != actor || !key.kind.equals(event)) continue;
            Sample sample = entry.getValue();
            String mode = sample.route.mode();
            if (!attached(event, mode) && at != null && key.anchor.distanceToSqr(at) > .01) continue;
            it.remove();
            Sample tail = sample.interrupted(now);
            if (tail == null) continue;
            TAILS.put(key, tail);
            if (TAILS.size() > MAX_TAILS) TAILS.pollFirstEntry();
        }
    }

    public static void frame() {
        if (LIVE.isEmpty() && TAILS.isEmpty()) return;
        long now = GpuSkillFx.visualTimeNanos();
        LIVE.values().removeIf(sample -> sample.elapsed(now) >= Math.min(.25, sample.remaining));
        for (var it = TAILS.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            Sample sample = entry.getValue();
            double elapsed = sample.elapsed(now);
            Key key = entry.getKey();
            String mode = sample.route.mode();
            if (elapsed >= sample.remaining || !CombatVisibility.region(Minecraft.getInstance(), sample.at)
                    || (attached(key.kind, mode) || key.kind.equals("v23_drowned_waterway")) && !visibleOwner(key.actor)
                    || mode.equals("line") && !CombatVisibility.region(Minecraft.getInstance(), sample.at.add(sample.data))) {
                it.remove();
                continue;
            }
            draw(key.kind, key.actor, sample.route, sample.at, sample.data, sample.age + elapsed,
                    sample.remaining - elapsed, true, true);
        }
    }

    public static void clear() {
        LIVE.clear();
        TAILS.clear();
    }

    public static void endActor(int actor) {
        LIVE.keySet().removeIf(key -> key.actor == actor);
        TAILS.keySet().removeIf(key -> key.actor == actor);
    }
}
