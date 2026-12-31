package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.client.mixin.CameraFovAccess;
import dev.mobarena.fullmod.movement.HeroInput;
import dev.mobarena.fullmod.visual.MatchStructureArt;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** A local follow camera. Combat still aims and checks obstruction from the hero. */
public final class MobaCamera {
    private static KeyMapping toggleKey;
    private static CameraType previousView;
    private static boolean mouseReleased;
    private static boolean watching, temporaryView, inMatch, recenterHeld;
    private static float observerYaw;
    private static final MobaCameraFollow follow = new MobaCameraFollow();
    private static long frameTime;
    private static float renderedYaw = Float.NaN;
    private static float zoomDistance, zoomTarget, artilleryZoom;
    private static LocalPlayer facingOwner;
    private static Level facingWorld;
    private static boolean walking;
    private static float walkingYaw, restingYaw;
    public record CursorTarget(Vec3 point, boolean valid, int entity, Vec3 ground) {
        CursorTarget(Vec3 point, boolean valid) { this(point, valid, -1, null); }
    }
    enum CursorUse {
        INTERACT, ATTACK, SKILL, HOSTILE_SKILL;

        // Keyboard casts read the live ray through the HUD. Mouse clicks belong to the HUD itself.
        boolean readsWorld(boolean overPanel) { return this == SKILL || this == HOSTILE_SKILL || !overPanel; }
        boolean enemiesOnly() { return this == ATTACK || this == HOSTILE_SKILL; }
    }

    private MobaCamera() {}

    static void init() {
        CameraSettings.load();
        CameraOcclusion.init();
        zoomDistance = zoomTarget = CameraSettings.distance;
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.mobarena.moba_camera", GLFW.GLFW_KEY_V, KeyMapping.Category.GAMEPLAY));
    }

    public static boolean active() { return previousView != null; }
    public static boolean observing() {
        var client = Minecraft.getInstance();
        return MatchClient.playing() && client.level != null && client.player != null
                && (client.player.isSpectator() || !SkeletonClient.active() && ClientRoster.number(MatchClient.state(), "respawn", 0) > 0);
    }
    /** World-space aim of the local camera, independent of the server-side player and its tracking radius. */
    public static Vec3 mapCenter() {
        return active() && MatchClient.playing() ? MatchObservation.center() : null;
    }

    public static boolean mapDetached() {
        return active() && MatchClient.playing() && MatchObservation.detached();
    }

    /** Minimap coordinates use north-up axes independently of the selected camera direction. */
    public static void mapClick(double x, double z) {
        mapInput(x, z, true);
    }

    static void mapInput(double x, double z, boolean allowFollow) {
        var mc = Minecraft.getInstance();
        if (!active() || !MatchClient.playing() || mc.level == null || mc.player == null
                || mc.screen != null || mc.getOverlay() != null || !mc.isWindowActive()
                || !Double.isFinite(x) || !Double.isFinite(z)) return;
        boolean observe = observing();
        if (!observe && !available(mc)) return;
        // A key released after this jump must not cast at the old cursor or the new map location.
        if (!observe) SkeletonClient.cancelSkillDrag();
        follow.clear();
        frameTime = 0;
        MatchObservation.mapClick(Math.clamp(x, 0, 1), Math.clamp(z, 0, 1), observe && allowFollow);
    }

    static boolean recenterKey(int action) {
        if (action == GLFW.GLFW_RELEASE) {
            boolean owned = recenterHeld;
            recenterHeld = false;
            return owned;
        }
        if (action == GLFW.GLFW_REPEAT) return recenterHeld;
        recenterHeld = action == GLFW.GLFW_PRESS && active() && MatchClient.playing()
                && (mapDetached() || CombatPreferences.cameraUnlocked());
        if (!recenterHeld) return false;
        MatchObservation.recenter();
        follow.clear();
        frameTime = 0;
        return true;
    }
    public static float pitch() { return CameraSettings.pitch; }
    public static float fov() { return CameraSettings.fov + artilleryZoom * 6.5F; }
    public static float distance() { return zoomDistance + artilleryZoom * 6.4F; }
    static int viewAngle() { return (int)ClientRoster.number(MatchClient.state(), "viewAngle", 0); }
    public static float yaw() {
        if (watching) return observerYaw;
        // MatchMap and the minimap use +X east, -Z north. Minecraft yaw 180 looks north.
        return HeroInput.overheadYaw(MatchClient.playing(), viewAngle());
    }

