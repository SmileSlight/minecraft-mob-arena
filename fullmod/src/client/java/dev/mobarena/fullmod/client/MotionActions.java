package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;

/** Per-actor action layer for the reviewed rigs. PlayerActions owns the timeline:
 * the local pose cannot fire, spend ammunition or start an attack on its own. */
final class MotionActions {
    record Selection(MotionLibrary.Clip clip, float time, float weight) {}
    private static final String[] PRIMARY = {"q","w","e","r"};
    private static final String[] MOVING = {"step_attack","walk_attack","step_shot","advance","step_cut",
            "stride","move_attack","stop_hit","step_hit","attack_move"};
    private static final String[] ALTERNATE = {"attack2","attack_alt","alt","attack_left","backhand","sweep","side_attack"};
    private static final String[] CRITICAL = {"crit","critical","crit_rend","crit_plasma"};
    // Frame numbers from the motion_lab release markers, at the exported 40 fps.
    private static final Map<String,int[]> BEATS = Map.of(
            "rapid",new int[]{13,30,47}, "flurry",new int[]{11,25,39},
            "r_loop",new int[]{11,40}, "duet",new int[]{9,35});
    private static final Map<Integer, MotionActions> ACTORS = new HashMap<>();
    private static final double OFF = Double.NEGATIVE_INFINITY;
    private static final int NONE = Integer.MIN_VALUE;

    private final String hero;
    private final MotionPassives passives = new MotionPassives();
    private final MotionVariantsOne first = new MotionVariantsOne();
    private final MotionPillager gun;
    private final MotionVariantsOne.Sequence series = new MotionVariantsOne.Sequence();
    private String attackId, windupSkill, override, ongoing;
    private int basicSerial = NONE, attackSerial = NONE, windup = NONE, deployed = NONE;
    private int critical = NONE, castSerial = NONE, channel = NONE, returned = NONE;
    private int beat;
    private double lastAttack = OFF;
    private boolean alternate, solo;
    private double overrideStart = OFF, overrideEnd = OFF, guardEnd = OFF, channelEnd = OFF;
    private double warrantSpinEnd = OFF;
    private int warrantSerial = NONE;
    private double poolEnd = OFF, poolX, poolZ, rescueAt = OFF, parasiteEnd = OFF, ongoingStart = OFF;
    // Smooth 220ms fade-out tail whenever a sustained/held clip (e.g. Drowned W swim, Piglin haste/coin) ends
    private MotionLibrary.Clip tailClip;
    private float tailTime, tailStartWeight;
    private double tailStart = OFF;

    private MotionActions(String hero) {
        this.hero = hero;
        gun = hero.equals("pillager") ? new MotionPillager() : null;
    }

    private static String identity(String style) {
        return style.equals("ender_dragon_grounded") ? "ender_dragon" : style;
    }

    private static MotionActions actor(int id, String style) {
        String hero = identity(style);
        MotionActions old = ACTORS.get(id);
        if (old != null && old.hero.equals(hero)) return old;
        if (old == null && ACTORS.size() >= 1024) ACTORS.remove(ACTORS.keySet().iterator().next());
        var state = new MotionActions(hero);
        ACTORS.put(id,state);
        return state;
    }

    static void clear() { ACTORS.clear(); }
    static void clear(int actor) { ACTORS.remove(actor); }

    static void cue(Wire.Cue cue) {
        var snapshot = ArenaCatalog.clientSnapshot();
        String hero = CueIds.hero(snapshot, cue.hero());
        if (hero == null || hero.isEmpty()) return;
        String skill = cue.skill() < 0 ? "" : CueIds.skill(snapshot, hero, cue.skill());
        if (skill == null) return;
        actor(cue.actor(),hero).onCue(cue, skill, ActorAnimatorStore.nowMs(cue.actor()));
    }

