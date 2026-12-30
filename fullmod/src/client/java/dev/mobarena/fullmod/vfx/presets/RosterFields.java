package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.num;
import static dev.mobarena.fullmod.data.DataJson.str;

/** A region is the server's geometry, not proof that its windup, landing or channel succeeded.
 * Only a verified contact lights a stationary field. Flights use the current sample, never a
 * delayed replica of their launch, and a hit spark is always the separate damage event. */
public final class RosterFields {
    private static final double PULSE = .42, COLLAPSE = .32;
    private static final int LIMIT = 384;
    private static final LinkedHashMap<Key, Field> FIELDS = new LinkedHashMap<>();
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    private record Key(int actor, int serial, boolean terminal) {}
    private RosterFields() {}

    // Seconds on the pausable match clock. Package-visible to test packet order without a renderer.
    static final class Lease {
        double born = Double.NaN, until;
        boolean persistent, stopped;
        boolean started() { return Double.isFinite(born); }
        void confirm(double now, double age, double duration, boolean flight) {
            if (started() || stopped) return;
            born = now - Math.max(0, age);
            persistent = !flight && duration > PULSE;
            until = born + (flight ? duration : Math.max(PULSE, duration));
        }
        void stop(double now, boolean flight) {
            if (stopped) return;
            stopped = true;
            // Do not start a collapse twice if the scheduled end is already fading.
            if (!started() || flight) until = now;
            else if (persistent) until = Math.min(until, now + COLLAPSE);
        }
    }

    private static final class Field {
        final String hero, skill;
        final Lease life = new Lease();
        final JsonObject definition;
        JsonObject area;
        final boolean flight, travel, passive;
        final String anchor;
        Vec3 origin, direction, blastAt;
        double flown;
        int target = -1;
        long announced = Long.MIN_VALUE;
        boolean sampled;
        double travelled;

        Field(String hero, String skill, JsonObject definition, boolean terminal) {
            this.hero = hero;
            this.skill = skill;
            this.definition = definition;
            area = ClientRoster.object(definition, "area");
            JsonObject motion = ClientRoster.object(definition, "travel");
            travel = !terminal && str(motion, "impact", "").equals("line");
            if (terminal) area = finishArea(area, motion);
            anchor = str(area, "anchor", "fixed");
            flight = anchor.equals("projectile") || anchor.equals("path");
            passive = num(definition, "slot", 0) == 0;
        }
    }

    static JsonObject finishArea(JsonObject area, JsonObject motion) {
        JsonObject end = new JsonObject();
        boolean fan = str(area, "shape", "").equals("line_fan") || str(motion, "finishShape", "").equals("cone");
        double radius = num(motion, "finishRadius", 0);
        end.addProperty("shape", fan ? "cone" : "sphere");
        end.addProperty("radius", radius);
        if (fan) {
            end.addProperty("length", num(motion, "finishLength", radius));
            end.addProperty("angle", num(motion, "finishAngle", num(area, "endAngle", 140)));
            end.addProperty("endSweepRadius", num(area, "endSweepRadius", 0));
        }
        return end;
    }

    /** Powder's clipped line and terminal disk are one release. Replays recover the
     * endpoint from the same wire segment if the original terminal cue is unavailable. */
    static CombatFootprint powderEnd(JsonObject definition, Vec3 start, Vec3 dir, Vec3 at) {
        var area = ClientRoster.object(definition, "area");
        float radius = (float)num(ClientRoster.object(definition, "powderTrail"), "blastRadius", 2);
        Vec3 center = at != null ? at : start.add(dir.scale(num(area, "length", 0)));
        return new CombatFootprint("round", center.add(0, -num(area, "originHeight", 0), 0),
                dir, radius, radius, 360, 0);
    }

    private static Field add(Key key, String hero, String skill, JsonObject definition) {
        Field field = new Field(hero, skill, definition, key.terminal);
        if (FIELDS.size() >= LIMIT) FIELDS.pollFirstEntry();
        FIELDS.put(key, field);
        return field;
    }

