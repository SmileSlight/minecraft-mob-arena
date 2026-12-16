package dev.mobarena.fullmod.server;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.server.ArenaServer.DamagePath;
import dev.mobarena.fullmod.server.ArenaServer.PreparedNativeHit;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Husk;
import org.junit.BeforeClass;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class MatchBuildingDamageTest {
    @BeforeClass public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test public void everyRosterWeaponCanSiegeButNoSkillOrBasicProcCanBorrowItsDamageType() throws IOException {
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            var catalog = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            var heroes = obj(catalog, "professions");
            assertTrue(heroes.size() >= 33);
            for (var row : heroes.entrySet()) {
                var hero = row.getValue().getAsJsonObject();
                var weapon = obj(hero, "weapon");
                String type = str(weapon, "damageType", "physical")
                        + ("ranged".equals(str(weapon, "mode", "melee")) ? "_projectile" : "");
                assertTrue(row.getKey(), DamagePath.WEAPON.canSiege(null, type, false));
                assertFalse(row.getKey(), DamagePath.effect(true).canSiege(null, type, false));
                assertFalse(row.getKey(), DamagePath.effect(false).canSiege(null, type, false));
                for (String id : obj(hero, "skills").keySet()) {
                    assertFalse(id, DamagePath.WEAPON.canSiege(id, type, false));
                    assertFalse(id, DamagePath.effect(true).canSiege(id, type, false));
                    assertFalse(id, DamagePath.effect(false).canSiege(id, type, false));
                }
            }
        }
        assertTrue(DamagePath.effect(true).triggersBasic());
        assertFalse(DamagePath.effect(false).triggersBasic());
        assertFalse(DamagePath.WEAPON.canSiege(null, "magic_projectile", true));
    }

    @Test public void damageSourceAndTargetAreBoundToOneWeaponContact() {
        var tower = new Husk(EntityType.HUSK, null);
        var nexus = new Husk(EntityType.HUSK, null);
        var type = Holder.direct(new DamageType("combat_physical", 0));
        var source = new DamageSource(type);
        var hit = new PreparedNativeHit(tower, source, "physical", null, false, DamagePath.WEAPON);
        assertTrue(hit.authorizesSiege(tower, source));
        assertFalse(hit.authorizesSiege(nexus, source));
        assertFalse(hit.authorizesSiege(tower, new DamageSource(type)));
        hit.entered = true;
        assertFalse(hit.authorizesSiege(tower, source));
        // Same native kind, same actor, no skill ID. Only the route distinguishes the secondary hit.
        for (boolean basic : new boolean[]{false, true}) {
            var proc = new PreparedNativeHit(tower, source, "physical", null, false, DamagePath.effect(basic));
            assertFalse(proc.authorizesSiege(tower, source));
        }
    }

    @Test public void detachedStructuresRejectNativeDamageWhileOtherMobsKeepTheirNormalRules() {
        var target = new Husk(EntityType.HUSK, null);
        var attacker = new Husk(EntityType.HUSK, null);
        var type = Holder.direct(new DamageType("combat_physical", 0));
        var attack = new DamageSource(type, attacker, attacker);
        assertTrue(MatchRooms.allowDamage(target, attack));
        target.addTag("mobarena_match_building");
        assertTrue(MatchUnits.building(target));
        for (var source : new DamageSource[]{attack, new DamageSource(type)}) {
            assertFalse(MatchRooms.allowDamage(target, source));
            assertEquals(0, ArenaServer.nativeDamage(target, source, 500), 0);
        }
    }
}