    private void onCue(Wire.Cue cue, String skill, double now) {
        first.cue(cue,skill,now);
        passives.cue(cue,skill,now);
        if (gun != null) gun.cue(cue,skill,now);
        int id = cue.serial();
        switch (cue.phase()) {
            case Wire.CUE_BASIC -> {
                overrideEnd = OFF;
                if (basicSerial != id) {
                    alternate = basicSerial != NONE && !alternate;
                    basicSerial = id;
                    critical = (cue.flags() & Wire.CUE_CRITICAL) != 0 ? id : NONE;
                }
            }
            case Wire.CUE_IMPACT -> {
                if (skill.isEmpty() && (cue.flags() & Wire.CUE_CRITICAL) != 0) {
                    var view = PlayerActions.basicView(cue.actor());
                    if (view != null && view.released() && view.serial() == basicSerial
                            && view.recoveryProgress() < .5F) critical = basicSerial;
                }
            }
            case Wire.CUE_WINDUP -> {
                if (id == castSerial && skill.equals(windupSkill)) return;
                windup = id;
                windupSkill = skill;
                overrideEnd = OFF;
            }
            case Wire.CUE_FIELD_START -> {
                deployed = id;
                if (hero.equals("zombified_piglin") && skill.equals("warrant")) {
                    warrantSerial = id;
                    warrantSpinEnd = now + EngineClock.ticksToMs(cue.duration());
                }
            }
            case Wire.CUE_FIELD_END -> {
                if (id == channel) channelEnd = OFF;
                if (id == warrantSerial) warrantSpinEnd = OFF;
            }
            case Wire.CUE_CANCEL -> {
                if (id == channel || id == 0) channelEnd = OFF;
                if (id == warrantSerial || id == 0) warrantSpinEnd = OFF;
                if (!skill.isEmpty() && id != 0 && (id == windup || id == castSerial) && gun == null) {
                    var rig = MotionLibrary.get(hero);
                    var clip = rig == null ? null : skillClip(rig,skill);
                    if (clip != null) play(cancel(rig,hero,clip.id()), now, 410);
                }
                if (id == windup || id == 0) windup = NONE;
            }
            case Wire.CUE_CAST -> {
                if (skill.isEmpty() || (cue.flags() & Wire.CUE_TERMINAL) != 0) return;
                if (skill.equals("skeleton_counter_v9") || skill.equals("parry_counter")) {
                    guardEnd = OFF;
                    play("counter",now,540);
                    return;
                }
                if (castSerial == id) return;
                castSerial = id;
                if (id == windup) overrideEnd = OFF;
                if (hero.equals("skeleton") && skill.equals("shove")) guardEnd = now + 900;
                if (hero.equals("zombified_piglin") && skill.equals("warrant")) {
                    warrantSerial = id;
                    warrantSpinEnd = Math.max(warrantSpinEnd, now + 4000.0);
                }
                if (hero.equals("guardian") && skill.equals("thread")
                        || hero.equals("ghast") && skill.equals("salvo")
                        || hero.equals("ender_dragon") && skill.equals("cloud")) {
                    channel = id;
                    var definition = ClientRoster.skill(hero,skill);
                    var section = ClientRoster.object(definition,hero.equals("ender_dragon") ? "area":"channel");
                    channelEnd = now + 50 * ClientRoster.number(section,hero.equals("ender_dragon") ? "duration":"durationTicks",0);
                }
                if (hero.equals("camel_husk") && skill.equals("w")) solo = now - rescueAt > 160;
                if (hero.equals("killer_rabbit") && skill.equals("roll")) series.accept(id,now,1500,3);
                if (recast(hero,skill)) {
                    var data = ClientRoster.object(ClientRoster.skill(hero,skill),"recast");
                    double window = 50 * ClientRoster.number(data,"windowTicks",0);
                    series.accept(id,now,window,(int)ClientRoster.number(data,"count",2));
                    if (hero.equals("endermite")) parasiteEnd = series.count(id) == 1 ? now + window : OFF;
                }
            }
            default -> { }
        }
    }

    private static boolean recast(String hero, String skill) {
        return switch (hero) {
            case "spider" -> skill.equals("molt");
            case "cave_spider" -> skill.equals("pinch");
            case "zoglin" -> skill.equals("w") || skill.equals("e");
            case "endermite" -> skill.equals("w");
            case "camel_husk" -> skill.equals("r");
            default -> false;
        };
    }

