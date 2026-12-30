package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Bridges ALL 52 MobArena heroes' live combat cues ({@link Wire.Cue}) and animation timeline events
 * into the new stylized 3D Mesh + Core Shader {@link VfxManager}, anchoring cast origins to real
 * bone world-space locators whenever available.
 */
public final class HeroVfxBridge {
    private HeroVfxBridge() {}

    /** Invoked from {@code GpuSkillFx.cue} for every validated hero combat cue across all 52 heroes. */
    public static void onCue(Wire.Cue cue, String hero, String skillId, JsonObject skill) {
        if (cue == null) return;
        if ((cue.phase() == Wire.CUE_CANCEL || cue.phase() == Wire.CUE_CAST) && RosterVfx.enabled(hero)) {
            String prime=hero+"/prime/"+cue.serial();
            for (VfxInstance layer : VfxManager.getInstance().activeInstances())
                if (layer.ownerActorId()==cue.actor() && layer.id().equals(prime)) layer.cancel();
        }
        if (cue.phase() == Wire.CUE_CANCEL) {
            if (cue.serial() == 0) {
                WitherSkeletonVfx.endActor(cue.actor());
                VfxManager.getInstance().cancelByOwner(cue.actor());
            }
            return;
        }
        if (hero == null || hero.isEmpty()) return;
        if ("wither_skeleton".equals(hero)) {
            WitherSkeletonVfx.onCue(cue, skillId, skill);
            return;
        }
        if (RosterVfx.enabled(hero)) {
            RosterVfx.onCue(cue,hero,skillId,skill);
            return;
        }
        HeroSkillVfxPresets.Palette palette = HeroSkillVfxPresets.paletteFor(hero);
        Vec3 cuePos = new Vec3(cue.x(), cue.y(), cue.z());
        Vec3 dir = new Vec3(cue.dx(), cue.dy(), cue.dz());
        float yawRad = VfxInstance.yawFromDirection(dir);
        float pitchRad = VfxInstance.pitchFromDirection(dir);

        // 1. Impact hit confirmation (all basic attacks & skills): crisp 2-frame HDR impact star + shock ring
        if (cue.phase() == Wire.CUE_IMPACT) {
            boolean isSkill = cue.skill() >= 0;
            float scale = isSkill ? 1.15F : 0.72F;
            VfxInstance flash = HeroSkillVfxPresets.impactFlash(cuePos, palette, scale)
                    .withOwner(cue.actor());
            VfxManager.getInstance().spawn(flash);
            return;
        }

        if (skillId == null || skillId.isEmpty() || cue.skill() < 0) return;

        JsonObject area = ClientRoster.object(skill, "area");
        String shape = ClientRoster.string(area, "shape", "");
        float radius = (float) ClientRoster.number(area, "radius", 2.4);
        float length = (float) ClientRoster.number(area, "length", 6.0);
        float width = (float) ClientRoster.number(area, "width", 2.0);
        float durSec = Math.clamp(cue.duration() / 20.0F, 0.25F, 1.80F);

        // Resolve real bone world-space locator from the skeletal rig when cast originates on actor
        Vec3 locatorPos = resolveLocator(cue.actor(), hero, skillId, cuePos);
        Vec3 groundPos = resolveGroundAnchor(cue.actor(), cuePos);

        // 2. Windup anticipation glow anchored directly to hand / weapon_tip / mouth locator
        if (cue.phase() == Wire.CUE_WINDUP) {
            float windupDur = Math.clamp(durSec, 0.20F, 0.85F);
            VfxInstance charge = HeroSkillVfxPresets.chargeAnticipation(locatorPos, yawRad, palette, windupDur)
                    .withOwner(cue.actor());
            VfxManager.getInstance().spawn(charge);
            return;
        }

        // 3. Skill cast / field activation / projectile launch: shape-matched multi-layer 3D VFX
        if (cue.phase() == Wire.CUE_CAST || cue.phase() == Wire.CUE_FIELD_START || cue.phase() == Wire.CUE_PROJECTILE) {
            VfxInstance inst = buildShapeVfx(shape, hero, skillId, groundPos, locatorPos, yawRad, pitchRad, radius, length, width, durSec, palette);
            if (inst != null) {
                VfxManager.getInstance().spawn(inst.withOwner(cue.actor()));
            }
        }
    }

