package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import net.minecraft.world.entity.HumanoidArm;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** Seven anatomy adapters. Every offset is local rendering data, never entity motion or collision. */
public final class FeedbackActionAdapters {
    public static final Set<String> IDS = Set.of("humanoid_agile_65", "humanoid_heavy_65_80", "mounted_duo",
            "quadruped_beast", "floating_hover", "arthropod_creeping", "elastic_cube_gel");
    private static final Set<String> IMPULSES = Set.of("hit", "shield_break", "landing", "wall_slam");
    private static final JsonObject DEFAULTS = readDefaults();
    private FeedbackActionAdapters() {}

    /** Organic animation-overhaul-inspired idle breathing & athletic stride articulation for humanoids. */
    static BonePose ambient(int actor,float age,float stride,float speed) {
        String hero = HeroAppearance.all().get(actor);
        if (hero==null || DefaultCostumes.isMonster(hero)) return BonePose.REST;
        age = (float)ClientHitFeedback.animationTicks(actor,age);
        float moving = Math.clamp(speed,0,1);
        float idle = 1 - moving;
        float breath = (float)Math.sin(age*.085F);
        float slowDrift = (float)Math.sin(age*.042F);
        float gait = stride * .6662F;
        float stepSin = (float)Math.sin(gait);
        float stepCos = (float)Math.cos(gait);
        float bounce = Math.abs(stepCos);
        boolean heavyRig = adapter(actor).equals("humanoid_heavy_65_80");
        float agile = heavyRig ? .72F : 1.0F;
        // Head: subtle breathing nod when idle, stabilizing counter-yaw while shoulders twist during walk.
        BonePose.Joint head = joint(0, -.12F * bounce * moving + .06F * breath * idle, 0,
                .022F * breath * idle + .035F * moving * agile,
                .028F * slowDrift * idle - stepSin * moving * .065F * agile,
                stepSin * moving * .022F * agile);
        // Torso: athletic forward lean, counter-rotating shoulder twist, side sway & natural vertical stride bob.
        BonePose.Joint body = joint(0, .10F * breath * idle - .32F * bounce * moving, 0,
                .018F * breath * idle + .095F * moving * agile,
                stepSin * moving * .115F * agile,
                .014F * slowDrift * idle + stepSin * moving * .042F * agile);
        // Arms: relaxed breathing shoulder flare at idle + dynamic counter-swing & outward athletic clearance on walk.
        BonePose.Joint rightArm = joint(.15F * idle, .14F * breath * idle - .22F * bounce * moving, -.18F * moving,
                .04F * breath * idle - .08F * moving,
                -stepSin * moving * .09F * agile,
                .065F + .025F * breath * idle + .055F * moving);
        BonePose.Joint leftArm = joint(-.15F * idle, .14F * breath * idle - .22F * bounce * moving, -.18F * moving,
                -.04F * breath * idle - .08F * moving,
                -stepSin * moving * .09F * agile,
                -.065F - .025F * breath * idle - .055F * moving);
        // Legs: subtle hip-weight shift at idle & crisper stride lift when walking.
        BonePose.Joint rightLeg = joint(0, -.18F * Math.max(0, stepSin) * moving, 0,
                0, .03F * idle, .022F * idle);
        BonePose.Joint leftLeg = joint(0, -.18F * Math.max(0, -stepSin) * moving, 0,
                0, -.03F * idle, -.022F * idle);
        return new BonePose(head, body, rightArm, leftArm, rightLeg, leftLeg,
                0, 0, 0, 0, 0, 0, 1);
    }

    /** Legacy size profiles retain the hero's anatomy; historical anatomy aliases are canonicalized. */
    public static String normalize(String requested, String hero) {
        if (requested != null && IDS.contains(requested)) return requested;
        return switch (requested == null ? "" : requested) {
            case "humanoid_heavy_65", "humanoid_heavy_80" -> "humanoid_heavy_65_80";
            case "hover" -> "floating_hover";
            case "gel" -> "elastic_cube_gel";
            default -> ClientRoster.string(heroDefaults(hero), "rigAdapter", "humanoid_agile_65");
        };
    }

    public static String adapter(String hero) {
        if (hero == null || hero.isEmpty()) return "humanoid_agile_65";
        JsonObject presentation = ClientRoster.object(ClientRoster.hero(hero), "presentation");
        return normalize(ClientRoster.string(presentation, "rigAdapter",
                ClientRoster.string(presentation, "hurtProfile", "")), hero);
    }

