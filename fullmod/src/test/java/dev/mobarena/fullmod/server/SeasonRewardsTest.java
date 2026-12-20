package dev.mobarena.fullmod.server;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.*;

public class SeasonRewardsTest {
    private final SeasonRewards ledger = new SeasonRewards();
    private final UUID a = new UUID(0, 1), b = new UUID(0, 2);

    @Test public void onlyDirectAlliesCanPassAssistCreditAndRepeatedEffectsNeverDuplicateIt() {
        var fighter = new UUID(0, 3);
        var controller = new UUID(0, 4);
        var healer = new UUID(0, 5);
        var shield = new UUID(0, 6);
        var remote = new UUID(0, 7);
        ledger.aid(healer, a, 150);
        ledger.aid(shield, fighter, 160);
        ledger.aid(healer, controller, 160);
        ledger.aid(remote, healer, 160);
        ledger.aid(controller, a, 170);
        ledger.control(controller, b, 100);
        ledger.control(controller, b, 170);
        ledger.control(a, b, 180);
        ledger.aid(a, a, 190);
        ledger.aid(b, a, 195);
        assertEquals(Set.of(fighter, controller, healer, shield),
                ledger.assistTicks(b, a, Map.of(a, 200, fighter, 120), 200).keySet());
    }

    @Test public void triumphUsesLastContributionIncludingHealingOrShieldingWithinThreeSeconds() {
        UUID fighter = new UUID(0, 3), support = new UUID(0, 4), controller = new UUID(0, 5);
        ledger.control(controller, b, 139);
        ledger.aid(support, a, 140);
        ledger.aid(fighter, a, 122);
        ledger.aid(support, fighter, 121);
        assertEquals(Map.of(fighter, 190, support, 140, controller, 139),
                ledger.assistTicks(b, a, Map.of(fighter, 190), 200));
    }

    @Test public void pureControlCanAssistButCannotClaimAnExecutionOrSurviveARespawn() {
        UUID controller = new UUID(0, 3);
        ledger.control(controller, b, 50);
        assertTrue(ledger.assistTicks(b, null, Map.of(), 55).isEmpty());
        assertTrue(ledger.assistTicks(b, a, Map.of(), 60).isEmpty());
        ledger.control(controller, b, 65);
        assertEquals(Set.of(controller), ledger.assistTicks(b, a, Map.of(), 70).keySet());
        ledger.aid(controller, a, 75);
        ledger.assistTicks(a, b, Map.of(), 80);
        assertTrue(ledger.assistTicks(b, a, Map.of(), 90).isEmpty());
    }

    @Test public void aidControlAndDamageShareAnInclusiveTenSecondWindow() {
        UUID controller = new UUID(0, 3), healer = new UUID(0, 4), fighter = new UUID(0, 5);
        ledger.control(controller, b, 5);
        ledger.aid(healer, a, 5);
        assertEquals(Set.of(controller, healer, fighter), ledger.assistTicks(b, a, Map.of(fighter, 5), 205).keySet());
        ledger.control(controller, b, 210);
        ledger.aid(healer, a, 210);
        assertTrue(ledger.assistTicks(b, a, Map.of(fighter, 210), 411).isEmpty());
    }

    @Test public void killValueClimbsOnlyAfterSixAndAssistsExcludeShutdownAndFirstBlood() {
        assertEquals(300, SeasonRewards.base(1));
        assertEquals(300, SeasonRewards.base(6));
        assertEquals(310, SeasonRewards.base(7));
        assertEquals(420, SeasonRewards.base(18));
        ledger.takedown(a, 2400);
        var price = ledger.price(a, 6, 0, 0);
        assertEquals(300, price.value());
        assertEquals(700, price.bonus());
        assertEquals(75, price.assistPool(0));
        assertEquals(75, price.assistPool(55 * 20));
        assertEquals(112, price.assistPool(115 * 20));
        assertEquals(150, price.assistPool(175 * 20));
        assertEquals(150, price.assistPool(60 * 60 * 20));
        assertEquals(210, ledger.price(a, 18, 0, 0).assistPool(175 * 20));
    }

    @Test public void trailingSideAccruesBountyFasterEvenWithNoPersonalDebt() {
        ledger.farm(a, 707, true);
        ledger.farm(b, 707, false);
        assertEquals(1, ledger.bonus(a, 0, -30));
        assertEquals(0, ledger.bonus(b, 0, 30));
        ledger.farm(a, 20, false);
        assertEquals(2, ledger.bonus(a, 0, 30));
    }

    @Test public void earnedGoldConvertsAcrossTheHiddenBufferWithoutPerPaymentRounding() {
        for (int i = 0; i < 20; i++) ledger.farm(a, 100);
        assertEquals(0, ledger.bonus(a, 0, 0));
        ledger.farm(a, 19);
        assertEquals(0, ledger.bonus(a, 0, 0));
        ledger.farm(a, 1);
        assertEquals(1, ledger.bonus(a, 0, 0));
        for (int i = 0; i < 3; i++) ledger.takedown(a, 1);
        assertEquals(2, ledger.bonus(a, 0, 0));
        assertEquals(0, ledger.bonus(b, 0, 0));
    }

