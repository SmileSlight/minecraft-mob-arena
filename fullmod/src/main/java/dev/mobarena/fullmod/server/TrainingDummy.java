package dev.mobarena.fullmod.server;

import com.mojang.math.Transformation;
import dev.mobarena.fullmod.MobArena;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A pumpkin-headed living target with a straw base and non-colliding archery target. */
final class TrainingDummy extends SnowGolem {
    private final List<Piece> parts = new ArrayList<>();
    private final Vec3 anchor;
    final String label;
    private final float heading;
    long lastHit = -1;
    private boolean rearm;

    private TrainingDummy(ServerLevel level, Vec3 at, String name) {
        super(EntityType.SNOW_GOLEM, level);
        setAttached(MobArena.TRAINING_DUMMY, true);
        anchor = at;
        label = name;
        Vec3 towards = HubTraining.spawn().subtract(at);
        heading = (float) Math.toDegrees(Math.atan2(-towards.x, towards.z));
        snapTo(at.x, at.y, at.z, heading, 0);
        setYHeadRot(heading);
        yBodyRot = heading;
        setNoAi(true);
        setNoGravity(true);
        setCanPickUpLoot(false);
        setPersistenceRequired();
        setSilent(true);
        skipDropExperience();
        setPumpkin(true);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(10_000);
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        setHealth(getMaxHealth());
        setCustomName(Component.literal(name + " · 演武草人").withColor(0xe9c685));
    }

    static TrainingDummy spawn(ServerLevel level, Vec3 at, String name) {
        var body = new TrainingDummy(level, at, name);
        if (!level.addFreshEntity(body)) return null;
        if (!body.part(level, Blocks.HAY_BLOCK, 0, .91f, .65f, .91f)
                || !body.part(level, Blocks.WAXED_CUT_COPPER, .60f, .95f, .09f, .95f)
                || !body.part(level, Blocks.TARGET, .69f, .81f, .69f, .81f)
                || !body.part(level, Blocks.HAY_BLOCK, 1.10f, 1.48f, .21f, .24f)) {
            body.clearStation();
            return null;
        }
        return body;
    }

    private boolean part(ServerLevel level, Block block, float y, float w, float h, float depth) {
        var piece = new Piece(level);
        piece.setBlockState(block.defaultBlockState());
        piece.setPos(anchor);
        var rotation = new Quaternionf().rotationY(-(float)Math.toRadians(heading));
        var offset = new Vector3f(-w / 2, y, -depth / 2).rotate(rotation);
        piece.setTransformation(new Transformation(offset, rotation, new Vector3f(w, h, depth), null));
        piece.setWidth(2);
        piece.setHeight(2);
        if (!level.addFreshEntity(piece)) return false;
        parts.add(piece);
        return true;
    }

    // Retain the native hurt pipeline and pumpkin model without snow trails, melting or AI.
    @Override public void aiStep() {}
    @Override public boolean isSensitiveToWater() { return false; }
    @Override public boolean readyForShearing() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean shouldBeSaved() { return false; }

    void knockedOut() {
        setHealth(1);
        rearm = true;
    }

    boolean intact() {
        if (!isAlive() || isRemoved()) return false;
        for (var piece : parts) if (piece.isRemoved()) return false;
        return true;
    }

    void maintain(long now, int interval) {
        if (distanceToSqr(anchor) > .0001) setPos(anchor);
        if (getDeltaMovement().lengthSqr() > 0) setDeltaMovement(Vec3.ZERO);
        setYRot(heading);
        setYHeadRot(heading);
        yBodyRot = heading;
        if (rearm || lastHit >= 0 && now - lastHit >= interval) {
            rearm = false;
            lastHit = -1;
            ArenaStatuses.clear(this);
            removeAllEffects();
            clearFire();
            setHealth(getMaxHealth());
        }
    }

    void clearStation() {
        for (Entity piece : parts) if (!piece.isRemoved()) piece.discard();
        parts.clear();
        if (!isRemoved()) discard();
    }

    private static final class Piece extends Display.BlockDisplay {
        Piece(ServerLevel level) { super(EntityType.BLOCK_DISPLAY, level); }
        @Override public boolean shouldBeSaved() { return false; }
    }
}