    public static String adapter(int actor) {
        String hero = HeroAppearance.all().get(actor);
        if ("skeleton_horse_rider".equals(hero) && SkeletonVisuals.hasStatus(actor, "horse_dismounted_v6"))
            return "humanoid_agile_65";
        if ("ender_dragon".equals(hero) && SkeletonVisuals.hasStatus(actor, "dragon_grounded"))
            return "quadruped_beast";
        return adapter(hero);
    }

    private static JsonObject heroDefaults(String hero) {
        return ClientRoster.object(ClientRoster.object(DEFAULTS, "heroes"), hero == null ? "" : hero);
    }

    public static float recoilTicks(String hero) { return number(heroDefaults(hero), "recoilTicks", 3, 2, 4); }

    private static float hurtDegrees(String hero, String adapter) {
        float fallback = switch (adapter) {
            case "humanoid_heavy_65_80", "quadruped_beast" -> 5;
            case "mounted_duo" -> 4;
            case "elastic_cube_gel" -> 0;
            default -> 10;
        };
        return number(heroDefaults(hero), "hurtDegrees", fallback, 0, 14);
    }

    /** Add a small anatomy-specific anticipation; authored limbs/keyframes remain the source of the swing. */
    static BonePose action(int actor, String hero, PlayerActions.ActionView view, BonePose base) {
        if (hero == null || hero.isEmpty()) return base;
        if (hero.equals("pillager")) return pillager(actor, view, base);
        // Ordinary attacks already carry their exact load/contact/recovery and confirmed recoil sample.
        if (PlayerActions.basicView(actor) != null) return base;
        if (view == null) return add(base, recoil(actor, hero));
        float phase = view.phase(), envelope = view.weight();
        float load = view.windup() ? smooth(Math.min(1, phase * 2)) : (float)Math.sin(Math.PI * phase);
        float lean = .035F * load * envelope;
        BonePose.Joint body = BonePose.Joint.ZERO, head = BonePose.Joint.ZERO;
        float pitch = 0, y = 0;
        switch (adapter(actor)) {
            case "humanoid_heavy_65_80" -> { body = joint(0, .5F * load, 0, lean, 0, 0); y = -.012F * load; }
            case "mounted_duo" -> { body = rotation(lean, 0, 0); head = rotation(-lean * .5F, 0, 0); }
            case "quadruped_beast" -> { body = rotation(lean * 2, 0, 0); head = rotation(-lean, 0, 0); }
            case "floating_hover" -> { body = rotation(-lean, 0, 0); head = rotation(lean, 0, 0); }
            case "arthropod_creeping" -> { body = joint(0, .35F * load, 0, lean, 0, 0); }
            case "elastic_cube_gel" -> { body = joint(0, .4F * load, 0, 0, 0, 0); }
            default -> { body = rotation(lean * .5F, 0, 0); }
        }
        BonePose anticipation = new BonePose(head, body, BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                BonePose.Joint.ZERO, BonePose.Joint.ZERO, 0, y, 0, pitch, 0, 0, envelope);
        return add(add(base, anticipation), recoil(actor, hero));
    }

    private static BonePose recoil(int actor, String hero) {
        float phase = PlayerActions.shotPhase(actor);
        if (phase < 0) return BonePose.REST;
        float amount = (1 - smooth(phase)) * (PlayerActions.shotEmpowered(actor) ? 1.35F : 1);
        String family = ClientRoster.weaponFamily(hero, false);
        if (!family.equals("bow") && !family.equals("crossbow")) return BonePose.REST;
        return new BonePose(rotation(-.025F * amount, 0, 0), rotation(-.025F * amount, 0, 0),
                joint(0, 0, .7F * amount, -.09F * amount, 0, 0),
                joint(0, 0, .5F * amount, -.07F * amount, 0, 0), BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                0, 0, .008F * amount, -.012F * amount, 0, 0, 1);
    }

    /** Shared owner/observer aim gate: accepted attack/cast clips, confirmed recoil, or the authoritative R lease. */
    public static float pillagerAimWeight(int actor) { return pillagerAimWeight(actor, PlayerActions.actionView(actor)); }

    private static float pillagerAimWeight(int actor, PlayerActions.ActionView view) {
        float aim = PlayerActions.braceWeight(actor);
        if (PlayerActions.shotPhase(actor) >= 0) aim = 1;
        if (view != null && (view.skill().isEmpty() || view.skill().equals("powder_bolt") || view.skill().equals("curtain_salvo")))
            aim = Math.max(aim, view.weight());
        return Math.clamp(aim, 0, 1);
    }

