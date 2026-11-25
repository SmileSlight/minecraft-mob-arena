package dev.mobarena.fullmod.platform;

import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.actor.ActorKind;
import dev.mobarena.combat.api.actor.CombatActor;
import dev.mobarena.combat.api.actor.HealthBackend;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatBlock;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.server.ArenaCombat;
import dev.mobarena.fullmod.server.ArenaServer;
import dev.mobarena.fullmod.server.ArenaStatuses;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** Runtime-only entity attachment. Persistent progression is a separate HeroProfile attachment. */
public final class NativeCombatActor implements CombatActor {
    private static AttachmentType<NativeCombatActor> TYPE;
    // An iteration index owns no combat data; entity attachments are the source of truth.
    private static final Set<LivingEntity> ATTACHED = new HashSet<>();
    private final LivingEntity entity;
    private final ActorId id;
    private final LifecycleScope actorScope;
    private LifecycleScope classScope;
    private final DirtyStatBlock nativeStats;
    private final StatBlock view = new StatView();
    private final HealthBackend health = new NativeHealth();
    private ArenaCombat combat;
    private long revision;

    private NativeCombatActor(LivingEntity entity) {
        this.entity = entity;
        id = new ActorId(entity.getUUID());
        actorScope = FabricPlatform.get().scope(entity.getUUID());
        classScope = actorScope.child("native");
        nativeStats = FabricPlatform.get().stats(Map.of(
                "health", (double) entity.getMaxHealth(), "armor", (double) entity.getArmorValue(),
                "move_speed", entity.getAttribute(Attributes.MOVEMENT_SPEED) == null ? 0 : entity.getAttributeValue(Attributes.MOVEMENT_SPEED),
                "attack_damage", entity.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 0 : entity.getAttributeValue(Attributes.ATTACK_DAMAGE)));
        actorScope.onClose(() -> {
            if (entity.getAttached(TYPE) == this) entity.removeAttached(TYPE);
            ATTACHED.remove(entity);
            combat = null;
        });
    }

    public static void register() {
        if (TYPE == null) TYPE = AttachmentRegistry.create(Identifier.fromNamespaceAndPath("mobarena", "combat_actor"));
    }
    public static NativeCombatActor peek(LivingEntity entity) { return TYPE == null ? null : entity.getAttached(TYPE); }
    public static NativeCombatActor get(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level) || !level.getServer().isSameThread())
            throw new IllegalStateException("CombatActor attachment requires the server thread");
        NativeCombatActor actor = peek(entity);
        if (actor == null || actor.actorScope.closed()) {
            actor = new NativeCombatActor(entity);
            entity.setAttached(TYPE, actor);
            ATTACHED.add(entity);
        }
        return actor;
    }
    public static void remove(LivingEntity entity) {
        NativeCombatActor actor = peek(entity);
        if (actor == null) return;
        entity.removeAttached(TYPE);
        ATTACHED.remove(entity);
        FabricPlatform.get().close(entity.getUUID());
    }
    public static void reset() { for (LivingEntity entity : List.copyOf(ATTACHED)) remove(entity); }

    public void bind(ArenaCombat next) {
        classScope.close();
        combat = next;
        revision++;
        classScope = actorScope.child("class:" + revision + ":" + next.heroId + ":" + ArenaCatalog.snapshot().revision());
        classScope.onClose(() -> next.close(ArenaServer.now()));
    }
    public ArenaCombat combat() { return combat; }
    @Override public ActorId id() { return id; }
    @Override public ActorKind kind() { return entity instanceof Player ? ActorKind.PLAYER : ActorKind.MOB; }
    @Override public StatBlock stats() { return view; }
    @Override public HealthBackend health() { return health; }
    @Override public LifecycleScope actorScope() { return actorScope; }
    @Override public LifecycleScope classScope() { return classScope; }
    @Override public long revision() { return revision; }

    private StatBlock block() { return combat == null ? nativeStats : combat.statBlock(); }
    private final class StatView implements StatBlock {
        @Override public double value(StatKey key) {
            double base = block().value(key);
            return (base + ArenaStatuses.bonus(entity, key.value())) * ArenaStatuses.multiplier(entity, key.value());
        }
        @Override public double base(StatKey key) { return block().base(key); }
        @Override public void setBase(StatKey key, double value) { block().setBase(key, value); }
        @Override public void setBases(Map<StatKey, Double> bases) { block().setBases(bases); }
        @Override public void put(StatModifier modifier) { block().put(modifier); }
        @Override public int removeSource(SourceKey source) { return block().removeSource(source); }
        @Override public int clearSourcePrefix(SourceKey prefix) { return block().clearSourcePrefix(prefix); }
        @Override public Map<StatKey, Double> bases() { return block().bases(); }
        @Override public List<StatModifier> modifiers() { return block().modifiers(); }
        @Override public Map<StatKey, Double> snapshot() {
            Map<StatKey, Double> result = new LinkedHashMap<>();
            block().snapshot().keySet().forEach(key -> result.put(key, value(key)));
            return Map.copyOf(result);
        }
    }
    private final class NativeHealth implements HealthBackend {
        private double lastHealth = -1, lastMaximum = -1;
        private long healthRevision;
        @Override public Snapshot snapshot() {
            double maximum = Math.max(1, entity.getMaxHealth());
            double current = Math.clamp(entity.getHealth(), 0, maximum);
            if (current != lastHealth || maximum != lastMaximum) {
                lastHealth = current; lastMaximum = maximum; healthRevision++;
            }
            return new Snapshot(current, maximum, healthRevision);
        }
        @Override public boolean commit(Snapshot expected, double value, double maximum) {
            // The native hurt/heal path is authoritative. An OWNED_HEALTH commit must fail, not deduct twice.
            return false;
        }
    }
}
