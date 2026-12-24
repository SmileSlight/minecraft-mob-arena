package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;

/** Per-actor repeater and removable cannon. Only server cues advance a shot.
 * The demonstration montages provide magazine poses, never a firing clock. */
final class MotionPillager {
    private static final double OFF = Double.NEGATIVE_INFINITY;
    private static final String SALVO = "curtain_salvo";
    private static final int[] ROUNDS_MS = {250, 1000, 1750, 2500};
    private static final int[] SHELLS_MS = {1650, 2450, 3300, 4300};
    private final float[] pose = new float[10];
    private int session, shotSerial, basicSerial, spent, basicChamber;
    private double opened = OFF, closing = OFF, lastShot = OFF, slide = OFF, sampled = OFF;
    private boolean mounted, shell, finalShell, boosted, followingSlide, cancelRun;
    private String attack = "attack";
    private PillagerClient.AmmoView ammo;
    private MotionActions.Selection current;
    private boolean powder;

    void cue(Wire.Cue cue, String skill, double nowMs) {
        if ((cue.flags() & Wire.CUE_TERMINAL) != 0) return;
        event(cue.phase(), cue.serial(), skill, (cue.flags() & Wire.CUE_EMPOWERED) != 0, nowMs);
    }

    void event(int phase, int serial, String skill, boolean heavy, double now) {
        if (phase == Wire.CUE_CANCEL) {
            if (mounted && (serial == 0 || serial == session)) close(now);
            return;
        }
        if (SALVO.equals(skill)) {
            if (phase == Wire.CUE_CAST && session != serial) {
                session = serial;
                mounted = true;
                opened = now;
                closing = lastShot = OFF;
                spent = 0;
                finalShell = cancelRun = false;
            } else if (phase == Wire.CUE_PROJECTILE && serial != shotSerial) {
                // Salvo projectiles have their own serial. Their individual
                // FIELD_END must never dismantle the entire cannon.
                shotSerial = serial;
                lastShot = now;
                shell = true;
                finalShell = heavy;
                spent = heavy ? 4 : Math.min(3, spent + 1);
            } else if (phase == Wire.CUE_FIELD_END && session == serial && mounted) {
                close(now);
            }
            return;
        }
        if (phase == Wire.CUE_CAST && "smokescreen".equals(skill)) return; // delayed cloud landing
        if (phase == Wire.CUE_BASIC || phase == Wire.CUE_CAST || phase == Wire.CUE_WINDUP) {
            // New server-accepted actions may interrupt cosmetic recovery.
            mounted = false;
            closing = lastShot = OFF;
            if ("quick_slide".equals(skill)) slide = now;
        }
        if (phase == Wire.CUE_BASIC) {
            basicSerial = serial;
            followingSlide = boosted || now - slide < 800;
            basicChamber = heavy ? 3 : Math.clamp(spent, 0, 2);
            attack = attackName(heavy, followingSlide, basicChamber);
        } else if (phase == Wire.CUE_PROJECTILE && (skill == null || skill.isEmpty()) && serial != shotSerial) {
            shotSerial = serial;
            lastShot = now;
            shell = false;
            spent = heavy ? 4 : Math.min(3, basicChamber + 1);
        }
    }

    static String attackName(boolean heavy, boolean slide, int chamber) {
        return heavy ? "last" : slide ? "slide_attack" : chamber == 1 ? "hip" : "attack";
    }

    private void close(double now) {
        mounted = false;
        closing = Math.max(now, lastShot + (finalShell ? 590 : 300));
    }

    MotionActions.Selection select(int actor, MotionLibrary.Rig rig, double nowMs,
                                   PlayerActions.ActionView action, PlayerActions.BasicView basic) {
        sampled = nowMs;
        ammo = PillagerClient.ammoView(actor);
        var level = Minecraft.getInstance().level;
        var entity = level == null ? null : level.getEntity(actor);
        boolean moving = entity != null && (Math.abs(entity.getX()-entity.xo) + Math.abs(entity.getZ()-entity.zo) > .001);
        powder = action != null && "powder_bolt".equals(action.skill());
        current = choose(rig, nowMs, action, basic, ammo, moving);
        return current;
    }

