package dev.mobarena.fullmod.vfx.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxManager;
import dev.mobarena.fullmod.vfx.presets.CyanBeamSkillVfx;
import dev.mobarena.fullmod.vfx.presets.HeroSkillVfxPresets;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Client-side command {@code /vfxtest <preset>} for instant iteration on the stylized 3D VFX engine.
 * Supports {@code cyan_beam}, {@code shockwave}, {@code slash}, {@code arcane_burst}, and {@code clear}.
 */
public final class VfxTestCommand {
    private static final List<String> PRESETS = List.of("cyan_beam", "shockwave", "slash", "arcane_burst", "clear");
    private static boolean registered;

    private VfxTestCommand() {}

    public static void init() {
        if (registered) return;
        registered = true;
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
                dispatcher.register(ClientCommandManager.literal("vfxtest")
                        .executes(ctx -> execute(ctx.getSource(), "cyan_beam"))
                        .then(ClientCommandManager.argument("preset", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(PRESETS, builder))
                                .executes(ctx -> execute(ctx.getSource(), StringArgumentType.getString(ctx, "preset"))))));
    }

    private static int execute(FabricClientCommandSource source, String preset) {
        var player = source.getPlayer();
        if (player == null) return 0;
        if ("clear".equalsIgnoreCase(preset)) {
            VfxManager.getInstance().clear();
            source.sendFeedback(Component.literal("[VFX] 已清空全部 3D 风格化特效实例。").withColor(0x88E0ED));
            return 1;
        }
        Vec3 look = player.getLookAngle();
        Vec3 flatDir = new Vec3(look.x, 0.0, look.z);
        if (flatDir.lengthSqr() < 1.0e-5) flatDir = new Vec3(0.0, 0.0, 1.0);
        else flatDir = flatDir.normalize();
        Vec3 spawnPos = player.position().add(flatDir.scale(1.3));
        float yawRad = VfxInstance.yawFromDirection(flatDir);

        VfxInstance inst = switch (preset.toLowerCase()) {
            case "cyan_beam" -> CyanBeamSkillVfx.create(spawnPos, yawRad, 0.0F);
            case "shockwave" -> HeroSkillVfxPresets.groundImpact(spawnPos, 3.6F, 0xFFAE38, 0xFF5A1F, 0x3A120A, 0.85F);
            case "slash" -> HeroSkillVfxPresets.meleeSlash(spawnPos.add(0, 1.0, 0), yawRad, 2.8F, 0xFF4769, 0x7A1230, 0.42F);
            case "arcane_burst" -> HeroSkillVfxPresets.arcaneSigilZone(spawnPos, 3.4F, 0xC86BFF, 0x5E1FCC, 0x1D0A38, 1.6F);
            default -> {
                source.sendError(Component.literal("[VFX] 未知预设: " + preset + "，可用: " + String.join(", ", PRESETS)));
                yield null;
            }
        };
        if (inst == null) return 0;
        VfxManager.getInstance().spawn(inst);
        source.sendFeedback(Component.literal("[VFX] 已在前方生成特效: " + preset + " (" + inst.layers().size() + " 层)").withColor(0x38F2FF));
        return 1;
    }
}