    public static void clear() { FIELDS.clear(); }
    public static void endActor(int actor) { FIELDS.keySet().removeIf(k -> k.actor == actor); }
    public static boolean active(int actor) {
        for (var entry : FIELDS.entrySet()) {
            Field f = entry.getValue();
            if (entry.getKey().actor == actor && !f.passive && !f.life.stopped) return true;
        }
        return false;
    }

    /**
     * Skills whose JSON {@code area} is an instant aiming/trigger placeholder (delay=0, duration<=1)
     * while a dedicated delayed {@code visual:*} projectile, leap, or wall signature owns the real arrival VFX.
     * Prevents premature target-point explosions before lobbed projectiles or leaps actually land.
     */
    private static boolean signatureOwnedPlaceholder(String hero, String skill) {
        return switch (hero + "/" + skill) {
            case "breeze/q", "breeze/w", "breeze/r",
                 "witch/q", "witch/w",
                 "blaze/updraft", "blaze/furnace",
                 "bogged/bog_ambush",
                 "cave_spider/burrow", "cave_spider/sac",
                 "spider_jockey/shaft", "spider_jockey/shove", "spider_jockey/draw", "spider_jockey/palisade",
                 "ender_dragon/breath",
                 "evoker/q",
                 "ghast/tear", "ghast/salvo",
                 "illusioner/magic_box_call",
                 "iron_golem/watch",
                 "charged_creeper/stormbringer_leap",
                 "creeper/creeper_crowstorm",
                 "phantom/bank",
                 "shulker/q",
                 "vex/e",
                 "zoglin/q" -> true;
            default -> false;
        };
    }

    /** Return true solely for messages owned by this renderer. CAST and CANCEL retain their
     * animation and sound routes. A cancelled recovery is not a cancelled deployed spell. */
    public static boolean cue(Wire.Cue cue) {
        boolean contact = cue.phase() == Wire.CUE_IMPACT && (cue.flags() & Wire.CUE_FIELD_CONTACT) != 0;
        if (!contact && cue.phase() != Wire.CUE_FIELD_START && cue.phase() != Wire.CUE_FIELD_END
                && cue.phase() != Wire.CUE_CANCEL && cue.phase() != Wire.CUE_CAST) return false;
        var level = Minecraft.getInstance().level;
        if (level == null || cue.skill() < 0) return false;
        var catalog = ArenaCatalog.clientSnapshot();
        String hero = CueIds.hero(catalog, cue.hero());
        if (hero.equals("wither_skeleton") || !RosterVfx.enabled(hero)) return false;
        String skill = CueIds.skill(catalog, hero, cue.skill());
        if (skill.isEmpty() || signatureOwnedPlaceholder(hero, skill)) return false;
        boolean terminal = contact && (cue.flags() & Wire.CUE_TERMINAL) != 0;
        Key key = new Key(cue.actor(), cue.serial(), terminal);
        Field f = FIELDS.get(key);
        double rate = EngineClock.LEGACY_TPS * EngineClock.scale(level);
        double now = MatchClient.gameTime(level.getGameTime()) / rate;
        if (cue.phase() == Wire.CUE_CANCEL) {
            if (f != null && !f.life.started()) FIELDS.remove(key);
            return false;
        }
        if (cue.phase() == Wire.CUE_FIELD_END) {
            if (f != null) {
                if (f.travel && f.origin != null) {
                    Vec3 end = new Vec3(cue.x(), cue.y(), cue.z());
                    f.travelled = Math.clamp(end.subtract(f.origin).dot(f.direction.multiply(1, 0, 1).normalize()),
                            0, num(f.area, "length", 0));
                }
                f.life.stop(now, f.flight);
            }
            return true;
        }
        // PillagerRuntime publishes Wire.Region independently of ArenaSkills. A terminal powder
        // release belongs to the clipped fuse, never to its already-removed flight region.
        boolean special = cue.phase() == Wire.CUE_CAST && hero.equals("pillager")
                && (skill.equals("smokescreen") || skill.equals("powder_bolt") && (cue.flags() & Wire.CUE_TERMINAL) != 0);
        if (cue.phase() == Wire.CUE_CAST && !special) return false;
        var release = ClientRegions.release(key.actor, key.serial);
        if (f == null) {
            JsonObject definition = release != null ? release.definition() : ClientRoster.skill(hero, skill);
            if (!definition.has("area")) return !special;
            f = add(key, hero, skill, definition);
        }
        if (special && skill.equals("powder_bolt")) f.blastAt = new Vec3(cue.x(), cue.y(), cue.z());
        if (f.life.stopped || f.life.started()) return !special;
        if (cue.phase() == Wire.CUE_FIELD_START) {
            f.announced = cue.serverTick();
            f.life.until = now + cue.duration() / rate;
            return true;
        }
        if (f.flight) return !special;
        // A clipped or charged segment may have replaced the original warning geometry.
        if (release != null && !terminal) f.area = ClientRoster.object(release.definition(), "area");
        f.origin = new Vec3(cue.x(), cue.y(), cue.z());
        f.direction = new Vec3(cue.dx(), cue.dy(), cue.dz()).normalize();
        if (f.direction.lengthSqr() < 1e-6) f.direction = SOUTH;
        double duration = cue.duration() / rate;
        if (special) {
            if (release == null) { FIELDS.remove(key); return false; }
            f.origin = release.center();
            f.direction = release.direction();
            duration = (num(f.area, "duration", 1) - num(f.area, "delay", 0)) / EngineClock.LEGACY_TPS;
        }
        // Replays announce at the current tick, followed by the original contact timestamp.
        double elapsed = f.announced > cue.serverTick() ? (f.announced - cue.serverTick()) / rate : 0;
        f.life.confirm(now, elapsed, duration, false);
        return !special;
    }