    static void returning(Wire.Region message) {
        if ((message.flags() & Wire.REGION_RETURNING) == 0) return;
        var state = ACTORS.get(message.actor());
        if (state == null || state.returned == message.serial()) return;
        if (state.hero.equals("breeze")) {
            state.first.returning(message, ActorAnimatorStore.nowMs(message.actor()));
            return;
        }
        if (!state.hero.equals("spider_jockey")) return;
        String skill = CueIds.skill(ArenaCatalog.clientSnapshot(),state.hero,message.skill());
        if (!"shaft".equals(skill)) return;
        state.returned = message.serial();
        if (state.castSerial == message.serial() && PlayerActions.basicView(message.actor()) == null)
            state.play("q_return", ActorAnimatorStore.nowMs(message.actor()), 530);
    }

    static void fx(Wire.Fx fx) {
        int id = fx.owner();
        if (fx.kind().equals("clear")) { clear(id); return; }
        String hero = HeroAppearance.all().get(id);
        if (hero == null || hero.isEmpty()) return;
        var state = actor(id,hero);
        double now = ActorAnimatorStore.nowMs(id);
        state.passives.fx(fx,now);
        state.first.fx(fx,now);
        switch (fx.kind()) {
            case "shield_style:damage_block:skeleton" -> state.guardEnd = now + EngineClock.ticksToMs(fx.duration());
            case "shield_style_end:damage_block:skeleton","shield_end:damage_block" -> state.guardEnd = OFF;
            case "visual:v19_dragon_pool" -> {
                if (fx.dy() > 0 && fx.duration() > 0) {
                    state.poolX = fx.x();
                    state.poolZ = fx.z();
                    state.poolEnd = now + EngineClock.ticksToMs(fx.duration());
                } else if (fx.duration() == 0 && state.poolX == fx.x() && state.poolZ == fx.z()) {
                    state.poolEnd = OFF;
                }
            }
            case "shield_style:universal:camel_husk" -> {
                // The rescue hit is sent to the passenger. The rider gets a distinct
                // shield lease of 44 + 20 legacy ticks for a rescue and 44 + 30 solo.
                if (hero.equals("camel_husk") && Math.abs(EngineClock.ticksToMs(fx.duration()) - 3200) < 40) {
                    state.rescueAt = now;
                    state.solo = false;
                }
            }
            case "visual:v23_ghast_ritual_stance", "visual:v23_wither_eclipse",
                 "visual:v23_guardian_laser", "visual:v23_guardian_fusion" -> {
                state.channelEnd = fx.duration() > 0 ? now + EngineClock.ticksToMs(fx.duration()) : OFF;
            }
            case "visual:v23_wither_eclipse_nova" -> state.channelEnd = OFF;
            case "visual:v23_wither_riposte" -> {
                if (hero.equals("wither_skeleton")) {
                    state.guardEnd = OFF;
                    state.play("counter", now, 520);
                }
            }
            case "visual:v23_silverfish_burrow" -> {
                if (hero.equals("silverfish")) state.play("passive_hide", now, 420);
            }
            case "visual:v23_silverfish_unburrow" -> {
                if (hero.equals("silverfish")) state.play("q", now, 460);
            }
            default -> { }
        }
    }

    static void adjustPillager(int actor,MotionLibrary.Rig rig,Map<String,ModelPart> parts,double nowMs) {
        var state = ACTORS.get(actor);
        if (state != null && state.gun != null) state.gun.adjust(actor,rig,parts,nowMs);
    }