    /** Fired by {@code AnimController} timeline events (e.g. {@code "vfx:cyan_beam"} or {@code "vfx:contact"}). */
    public static void onAnimEvent(int actorId, String hero, String eventId, Vec3 boneWorldPos, Vec3 forwardDir, Vec3 groundPos) {
        if (eventId == null || boneWorldPos == null || RosterVfx.enabled(hero)) return;
        Vec3 dir = (forwardDir != null && forwardDir.lengthSqr() > 1.0e-5) ? forwardDir.normalize() : new Vec3(0, 0, 1);
        float yaw = VfxInstance.yawFromDirection(dir);
        float pitch = VfxInstance.pitchFromDirection(dir);
        if ("vfx:cyan_beam".equals(eventId)) {
            VfxManager.getInstance().spawn(
                    CyanBeamSkillVfx.createFromLocator(boneWorldPos, groundPos, yaw, pitch).withOwner(actorId));
            return;
        }
        HeroSkillVfxPresets.Palette palette = HeroSkillVfxPresets.paletteFor(hero);
        if ("vfx:contact".equals(eventId)) {
            VfxManager.getInstance().spawn(
                    HeroSkillVfxPresets.impactFlash(boneWorldPos, palette, 0.65F).withOwner(actorId));
        } else if ("vfx:slash".equals(eventId)) {
            VfxManager.getInstance().spawn(
                    HeroSkillVfxPresets.meleeSlash(boneWorldPos, yaw, 2.2F, palette.brightCore(), palette.darkUnderlay(), 0.32F)
                            .withOwner(actorId));
        }
    }

    private static VfxInstance buildShapeVfx(String shape, String hero, String skillId,
                                             Vec3 groundPos, Vec3 locatorPos,
                                             float yawRad, float pitchRad,
                                             float radius, float length, float width, float durSec,
                                             HeroSkillVfxPresets.Palette palette) {
        return switch (shape) {
            case "line", "beam", "ray" -> {
                float beamLen = Math.clamp(length, 3.0F, 16.0F);
                yield HeroSkillVfxPresets.heroBeam(groundPos, yawRad, pitchRad, beamLen, palette);
            }
            case "cone", "fan", "arc" -> {
                if (length <= 3.6F) {
                    yield HeroSkillVfxPresets.meleeSlash(locatorPos, yawRad, Math.max(1.8F, length),
                            palette.brightCore(), palette.darkUnderlay(), Math.min(durSec, 0.45F));
                }
                yield HeroSkillVfxPresets.coneGust(locatorPos, yawRad, pitchRad,
                        Math.clamp(length, 2.5F, 11.0F), Math.max(1.8F, width), palette, Math.min(durSec, 0.70F));
            }
            case "disc", "circle", "ring", "ellipse" -> {
                float r = Math.clamp(radius, 1.4F, 6.5F);
                if (durSec >= 0.95F) {
                    yield HeroSkillVfxPresets.arcaneSigilZone(groundPos, r,
                            palette.brightCore(), palette.midEnergy(), palette.darkUnderlay(), Math.min(durSec, 1.50F));
                }
                yield HeroSkillVfxPresets.groundImpact(groundPos, r,
                        palette.brightCore(), palette.midEnergy(), palette.darkUnderlay(), Math.min(durSec, 0.85F));
            }
            case "sphere", "burst" -> HeroSkillVfxPresets.groundImpact(groundPos, Math.clamp(radius, 1.4F, 5.5F),
                    palette.brightCore(), palette.midEnergy(), palette.darkUnderlay(), Math.min(durSec, 0.75F));
            default -> {
                // Melee cleave or projectile muzzle burst
                if (radius > 0.1F && radius <= 3.2F) {
                    yield HeroSkillVfxPresets.meleeSlash(locatorPos, yawRad, Math.max(1.7F, radius),
                            palette.brightCore(), palette.darkUnderlay(), 0.34F);
                }
                yield HeroSkillVfxPresets.impactFlash(locatorPos, palette, 0.95F);
            }
        };
    }

    static Vec3 resolveLocator(int actorId, String hero, String skillId, Vec3 fallback) {
        if (actorId < 0) return fallback;
        Vec3 pos = switch (hero) {
            case "spider", "cave_spider", "bee" -> RigSocketRegistry.position(actorId, RigSocketRegistry.SPINNERET, 1.0F);
            case "guardian", "elder_guardian", "ghast", "blaze", "wither", "ender_dragon" ->
                    RigSocketRegistry.position(actorId, RigSocketRegistry.MOUTH, 1.0F);
            case "warden" -> RigSocketRegistry.position(actorId, RigSocketRegistry.CHEST, 1.0F);
            default -> null;
        };
        if (pos != null) return pos;
        pos = RigSocketRegistry.position(actorId, RigSocketRegistry.WEAPON_TIP, 1.0F);
        if (pos != null) return pos;
        pos = RigSocketRegistry.position(actorId, RigSocketRegistry.RIGHT_HAND, 1.0F);
        return pos != null ? pos : fallback;
    }

    private static Vec3 resolveGroundAnchor(int actorId, Vec3 cuePos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null && actorId >= 0) {
            Entity e = mc.level.getEntity(actorId);
            if (e != null && e.position().distanceToSqr(cuePos) < 9.0) {
                return new Vec3(cuePos.x, e.getY(), cuePos.z);
            }
        }
        return cuePos;
    }
}
