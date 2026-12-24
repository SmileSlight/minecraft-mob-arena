package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SlimeCue;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;

/** One-shot gestures from confirmed contacts, visible effects and the owner's resource panel.
 * No extra packets or client-side stacks. The basic release and manual cast always have priority. */
final class MotionPassives {
    private static final double OFF = Double.NEGATIVE_INFINITY;
    private MotionLibrary.Rig bound;
    private MotionLibrary.Clip clip;
    private String contact, signal;
    private double contactAt = OFF, signalAt = OFF, basicAt = OFF, started = OFF, visible = OFF;
    private double checkedFeedback = OFF, brokenUntil = OFF, moveBlend, lastPoseAt = OFF;
    private long lastFeedback;
    private ClientStats.Snapshot previous;
    private double resource = -1;

    static MotionLibrary.Clip clip(MotionLibrary.Rig rig) {
        for (var c : rig.clips().values()) {
            String id = c.id();
            if (id.equals("passive") || id.startsWith("passive_")
                    || id.equals("nugget") || id.equals("breach") || id.equals("feud")) return c;
        }
        return null;
    }

    void cue(Wire.Cue cue, String skill, double nowMs) {
        int phase = cue.phase();
        if (phase == Wire.CUE_BASIC || phase == Wire.CUE_WINDUP || phase == Wire.CUE_CANCEL && cue.serial() == 0) {
            // Never resume an old flourish after a new attack or a full animation reset.
            started = visible = basicAt = signalAt = contactAt = OFF;
            return;
        }
        if (phase == Wire.CUE_FIELD_START && "cage".equals(skill)) {
            signal("cage", nowMs);
            return;
        }
        if (phase != Wire.CUE_IMPACT) return;
        if (skill == null || skill.isEmpty()) {
            basicAt = nowMs;
            return;
        }
        if ("molt".equals(skill) && (cue.flags() & SlimeCue.FRIENDLY_CONTACT) == 0) return;
        if ((cue.flags() & Wire.CUE_EMPOWERED) != 0) {
            if (skill.equals("gnaw")) signal("hide", nowMs);
            if (skill.equals("brand")) signal("armor", nowMs);
        }
        contact = skill;
        contactAt = nowMs;
    }

    void fx(Wire.Fx fx, double nowMs) {
        if (fx.duration() <= 0) return;
        switch (fx.kind()) {
            case "status:break_passive" -> {
                brokenUntil = nowMs + EngineClock.ticksToMs(fx.duration());
                started = visible = basicAt = signalAt = contactAt = OFF;
            }
            case "status_end:break_passive" -> brokenUntil = OFF;
            case "status:magma_split_stasis_v19", "visual:v19_revive" -> signal("hearth", nowMs);
            case "status:damage_boost" -> signal("nightfall", nowMs);
            case "visual:v20_frost_pop" -> signal("frost_blight", nowMs);
            case "visual:v20_mirror_hop" -> signal("martial_poise", nowMs);
            case "visual:v20_effigy" -> signal("harmless_effigy", nowMs);
            case "visual:v20_thunder_chain" -> signal("relentless_storm", nowMs);
            case "visual:v19_dragon_crystal" -> {
                // Crystals also send periodic lease refreshes with their remaining lifetime.
                if (fx.duration() == EngineClock.legacyTicksToEngine(130))
                    signal("crystal", nowMs);
            }
            case "visual:v23_guardian_brand_pop" -> signal("quill", nowMs);
            case "visual:v23_ghast_echo" -> signal("return_to_sender", nowMs);
            case "visual:v23_creaking_reform", "visual:v23_villager_bailout_revive", "visual:v23_zoglin_undying" ->
                    signal("passive", nowMs);
            case "visual:v23_jockey_remount" -> signal("notch", nowMs);
            default -> { }
        }
    }

    private void signal(String id, double nowMs) {
        signal = id;
        signalAt = nowMs;
    }