    static Selection select(int actor,MotionLibrary.Rig rig,String style,double nowMs) {
        var action = PlayerActions.actionView(actor);
        var basic = PlayerActions.basicView(actor);
        var state = actor(actor,style);
        if (action != null && !state.hero.equals(identity(action.hero()))) action = null;
        if (basic != null && !state.hero.equals(identity(basic.hero()))) basic = null;
        var passive = state.passives.select(actor,rig,style,nowMs,action,basic);
        if (state.gun != null) {
            var shot = state.gun.select(actor,rig,nowMs,action,basic);
            if (shot != null || action != null && action.skill().equals("curtain_salvo")) return shot;
        }
        if (state.overrideEnd > nowMs && state.override != null) {
            var clip = rig.clips().get(state.override);
            if (clip != null) {
                state.tailClip = null;
                float t = unit((nowMs-state.overrideStart)/(state.overrideEnd-state.overrideStart));
                return new Selection(clip, t, smooth(t*10)*smooth((1-t)*5));
            }
        }
        if (basic != null) { state.tailClip = null; return state.attack(actor,rig,style,nowMs,basic); }
        if (style.equals("zombified_piglin") && zombifiedSpinActive(actor, nowMs)
                && (action == null || action.skill().isEmpty() || action.skill().equals("warrant"))) {
            var spinClip = rig.clips().get("spin");
            if (spinClip != null) {
                state.tailClip = null;
                return state.sustain(spinClip, nowMs, 1);
            }
        }
        if (action != null && !action.skill().isEmpty()) {
            var clip = skillClip(rig,action.skill());
            if (clip != null) { state.tailClip = null; return state.skill(actor,rig,style,nowMs,action,clip); }
        }
        String hold = state.held(actor,style,nowMs);
        if (hold == null && passive != null) { state.tailClip = null; return passive; }
        if (hold == null) hold = state.first.sustained(actor,style,nowMs);
        var clip = hold == null ? null : rig.clips().get(hold);
        if (clip == null) {
            state.ongoing = null;
            if (state.tailClip != null) {
                if (Double.isInfinite(state.tailStart)) state.tailStart = nowMs;
                double fade = (nowMs - state.tailStart) / 220.0;
                if (fade >= 1.0 || fade < 0) {
                    state.tailClip = null;
                    state.tailStart = OFF;
                    return null;
                }
                float w = state.tailStartWeight * (1F - smooth(fade));
                double dt = (nowMs - state.tailStart) * state.tailClip.fps() / (1000. * Math.max(1, state.tailClip.frames() - 1));
                float t = state.tailClip.loop() ? (float)((state.tailTime + dt) % 1.0) : unit(state.tailTime + dt);
                return new Selection(state.tailClip, t, w);
            }
            return null;
        }
        Selection sel = state.sustain(clip,nowMs,1);
        state.tailClip = sel.clip();
        state.tailTime = sel.time();
        state.tailStartWeight = sel.weight();
        state.tailStart = OFF;
        return sel;
    }

    private void play(String id,double now,double duration) {
        override = id;
        overrideStart = now;
        overrideEnd = now + duration;
    }

    static boolean zombifiedSpinActive(int actor, double nowMs) {
        if (SkeletonVisuals.hasStatus(actor, "zombified_piglin_revenge_lifesteal_v8")) return true;
        var state = ACTORS.get(actor);
        return state != null && state.hero.equals("zombified_piglin") && nowMs < state.warrantSpinEnd;
    }

    private String held(int actor,String style,double now) {
        return switch (style) {
            case "skeleton" -> now < guardEnd ? "guard" : null;
            case "zombified_piglin" -> (now < warrantSpinEnd || SkeletonVisuals.hasStatus(actor, "zombified_piglin_revenge_lifesteal_v8")) ? "spin" : null;
            case "ender_dragon" -> now < channelEnd ? "r_sweep_hold" : null;
            case "ender_dragon_grounded" -> now < poolEnd ? "r_altar_loop" : null;
            case "guardian" -> now < channelEnd ? "q_channel" : null;
            case "ghast" -> now < channelEnd || SkeletonVisuals.hasStatus(actor, "ghast_artillery_v23") ? "r_brace" : null;
            case "wither" -> now < channelEnd ? "r_choir_loop" : null;
            case "silverfish" -> SkeletonVisuals.hasStatus(actor, "silverfish_burrowed_v23") && !actorMoving(actor) ? "burrow_idle" : null;
            case "endermite" -> now < parasiteEnd ? "w_parasite" : null;
            default -> null;
        };
    }