    /** Consume the single shared sample list before the legacy renderer filters authored heroes. */
    public static void frame(List<ClientRegions.Sample> samples, double frameTick, Vec3 eye) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { clear(); return; }
        double rate = EngineClock.LEGACY_TPS * EngineClock.scale(client.level);
        double now = frameTick / rate;
        for (Field f : FIELDS.values()) f.sampled = false;
        for (ClientRegions.Sample sample : samples) {
            if (sample.hero().equals("wither_skeleton") || !RosterVfx.enabled(sample.hero())
                    || signatureOwnedPlaceholder(sample.hero(), sample.skill())) continue;
            Key key = new Key(sample.actor(), sample.serial(), false);
            Field f = FIELDS.get(key);
            if (f == null) f = add(key, sample.hero(), sample.skill(), sample.definition());
            if (f.life.stopped) continue;
            f.sampled = true;
            f.target = sample.target();
            f.area = sample.area();
            double delay = num(f.area, "delay", 0);
            double age = sample.age() - delay;
            // The wire sample rounds up the remaining legacy ticks. Undo the fractional part
            // so the final dissolution is smooth at both 20 and 60+ rendered frames/second.
            double left = (sample.remaining() - (sample.age() - Math.floor(sample.age()))) / EngineClock.LEGACY_TPS;
            if (!f.life.started()) {
                f.life.until = now + left;
                // Flights and Pillager's bespoke runtime are already authoritative region leases.
                // Never infer a normal field's contact merely from passing its advertised delay.
                if (age < 0 || !f.flight && !f.hero.equals("pillager")) continue;
                f.life.confirm(now, age / EngineClock.LEGACY_TPS, age / EngineClock.LEGACY_TPS + left, f.flight);
                f.origin = sample.center();
                f.direction = sample.direction();
            }
            if (f.life.persistent || f.flight) f.life.until = now + left;
            if (f.flight && f.origin != null) {
                // A bounce must not stretch a trail back through the wall. Keep the length
                // to the new leg's travelled distance, also when a returning projectile flips.
                if (f.direction.dot(sample.direction()) < 0) f.flown = 0;
                else f.flown += sample.center().distanceTo(f.origin);
            }
            if (f.flight || f.area.has("advance") || f.anchor.equals("follow") || f.anchor.equals("lock")
                    || ClientRoster.flag(f.area, "trackOriginToEnd")) {
                f.origin = sample.center();
                f.direction = sample.direction();
            }
        }
        var it = FIELDS.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Key key = entry.getKey();
            Field f = entry.getValue();
            if (!f.sampled && !key.terminal) f.life.stop(now, f.flight);
            double remaining = f.life.until - now;
            if (remaining <= 0) { it.remove(); continue; }
            if (!f.life.started() || f.origin == null || f.origin.distanceToSqr(eye) > 96 * 96
                    || !CombatVisibility.region(client, f.origin)) continue;
            if ((f.anchor.equals("follow") || f.travel || ClientRoster.flag(f.area, "trackOriginToEnd"))
                    && !visible(client, key.actor)) continue;
            if (f.anchor.equals("lock") && f.target >= 0 && !visible(client, f.target)) continue;
            double age = Math.max(0, now - f.life.born);
            if (f.travel) {
                // Damage sweeps only the distance actually crossed. The terminal arc has its
                // own contact and can never appear at the untravelled far end on cancellation.
                var actor = client.level.getEntity(key.actor);
                if (actor == null) continue;
                float partial = (float)Math.clamp(frameTick - MatchClient.gameTime(client.level.getGameTime()), 0, 1);
                Vec3 forward = f.direction.multiply(1, 0, 1).normalize();
                double distance = actor.getPosition(partial).subtract(f.origin).dot(forward);
                if (!f.life.stopped) f.travelled = Math.max(f.travelled, Math.min(num(f.area, "length", 0), distance));
                float launch = (float)num(f.area, "startSweepRadius", 0);
                if (launch > 0 && age < PULSE)
                    RosterVfx.field(f.hero, f.skill, key.actor,
                            new CombatFootprint("round", f.origin, forward, launch, launch, 360, 0),
                            age, PULSE - age, false, false);
                if (f.travelled <= 0) continue;
                float width = (float)num(f.area, "radius", num(f.area, "width", 1.8) * .5);
                submit(f, key, new CombatFootprint("line", f.origin, forward, width, (float)f.travelled, 360, 0), age, remaining);
            } else if (f.flight) {
                float radius = (float)num(f.area, "radius", .5);
                RosterVfx.bolt(f.hero, f.skill, key.actor, f.origin, f.direction, (float)f.flown, (float)age, radius);
            } else {
                if (f.hero.equals("pillager") && f.skill.equals("powder_bolt") && f.definition.has("powderTrail")) {
                    CombatFootprint blast = powderEnd(f.definition, f.origin, f.direction, f.blastAt);
                    if (CombatVisibility.region(client, blast.origin()))
                        RosterVfx.field(f.hero, "powder_bolt_blast", key.actor, blast, age, remaining, false, false);
                }
                for (CombatFootprint surface : CombatFootprint.resolve(f.area, f.origin, f.direction)) {
                    if (CombatVisibility.region(client, surface.origin())) submit(f, key, surface, age, remaining);
                }
            }
        }
    }

    private static boolean visible(Minecraft client, int id) {
        return client.level.getEntity(id) instanceof LivingEntity living && CombatVisibility.entity(client, living);
    }

    private static void submit(Field f, Key key, CombatFootprint footprint, double age, double remaining) {
        RosterVfx.field(f.hero, f.skill, key.actor, footprint, age, remaining, f.life.persistent,
                f.flight || f.area.has("advance"));
    }
}