    private static BonePose pillager(int actor, PlayerActions.ActionView view, BonePose authored) {
        float brace = PlayerActions.braceWeight(actor), shotPhase = PlayerActions.shotPhase(actor);
        PlayerActions.BasicView basic = PlayerActions.basicView(actor);
        float load = basic != null ? smooth(basic.windupProgress()) : 0;
        float shot = shotPhase < 0 ? 0 : 1 - smooth(shotPhase);
        if (PlayerActions.shotEmpowered(actor)) shot *= 1.35F;
        // Reference idle: shoulder remains lowered, the grip sits at the waist and the muzzle slopes toward the knee.
        // The shoulder and grip-centered wrist supply this pose; native display, scale and item translation stay authored.
        BonePose carry = new BonePose(BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                rotation(-.58F, -.10F, -.045F), rotation(-.16F, .12F, .06F),
                BonePose.Joint.ZERO, BonePose.Joint.ZERO, 0, 0, 0, 0, 0, 0, 1);
        // Weapon X/Y/Z author axes stay orthogonal; pitch moves both grips together, with no item swaps.
        // When deployed in Curtain Salvo (brace > 0), drop into a low, planted rifle-brace kneeling stance.
        BonePose ready = new BonePose(
                rotation(-.04F * brace, .06F * brace, 0),
                rotation(.14F * brace, -.12F - .10F * brace, 0),
                joint(0, .06F * brace, .95F * shot, -1.553F - .05F * brace - .18F * shot - .025F * load, -.157F - .06F * brace, -.035F),
                joint(0, .05F * brace, .85F * shot - .45F * load, -1.431F - .06F * brace - .17F * shot - .025F * load, .506F + .08F * brace - .025F * load, .14F),
                rotation(-.56F * brace, -.08F * brace, .09F * brace),
                rotation(.42F * brace, .10F * brace, -.08F * brace),
                0, -.14F * brace, .018F * shot, -.032F * shot, 0, 0, 1);
        if (view == null || view.skill().isEmpty() || view.skill().equals("curtain_salvo"))
            return mix(carry, ready, pillagerAimWeight(actor, view));
        // A confirmed shot or R recovery can outlive the next Q/W/E clip's opening envelope.
        // Keep that same raised baseline for shoulder, sight tracking and wrist, then blend the authored action.
        BonePose baseline = mix(carry, ready, pillagerAimWeight(actor, view));
        return mix(baseline, authored, Math.clamp(view.weight(), 0, 1));
    }

    /** Creature anticipation/contact/recovery at the same accepted release as damage or projectile launch. */
    static BonePose basicRoot(int actor) {
        PlayerActions.BasicView basic = PlayerActions.basicView(actor);
        if (basic == null || !DefaultCostumes.isMonster(basic.hero())) return BonePose.REST;
        float load = basic.released() ? 0 : smooth(basic.windupProgress());
        float follow = basic.released() ? 1-smooth(basic.recoveryProgress()) : 0;
        float hit = basic.impulse();
        float y = 0, z = .025F*load-.10F*hit-.025F*follow;
        float pitch = .035F*load-.09F*hit, yaw = 0, roll = 0;
        switch (adapter(actor)) {
            case "quadruped_beast" -> {
                y = -.018F*load+.012F*hit; z = .035F*load-.13F*hit-.035F*follow;
                pitch = .045F*load-.10F*hit; yaw = .035F*load-.05F*hit;
            }
            case "floating_hover" -> {
                y = .018F*load-.02F*hit; z = .025F*load-.095F*hit-.025F*follow;
                pitch = .055F*load-.07F*hit; roll = .025F*load-.035F*hit;
            }
            case "arthropod_creeping" -> {
                y = -.018F*load+.025F*hit; z = .025F*load-.12F*hit-.025F*follow;
                pitch = .035F*load-.065F*hit; yaw = .04F*load-.06F*hit;
            }
            case "elastic_cube_gel" -> { z = .018F*load-.09F*hit-.025F*follow; pitch = 0; }
            case "mounted_duo" -> { z = .025F*load-.075F*hit-.02F*follow; pitch = .025F*load-.06F*hit; }
            default -> { }
        }
        return new BonePose(BonePose.Joint.ZERO,BonePose.Joint.ZERO,BonePose.Joint.ZERO,BonePose.Joint.ZERO,
                BonePose.Joint.ZERO,BonePose.Joint.ZERO,0,y,z,pitch,yaw,roll,basic.weight());
    }