    private static boolean actorMoving(int actor) {
        var world = Minecraft.getInstance().level;
        var owner = world == null ? null : world.getEntity(actor);
        if (owner == null) return false;
        double dx = owner.getX() - owner.xo, dz = owner.getZ() - owner.zo;
        return dx * dx + dz * dz > 0.0001;
    }

    private Selection sustain(MotionLibrary.Clip clip,double now,float weight) {
        if (!clip.id().equals(ongoing)) {
            ongoing = clip.id();
            ongoingStart = now;
        }
        double age = Math.max(0, now - ongoingStart);
        double t = age * clip.fps() / (1000. * (clip.frames()-1));
        return new Selection(clip,clip.loop() ? (float)(t%1) : unit(t),unit(weight)*smooth(age/140));
    }

    private Selection attack(int actor,MotionLibrary.Rig rig,String style,double now,PlayerActions.BasicView view) {
        if (attackSerial != view.serial()) {
            attackSerial = view.serial();
            String id = first.basic(actor,style,view,now);
            if (style.equals("skeleton") && SkeletonVisuals.hasStatus(actor,"skeleton_draw")) id = "rapid";
            if (id == null) {
                var world = Minecraft.getInstance().level;
                var owner = world == null ? null : world.getEntity(actor);
                boolean walking = owner != null && Math.abs(owner.getX()-owner.xo)+Math.abs(owner.getZ()-owner.zo) > .001;
                id = attackName(rig,walking,alternate,false);
            }
            int[] beats = BEATS.get(id);
            beat = beats != null && id.equals(attackId) && now - lastAttack < 1500 ? (beat+1)%beats.length : 0;
            lastAttack = now;
            attackId = id;
        }
        String id = view.serial() == critical ? attackName(rig,false,false,true) : attackId;
        var clip = rig.clips().getOrDefault(id,rig.clips().get("attack"));
        return basicSample(clip,view,beat);
    }

    static String attackName(MotionLibrary.Rig rig,boolean moving,boolean alternate,boolean crit) {
        if (crit) for (String id : CRITICAL) if (rig.clips().containsKey(id)) return id;
        if (moving) for (String id : MOVING) if (rig.clips().containsKey(id)) return id;
        if (alternate) for (String id : ALTERNATE) if (rig.clips().containsKey(id)) return id;
        return "attack";
    }

    static Selection basicSample(MotionLibrary.Clip clip,PlayerActions.BasicView view,int beat) {
        float contact = contact(clip), from = 0, to = 1;
        // A review clip can demonstrate several shots. Sample only the part between
        // adjacent midpoints, advancing to the next stroke on a fresh server serial.
        int[] beats = BEATS.get(clip.id());
        if (beats != null) {
            float frames = clip.frames()-1;
            contact = beats[beat] / frames;
            if (beat > 0) from = (beats[beat-1]+beats[beat])/(2*frames);
            if (beat+1 < beats.length) to = (beats[beat]+beats[beat+1])/(2*frames);
        }
        float t = view.released() ? contact + (to-contact)*unit(view.recoveryProgress())
                : from + (contact-from)*unit(view.windupProgress());
        return new Selection(clip,t,unit(view.weight()));
    }

    static MotionLibrary.Clip skillClip(MotionLibrary.Rig rig,String skill) {
        if (skill == null || skill.isEmpty()) return null;
        if (skill.equals("skeleton_counter_v9")) return rig.clips().get("counter");
        for (String key : PRIMARY) {
            var clip = rig.clips().get(key);
            if (clip != null && skill.equals(clip.skillId())) return clip;
        }
        for (var clip : rig.clips().values()) if (skill.equals(clip.skillId())) return clip;
        return null;
    }

