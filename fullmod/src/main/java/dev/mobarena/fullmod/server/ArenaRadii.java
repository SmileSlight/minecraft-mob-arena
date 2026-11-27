package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.data.DataJson;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** One authoritative profile for damage, selection feedback and unit-to-unit movement. */
final class ArenaRadii {
    private static final Map<String, Profile> PROFILES = new HashMap<>();
    private static long revision = -1;
    private record Form(String status, CombatRadii radii) {}
    private record Profile(CombatRadii base, List<Form> forms) {}

    private ArenaRadii() {}

    static CombatRadii configured(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player) || !ArenaServer.active(player)) return null;
        var catalog = ArenaCatalog.snapshot();
        if (revision != catalog.revision()) {
            PROFILES.clear();
            revision = catalog.revision();
        }
        var profile = PROFILES.computeIfAbsent(ArenaServer.heroId(player), id -> {
            var hero = catalog.hero(id);
            CombatRadii base = CombatRadii.of(hero);
            if (base == null) return new Profile(null, List.of());
            var forms = DataJson.obj(hero, "combatRadiusForms").entrySet().stream().map(entry -> {
                var values = entry.getValue().getAsJsonObject();
                return new Form(entry.getKey(), new CombatRadii(DataJson.num(values, "hit", base.hit()),
                        DataJson.num(values, "selection", base.selection()), DataJson.num(values, "push", base.push())));
            }).toList();
            return new Profile(base, forms);
        });
        for (Form form : profile.forms) if (ArenaStatuses.stacks(player, form.status) > 0) return form.radii;
        return profile.base;
    }

    static double nativeRadius(LivingEntity entity) {
        return Math.clamp(entity.getBbWidth() * .5, CombatRadii.MIN_RADIUS, CombatRadii.MAX_RADIUS);
    }

    static double hit(LivingEntity entity) {
        CombatRadii profile = configured(entity);
        return profile == null ? nativeRadius(entity) : profile.hit();
    }

    static double selection(LivingEntity entity) {
        CombatRadii profile = configured(entity);
        return profile == null ? Math.min(CombatRadii.MAX_RADIUS, nativeRadius(entity) + .15) : profile.selection();
    }
}