    public static boolean scrollZoom(long window, double vertical) {
        var client = Minecraft.getInstance();
        if (window != client.getWindow().handle() || client.screen != null || client.getOverlay() != null
                || !client.isWindowActive()) return false;
        if (TrainingHeroPanel.scroll(client, vertical)) return true;
        // Never let the vanilla spectator menu take the wheel or change flight speed.
        boolean observe = observing();
        if (!active() || !observe && (!available(client) || CombatPreferences.cameraUnlocked())
                || !Double.isFinite(vertical) || vertical == 0 || !SkeletonClient.ctrl()) return observe;
        zoomTarget = (float)Math.clamp(zoomTarget * Math.pow(.88, Math.clamp(vertical, -8, 8)),
                CameraSettings.MIN_DISTANCE, CameraSettings.MAX_DISTANCE);
        return true;
    }

    public static void toggle(Minecraft client) {
        if (observing()) return;
        if (active()) {
            if (CombatPreferences.leagueControls()) return;
            reset(client);
        } else if (available(client) && client.screen == null && client.getOverlay() == null) {
            SkeletonClient.interrupt();
            previousView = client.options.getCameraType();
            follow.clear(); frameTime = 0;
            resetFacing(client.player);
            setView(client, CameraType.THIRD_PERSON_BACK);
            syncCursor(client);
        }
    }

    private static boolean available(Minecraft client) {
        return SkeletonClient.active() && client.level != null && client.player != null
                && client.getCameraEntity() == client.player && client.player.isAlive() && !client.player.isSpectator();
    }

    static void tick(Minecraft client) {
        MatchHud.validateMapDrag();
        if (client.screen != null || client.getOverlay() != null || !client.isWindowActive()) recenterHeld = false;
        if (inMatch != MatchClient.playing()) {
            inMatch = MatchClient.playing();
            resetTracking(client);
        }
        if (observing()) {
            if (!watching) {
                temporaryView = !active();
                observerYaw = active() && Float.isFinite(renderedYaw) ? renderedYaw : yaw();
                watching = true;
                if (temporaryView) previousView = client.options.getCameraType();
                resetTracking(client);
                SkeletonClient.enterObservation(client);
            }
            while (toggleKey.consumeClick()) { /* Ignore camera toggles until respawn. */ }
            setView(client, CameraType.THIRD_PERSON_BACK);
            syncCursor(client);
            return;
        }
        if (watching) {
            watching = false;
            resetTracking(client);
            if (temporaryView) reset(client);
            temporaryView = false;
        }
        if (active() && !available(client)) reset(client);
        // F5 hands control back to the vanilla perspective selected by the player.
        if (active() && client.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            previousView = client.options.getCameraType();
            reset(client);
        }
        while (toggleKey.consumeClick()) toggle(client);
        if (!active() && CombatPreferences.leagueControls() && available(client) && client.screen == null) toggle(client);
        if (active()) {
            syncCursor(client);
            restoreFacing(client);
        }
    }

    private static void resetTracking(Minecraft client) {
        MatchHud.cancelMapDrag();
        MatchObservation.clear();
        recenterHeld = false;
        follow.clear();
        frameTime = 0;
        resetFacing(client.player);
    }

    static void reset(Minecraft client) {
        watching = temporaryView = recenterHeld = false;
        MatchHud.cancelMapDrag();
        MatchObservation.clear();
        if (!active()) return;
        CameraType restore = previousView;
        previousView = null;
        resetFacing(null);
        CameraOcclusion.reset();
        setView(client, restore);
        follow.clear(); frameTime = 0;
        syncCursor(client);
        SkeletonClient.interrupt();
    }

