package dev.mobarena.core;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SkillStatusOwnershipTest {
    private static SkillStatus.Layer layer(UUID source) {
        return new SkillStatus.Layer(200, source, false, 1, 0, 20, "", 1, 1, false, "zombie", false);
    }

    @Test void sameNameExternalLayerSurvivesClassChange() {
        UUID owner = UUID.randomUUID(), enemy = UUID.randomUUID();
        var group = new SkillStatus.BuffStack();
        group.layers.add(layer(owner));
        var hostile = layer(enemy);
        group.layers.add(hostile);
        Map<String, SkillStatus.BuffStack> states = new LinkedHashMap<>(Map.of("shared", group));
        assertEquals(0, SkillStatus.removeOwnLayers(states, owner));
        assertEquals(1, states.size());
        assertEquals(java.util.List.of(hostile), group.layers);
    }

    @Test void selfOwnedGroupsAreRemovedWithoutDeletingOtherSources() {
        UUID owner = UUID.randomUUID(), ally = UUID.randomUUID();
        var own = new SkillStatus.BuffStack();
        own.layers.add(layer(owner));
        var foreign = new SkillStatus.BuffStack();
        foreign.layers.add(layer(ally));
        Map<String, SkillStatus.BuffStack> states = new LinkedHashMap<>(Map.of("stance", own, "ally", foreign));
        assertEquals(1, SkillStatus.removeOwnLayers(states, owner));
        assertEquals(Map.of("ally", foreign), states);
    }

    @Test void unownedGroupsAndTheirTimersRemainUntouched() {
        var group = new SkillStatus.BuffStack();
        var external = layer(UUID.randomUUID());
        external.next = 37;
        group.layers.add(external);
        Map<String, SkillStatus.BuffStack> states = new LinkedHashMap<>(Map.of("poison", group));
        assertEquals(0, SkillStatus.removeOwnLayers(states, UUID.randomUUID()));
        assertEquals(200, external.until);
        assertEquals(37, external.next);
    }

    @Test void repeatedClassCleanupIsIdempotent() {
        UUID owner = UUID.randomUUID();
        var group = new SkillStatus.BuffStack();
        group.layers.add(layer(owner));
        Map<String, SkillStatus.BuffStack> states = new LinkedHashMap<>(Map.of("stance", group));
        assertEquals(1, SkillStatus.removeOwnLayers(states, owner));
        assertEquals(0, SkillStatus.removeOwnLayers(states, owner));
        assertTrue(states.isEmpty());
    }
}
