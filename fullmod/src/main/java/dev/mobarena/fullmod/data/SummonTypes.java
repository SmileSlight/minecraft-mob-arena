package dev.mobarena.fullmod.data;

import java.util.Set;

/** Shared offline/runtime contract: destructive vanilla bosses are not summon primitives. */
public final class SummonTypes {
    public static final Set<String> TYPES = Set.of("minecraft:wolf", "minecraft:zombie", "minecraft:skeleton",
            "minecraft:bee", "minecraft:vex", "minecraft:iron_golem", "minecraft:spider", "minecraft:cave_spider",
            "minecraft:endermite", "minecraft:silverfish", "minecraft:rabbit", "minecraft:panda", "minecraft:ravager",
            "minecraft:blaze", "minecraft:ghast", "minecraft:guardian", "minecraft:elder_guardian",
            "minecraft:wither_skeleton", "minecraft:cat", "minecraft:allay", "minecraft:phantom", "minecraft:chicken",
            "minecraft:skeleton_horse", "minecraft:enderman", "minecraft:zombified_piglin", "minecraft:slime",
            "minecraft:magma_cube");
    private SummonTypes() {}
}