    private static void setView(Minecraft client, CameraType view) {
        CameraType old = client.options.getCameraType();
        if (old == view) return;
        client.options.setCameraType(view);
        if (client.level == null) return;
        if (old.isFirstPerson() != view.isFirstPerson())
            client.gameRenderer.checkEntityPostEffect(view.isFirstPerson() ? client.getCameraEntity() : null);
        client.levelRenderer.needsUpdate();
    }

    private static void syncCursor(Minecraft client) {
        long window = client.getWindow().handle();
        boolean worldInput = client.screen == null && client.getOverlay() == null && client.isWindowActive();
        if (active() && worldInput) {
            if (client.mouseHandler.isMouseGrabbed()) { mouseReleased = true; client.mouseHandler.releaseMouse(); }
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        } else if (!active() && mouseReleased) {
            if (worldInput) client.mouseHandler.grabMouse();
            mouseReleased = false;
        }
    }

    public static void restoreFacing(Minecraft client) {
        if (active() && available(client) && client.screen == null && client.getOverlay() == null) {
            if (facingOwner != client.player || facingWorld != client.level) resetFacing(client.player);
            // 1. Skills that explicitly allow turning during charge/channel track live aim direction in real time!
            if (SkeletonClient.isTurnableChargeHeld()) {
                Vec3 aim = SkeletonClient.previewDirection();
                if (aim != null && aim.horizontalDistanceSqr() > 1e-5) {
                    restingYaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));
                }
                client.player.setYRot(restingYaw);
                client.player.yHeadRot = restingYaw;
                client.player.yBodyRot = restingYaw;
                client.player.setXRot(0);
                return;
            }
            // 2. Active basic swing or skill cast faces target/aim direction cleanly (true MOBA orb-walking / kiting!),
            // while MobaCamera.movement() preserves screen-space WASD movement direction!
            Vec3 facing = SkeletonClient.actionFacing();
            if (facing != null && facing.horizontalDistanceSqr() > 1e-5) {
                pointAim(client, client.player.getEyePosition().add(facing));
                restingYaw = client.player.getYRot();
                client.player.yBodyRot = restingYaw;
                client.player.yHeadRot = restingYaw;
                return;
            }
            // 3. Otherwise face screen-space WASD movement direction while walking!
            if (walking && !ClientControl.locksMove() && !ClientMotion.driving()) {
                faceWalking(client.player);
                return;
            }
            client.player.setYRot(restingYaw);
            client.player.setXRot(0);
        } else walking = false;
    }

    private static void resetFacing(LocalPlayer player) {
        if (facingOwner != player || player != null && facingWorld != player.level()) follow.clear();
        facingOwner = player;
        facingWorld = player == null ? null : player.level();
        walking = false;
        walkingYaw = restingYaw = player == null ? 0 : player.getYRot();
    }

    /** Take the already clamped screen-space input, never knockback or a dash velocity. */
    public static void movementFacing(Minecraft client, Vec2 input) {
        if (facingOwner != client.player || facingWorld != client.level) resetFacing(client.player);
        walking = active() && available(client) && client.screen == null && client.getOverlay() == null
                && !ClientControl.locksMove() && !ClientMotion.driving()
                && Float.isFinite(input.x) && Float.isFinite(input.y) && input.lengthSquared() > .0001F;
        if (walking) {
            // The same camera-to-world map used by movement(), before player-yaw compensation.
            Vec3 travel = new Vec3(input.x, 0, input.y).yRot((float)Math.toRadians(-yaw()));
            walkingYaw = restingYaw = (float)Math.toDegrees(Math.atan2(-travel.x, travel.z));
        }
        restoreFacing(client);
    }

    private static void faceWalking(LocalPlayer player) {
        player.setYRot(walkingYaw);
        player.setXRot(0);
        // Vanilla's head/body clamp otherwise interprets a 90/180-degree turn as strafing/backpedalling.
        // Leave the previous-tick rotations intact so the renderer interpolates the turn normally.
        player.yBodyRot = walkingYaw;
        player.yHeadRot = walkingYaw;
    }

    /** Vanilla updates body yaw after KeyboardInput; keep the rendered root on the WASD heading. */
    public static void finishMovementFacing(Minecraft client) {
        if (!active() || !available(client) || facingOwner != client.player || facingWorld != client.level
                || client.screen != null || client.getOverlay() != null || ClientControl.locksMove() || ClientMotion.driving()) {
            walking = false;
            return;
        }
        if (SkeletonClient.isTurnableChargeHeld()) {
            Vec3 aim = SkeletonClient.previewDirection();
            if (aim != null && aim.horizontalDistanceSqr() > 1e-6) {
                float aimYaw = (float)Math.toDegrees(Math.atan2(-aim.x, aim.z));
                client.player.yBodyRot = aimYaw;
                client.player.yHeadRot = aimYaw;
            }
            return;
        }
        Vec3 action = SkeletonClient.actionFacing();
        if (action != null && action.horizontalDistanceSqr() > 1e-6) {
            float actYaw = (float)Math.toDegrees(Math.atan2(-action.x, action.z));
            client.player.yBodyRot = actYaw;
            client.player.yHeadRot = actYaw;
            return;
        }
        if (walking) {
            client.player.yBodyRot = walkingYaw;
            client.player.yHeadRot = walkingYaw;
        }
    }

    public static Vec3 pivot(Minecraft client, float partialTick) {
        float yaw = yaw();
        if (yaw != renderedYaw) {
            renderedYaw = yaw;
            frameTime = 0;
            follow.clear();
        }
        long now = System.nanoTime();
        double elapsed = frameTime == 0 ? 0 : Math.clamp((now - frameTime) / 1_000_000_000.0, 0, .05);
        frameTime = now;
        zoomDistance += (zoomTarget - zoomDistance) * (float)(-Math.expm1(-16 * elapsed));
        float artTarget = 0F;
        if (client.player != null && SkeletonClient.active()) {
            int pid = client.player.getId();
            if (dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(pid, "pillager_curtain_salvo")
                    || ClientStatusCounts.count(pid, "pillager_curtain_salvo") > 0
                    || PlayerActions.braceWeight(pid) > 0.1F) {
                artTarget = 1.0F;
            } else if (dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(pid, "ghast_artillery_v23")
                    || ClientStatusCounts.count(pid, "ghast_artillery_v23") > 0) {
                artTarget = 1.15F;
            }
        }
        artilleryZoom += (artTarget - artilleryZoom) * (float)(-Math.expm1(-6.5 * elapsed));
        boolean match = MatchClient.playing(), observe = match && observing();
        Vec3 eye = client.player.getEyePosition(partialTick);
        if (observe || match && MatchObservation.detached()) {
            follow.clear();
            return MatchObservation.pivot(client, partialTick, elapsed, yaw, observe, eye);
        }
        if (match) eye = MobaCameraFollow.lanePivot(eye, ClientMatchMap.from(MatchClient.state()).groundY());
        boolean unlocked = CombatPreferences.cameraUnlocked() && !recenterHeld;
        Vec3 center = follow.sample(eye, unlocked, ClientMotion.driving(), MatchClient.visualNanos(now));
        if (match) return MatchObservation.pivot(client, partialTick, recenterHeld ? 0 : elapsed, yaw, false, center);
        if (!unlocked) return center;
        // Free practice has no distant terrain. Keep its original pan limit around the hero.
        Vec3 pan = center.subtract(eye);
        if (client.screen == null && client.getOverlay() == null && client.isWindowActive() && !CombatPanels.pointerOverPanel()) {
            double x = client.mouseHandler.xpos(), y = client.mouseHandler.ypos();
            int width = client.getWindow().getScreenWidth(), height = client.getWindow().getScreenHeight();
            double margin = CameraSettings.edgeMargin;
            double horizontal = x < margin ? -1 : x > width - margin ? 1 : 0;
            double vertical = y < margin ? -1 : y > height - margin ? 1 : 0;
            Vec3 velocity = new Vec3(-horizontal, 0, -vertical).yRot((float)Math.toRadians(-yaw));
            if (velocity.lengthSqr() > 0 && x >= 0 && y >= 0 && x <= width && y <= height) {
                Vec3 requested = pan.add(velocity.normalize().scale(CameraSettings.panSpeed * elapsed));
                if (requested.length() > CameraSettings.panLimit) requested = requested.normalize().scale(CameraSettings.panLimit);
                if (CombatVisibility.region(client, client.player.position().add(requested))) pan = requested;
            }
        }
        if (pan.lengthSqr() > CameraSettings.panLimit * CameraSettings.panLimit)
            pan = pan.normalize().scale(CameraSettings.panLimit);
        return follow.hold(eye.add(pan));
    }

    public static Vec2 movement(Vec2 input, float playerYaw) {
        double angle = Math.toRadians(yaw() - playerYaw);
        double c = Math.cos(angle), s = Math.sin(angle);
        return new Vec2((float)(input.x*c - input.y*s), (float)(input.y*c + input.x*s));
    }

    /** Project the cursor through the rendered lens, including aspect ratio and current FOV. */
    public static void aim(Minecraft client) {
        pointAim(client, aimPoint(client));
    }

    private static Vec3 aimPoint(Minecraft client) {
        var cursor = cursorTarget(client, CursorUse.SKILL);
        return cursor.valid() && cursor.entity() >= 0 ? cursor.point() : skillGround(client);
    }

    public static Vec3 aimPoint() { return aimPoint(Minecraft.getInstance()); }
    public static CursorTarget cursorTarget() { return cursorTarget(Minecraft.getInstance(), CursorUse.INTERACT); }
    public static CursorTarget skillTarget() { return cursorTarget(Minecraft.getInstance(), CursorUse.SKILL); }
    public static CursorTarget hostileSkillTarget() { return cursorTarget(Minecraft.getInstance(), CursorUse.HOSTILE_SKILL); }
    public static Vec3 cursorGround() {
        CursorTarget cursor = skillTarget();
        return cursor.valid() ? cursor.ground() : null;
    }

    /** Unsnapped floor aim for movement and directional skills. It grants no vision or landing permission. */
    public static Vec3 skillGround() { return skillGround(Minecraft.getInstance()); }

    private static Vec3 skillGround(Minecraft client) {
        if (!canAim(client)) return null;
        double floor = MatchClient.playing() && MatchClient.state().has("groundY")
                ? ClientMatchMap.from(MatchClient.state()).groundY()
                : ClientArenaGeometry.groundAnchor(client.player, client.player.position()).y;
        return MobaPointer.ground(client.gameRenderer.getMainCamera().position(), pointerRay(client), floor);
    }

    /** A flight drag may sample terrain in fog. Never return a hidden entity or change cursor validity. */
    public static Vec3 dragGround(com.google.gson.JsonObject skill) {
        CursorTarget cursor = skillTarget();
        if (cursor.valid()) return cursor.ground();
        Vec3 foot = cursor.ground();
        return foot != null && cursor.entity() < 0 && ClientArenaGeometry.flyby(skill)
                && MatchFog.flybyPoint(foot) && PillagerClient.visible(Minecraft.getInstance(), foot, null) ? foot : null;
    }

    public static void pointAim(Minecraft client, Vec3 target) {
        if (client.player == null || target == null) return;
        Vec3 delta = target.subtract(client.player.getEyePosition());
        if (delta.lengthSqr() < .0001) return;
        if (delta.horizontalDistanceSqr() > .0025)
            client.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        client.player.setXRot((float)Math.toDegrees(Math.atan2(-delta.y, delta.horizontalDistance())));
    }

    /** Project without a chunk lookup. Panning to a distant lane must not require the hero to load it first. */
    static Vec3 walkDestination(Minecraft client) {
        if (!available(client) || !acceptsWalkClick(CombatPreferences.classic(), mapDetached(), CombatPanels.pointerOverPanel()))
            return null;
        if (MatchClient.playing() && !MatchClient.state().has("groundY")) return null;
        // MatchWalk clamps to the playable boundary and snaps solid cells to nearby walkable ground.
        return skillGround(client);
    }

    static boolean acceptsWalkClick(boolean classic, boolean detached, boolean overPanel) {
        return (classic || detached) && !overPanel;
    }

    static Vec3 pointerRay(Minecraft client) {
        var camera = client.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || !camera.isDetached() || camera.entity() != client.player) return null;
        var window = client.getWindow();
        int width = window.getScreenWidth(), height = window.getScreenHeight();
        double x = client.mouseHandler.xpos(), y = client.mouseHandler.ypos();
        float fov = ((CameraFovAccess)client.gameRenderer).mobarena$fov(camera, camera.getPartialTickTime(), true);
        return MobaPointer.ray(width, height, x, y, client.gameRenderer.getProjectionMatrix(fov), camera.rotation());
    }

    private static boolean canAim(Minecraft client) {
        return active() && available(client) && client.screen == null && client.getOverlay() == null
                && client.isWindowActive() && !MatchClient.paused();
    }

    static CursorTarget attackCursor(Minecraft client) {
        return cursorTarget(client, CursorUse.ATTACK);
    }

    private static CursorTarget cursorTarget(Minecraft client, CursorUse use) {
        Vec3 fallback = client.player == null ? Vec3.ZERO : client.player.getEyePosition().add(client.player.getLookAngle().scale(16));
        if (!canAim(client) || !use.readsWorld(CombatPanels.pointerOverPanel()))
            return new CursorTarget(fallback, false);
        boolean attacking = use.enemiesOnly();
        var camera = client.gameRenderer.getMainCamera();
        Vec3 ray = pointerRay(client);
        if (ray == null) return new CursorTarget(fallback, false);
        Vec3 origin = camera.position(), end = origin.add(ray.scale(96));
        var block = CameraOcclusion.clipCursor(client, origin, end);
        Vec3 hit = block.getLocation();
        LivingEntity selected = ClientArenaGeometry.actor(client.player) == null
                ? nativeCursorEntity(client, origin, hit, attacking)
                : ClientArenaGeometry.pickThroughCursor(client, origin, hit, attacking);
        // Keep the tall silhouette out of spell placement and right-click hero inspection.
        if (use == CursorUse.ATTACK && MatchClient.playing() && selected == null)
            selected = MatchStructureTargets.pick(client, origin, hit);
        Vec3 point = selected == null ? hit : ClientArenaGeometry.aimPoint(selected);
        // Units have two independent destinations: missiles aim at their body, ground areas at their feet.
        Vec3 ground = selected != null ? ClientArenaGeometry.groundAnchor(selected, selected.getPosition(camera.getPartialTickTime()))
                : block.getType() == HitResult.Type.BLOCK ? hit : null;
        if (ground != null && selected == null && MatchClient.playing()) {
            var map = ClientMatchMap.from(MatchClient.state());
            // Decorative geometry far below the bridge isn't a legal anchor for wards or area casts.
            if (map.singleLane() && ground.y < map.groundY() - .5) return new CursorTarget(hit, false);
        }
        return new CursorTarget(point, CombatVisibility.region(client, point), selected == null ? -1 : selected.getId(), ground);
    }

    private static LivingEntity nativeCursorEntity(Minecraft client, Vec3 origin, Vec3 hit, boolean attacking) {
        double closest = origin.distanceToSqr(hit);
        LivingEntity selected = null;
        for (LivingEntity candidate : client.level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, hit).inflate(.1),
                entity -> entity != client.player && entity.isPickable()
                        && (!attacking || !MatchStructureArt.anchor(entity) && ClientArenaGeometry.hostileAimCandidate(client.player, entity))
                        && !ClientDecoys.isAlliedDecoy(client.player, entity.getId())
                        && CombatVisibility.entity(client, entity))) {
            var entry = candidate.getBoundingBox().clip(origin, hit);
            if (entry.isEmpty()) continue;
            double distance = origin.distanceToSqr(entry.get());
            if (distance < closest) {
                closest = distance;
                selected = candidate;
            }
        }
        return selected;
    }
}
