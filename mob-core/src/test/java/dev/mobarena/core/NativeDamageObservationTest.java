package dev.mobarena.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class NativeDamageObservationTest {
    @Test
    void recordsActualHealthLossRatherThanPredictedDamage() {
        var observed = NativeDamageObservation.capture(200, 0, 193, 0, 60, 0, 0);

        assertEquals(7, observed.healthDamage());
        assertEquals(0, observed.absorbedDamage());
        assertEquals(193, observed.remainingHealth());
        assertTrue(observed.landed());
    }

    @Test
    void capsHealthLossByFinalEventDamage() {
        var observed = NativeDamageObservation.capture(200, 0, 100, 0, 12, 0, 0);

        assertEquals(12, observed.healthDamage());
        assertEquals(100, observed.remainingHealth());
    }

    @Test
    void boundsOverkillByHealthBeforeAndPreservesExactZero() {
        var observed = NativeDamageObservation.capture(12, 0, 0, 0, 1_000_000, 0, 0);

        assertEquals(12, observed.healthDamage());
        assertEquals(0.0, observed.remainingHealth());
        assertTrue(observed.landed());
    }

    @Test
    void usesTotemSurvivingHealthInsteadOfPredictedLethality() {
        var observed = NativeDamageObservation.capture(20, 0, 1, 8, 1_000_000, 0, 0);

        assertEquals(19, observed.healthDamage());
        assertEquals(0, observed.absorbedDamage());
        assertEquals(1, observed.remainingHealth());
        assertTrue(observed.remainingHealth() > 0);
        assertTrue(observed.landed());
    }

    @Test
    void neverRoundsSmallPositiveRemainingHealthIntoDeath() {
        double remaining = 1e-12;
        var observed = NativeDamageObservation.capture(1, 0, remaining, 0, 10, 0, 0);

        assertEquals(remaining, observed.remainingHealth());
        assertTrue(observed.remainingHealth() > 0);
        assertTrue(observed.healthDamage() < 1);
    }

    @Test
    void unchangedHealthDoesNotTurnFinalDamageIntoAFakeHit() {
        var observed = NativeDamageObservation.capture(100, 0, 100, 0, 50, 0, 0);

        assertEquals(0, observed.healthDamage());
        assertEquals(0, observed.absorbedDamage());
        assertEquals(100, observed.remainingHealth());
        assertFalse(observed.landed());
    }

    @Test
    void lateHealingDoesNotProduceNegativeDamageOrAFakeHit() {
        var observed = NativeDamageObservation.capture(100, 5, 125, 8, 50, 3, 0);

        assertEquals(0, observed.healthDamage());
        assertEquals(0, observed.absorbedDamage());
        assertEquals(125, observed.remainingHealth());
        assertFalse(observed.landed());
    }

    @Test
    void zeroFinalDamageSuppressesUnrelatedHealthLoss() {
        var observed = NativeDamageObservation.capture(100, 0, 75, 0, 0, 0, 0);

        assertEquals(0, observed.healthDamage());
        assertEquals(75, observed.remainingHealth());
        assertFalse(observed.landed());
    }

    @Test
    void recordsActualAbsorptionLossRatherThanItsPrediction() {
        var observed = NativeDamageObservation.capture(100, 12, 100, 10, 0, 12, 0);

        assertEquals(0, observed.healthDamage());
        assertEquals(2, observed.absorbedDamage());
        assertTrue(observed.landed());
    }

    @Test
    void capsNativeAbsorptionByExpectedEventAbsorption() {
        var observed = NativeDamageObservation.capture(100, 20, 88, 0, 12, 4, 3);

        assertEquals(12, observed.healthDamage());
        assertEquals(7, observed.absorbedDamage());
    }

    @Test
    void cannotConsumeMoreNativeAbsorptionThanExistedBeforeHit() {
        var observed = NativeDamageObservation.capture(100, 4, 100, 0, 0, 100, 0);

        assertEquals(4, observed.absorbedDamage());
    }

    @Test
    void zeroExpectedAbsorptionDoesNotCreditAnUnrelatedAbsorptionLoss() {
        var observed = NativeDamageObservation.capture(100, 8, 100, 2, 0, 0, 0);

        assertEquals(0, observed.absorbedDamage());
        assertFalse(observed.landed());
    }

    @Test
    void anAbsorptionGainIsNotShieldDamage() {
        var observed = NativeDamageObservation.capture(100, 4, 100, 12, 0, 8, 0);

        assertEquals(0, observed.absorbedDamage());
        assertFalse(observed.landed());
    }

    @Test
    void sumsConsumedCustomShieldAndBoundedNativeAbsorption() {
        var observed = NativeDamageObservation.capture(100, 10, 93, 4, 20, 4, 30);

        assertEquals(7, observed.healthDamage());
        assertEquals(34, observed.absorbedDamage());
        assertEquals(93, observed.remainingHealth());
    }

    @Test
    void customShieldOnlyDamageStillCountsAsLanded() {
        var observed = NativeDamageObservation.capture(100, 0, 100, 0, 0, 0, 75);

        assertEquals(0, observed.healthDamage());
        assertEquals(75, observed.absorbedDamage());
        assertTrue(observed.landed());
    }

    @Test
    void genuineCustomShieldConsumptionSurvivesLateHealing() {
        var observed = NativeDamageObservation.capture(100, 5, 120, 8, 60, 10, 30);

        assertEquals(0, observed.healthDamage());
        assertEquals(30, observed.absorbedDamage());
        assertEquals(120, observed.remainingHealth());
        assertTrue(observed.landed());
    }

    @Test
    void preservesFractionalHealthAndBothShieldContributions() {
        var observed = NativeDamageObservation.capture(100.5, 2.25, 100.125, 1.625, .375, .75, .125);

        assertEquals(.375, observed.healthDamage());
        assertEquals(.75, observed.absorbedDamage());
        assertEquals(100.125, observed.remainingHealth());
    }

    @Test
    void allZeroSnapshotDoesNotLand() {
        var observed = NativeDamageObservation.capture(0, 0, 0, 0, 0, 0, 0);

        assertEquals(0, observed.healthDamage());
        assertEquals(0, observed.absorbedDamage());
        assertEquals(0, observed.remainingHealth());
        assertFalse(observed.landed());
    }

    @Test
    void acceptsLargeFiniteValuesWhenTheResultDoesNotOverflow() {
        var observed = NativeDamageObservation.capture(Double.MAX_VALUE, 0, 0, 0,
                Double.MAX_VALUE, 0, Double.MAX_VALUE);

        assertEquals(Double.MAX_VALUE, observed.healthDamage());
        assertEquals(Double.MAX_VALUE, observed.absorbedDamage());
        assertEquals(0, observed.remainingHealth());
        assertTrue(observed.landed());
    }

    @Test
    void rejectsOverflowOfIndividuallyFiniteShieldContributions() {
        assertThrows(IllegalArgumentException.class, () -> NativeDamageObservation.capture(
                100, Double.MAX_VALUE, 100, 0, 0, Double.MAX_VALUE, Double.MAX_VALUE));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCaptureValues")
    void rejectsInvalidInputsAtEveryCapturePosition(String name, double[] inputs) {
        assertThrows(IllegalArgumentException.class, () -> NativeDamageObservation.capture(
                inputs[0], inputs[1], inputs[2], inputs[3], inputs[4], inputs[5], inputs[6]), name);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidRecordValues")
    void rejectsInvalidValuesInDirectConstruction(String name, double[] inputs) {
        assertThrows(IllegalArgumentException.class,
                () -> new NativeDamageObservation(inputs[0], inputs[1], inputs[2]), name);
    }

    private static Stream<Arguments> invalidCaptureValues() {
        return invalidValues(new String[] {"healthBefore", "absorptionBefore", "healthAfter",
                "absorptionAfter", "finalDamage", "expectedAbsorption", "consumedShield"},
                new double[] {20, 10, 15, 8, 5, 2, 1});
    }

    private static Stream<Arguments> invalidRecordValues() {
        return invalidValues(new String[] {"healthDamage", "absorbedDamage", "remainingHealth"},
                new double[] {5, 3, 15});
    }

    private static Stream<Arguments> invalidValues(String[] fields, double[] valid) {
        List<Arguments> cases = new ArrayList<>();
        for (int position = 0; position < fields.length; position++) {
            for (double value : new double[] {Double.NaN, Double.POSITIVE_INFINITY,
                    Double.NEGATIVE_INFINITY, -1, -Double.MIN_VALUE}) {
                double[] inputs = valid.clone();
                inputs[position] = value;
                cases.add(Arguments.of(fields[position] + " rejects " + value, inputs));
            }
        }
        return cases.stream();
    }
}