    private Selection skill(int actor,MotionLibrary.Rig rig,String style,double now,PlayerActions.ActionView action,
                            MotionLibrary.Clip base) {
        String id = base.id();
        String choice = first.variant(actor,style,id,action,now);
        if (choice == null && action.windup() && action.serial() != deployed)
            choice = charge(style,id);
        if (choice == null && !action.windup()) {
            if (series.count(action.serial()) > 1) choice = secondCast(style,id);
            if (style.equals("camel_husk") && id.equals("w") && solo) choice = "w_solo";
            if (style.equals("panda") && id.equals("q")) choice = "q_roll";
            if (action.phase() >= .57F && (action.serial() == channel || style.equals("skeleton") && id.equals("w"))) {
                String hold = held(actor,style,now);
                if (hold != null) choice = hold;
            }
        }
        var clip = choice == null ? base : rig.clips().getOrDefault(choice,base);
        if (clip.loop()) {
            if (clip.id().equals("w_single")) return new Selection(clip,unit((action.phase()-.45F)/.55F),action.weight());
            return sustain(clip,now,action.weight());
        }
        return castSample(clip,action,windup == action.serial() && action.skill().equals(windupSkill));
    }

    static Selection castSample(MotionLibrary.Clip clip,PlayerActions.ActionView action,boolean hasWindup) {
        float phase = unit(action.phase()), hit = contact(clip);
        float start = action.hero().equals("bee") && action.skill().equals("sting") ? 5/18F
                : action.frames() != null ? .45F : 0;
        float end = action.frames() != null ? .40F : start > 0 ? start : 1;
        // Long montage clips (e.g. wither_skeleton/r f=199 contact=18, zombified_piglin/r f=193 contact=12)
        // must not rocket through 4+ seconds of showcase frames during a short 150-300ms recovery!
        float tailCap = 1F;
        if (!action.windup() && clip.frames() > 110 && hit < .25F) {
            tailCap = Math.min(1F, hit + 30F / Math.max(1F, clip.frames() - 1F));
        }
        float t;
        if (action.windup()) {
            // Drowned Q (tines) hides its trident right at/after contact frame 15; hold smoothly pre-contact while charging!
            if (action.hero().equals("drowned") && action.skill().equals("tines")) {
                t = hit * 0.80F * unit(phase / 0.55F);
            } else {
                t = hit * unit(phase/end);
            }
        }
        else if (start > 0 || hasWindup) t = hit+(tailCap-hit)*unit((phase-start)/(1-start));
        else t = phase * tailCap;
        return new Selection(clip,t,unit(action.weight()));
    }

    private static float contact(MotionLibrary.Clip clip) {
        return clip.contact() > 0 ? clip.contact()/(float)(clip.frames()-1) : .45F;
    }

    static String charge(String hero,String id) {
        return switch (hero) {
            case "stray","mutant_zombie" -> id.equals("q") ? "q_hold" : null;
            case "skeleton_horse_rider","hoglin" -> id.equals("r") ? "r_charge" : null;
            case "panda" -> id.equals("q") ? "q_charge" : null;
            default -> null;
        };
    }

    static String secondCast(String hero,String id) {
        return switch (hero) {
            case "spider" -> id.equals("e") ? "e_swap" : null;
            case "cave_spider" -> id.equals("q") ? "q_second" : null;
            case "zoglin" -> id.equals("e") ? "e_second" : id.equals("w") ? "crit" : null;
            case "endermite" -> id.equals("w") ? "w_eject" : null;
            case "camel_husk" -> id.equals("r") ? "r" : null;
            case "killer_rabbit" -> id.equals("q") ? "q_chain" : null;
            default -> null;
        };
    }

    static String cancel(MotionLibrary.Rig rig,String hero,String base) {
        for (String key : new String[]{base+"_cancel",base+"_break",base+"_cut","cancel"})
            if (rig.clips().containsKey(key)) return key;
        if (hero.equals("iron_golem") && base.equals("r")) return "release";
        if (hero.equals("piglin") && base.equals("r")) return "lost";
        if (hero.equals("drowned") && base.equals("w")) return "brake";
        return null;
    }

    private static float unit(double t) { return (float)Math.clamp(t,0.,1.); }
    private static float smooth(double t) { float u = unit(t); return u*u*(3-2*u); }
}
