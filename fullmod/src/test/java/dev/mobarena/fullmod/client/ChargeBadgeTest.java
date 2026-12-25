package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ChargeBadgeTest {
    private static final int SECOND = EngineClock.targetTps();

    @Test public void cooldownTexturesReadLeftToRightAtEveryDigitCount() throws IOException {
        // The entire badge uses a single 32px canvas. Check the painted bounds of every
        // shipped glyph so 10 cannot silently render as 01 when the atlas changes.
        for (int count = 1; count <= 5; count++) {
            int previousRight = -1;
            for (int index = 0; index < count; index++) {
                int left = 32, right = -1;
                for (int value = 0; value < 10; value++) {
                    String seconds = Integer.toString(value).repeat(count);
                    var id = SkillBadges.cooldownDigit(seconds, index);
                    assertTrue(id.getPath(), id.getPath().endsWith("_" + value + ".png"));
                    try (var in = getClass().getResourceAsStream("/assets/mobarena/" + id.getPath())) {
                        assertNotNull(id.toString(), in);
                        var image = javax.imageio.ImageIO.read(in);
                        boolean painted = false;
                        for (int x = 0; x < image.getWidth(); x++) for (int y = 0; y < image.getHeight(); y++) {
                            if ((image.getRGB(x, y) >>> 24) == 0) continue;
                            left = Math.min(left, x);
                            right = Math.max(right, x);
                            painted = true;
                        }
                        assertTrue(id.toString(), painted);
                    }
                }
                assertTrue(count + " digits, index " + index, left > previousRight);
                previousRight = right;
            }
        }
        for (String seconds : new String[]{"9", "10", "12", "21", "120", "12345"})
            for (int i = 0; i < seconds.length(); i++)
                assertTrue(seconds, SkillBadges.cooldownDigit(seconds, i).getPath().endsWith("_" + seconds.charAt(i) + ".png"));
    }

    private static ClientStats.SkillState decode(int count, String next) {
        String state = "{\"charges\":" + count + ",\"maxCharges\":2"
                + (next.isEmpty() ? "" : ",\"nextChargeAt\":" + next) + "}";
        var owner = JsonParser.parseString("{\"hero\":\"killer_rabbit\",\"skillStates\":{\"roll\":" + state + "}}").getAsJsonObject();
        return ClientStats.decode(owner).skillState("roll");
    }

    @Test public void availableUsesHaveTheirOwnCountdownInBothIconModesAndTooltip() {
        long end = 3_000_000_000L;
        var partial = decode(1, Long.toString(end));
        assertEquals(1, partial.charges());
        assertEquals(2, partial.maxCharges());
        assertEquals(end, partial.nextChargeAt());
        int ticks = partial.rechargeTicks(end - 6L * SECOND);
        assertEquals("6s", SkillBadges.rechargeLabel(partial, ticks, 0, SECOND));
        assertEquals("充能 1/2  ·  6 秒后恢复 1 次", SkeletonGuide.chargeText(partial, ticks, SECOND));
        ticks = partial.rechargeTicks(end - SECOND - 1);
        assertEquals("2s", SkillBadges.rechargeLabel(partial, ticks, 0, SECOND));
        assertEquals("充能 1/2  ·  1.1 秒后恢复 1 次", SkeletonGuide.chargeText(partial, ticks, SECOND));
        assertEquals("1s", SkillBadges.rechargeLabel(partial, partial.rechargeTicks(end - 1), 0, SECOND));
        assertEquals("", SkillBadges.rechargeLabel(partial, partial.rechargeTicks(end), 0, SECOND));
        assertEquals(1, partial.charges()); // Waiting for the authoritative next snapshot never grants a local use.
    }

    @Test public void emptyStockUsesTheCentralCooldownUnlessTheServerAllowsFreeCasts() {
        var empty = decode(0, "300");
        assertEquals("", SkillBadges.rechargeLabel(empty, SECOND, SECOND, SECOND));
        assertEquals("1s", SkillBadges.rechargeLabel(empty, SECOND, 0, SECOND));
        assertEquals("充能 0/2  ·  1 秒后恢复 1 次", SkeletonGuide.chargeText(empty, SECOND, SECOND));
    }

    @Test public void fullLegacyOrInvalidSnapshotsNeverFabricateATimer() {
        for (var state : java.util.List.of(decode(2, "900"), decode(1, ""), decode(1, "null"),
                decode(1, "-5"), decode(1, "\"bad\""))) {
            assertEquals(0, state.rechargeTicks(100));
            assertEquals("", SkillBadges.rechargeLabel(state, 0, 0, SECOND));
            assertFalse(SkeletonGuide.chargeText(state, 0, SECOND).contains("秒"));
        }
        assertTrue(ClientStats.decode(new JsonObject()).skillStates().isEmpty());
    }

    @Test public void expandedGuideUsesTheRechargeIntervalInsteadOfTheNominalSpellCooldown() {
        var skill = JsonParser.parseString("{\"slot\":1,\"cooldown\":8,\"charges\":{\"rechargeSeconds\":6}}").getAsJsonObject();
        String charged = SkillTooltipDetails.stats(skill, new JsonObject());
        assertTrue(charged.contains("充能 6 秒/次"));
        assertFalse(charged.contains("冷却"));
        skill.remove("charges");
        assertTrue(SkillTooltipDetails.stats(skill, new JsonObject()).contains("冷却 8 秒"));
    }

    @Test public void recastDeadlineIsSeparateFromStockAndNeverExtendedByDecoding() {
        long end = 3_000_000_000L;
        var owner = JsonParser.parseString("""
                {"hero":"magma_cube","skillStates":{"spring":{"recasts":2,"recastUntil":3000000000}}}
                """).getAsJsonObject();
        var window = ClientStats.decode(owner).skillState("spring");
        assertEquals(0, window.maxCharges());
        assertEquals(0, window.rechargeTicks(end - SECOND));
        assertEquals(2, window.recasts());
        assertEquals("还可免费施放 2 次  ·  剩余 3.5 秒", SkeletonGuide.recastText(window,
                window.recastTicks(end - 7L * SECOND / 2), SECOND));
        assertEquals(1, window.recastTicks(end - 1));
        assertEquals("", SkeletonGuide.recastText(window, window.recastTicks(end), SECOND));
        owner.getAsJsonObject("skillStates").getAsJsonObject("spring").remove("recastUntil");
        assertNull(ClientStats.decode(owner).skillState("spring"));
    }

    @Test public void geometryUsesChargeEndpointsWithoutRepeatingExplicitDimensions() {
        var lunge = JsonParser.parseString("""
                {"area":{"shape":"box","length":4.5,"width":2.8,"radius":1.4,
                    "chargeGeometry":{"minLength":3.6,"maxLength":5.8,"minWidth":2.6,"maxWidth":2.2}},
                 "charge":{"maxTicks":26,"minMultiplier":1,"maxMultiplier":1.45,"scaleRadius":false}}
                """).getAsJsonObject();
        String stats = SkillTooltipDetails.stats(lunge, new JsonObject());
        assertTrue(stats.contains("长度 3.6 → 5.8 格"));
        assertTrue(stats.contains("宽度 2.6 → 2.2 格"));
        assertFalse(stats.contains("4.5 格"));
        lunge.addProperty("description", "锤击长度由3.6格增至5.8格，宽度由2.6格收窄至2.2格。");
        assertTrue(SkillTooltipDetails.stats(lunge, new JsonObject()).isBlank());
        var pulse = JsonParser.parseString("""
                {"area":{"shape":"sphere","radius":2.8},"charge":{"maxTicks":20,"minMultiplier":1,"maxMultiplier":1.35}}
                """).getAsJsonObject();
        assertEquals("半径 2.8 → 3.78 格", SkillTooltipDetails.stats(pulse, new JsonObject()));
        var ring = JsonParser.parseString("""
                {"area":{"shape":"ring","innerRadius":1.6,"radius":3.4}}
                """).getAsJsonObject();
        assertEquals("环形范围 1.6 至 3.4 格", SkillTooltipDetails.stats(ring, new JsonObject()));
    }

    @Test public void meterLabelsDistinguishBrewGritAndRebirthStates() {
        var rows = HeroResourceBars.parse(JsonParser.parseString("""
                {"heroResources":[
                    {"id":"witch_brew","name":"青萤剂","max":1,"state":"acid"},
                    {"id":"panda_grit","name":"豪劲","max":350,"value":114.6},
                    {"id":"magma_rebirth","name":"熔核裂生","max":150,"value":150},
                    {"id":"magma_rebirth","name":"熔核裂生","max":150,"value":150,"enabled":false},
                    {"id":"magma_rebirth","name":"熔核裂生","max":150,"value":1},
                    {"id":"drowned_grey","name":"溺水灰血","max":761.761,"value":0},
                    {"id":"rider_inertia","name":"铁骑势能","max":100,"value":96.67}
                ]}
                """).getAsJsonObject());
        assertEquals("当前魔药 · 青萤剂", HeroResourceBars.label(rows.get(0)));
        assertEquals("豪劲 115/350", HeroResourceBars.label(rows.get(1)));
        assertEquals("熔核裂生 · 就绪", HeroResourceBars.label(rows.get(2)));
        assertEquals("熔核裂生 · 已封锁", HeroResourceBars.label(rows.get(3)));
        assertEquals("熔核裂生 · 149 秒", HeroResourceBars.label(rows.get(4)));
        assertEquals("溺水灰血 0/762", HeroResourceBars.label(rows.get(5)));
        assertEquals("铁骑势能 97/100", HeroResourceBars.label(rows.get(6)));
    }

    @Test public void dragonUsesAllThreeServerSelectedVariantsAndMatchingAttackType() {
        assertTrue(ClientRoster.dragonRanged(0));
        assertFalse(ClientRoster.dragonRanged(1));
        String hero = "ender_dragon";
        var air = new Wire.HeroState(hero, 7.4f, 1, "mana", "breath", "sweep", "glide", "cloud");
        var ground = new Wire.HeroState(hero, 3.1f, 1, "mana", "landed_jaws", "seam", "glide", "perch_cataclysm");
        assertEquals("breath", ClientRoster.activeSlot(hero, 2, air));
        assertEquals("landed_jaws", ClientRoster.activeSlot(hero, 2, ground));
        assertEquals("sweep", ClientRoster.activeSlot(hero, 3, air));
        assertEquals("seam", ClientRoster.activeSlot(hero, 3, ground));
        assertEquals("glide", ClientRoster.activeSlot(hero, 4, ground));
        assertEquals("cloud", ClientRoster.activeSlot(hero, 5, air));
        assertEquals("perch_cataclysm", ClientRoster.activeSlot(hero, 5, ground));
        assertEquals("", ClientRoster.activeSlot("stray", 5, ground));
        assertTrue(SkeletonGuide.basic(hero, new JsonObject(), false).kind().contains("远程"));
        assertTrue(SkeletonGuide.basic(hero, new JsonObject(), true).kind().contains("近战"));
        var rows = HeroResourceBars.parse(JsonParser.parseString("""
                {"heroResources":[{"id":"ender_dragon_stance","name":"天穹翱翔相","state":"skyborne","max":2,"value":0}]}
                """).getAsJsonObject());
        assertEquals("天穹翱翔相 · 末影水晶 0/2", HeroResourceBars.label(rows.getFirst()));
        var shift = JsonParser.parseString("""
                {"slot":3,"cost":0,"cooldown":6.5,"area":{"range":5.2,"radius":3.6},
                 "effects":[{"type":"dragon_form_shift"}]}
                """).getAsJsonObject();
        var definition = new JsonObject();
        definition.addProperty("id", hero);
        String stats = SkillTooltipDetails.stats(shift, definition);
        assertTrue(stats.contains("冷却 6.5 秒"));
        assertFalse("Do not advertise dive-only reach when taking off", stats.contains("5.2 格"));
    }

    private static JsonObject definition(String path) throws IOException {
        try (var stream = ChargeBadgeTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void reworkedHeroesDisplayManaWithoutOverridingOtherResources() throws IOException {
        for (String hero : new String[]{"creeper", "charged_creeper", "stray", "parched", "illusioner", "bogged", "piglin_brute"}) {
            var definition = definition("professions/" + hero);
            var row = new JsonObject();
            row.addProperty("hero", hero);
            boolean rage = hero.equals("piglin_brute");
            row.add("resourceType", definition.getAsJsonObject("resource").get("type"));
            assertEquals(rage ? "怒气" : "法力",
                    StatPresentation.resourceName(ClientStats.decode(row)));
            if (rage) continue;
            var card = SkeletonGuide.basic(hero, definition, false);
            assertEquals(definition.getAsJsonObject("weapon").get("name").getAsString(), card.title());
            assertTrue(card.kind().contains("charged_creeper".equals(hero) ? "近战" : "远程"));
            double range = definition.getAsJsonObject("weapon").get("range").getAsDouble();
            assertTrue(card.stats().contains("基础射程 " + SkeletonGuide.value(range) + " 格"));
            for (var value : definition.getAsJsonObject("skills").entrySet()) {
                var skill = value.getValue().getAsJsonObject();
                if (!skill.has("cost") || skill.get("cost").getAsDouble() <= 0) continue;
                assertTrue(value.getKey(), SkillTooltipDetails.stats(skill, definition).contains(" 法力"));
            }
        }
    }

    @Test public void scriptedControlsExplainPlayerEffectsWithoutRepeatingStoredCharges() throws IOException {
        var statuses = new HashMap<String, JsonObject>();
        for (String[] row : new String[][]{{"stray", "permafrost_chain", "root"}, {"bogged", "bog_ambush", "camouflage"},
                {"parched", "ricochet_slug", "ignite"}, {"illusioner", "mirror_sentinel", "blind"},
                {"illusioner", "magic_box_call", "airborne"}, {"creeper", "terrify_hiss", "fear"},
                {"creeper", "phosphor_reap", "silence"}, {"charged_creeper", "thundering_smash", "stun"},
                {"charged_creeper", "stormbringer_leap", "disarm"}}) {
            var hero = definition("professions/" + row[0]);
            var skill = hero.getAsJsonObject("skills").getAsJsonObject(row[1]);
            var status = definition("statuses/" + row[2]);
            statuses.put(row[2], status);
            assertTrue(row[1], SkillTooltipDetails.glossary(skill, statuses).stream()
                    .anyMatch(term -> term.name().equals(status.get("name").getAsString()) && !term.explanation().isBlank()));
            if (row[1].equals("mirror_sentinel")) {
                var stats = SkillTooltipDetails.stats(skill, hero);
                assertTrue(skill.get("description").getAsString().contains("最多储存2次") || stats.contains("储存上限 2 次"));
                assertFalse(skill.get("description").getAsString().contains("最多储存2次") && stats.contains("储存上限 2 次"));
            }
        }
    }

    @Test public void guideDistinguishesFirstCastCostFromPerRankStorage() {
        var skill = JsonParser.parseString("""
                {"slot":1,"cost":15,"recast":{"count":2,"windowTicks":60},"cooldown":8}
                """).getAsJsonObject();
        assertTrue(SkillTooltipDetails.stats(skill, new JsonObject()).contains("首段消耗 15"));
        skill.remove("recast");
        skill.add("charges", JsonParser.parseString("""
                {"max":3,"maxByRank":[2,2,2,3,3],"rechargeSeconds":5.5}
                """));
        String stats = SkillTooltipDetails.stats(skill, new JsonObject());
        assertTrue(stats.contains("充能 5.5 秒/次"));
        assertTrue(SkeletonGuide.selectRank(stats, 3).contains("储存上限 2 次"));
        assertTrue(SkeletonGuide.selectRank(stats, 4).contains("储存上限 3 次"));
        skill.add("charges", JsonParser.parseString("""
                {"max":2,"rechargeSeconds":17}
                """));
        stats = SkillTooltipDetails.stats(skill, new JsonObject());
        assertTrue(stats.contains("充能 17 秒/次"));
        assertTrue(stats.contains("储存上限 2 次"));
    }
}