    /** A mouth/core/front-claw impulse for creature first-person grips, with no imaginary player arms. */
    static boolean firstPerson(int actor, HumanoidArm arm, PoseStack stack, BonePose pose) {
        String hero = HeroAppearance.all().get(actor);
        String rig = adapter(actor);
        if (rig.startsWith("humanoid_") || rig.equals("mounted_duo")) return false;
        PlayerActions.ActionView view = PlayerActions.actionView(actor);
        PlayerActions.BasicView basic = PlayerActions.basicView(actor);
        float phase = view == null ? 0 : view.phase();
        float pulse = basic != null ? basic.impulse() * basic.weight()
                : view == null ? 0 : (float)Math.sin(Math.PI * phase) * view.weight();
        float charge = basic != null ? (basic.released() ? 0 : smooth(basic.windupProgress())*basic.weight())
                : view != null && view.windup() ? view.weight() : pulse;
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float drive = pulse, pitch = -.06F * pulse, lift = 0;
        switch (rig) {
            case "quadruped_beast" -> { drive *= 1.2F; pitch = -.08F * pulse + .025F * charge; }
            case "floating_hover" -> { drive *= .65F; lift = .025F * charge; pitch = .045F * pulse; }
            case "arthropod_creeping" -> { drive *= 1.35F; lift = -.025F * charge; pitch = -.055F * pulse; }
            case "elastic_cube_gel" -> { lift = -.025F * charge; pitch = .07F * pulse; }
            default -> { }
        }
        // Receive offsets are the same anatomical sample that third-person uses, reduced for aiming comfort.
        stack.translate(side * -.018F * drive + pose.x() * .2F, lift + pose.y() * .2F,
                (basic == null ? -.065F*drive : .025F*charge-.13F*drive) + pose.z() * .35F);
        stack.mulPose(Axis.XP.rotation(pitch + pose.pitch() * .25F));
        stack.mulPose(Axis.ZP.rotation(pose.roll() * .3F));
        return true;
    }

    /** Confirmed hurt/control only; absorption and parry keep a planted pose and colored feedback. */
    public static BonePose receive(int actor) {
        var reaction = ClientHitFeedback.reaction(actor);
        String hero = HeroAppearance.all().get(actor);
        if (reaction == null || hero == null || hero.isEmpty()) return BonePose.REST;
        String kind = reaction.kind();
        if (kind.equals("shield_absorb") || kind.equals("block")) return BonePose.REST;
        float progress = finite(reaction.progress(), 0, 0, 1);
        float strength = finite(reaction.strength(), .35F, 0, 1);
        String anatomy = "skeleton_horse_rider".equals(hero) && SkeletonVisuals.hasStatus(actor, "horse_dismounted_v6")
                || "ender_dragon".equals(hero) && SkeletonVisuals.hasStatus(actor, "dragon_grounded")
                ? adapter(actor) : normalize(reaction.hurtProfile(), hero);
        float pulse = hitPulse(progress) * strength;
        if (kind.equals("control")) return control(actor, anatomy, reaction.detail(), progress, strength);
        if (kind.equals("landing")) return landing(anatomy, progress, strength);
        if (!kind.equals("hit") && !kind.equals("shield_break") && !kind.equals("wall_slam")) return BonePose.REST;
        if (kind.equals("shield_break")) pulse *= .65F;
        float dx = finite(reaction.dx(), 0, -1, 1), dz = finite(reaction.dz(), 1, -1, 1);
        var level = Minecraft.getInstance().level;
        float bodyYaw = level != null && level.getEntity(actor) instanceof LivingEntity living ? living.yBodyRot : 0;
        float yaw = (bodyYaw - 180) * Mth.DEG_TO_RAD;
        float across = dx * Mth.cos(yaw) + dz * Mth.sin(yaw);
        float forward = dz * Mth.cos(yaw) - dx * Mth.sin(yaw);
        float degrees = "skeleton_horse_rider".equals(hero) && anatomy.equals("humanoid_agile_65") ? 10 : hurtDegrees(hero, anatomy);
        float bend = degrees * Mth.DEG_TO_RAD * pulse;
        BonePose.Joint head = rotation(-bend * .5F, -across * bend * .2F, 0);
        BonePose.Joint body = rotation(-forward * bend * .45F, across * bend * .25F, across * bend * .35F);
        BonePose.Joint right = rotation(bend * .4F, 0, bend * .3F), left = rotation(bend * .4F, 0, -bend * .3F);
        float x = across * .025F * pulse, y = -.015F * pulse, z = forward * .035F * pulse;
        float pitch = forward * bend, roll = -across * bend;
        switch (anatomy) {
            case "humanoid_heavy_65_80" -> { x *= .3F; z *= .3F; right = left = rotation(bend * .12F, 0, 0); }
            case "mounted_duo" -> { y *= .5F; body = rotation(-forward * bend * .8F, 0, across * bend * .6F); right = left = BonePose.Joint.ZERO; }
            case "quadruped_beast" -> { y *= .7F; right = left = BonePose.Joint.ZERO; }
            case "floating_hover" -> {
                float pendulum = (float)Math.sin(progress * Math.PI * 2.5) * (float)Math.exp(-progress * 3) * strength;
                pitch = forward * hurtDegrees(hero, anatomy) * Mth.DEG_TO_RAD * pendulum;
                roll = -across * hurtDegrees(hero, anatomy) * Mth.DEG_TO_RAD * pendulum;
                y = 0; right = left = BonePose.Joint.ZERO;
            }
            case "arthropod_creeping" -> { y = -.028F * pulse; head = rotation(bend * .6F, 0, 0); right = left = BonePose.Joint.ZERO; }
            case "elastic_cube_gel" -> {
                x = z = pitch = 0; roll = across * .022F * pulse;
                body = joint(0, .7F * pulse, 0, 0, 0, 0); head = right = left = BonePose.Joint.ZERO;
            }
            default -> { }
        }
        BonePose result = new BonePose(head, body, right, left, BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                x, y, z, pitch, 0, roll, 1);
        return kind.equals("wall_slam") ? add(result, landing(anatomy, progress, strength * .6F)) : result;
    }

