package dev.mobarena.fullmod.server;

import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class AssassinGearTest {
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2);
    private static final double EPS = 1e-8;

    @Test public void eclipseRequiresIndependentCastsOnSameHero() {
        var marks = new AssassinGear.EclipseMarks();
        marks.cast("arrows");
        assertFalse(marks.trigger(A, false, "arrows", 1, 90));
        assertFalse(marks.trigger(A, false, "arrows", 10, 90));
        assertFalse(marks.trigger(B, true, null, 11, 90));
        marks.cast("arrows");
        assertTrue(marks.trigger(A, false, "arrows", 91, 90));
        assertFalse(marks.trigger(B, true, null, 92, 90)); // A consumed all pending marks
        assertFalse(marks.trigger(B, true, null, 92, 90));
        assertTrue(marks.trigger(B, true, null, 94, 90));
        assertFalse(marks.trigger(A, true, null, 100, 90));
        assertFalse(marks.trigger(A, false, "slash", 191, 90));
        assertTrue(marks.trigger(A, true, null, 191, 90));
    }

    @Test public void meleeAndRangedValuesAreDistinct() {
        assertEquals(120, AssassinGear.eclipseDamage(false, 2000), EPS);
        assertEquals(80, AssassinGear.eclipseDamage(true, 2000), EPS);
        assertEquals(200, AssassinGear.eclipseShield(100), EPS);
        assertEquals(80, AssassinGear.cleave(false, 200), EPS);
        assertEquals(40, AssassinGear.cleave(true, 200), EPS);
        assertEquals(160, AssassinGear.activeDamage(200, false), EPS);
        assertEquals(200, AssassinGear.activeDamage(200, true), EPS);
    }

    @Test public void axiomUsesThreeSecondWindowAndTotalNotRemainingCooldown() {
        assertTrue(AssassinGear.recent(50, 230, 180));
        assertFalse(AssassinGear.recent(50, 231, 180));
        assertFalse(AssassinGear.recent(-1, 10, 180));
        assertEquals(900, AssassinGear.refundTicks(6000, 0));
        assertEquals(1062, AssassinGear.refundTicks(6000, 18));
        assertEquals(1350, AssassinGear.refundTicks(6000, 50));
        assertEquals(6000, AssassinGear.refundTicks(6000, 999));
    }

    private static ArenaShields.Layer layer(ArenaShields.Type type, int charges) {
        return new ArenaShields.Layer(null, "", "", "", "", "", "", type, 250, 120, 0, charges, 0, false);
    }

    @Test public void serpentRefreshesNeverCompoundsAndHonorsReservedDamage() {
        var reaver = new AssassinGear.ShieldReaver();
        var shield = layer(ArenaShields.Type.UNIVERSAL, -1);
        shield.reserved = 50;
        assertEquals(70, AssassinGear.cut(shield, reaver.apply(true, 10, 180)), EPS);
        assertEquals(.65, reaver.scale(10), EPS);
        assertEquals(0, AssassinGear.cut(shield, reaver.apply(true, 20, 180)), EPS);
        assertEquals(30, AssassinGear.cut(shield, reaver.apply(false, 30, 180)), EPS);
        assertEquals(150, shield.amount, EPS);
        assertEquals(0, reaver.apply(true, 60, 180), EPS);
        assertEquals(.50, reaver.scale(209), EPS);
        assertEquals(.65, reaver.scale(210), EPS);
        assertEquals(1, reaver.scale(240), EPS);
        reaver.apply(false, 241, 180);
        reaver.clear();
        assertEquals(1, reaver.scale(241), EPS);
    }

    @Test public void serpentLeavesSpellShieldsAndChargeBasedBlocksAlone() {
        for (var type : new ArenaShields.Type[]{ArenaShields.Type.SPELL, ArenaShields.Type.DAMAGE_BLOCK,
                ArenaShields.Type.PHYSICAL_BLOCK, ArenaShields.Type.PROJECTILE}) {
            var shield = layer(type, 2);
            assertEquals(0, AssassinGear.cut(shield, .50), EPS);
            assertEquals(2, shield.charges);
            assertEquals(250, shield.amount, EPS);
        }
        assertEquals(125, AssassinGear.cut(layer(ArenaShields.Type.PROJECTILE, -1), .5), EPS);
    }

    @Test public void umbralTriplesDamageAndDetectsOnlyNearbyGroundPoints() {
        assertEquals(1, MatchVision.wardDamage(false));
        assertEquals(3, MatchVision.wardDamage(true));
        assertTrue(MatchVision.withinScan(Vec3.ZERO, new Vec3(0, 2, -8)));
        assertFalse(MatchVision.withinScan(Vec3.ZERO, new Vec3(8, 0, .1)));
    }

    @Test public void preparationCannotBeRenewedByFurtherCombat() {
        var p = new AssassinGear.Preparation();
        assertFalse(p.update(true, 1, 180));
        assertTrue(p.update(false, 500, 180));
        assertTrue(p.update(true, 600, 180));
        assertTrue(p.update(true, 779, 180));
        assertFalse(p.update(true, 780, 180));
        assertFalse(p.update(true, 800, 180));
        assertTrue(p.update(false, 1300, 180));
        p.clear();
        assertFalse(p.update(true, 1301, 180));
        assertEquals(200d / 340, AssassinGear.rush(90, 90), EPS);
        assertEquals(100d / 340, AssassinGear.rush(45, 90), EPS);
        assertEquals(0, AssassinGear.rush(-1, 90), EPS);
    }

    @Test public void gloryAndVoltaicCharge() {
        assertEquals(17, AssassinGear.glory(1), EPS);
        assertEquals(35, AssassinGear.glory(10), EPS);
        assertEquals(10, AssassinGear.charge(0, 2.4, false, false), EPS);
        assertEquals(17.5, AssassinGear.charge(0, 2.4, true, false), EPS);
        assertEquals(6, AssassinGear.charge(0, 0, false, true), EPS);
        assertEquals(12, AssassinGear.charge(12, 130, true, false), EPS);
        assertEquals(100, AssassinGear.charge(99, .7, true, true), EPS);
    }
}