    @Test public void repeatDeathsReduceTheValueAndFarmErasesDebtAtTheCatchupRate() {
        ledger.death(a, 1, 350);
        assertEquals(200, ledger.price(a, 1, 0, 0).value());
        assertEquals(100, ledger.price(a, 1, 0, 0).assistPool(175 * 20));
        ledger.death(a, 1, 0);
        assertEquals(200, ledger.price(a, 1, 0, 0).value());
        ledger.farm(a, 350);
        assertEquals(250, ledger.price(a, 1, 0, 0).value());
        ledger.farm(a, 350 + 2020);
        assertEquals(300, ledger.price(a, 1, 0, 0).value());
        assertEquals(1, ledger.bonus(a, 0, 0));
        for (int i = 0; i < 12; i++) ledger.death(b, 1, 300);
        assertEquals(100, ledger.price(b, 1, 0, 0).value());
        ledger.takedown(b, 300);
        assertEquals(200, ledger.price(b, 1, 0, 0).value());
    }

    @Test public void deferredBountySurvivesMoreThanOneShutdownAndOtherPlayersAreIndependent() {
        ledger.takedown(a, 3 * (100 + 1520));
        assertEquals(700, ledger.bonus(a, 0, 0));
        ledger.death(a, 1, 1000);
        assertEquals(700, ledger.bonus(a, 0, 0));
        ledger.death(a, 1, 1000);
        assertEquals(120, ledger.bonus(a, 0, 0));
        ledger.death(a, 1, 420);
        assertEquals(0, ledger.bonus(a, 0, 0));
        assertEquals(300, ledger.price(a, 1, 0, 0).value());
        assertEquals(300, ledger.price(b, 1, 0, 0).value());
        assertEquals(300, new SeasonRewards().price(a, 1, 0, 0).value());
    }

    @Test public void onlyASmallLeadAfterSixMinutesSuppressesThePublishedShutdown() {
        ledger.takedown(a, 900);
        assertEquals(200, ledger.bonus(a, 360 * 20 - 1, 500));
        assertEquals(0, ledger.bonus(a, 360 * 20, 500));
        assertEquals(100, ledger.price(a, 1, 360 * 20, 1500).bonus());
        assertEquals(200, ledger.bonus(a, 360 * 20, 2500));
        assertEquals(200, ledger.bonus(a, 360 * 20, -200));
    }

    @Test public void strategicGoldIsATeamPoolThatNeitherPaysTheLeaderNorLosesRemainders() {
        assertEquals(0, SeasonRewards.objective(840 * 20 - 1, 9000));
        assertEquals(0, SeasonRewards.objective(840 * 20, -9000));
        assertEquals(0, SeasonRewards.objective(840 * 20, 2999));
        assertEquals(500, SeasonRewards.objective(840 * 20, 3000));
        assertEquals(650, SeasonRewards.objective(840 * 20, 6000));
        assertEquals(800, SeasonRewards.objective(840 * 20, 15000));
        for (int pool : new int[]{75, 113, 150, 501, 650, 799, 800}) {
            for (int n = 1; n <= 5; n++) {
                int total = 0;
                for (int i = 0; i < n; i++) total += SeasonRewards.share(pool, n, i);
                assertEquals(pool, total);
            }
        }
    }

    @Test public void victimLevelDeterminesThePoolAndEachParticipantGetsItsOwnLevelCorrection() {
        assertEquals(117.6, SeasonRewards.killXp(1, 1), 1e-6);
        assertEquals(327.6, SeasonRewards.killXp(6, 6), 1e-6);
        assertEquals(327.6 * 1.18, SeasonRewards.killXp(6, 5), 1e-6);
        assertEquals(327.6 * .93, SeasonRewards.killXp(6, 7), 1e-6);
        assertEquals(789.6, SeasonRewards.killXp(18, 18), 1e-6);
        assertEquals(11.76, SeasonRewards.killXp(1, 18), 1e-6);
    }

    @Test public void fractionalMinionAndHeroXpStayInTheSameSeatsLedger() {
        int total = 0;
        for (int i = 0; i < 50; i++) total += ledger.xp(a, 62 * 1.24 / 2);
        assertEquals(1922, total);
        assertEquals(0, ledger.xp(a, .5));
        assertEquals(0, ledger.xp(b, .5));
        assertEquals(1, ledger.xp(a, .5));
        assertEquals(0, ledger.xp(a, Double.NaN));
        assertEquals(0, ledger.xp(b, -1));
        assertEquals(1, ledger.xp(b, .5));
        total = 0;
        for (int i = 0; i < 5; i++) total += ledger.xp(a, SeasonRewards.killXp(1, 1) / 2);
        assertEquals(294, total);
    }
}
