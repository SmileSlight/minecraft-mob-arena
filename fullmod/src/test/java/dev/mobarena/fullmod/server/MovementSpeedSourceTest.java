package dev.mobarena.fullmod.server;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import dev.mobarena.fullmod.match.RuneBook;
import dev.mobarena.fullmod.match.SummonerBook;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class MovementSpeedSourceTest {
    private static final StatKey SPEED = new StatKey("move_speed");
    private static final double EPS = 1e-12;

    @Test public void ordinaryEquipmentAndRoamingBonusesNeverTriggerABurst() {
        var gear = new Gear(null, List.of("youmuu", "symbiotic"), new LaneQuest());
        for (String source : List.of("youmuu_roam", "symbiotic", "jungle_path", "trinity", "cosmic"))
            gear.bonus(source, "move_speed", .12, 6);
        gear.bonus("phase", "attack_speed", .30, 6);
        assertEquals(0, gear.burstSpeedRatio(), EPS);
        gear.bonus("youmuu", "move_speed", .20, 6);
        assertEquals(.20, gear.burstSpeedRatio(), EPS);
        gear.bonus("youmuu", "move_speed", 0, 0);
        assertEquals(0, gear.burstSpeedRatio(), EPS);
    }

    @Test public void timedEffectsRefreshAndExpireOnTheirOwnClock() {
        var gear = new Gear(null, List.of(), new LaneQuest());
        double ghost = SummonerBook.ghost(1);
        gear.bonus("summoner_ghost", "move_speed", ghost, 10);
        gear.bonus("phase", "move_speed", .25, 3);
        gear.bonus("phase", "move_speed", .30, 3);
        gear.bonus("nimbus", "move_speed", .22, 2);
        assertEquals(ghost + .30 + .22, gear.burstSpeedRatio(), EPS);
        gear.now = gear.ticks(2);
        assertEquals(ghost + .30, gear.burstSpeedRatio(), EPS);
        gear.now = gear.ticks(3);
        assertEquals(ghost, gear.burstSpeedRatio(), EPS);
        gear.now = gear.ticks(10);
        assertEquals(0, gear.burstSpeedRatio(), EPS);
    }

    @Test public void celerityAndScuttlePreserveTheOriginalSpeedForEveryBase() {
        var gear = new Gear(null, List.of(), new LaneQuest());
        gear.runes = new RuneEffects(RuneBook.recommend("silverfish", "support"));
        assertTrue(gear.runes.has("celerity"));
        gear.bonus("shurelya", "move_speed", .30, 4);
        assertEquals(.30 * 1.07, gear.burstSpeedRatio(), EPS);
        for (double base : new double[]{.0935, .0995, .10, .1095}) {
            var stats = new DirtyStatBlock(MainThreadGuard.ownerThread());
            stats.setBase(SPEED, base);
            stats.put(new StatModifier(new SourceKey("match/economy/items"), SPEED,
                    StatModifier.Operation.ADD_PERCENT, .01 + (.20 + .30) * 1.07));
            assertEquals(0, MatchEconomy.applyBlessing(stats, "blue", true), EPS);
            double river = MatchEconomy.applyBlessing(stats, "scuttle", true);
            assertEquals(.30 * 1.07, river, EPS);
            var split = MatchEconomy.MovementSpeed.split(stats, gear.burstSpeedRatio() + river);
            assertEquals(base, split.base(), EPS);
            assertEquals(base * (.01 + .20 * 1.07), split.equipment(), EPS);
            assertEquals(base * .60 * 1.07, split.burst(), EPS);
            assertEquals(stats.value(SPEED), split.base() + split.equipment() + split.burst(), EPS);
        }
    }
}