    MotionActions.Selection choose(MotionLibrary.Rig rig, double now, PlayerActions.ActionView action,
                                   PlayerActions.BasicView basic, PillagerClient.AmmoView state, boolean moving) {
        if (state != null) {
            boosted = !state.salvo() && state.boosted();
            if (state.salvo() && !mounted && closing == OFF && basic == null) {
                // Join an already visible channel without replaying its installation.
                mounted = true;
                opened = now - 1000;
                session = -1;
                finalShell = cancelRun = false;
                lastShot = OFF;
            } else if (!state.salvo() && mounted && now - opened > 180) close(now);
            if (state.salvo() == mounted && closing == OFF && now - lastShot >= 100)
                spent = Math.clamp(state.capacity() - state.remaining(), 0, 4);
        }
        if (state == null && mounted && now - opened > 6000) close(now);
        if (basic != null && !mounted) {
            if (basic.serial() != basicSerial || !basic.released() && state != null && !state.salvo()) {
                boolean fresh = basic.serial() != basicSerial;
                basicSerial = basic.serial();
                if (fresh) followingSlide = boosted || now - slide < 800;
                basicChamber = Math.clamp(spent, 0, 3);
                attack = attackName(basicChamber == 3 || !fresh && attack.equals("last"), followingSlide, basicChamber);
            }
            var clip = rig.clips().get(attack);
            float contact = contact(clip);
            float from = attack.equals("slide_attack") ? 0.4F : 0F;
            float t = basic.released() ? contact + (1-contact) * basic.recoveryProgress()
                    : from + (contact-from) * basic.windupProgress();
            float weight = basic.released() ? fade(basic.recoveryProgress()) : Math.min(1, basic.windupProgress()*5);
            return new MotionActions.Selection(clip, t, weight);
        }
        if (mounted || now < closing) {
            if (now - lastShot < (finalShell ? 590 : 520)) {
                var clip = rig.clips().get(finalShell ? "finale" : "fire");
                return new MotionActions.Selection(clip, contact(clip) + (1-contact(clip))
                        * unit((now-lastShot)/(finalShell ? 590 : 520)), 1);
            }
            if (now-opened < 900 && lastShot == OFF)
                return new MotionActions.Selection(rig.clips().get("deploy"), unit((now-opened)/900), 1);
            // The avatar already follows the player's real aim direction.
            // Avoid applying the standalone 'track' demo's autonomous yaw.
            return new MotionActions.Selection(rig.clips().get("aim"), (float)(((now-opened)%2400)/2400), 1);
        }
        if (closing != OFF) {
            float u = unit((now-closing)/1040);
            if (u < 1) {
                cancelRun |= moving;
                String key = cancelRun ? "to_run" : finalShell ? "stow" : "cancel";
                var clip = rig.clips().get(key);
                // cancel and to_run include an introductory deployment in the viewer.
                float offset = key.equals("stow") ? 0 : 1.8F / 3.5F;
                return new MotionActions.Selection(clip, offset+(1-offset)*u, fade(u));
            }
            closing = OFF;
            spent = 0;
        }
        if (state != null && state.reloading() && (action == null || action.skill().isEmpty())) {
            // Last-shot recoil overlaps the beginning of the server reload timer.
            float t = unit((state.reloadProgress()-.20)/.80);
            float enter = unit((state.reloadProgress() - .10) / .11);
            return new MotionActions.Selection(rig.clips().get("reload"), t, enter * enter * (3 - 2 * enter) * fade(t));
        }
        return null;
    }

    private static float contact(MotionLibrary.Clip clip) {
        return (float) clip.contact() / (clip.frames()-1);
    }

    private static float unit(double x) { return (float) Math.clamp(x, 0., 1.); }
    private static float fade(float u) { return unit((1-u)*7); }

    static float magazineTime(MotionLibrary.Clip clip, boolean cannon, int spent, double ageMs) {
        int index = Math.clamp(spent, 0, 4);
        double at = index == 0 ? (cannon ? 1400 : 0)
                : (cannon ? SHELLS_MS : ROUNDS_MS)[index-1] + Math.clamp(ageMs, 0., 410.);
        return unit(at * clip.fps() / (1000 * (clip.frames()-1)));
    }

    /** Align the four independent primers even while walking or using another skill.
     * Use the actual montage for retract/overshoot/feed instead of restaging those
     * transforms by hand. Preserve the launched dart's original recoil trajectory. */
    void adjust(int actor, MotionLibrary.Rig rig, Map<String, ModelPart> parts, double nowMs) {
        if (sampled != nowMs || (ammo == null && lastShot == OFF && !mounted)) return;
        String key = current == null ? "" : current.clip().id();
        if (key.equals("reload") || key.equals("stow") || key.equals("deploy")
                || key.equals("cancel") || key.equals("to_run")) return;
        boolean cannon = mounted || nowMs < closing;
        if (!cannon && ammo != null && ammo.reloading() && key.isEmpty()) return;
        var clip = rig.clips().get(cannon ? "r" : "barrage");
        double age = shell == cannon ? Math.max(0,nowMs-lastShot) : Double.POSITIVE_INFINITY;
        float phase = magazineTime(clip, cannon, spent, age);
        boolean feed = !powder && age > 205;
        for (int i=0; i<rig.bones().size(); i++) {
            var bone = rig.bones().get(i);
            String name = bone.name();
            boolean drum = name.equals("drum");
            if (!drum && !name.startsWith("chamber_") && !(feed && (name.equals("arrow")
                    || name.equals("bolt_left") || name.equals("bolt_right") || name.equals("bolt_heavy")))) continue;
            ModelPart part = parts.get(name);
            if (part == null) continue;
            clip.sample(i,phase,pose);
            part.setPos(bone.offset()[0]+pose[0],bone.offset()[1]+pose[1],bone.offset()[2]+pose[2]);
            part.setRotation(0, drum ? (float)(2*Math.atan2(pose[4],pose[6])) : 0, 0);
            part.xScale = pose[7];
            part.yScale = pose[8];
            part.zScale = pose[9];
            part.visible = pose[7] > .0011F && !MotionProjectileProps.detached("pillager", name, clip, phase, pose);
        }
    }
}