    /** Small visual arc layered over server-owned Y; neither velocity nor actual height is changed. */
    private static BonePose control(int actor, String anatomy, String detail, float phase, float strength) {
        float hold = smooth(Math.min(1, phase / .1F)) * (1 - smooth(Math.max(0, (phase - .85F) / .15F)));
        boolean humanoid = anatomy.startsWith("humanoid_") || anatomy.equals("mounted_duo");
        float curl = 0, pitch = 0, roll = 0, y = 0;
        switch (detail) {
            case "knockup", "airborne", "lift" -> {
                // Fast rise / apex hold / accelerating fall; max +.14 blocks, supplemental to real physics.
                float arc = phase < .3F ? smooth(phase / .3F) : phase < .48F ? 1
                        : 1 - (float)Math.pow((phase - .48F) / .52F, 2);
                y = Math.clamp(arc, 0, 1) * .14F * strength;
                pitch = -.14F * (float)Math.sin(Math.PI * phase) * strength;
                roll = .18F * (float)Math.sin(Math.PI * phase) * strength;
                curl = .35F * hold;
            }
            case "stun", "stagger" -> { pitch = .045F * hold; roll = (float)Math.sin(phase * Math.PI * 7) * .025F * hold; curl = .12F * hold; }
            case "fear" -> { pitch = .10F * hold; curl = .32F * hold; y = -.018F * hold; }
            case "sleep" -> { pitch = .09F * hold; curl = .28F * hold; y = -.035F * hold; }
            case "silence", "disarm", "root", "grab", "knockback" -> { pitch = .035F * hold; curl = .08F * hold; }
            default -> { return BonePose.REST; }
        }
        BonePose.Joint arms = humanoid ? rotation(-curl, 0, 0) : BonePose.Joint.ZERO;
        BonePose.Joint legs = humanoid ? rotation(-curl * .65F, 0, 0) : BonePose.Joint.ZERO;
        return new BonePose(rotation(detail.equals("sleep") ? .22F * hold : -.08F * hold, 0, 0),
                rotation(pitch * .6F, 0, roll * .4F), arms, arms, legs, legs,
                0, y, 0, pitch, 0, roll, 1);
    }

    private static BonePose landing(String anatomy, float phase, float strength) {
        float pulse = hitPulse(phase) * strength;
        boolean humanoid = anatomy.startsWith("humanoid_") || anatomy.equals("mounted_duo");
        var knees = humanoid ? rotation(-.45F * pulse, 0, 0) : BonePose.Joint.ZERO;
        float compression = anatomy.equals("floating_hover") ? .015F : .055F;
        return new BonePose(rotation(-.07F * pulse, 0, 0), rotation(.10F * pulse, 0, 0),
                BonePose.Joint.ZERO, BonePose.Joint.ZERO, knees, knees,
                0, -compression * pulse, 0, .055F * pulse, 0, 0, 1);
    }