    MotionActions.Selection select(int actor, MotionLibrary.Rig rig, String style, double nowMs,
                                   PlayerActions.ActionView action, PlayerActions.BasicView basic) {
        if (bound != rig) {
            bound = rig;
            clip = clip(rig);
            started = visible = OFF;
            previous = null;
            resource = -1;
        }
        if (clip == null) return null;
        if (nowMs < brokenUntil) {
            basicAt = signalAt = contactAt = OFF;
            return null;
        }
        String id = clip.skillId();
        double event = id.equals(signal) ? signalAt : OFF;
        if (id.equals(contact) && !style.equals("magma_cube") && !style.equals("ender_dragon"))
            event = Math.max(event, contactAt);
        // These two attack passives have no internal cooldown or health/stack condition.
        if (style.equals("piglin") || style.equals("enderman")) event = Math.max(event, basicAt);
        if (actor >= 0 && nowMs - checkedFeedback >= 50) {
            checkedFeedback = nowMs;
            if (ownerThreshold(actor, style) || confirmed(actor, style, id)) event = nowMs;
        }
        double duration = (clip.frames() - 1) * 1000. / clip.fps();
        if (event > started && nowMs - event < duration - 100 && event - started >= duration * .85) {
            started = event;
            visible = OFF;
        }
        double age = nowMs - started;
        if (age < 0 || age >= duration || action != null || basic != null) return null;
        if (visible == OFF) visible = nowMs;
        double blend = Math.clamp(Math.min((nowMs - visible) / 85, (duration - age) / 155), 0., 1.);
        // Leave the gait visible during a proc. Ease in/out rather than snapping the feet on the
        // frame a player starts moving. These clips share the whole skeleton with locomotion.
        if (actor >= 0 && nowMs != lastPoseAt) {
            var level = Minecraft.getInstance().level;
            var owner = level == null ? null : level.getEntity(actor);
            boolean moving = owner != null && Math.hypot(owner.getX() - owner.xo, owner.getZ() - owner.zo) > .001;
            moveBlend += ((moving ? 1 : 0) - moveBlend) * Math.clamp((nowMs - lastPoseAt) / 110, 0., 1.);
            lastPoseAt = nowMs;
        }
        float weight = (float)(blend * blend * (3 - 2 * blend) * (1 - .6 * moveBlend));
        return new MotionActions.Selection(clip, (float)(age / duration), weight);
    }

    /** These passives are settled as a heal, resource gain, shield or control instead of direct damage. */
    private boolean confirmed(int actor, String style, String id) {
        switch (style) {
            case "zombie", "piglin_brute", "bee", "elder_guardian", "zombified_piglin",
                    "cave_spider", "wither_skeleton", "wither", "skeleton_horse_rider" -> { }
            default -> { return false; }
        }
        var events = ClientHitFeedback.visuals();
        long seen = lastFeedback;
        for (int i = events.size() - 1; i >= 0; i--) {
            var e = events.get(i).event();
            if (e.id() <= seen) break;
            lastFeedback = Math.max(lastFeedback, e.id());
            if (style.equals("zombified_piglin") && e.target() == actor && e.kind().equals("hit") && local(actor)
                    && freshMark(e.actor(), "zombified_piglin_grudge", 100, true)) return true;
            if (e.actor() != actor || !style.equals(e.hero())) continue;
            if (id.equals(e.skill()) && e.amount() > 0) return true;
            if (style.equals("wither") && e.kind().equals("hit") && e.detail().equals("periodic")
                    && ClientStatusCounts.count(e.target(), "wither") > 0) return true;
            if (e.kind().equals("hit") && !e.detail().equals("periodic")) {
                // Momentum stays at 100 after this strike. The actual armor fracture is the receipt.
                if (style.equals("skeleton_horse_rider")
                        && freshMark(e.target(), "skeleton_horse_rider_fracture", 60, false)) return true;
                if (style.equals("wither_skeleton") && e.basic()
                        && freshMark(e.target(), "wither", 60, false)) return true;
            }
        }
        return false;
    }

    private static boolean freshMark(int target, String key, int duration, boolean privateMark) {
        if (target < 0) return false;
        double ticks = privateMark ? ClientStatusCounts.privateRemainingTicks(target, key)
                : ClientStatusCounts.remainingTicks(target, key);
        return ticks >= EngineClock.legacyTicksToEngine(duration - 5);
    }

    private static boolean local(int actor) {
        var player = Minecraft.getInstance().player;
        return player != null && actor == player.getId();
    }

    /** Only the local player receives these counters. Never infer another player's hidden stacks. */
    private boolean ownerThreshold(int actor, String style) {
        String key = switch (style) {
            case "bogged" -> "bogged_venom_v20";
            case "cave_spider" -> "poison";
            case "warden" -> "sculk_echo";
            case "iron_golem" -> "golem_damage_stage";
            default -> null;
        };
        if (key == null || !local(actor)) return false;
        var stats = ClientStats.current();
        if (stats == null || previous == stats || !style.equals(stats.hero())) return false;
        previous = stats;
        double old = resource;
        resource = 0;
        for (var row : stats.heroResources()) {
            if (row.id().equals(key) && row.enabled())
                resource = Math.max(resource, style.equals("iron_golem") ? row.value() : row.ready() ? 1 : 0);
        }
        return old >= 0 && resource > old;
    }
}
