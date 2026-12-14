package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

/** Keeps a player's outside character in the same save transaction as the temporary match character. */
final class MatchParticipant {
    private static AttachmentType<ReturnState> outside;
    private static AttachmentType<Boolean> downed;

    private MatchParticipant() {}

    private record Vitals(float health, float absorption, int food, float saturation, int experience,
                          int level, float progress, List<MobEffectInstance> effects) {
        private static final Codec<Vitals> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("health").forGetter(Vitals::health),
                Codec.FLOAT.fieldOf("absorption").forGetter(Vitals::absorption),
                Codec.INT.fieldOf("food").forGetter(Vitals::food),
                Codec.FLOAT.fieldOf("saturation").forGetter(Vitals::saturation),
                Codec.INT.fieldOf("experience").forGetter(Vitals::experience),
                Codec.INT.fieldOf("level").forGetter(Vitals::level),
                Codec.FLOAT.fieldOf("progress").forGetter(Vitals::progress),
                MobEffectInstance.CODEC.listOf().fieldOf("effects").forGetter(Vitals::effects)
        ).apply(i, Vitals::new));

        static Vitals capture(ServerPlayer player) {
            var food = player.getFoodData();
            return new Vitals(player.getHealth(), player.getAbsorptionAmount(), food.getFoodLevel(),
                    food.getSaturationLevel(), player.totalExperience, player.experienceLevel,
                    player.experienceProgress, player.getActiveEffects().stream().map(MobEffectInstance::new).toList());
        }

        void restore(ServerPlayer player) {
            for (var effect : effects) player.addEffect(new MobEffectInstance(effect));
            player.setHealth(Math.min(health > 0 ? health : 1, player.getMaxHealth()));
            player.setAbsorptionAmount(absorption);
            player.getFoodData().setFoodLevel(food);
            player.getFoodData().setSaturation(saturation);
            setExperience(player, experience, level, progress);
        }
    }

    private record ReturnState(HeroProfile profile, List<ItemStack> inventory, List<ItemStack> carried,
                               int selected, Vitals vitals,
                               ResourceKey<Level> world, Vec3 position, float yaw, float pitch, GameType mode,
                               boolean flying, String team, boolean freeCooldown, boolean freeResource) {
        private static final Codec<ReturnState> CODEC = RecordCodecBuilder.create(i -> i.group(
                HeroProfile.CODEC.fieldOf("profile").forGetter(ReturnState::profile),
                ItemStack.OPTIONAL_CODEC.listOf().fieldOf("inventory").forGetter(ReturnState::inventory),
                ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("carried", List.of()).forGetter(ReturnState::carried),
                Codec.intRange(0, 8).fieldOf("selected").forGetter(ReturnState::selected),
                Vitals.CODEC.fieldOf("vitals").forGetter(ReturnState::vitals),
                Level.RESOURCE_KEY_CODEC.fieldOf("world").forGetter(ReturnState::world),
                Vec3.CODEC.fieldOf("pos").forGetter(ReturnState::position),
                Codec.FLOAT.fieldOf("yaw").forGetter(ReturnState::yaw),
                Codec.FLOAT.fieldOf("pitch").forGetter(ReturnState::pitch),
                GameType.CODEC.fieldOf("mode").forGetter(ReturnState::mode),
                Codec.BOOL.fieldOf("flying").forGetter(ReturnState::flying),
                Codec.STRING.fieldOf("team").forGetter(ReturnState::team),
                Codec.BOOL.fieldOf("free_cooldown").forGetter(ReturnState::freeCooldown),
                Codec.BOOL.fieldOf("free_resource").forGetter(ReturnState::freeResource)
        ).apply(i, ReturnState::new));

        static ReturnState capture(ServerPlayer player) {
            var inventory = player.getInventory();
            int selected = inventory.getSelectedSlot();
            var vitals = Vitals.capture(player);
            boolean cooldown = OpTraining.freeCooldown(player);
            boolean resource = OpTraining.freeResource(player);
            // Flush energy and cooldowns before saving the profile. Unpack all independent slot
            // escrows first so the snapshot owns exactly one copy of each real inventory stack.
            ArenaServer.clear(player);
            var profile = HeroProfile.get(player);
            List<ItemStack> carried = List.of();
            if (profile.active()) {
                // An equipped non-OP can keep real items in slots 8 and 9, on top of a full
                // escrowed hotbar. Temporarily separate everything currently carried so that
                // unpacking equipment cannot displace it or drop it into the practice world.
                var loose = new ArrayList<ItemStack>(inventory.getContainerSize());
                for (int i = 0; i < inventory.getContainerSize(); i++) {
                    var item = inventory.getItem(i);
                    if (item.isEmpty() || HeroKit.isKit(item)) {
                        loose.add(ItemStack.EMPTY);
                    } else {
                        loose.add(item.copy());
                        inventory.setItem(i, ItemStack.EMPTY);
                    }
                }
                carried = List.copyOf(loose);
                HeroKit.restore(player);
                profile = profile.equip(List.of(), profile.originalSlot());
            }
            var items = new ArrayList<ItemStack>(inventory.getContainerSize());
            for (int i = 0; i < inventory.getContainerSize(); i++) items.add(inventory.getItem(i).copy());
            var team = player.getTeam();
            return new ReturnState(profile, List.copyOf(items), carried, selected, vitals, player.level().dimension(),
                    player.position(), player.getYRot(), player.getXRot(), player.gameMode(),
                    player.getAbilities().flying, team == null ? "" : team.getName(), cooldown, resource);
        }
    }

    static void register() {
        outside = AttachmentRegistry.create(HeroKit.id("match_return"),
                b -> b.persistent(ReturnState.CODEC).copyOnDeath());
        downed = AttachmentRegistry.create(HeroKit.id("match_waiting"),
                b -> b.persistent(Codec.BOOL).copyOnDeath());
    }

    static boolean saved(ServerPlayer player) {
        return outside != null && player.hasAttached(outside);
    }

    static boolean waiting(ServerPlayer player) {
        return saved(player) && player.getAttachedOrElse(downed, false);
    }

    static boolean begin(ServerPlayer player, String hero, PlayerTeam team, ServerLevel level, Vec3 fountain) {
        if (saved(player) || !player.isAlive() || player.isSpectator() || ArenaCatalog.snapshot().hero(hero) == null)
            return false;
        player.closeContainer();
        player.stopRiding();
        if (player.isSleeping()) player.stopSleepInBed(true, true);
        player.setAttached(outside, ReturnState.capture(player));
        try {
            ArenaStatuses.clearSource(player);
            resetBody(player);
            player.getInventory().clearContent();
            setExperience(player, 0, 0, 0);
            var fresh = new HeroProfile("", Map.of(), List.of(), 0, Optional.empty());
            fresh.choose(hero).save(player);
            level.getServer().getScoreboard().addPlayerToTeam(player.getScoreboardName(), team);
            player.setGameMode(GameType.ADVENTURE);
            move(player, level, fountain, player.getYRot(), 0);
            HeroKit.equip(player);
            activate(player, true);
            return true;
        } catch (RuntimeException failure) {
            restore(player);
            throw failure;
        }
    }

    /** Rejoin a live match without resetting this life's health, mana or cooldowns. */
    static void reconnect(ServerPlayer player, ServerLevel level, Vec3 fountain) {
        if (!saved(player)) return;
        player.removeAttached(downed);
        player.setGameMode(GameType.ADVENTURE);
        if (player.level() != level) move(player, level, fountain, player.getYRot(), 0);
        activate(player, false);
    }

    static void down(ServerPlayer player) {
        if (!saved(player)) return;
        // ALLOW_DEATH fires with zero health. Restore a live body before the vanilla death check.
        player.setHealth(1);
        player.setAttached(downed, true);
        player.closeContainer();
        ArenaServer.clear(player);
        resetBody(player);
        player.setGameMode(GameType.SPECTATOR);
        ArenaServer.sync(player);
    }

    static void hold(ServerPlayer player, ServerLevel level, Vec3 fountain) {
        if (!waiting(player)) return;
        if (!player.isSpectator()) player.setGameMode(GameType.SPECTATOR);
        if (player.getCamera() != player) player.setCamera(player);
        if (player.level() != level || player.distanceToSqr(fountain) > 4)
            move(player, level, fountain, player.getYRot(), 0);
    }

    static void revive(ServerPlayer player, ServerLevel level, Vec3 fountain) {
        if (!saved(player)) return;
        player.removeAttached(downed);
        resetBody(player);
        player.setGameMode(GameType.ADVENTURE);
        move(player, level, fountain, player.getYRot(), 0);
        activate(player, true);
    }

    private static void activate(ServerPlayer player, boolean freshLife) {
        // On reconnect the saved hotbar selection can still be a skill or a spectator slot.
        // The server only accepts ordinary attacks while the basic-attack slot is selected.
        HeroKit.selectWeapon(player, 0);
        if (ArenaServer.combat(player) == null) ArenaServer.resume(player, freshLife);
        if (freshLife) {
            player.setHealth(player.getMaxHealth());
            var combat = ArenaServer.combat(player);
            if (combat != null) {
                var resource = ArenaJson.obj(combat.hero, "resource");
                double max = ArenaJson.num(resource, "max", 0);
                double initial = ArenaJson.num(resource, "initial", max);
                // A full mana pool includes equipment and growth. Empty rage and heat stay empty.
                double target = initial >= max ? combat.maximumResource() : initial;
                combat.resource(target - combat.resource());
            }
        }
        sync(player);
    }

    /** Safe to invoke on normal departure, during shutdown or on a later login after a restart. */
    static void restore(ServerPlayer player) {
        if (!saved(player)) return;
        ReturnState backup = player.getAttached(outside);
        player.closeContainer();
        if (ArenaServer.active(player)) ArenaServer.leave(player);
        resetBody(player);
        var server = player.level().getServer();
        var board = server.getScoreboard();
        var team = board.getPlayerTeam(backup.team());
        if (team == null) board.removePlayerFromTeam(player.getScoreboardName());
        else board.addPlayerToTeam(player.getScoreboardName(), team);
        var destination = server.getLevel(backup.world());
        if (destination != null) move(player, destination, backup.position(), backup.yaw(), backup.pitch());
        else {
            var spawn = server.getRespawnData();
            var spawnLevel = server.getLevel(spawn.dimension());
            move(player, spawnLevel == null ? server.overworld() : spawnLevel,
                    Vec3.atBottomCenterOf(spawn.pos()), spawn.yaw(), spawn.pitch());
        }
        player.setGameMode(backup.mode());
        player.getAbilities().flying = backup.flying() && player.getAbilities().mayfly;
        player.onUpdateAbilities();
        var inventory = player.getInventory();
        inventory.clearContent();
        for (int i = 0; i < backup.inventory().size(); i++) inventory.setItem(i, backup.inventory().get(i).copy());
        player.removeAttached(downed);
        // The usual kit code must see the player's real OP permissions and camera preferences.
        // Re-attach the recovery record on failure so the next login can finish the same restore.
        player.removeAttached(outside);
        try {
            restorePractice(player, backup);
        } catch (RuntimeException failure) {
            player.setAttached(outside, backup);
            throw failure;
        }
    }

    private static void restorePractice(ServerPlayer player, ReturnState backup) {
        var inventory = player.getInventory();
        var profile = backup.profile();
        boolean retired = !profile.hero().isEmpty() && ArenaCatalog.snapshot().hero(profile.hero()) == null;
        if (retired || !OpTraining.allowed(player)) profile = profile.restoreTraining();
        var displaced = new ArrayList<ItemStack>();
        // Return normal storage before equipping the outside hero. A player promoted to OP during
        // the game may now have three extra training items: let the usual slot escrow keep the
        // original stacks even if their backpack is completely full. The hotbar has two separate
        // sets of stacks and must wait until equip() has saved the original nine.
        returnCarried(player, backup.carried(), 9, backup.carried().size(), displaced);
        if (!profile.hero().isEmpty() && !retired) {
            profile.save(player);
            inventory.setSelectedSlot(profile.originalSlot());
            OpTraining.restorePreferences(player, backup.freeCooldown(), backup.freeResource());
            HeroKit.equip(player);
            ArenaServer.resume(player, false);
        } else {
            // A removed hero can return in a future catalog. Persist its real build, never the
            // temporary training build, even though the player must return unequipped today.
            profile.unequip().save(player);
        }
        returnCarried(player, backup.carried(), 0, Math.min(9, backup.carried().size()), displaced);
        // Only a retired hero or changed slot permissions should require finding another slot.
        for (var item : displaced) inventory.placeItemBackInInventory(item);
        HeroKit.selectWeapon(player, retired ? profile.originalSlot() : backup.selected());
        backup.vitals().restore(player);
        sync(player);
    }

    private static void returnCarried(ServerPlayer player, List<ItemStack> items, int first, int end,
                                      List<ItemStack> displaced) {
        var inventory = player.getInventory();
        for (int i = first; i < end; i++) {
            var item = items.get(i);
            if (item.isEmpty()) continue;
            if (i < inventory.getContainerSize() && inventory.getItem(i).isEmpty()) inventory.setItem(i, item.copy());
            else displaced.add(item.copy());
        }
    }

    private static void resetBody(ServerPlayer player) {
        ArenaStatuses.clear(player);
        player.stopUsingItem();
        player.removeAllEffects();
        player.clearFire();
        player.resetFallDistance();
        player.setAbsorptionAmount(0);
        player.setDeltaMovement(Vec3.ZERO);
        player.setCamera(player);
        player.hurtTime = 0;
        player.invulnerableTime = 0;
    }

    private static void move(ServerPlayer player, ServerLevel level, Vec3 target, float yaw, float pitch) {
        player.stopRiding();
        player.resetFallDistance();
        player.setDeltaMovement(Vec3.ZERO);
        player.teleportTo(level, target.x, target.y, target.z, Set.of(), yaw, pitch, true);
    }

    private static void setExperience(ServerPlayer player, int total, int level, float progress) {
        player.totalExperience = total;
        player.experienceLevel = level;
        player.experienceProgress = progress;
        player.connection.send(new ClientboundSetExperiencePacket(progress, total, level));
    }

    private static void sync(ServerPlayer player) {
        player.getInventory().setChanged();
        player.inventoryMenu.sendAllDataToRemote();
        ArenaServer.forget(player);
        ArenaServer.sync(player);
    }
}