    /** Shared nonhumanoid scale envelope; renderer applies horizontal reciprocal-square-root scale. */
    public static float receiveScaleY(int actor) {
        String hero = HeroAppearance.all().get(actor);
        if (!adapter(hero).equals("elastic_cube_gel")) return 1;
        boolean magma = "magma_cube".equals(hero);
        float scale = 1;
        PlayerActions.BasicView basic = PlayerActions.basicView(actor);
        if (basic != null) {
            float load = basic.released() ? 0 : smooth(basic.windupProgress());
            scale += (-(magma ? .035F : .16F)*load+(magma ? .055F : .13F)*basic.impulse())*basic.weight();
        }
        var reaction = ClientHitFeedback.reaction(actor);
        if (reaction != null && IMPULSES.contains(reaction.kind())) {
            float pulse = hitPulse(finite(reaction.progress(), 0, 0, 1)) * finite(reaction.strength(), .35F, 0, 1);
            scale *= 1-pulse*(magma ? .045F : .20F);
        }
        return scale;
    }

    static BonePose add(BonePose a, BonePose b) {
        if (!a.active()) return b;
        if (!b.active()) return a;
        return new BonePose(add(a.head(), a.weight(), b.head(), b.weight()), add(a.body(), a.weight(), b.body(), b.weight()),
                add(a.rightArm(), a.weight(), b.rightArm(), b.weight()), add(a.leftArm(), a.weight(), b.leftArm(), b.weight()),
                add(a.rightLeg(), a.weight(), b.rightLeg(), b.weight()), add(a.leftLeg(), a.weight(), b.leftLeg(), b.weight()),
                a.x()*a.weight()+b.x()*b.weight(), a.y()*a.weight()+b.y()*b.weight(), a.z()*a.weight()+b.z()*b.weight(),
                a.pitch()*a.weight()+b.pitch()*b.weight(), a.yaw()*a.weight()+b.yaw()*b.weight(), a.roll()*a.weight()+b.roll()*b.weight(), 1);
    }

    private static BonePose mix(BonePose a, BonePose b, float amount) {
        float keep = 1 - amount;
        return add(new BonePose(a.head(), a.body(), a.rightArm(), a.leftArm(), a.rightLeg(), a.leftLeg(),
                a.x(), a.y(), a.z(), a.pitch(), a.yaw(), a.roll(), keep),
                new BonePose(b.head(), b.body(), b.rightArm(), b.leftArm(), b.rightLeg(), b.leftLeg(),
                        b.x(), b.y(), b.z(), b.pitch(), b.yaw(), b.roll(), amount));
    }

    private static BonePose.Joint add(BonePose.Joint a, float aw, BonePose.Joint b, float bw) {
        return joint(a.x()*aw+b.x()*bw, a.y()*aw+b.y()*bw, a.z()*aw+b.z()*bw,
                a.pitch()*aw+b.pitch()*bw, a.yaw()*aw+b.yaw()*bw, a.roll()*aw+b.roll()*bw);
    }
    private static BonePose.Joint rotation(float x, float y, float z) { return BonePose.Joint.rotation(x, y, z); }
    private static BonePose.Joint joint(float x,float y,float z,float pitch,float yaw,float roll) { return new BonePose.Joint(x,y,z,pitch,yaw,roll); }
    private static float smooth(float x) { return x*x*(3-2*x); }
    private static float hitPulse(float p) { return smooth(Math.min(1, p/.12F)) * (float)Math.exp(-p*3.5F) * (1-p); }
    private static float finite(double x,float fallback,float min,float max) { return Double.isFinite(x) ? (float)Math.clamp(x,min,max) : fallback; }
    private static float number(JsonObject node,String key,float fallback,float min,float max) {
        try { return finite(ClientRoster.number(node,key,fallback),fallback,min,max); } catch (RuntimeException ignored) { return fallback; }
    }
    private static JsonObject readDefaults() {
        var stream = FeedbackActionAdapters.class.getResourceAsStream("/assets/mobarena/v7_action_profiles.json");
        if (stream == null) return new JsonObject();
        try (stream) {
            byte[] bytes = stream.readNBytes(65537);
            if (bytes.length > 65536) return new JsonObject();
            JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject heroes = ClientRoster.object(root,"heroes");
            return heroes.size() <= 64 ? root : new JsonObject();
        } catch (IOException | RuntimeException ignored) { return new JsonObject(); }
    }
}
