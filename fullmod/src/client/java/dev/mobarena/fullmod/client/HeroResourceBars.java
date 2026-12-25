package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Presentation of server-projected resources. This class never earns stacks or spends resources. */
public final class HeroResourceBars {
    public record Entry(String id, String name, String kind, double value, double max, boolean ready,
                        int color, String source, boolean primary, boolean enabled, String state, int segmentCount,
                        List<Double> thresholds, List<Double> tickSeparators,
                        int targetEntity, String targetName, String targetHero, int remainingTicks, int durationTicks,
                        String statusKey, double bonusPercent, double regenPer5, double decayPer5,
                        String summary, String details, boolean groundRing) {}
    private record Theme(int dark, int light, int highlight, String motif) {}
    private record HudBounds(double x, double y, double width, double height) {
        boolean contains(double px, double py) { return px >= x && py >= y && px < x + width && py < y + height; }
    }
    private static final int EMPTY = 0xff142027, FRAME = 0xff9c8862;
    private static final List<String> KINDS = List.of("bar", "segments", "counter", "target");
    private static final List<String> DEFAULT_GROUND_RINGS = List.of(
            "ravager_momentum", "rider_inertia",
            "piglin_brute_rage", "blaze_heat", "piglin_battle_gold", "panda_tai_chi",
            "jockey_mount_hp", "jockey_courage", "drowned_grey", "vindicator_fury");
    private static final List<HudBounds> HUD_BOUNDS = new ArrayList<>();

    private HeroResourceBars() {}

    static List<Entry> parse(JsonObject snapshot) {
        if (!snapshot.has("heroResources") || !snapshot.get("heroResources").isJsonArray()) return List.of();
        List<Entry> result = new ArrayList<>();
        for (var raw : snapshot.getAsJsonArray("heroResources")) {
            if (result.size() >= 32) break;
            if (!raw.isJsonObject()) continue;
            try {
                var row = raw.getAsJsonObject();
                String id = ClientRoster.string(row, "id", ""), kind = ClientRoster.string(row, "kind", "bar");
                double maximum = number(row, "max", 0);
                if (id.isEmpty() || !KINDS.contains(kind) || maximum <= 0) continue;
                result.add(new Entry(id, ClientRoster.string(row, "name", id), kind,
                        Math.clamp(number(row, "value", 0), 0, maximum), maximum, ClientRoster.flag(row, "ready"),
                        color(ClientRoster.string(row, "color", "#83BDB4")), ClientRoster.string(row, "source", ""),
                        ClientRoster.flag(row, "primary"), !row.has("enabled") || ClientRoster.flag(row, "enabled"),
                        ClientRoster.string(row, "state", ""), Math.clamp(integer(row, "segmentCount", (int)Math.round(maximum)), 1, 12),
                        markers(row, "thresholds", maximum), markers(row, "tickSeparators", maximum), integer(row, "targetEntity", 0),
                        ClientRoster.string(row, "targetName", ""), ClientRoster.string(row, "targetHero", ""),
                        Math.max(0, integer(row, "remainingTicks", 0)), Math.max(0, integer(row, "durationTicks", 0)), ClientRoster.string(row, "statusKey", ""),
                        number(row, "bonusPercent", 0), number(row, "regenPer5", 0), number(row, "decayPer5", 0),
                        ClientRoster.string(row, "summary", ""), ClientRoster.string(row, "details", ""),
                        row.has("groundRing") ? ClientRoster.flag(row, "groundRing") : DEFAULT_GROUND_RINGS.contains(id)));
            } catch (RuntimeException invalidRow) {
                // One malformed optional resource must not discard the current combat attribute snapshot.
            }
        }
        return List.copyOf(result);
    }

    private static List<Entry> local(ClientStats.Snapshot state) {
        return state == null ? List.of() : state.heroResources().stream()
                .filter(entry -> !entry.kind().equals("target") && entry.targetEntity() <= 0).toList();
    }

    static Entry primary(ClientStats.Snapshot state) {
        if (state == null) return null;
        var rows = local(state);
        for (Entry entry : rows)
            if (entry.primary() || entry.source().contains("ArenaCombat.resource")) return entry;
        if (state.maxResource() <= 0) return rows.isEmpty() ? null : rows.getFirst();
        if (state.resourceType().equals("none")) return null;
        return new Entry("resource", StatPresentation.resourceName(state), "bar", state.resource(), state.maxResource(),
                false, nativeColor(state.resourceType()), "server snapshot resource", true, true, "", 1, List.of(), List.of(),
                0, "", "", 0, 0, "", 0, Math.max(0, state.resourceRegenPer5()), Math.max(0, -state.resourceRegenPer5()),
                "数值与恢复由服务端同步。", "", false);
    }

    /** Returns the hero resource entry that should render as a thin hollow arc-sweep ring under the player model, or null. */
    public static Entry groundRingEntry(ClientStats.Snapshot state) {
        if (state == null) return null;
        for (Entry entry : local(state)) {
            if (entry.groundRing() && entry.enabled() && entry.max() > 0) return entry;
        }
        return null;
    }

    /** Computes a foot-hugging ground ring radius from the hero's visual bounds and entity width. */
    public static double groundRingRadius(String hero, double entityBbWidth) {
        double width = entityBbWidth;
        var visual = HumanoidCostumes.visualBounds(hero);
        if (visual != null) width = Math.max(width, Math.max(visual.getXsize(), visual.getZsize()));
        return Math.clamp(width * 0.56, 0.46, 1.25);
    }

    static List<Entry> extras(ClientStats.Snapshot state) {
        Entry main = primary(state);
        return local(state).stream().filter(entry -> !entry.equals(main)).limit(3).toList();
    }

    static int extraHeight(ClientStats.Snapshot state, int rowHeight) { return extras(state).size() * rowHeight; }

    static void drawPrimary(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                            ClientStats.Snapshot state, boolean flash) {
        Entry main = primary(state);
        if (main == null) {
            resourceLabel(graphics, font, state != null && !state.synced() ? "资源同步中" : "无主资源",
                    x, y, width, height);
            return;
        }
        draw(graphics, font, x, y, width, height, main, state.hero(), flash);
    }

    static void drawExtras(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                           ClientStats.Snapshot state) {
        var rows = extras(state);
        for (int i = 0; i < rows.size(); i++)
            draw(graphics, font, x, y + i * (height + 1), width, height, rows.get(i), state.hero(), false);
    }

    static void draw(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                     Entry entry, String hero, boolean flash) {
        entry = authorizeTarget(entry);
        if (entry == null) return;
        Theme theme = theme(hero, entry);
        int frame = !entry.enabled() ? 0xff61726a : flash ? 0xffd95862 : entry.ready() ? theme.highlight() : FRAME;
        graphics.fill(x, y, x + width, y + height, frame);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, EMPTY);
        if (entry.id().equals("witch_brew")) {
            drawPotions(graphics, font, x, y, width, height, entry);
            return;
        }
        if (entry.id().equals(PillagerClient.MAGAZINE) && entry.state().equals("reload")) {
            double progress = entry.durationTicks() > 0 ? 1 - entry.remainingTicks() / (double)entry.durationTicks() : 0;
            int fill = (int)Math.round((width - 2) * Math.clamp(progress, 0, 1));
            if (fill > 0) graphics.fillGradient(x + 1, y + 1, x + 1 + fill, y + height - 1, 0xffd5c397, 0xff766246);
            resourceLabel(graphics, font, "换弹 " + SkeletonGuide.value(EngineClock.ticksToSeconds(entry.remainingTicks(), Minecraft.getInstance().level)) + "秒",
                    x, y, width, height);
            return;
        }
        if (entry.kind().equals("segments") || entry.kind().equals("counter")) {
            drawSegments(graphics, font, x, y, width, height, entry, theme);
            return;
        }
        int span = width - 2, fill = (int)Math.round(span * Math.clamp(entry.value() / entry.max(), 0, 1));
        if (theme.motif().equals("heat") && entry.thresholds().size() >= 2) {
            List<Double> cuts = new ArrayList<>(); cuts.add(0.0); cuts.addAll(entry.thresholds()); cuts.add(entry.max());
            int[] heat = {0xffffecd0, 0xfff5a644, 0xfff04d35};
            for (int i = 0; i + 1 < cuts.size(); i++) {
                int start = (int)Math.round(span * cuts.get(i) / entry.max());
                int boundary = (int)Math.round(span * cuts.get(i + 1) / entry.max());
                graphics.fill(x + 1 + start, y + 1, x + 1 + boundary, y + height - 1,
                        mix(heat[Math.min(i, 2)], EMPTY, .82f));
                int end = Math.min(fill, boundary);
                if (end > start) graphics.fillGradient(x + 1 + start, y + 1, x + 1 + end, y + height - 1,
                        heat[Math.min(i, 2)], mix(heat[Math.min(i, 2)], 0xff4c2025, .52f));
            }
        } else if (fill > 0) graphics.fillGradient(x + 1, y + 1, x + fill + 1, y + height - 1,
                flash ? 0xffc85a63 : theme.light(), flash ? 0xff6d2d35 : theme.dark());
        if (fill > 0) texture(graphics, x + 1, y + 1, fill, height - 2, theme);
        for (double threshold : entry.thresholds()) {
            int marker = x + 1 + (int)Math.round(span * threshold / entry.max());
            graphics.fill(marker, y + 1, marker + 1, y + height - 1, 0xdd10191d);
            graphics.fill(marker - 1, y, marker + 2, y + 2, theme.highlight());
        }
        for (double reference : entry.tickSeparators()) {
            int marker = x + 1 + (int)Math.round(span * reference / entry.max());
            for (int row = y + 2; row < y + height - 2; row += 3)
                graphics.fill(marker, row, marker + 1, row + 1, 0xbbd5d1bd);
        }
        resourceLabel(graphics, font, label(entry), x, y, width, height);
    }

    private static void resourceLabel(GuiGraphics g, Font font, String label, int x, int y, int width, int height) {
        if (height >= 12 && CombatPreferences.details() && MobaCamera.active())
            CombatPanels.fittedLabel(g, font, label, x + width / 2, y + height / 2, width - 4, 1.25f, 0xfff7f4e8);
        else CombatHud.centerFit(g, font, label, x + width / 2, y + Math.max(0, (height - 9) / 2), width - 4);
    }

    private static void drawSegments(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                                     Entry entry, Theme theme) {
        int count = entry.segmentCount();
        boolean magazine = entry.id().equals(PillagerClient.MAGAZINE), salvo = entry.id().equals(PillagerClient.SALVO);
        boolean dragon = entry.id().equals("ender_dragon_stance");
        int label = dragon ? Math.min(86, width / 2) : Math.min(62, width / 3), span = width - label - 4;
        String caption = magazine ? "弹 " + SkeletonGuide.value(entry.value()) + "/" + SkeletonGuide.value(entry.max())
                : salvo ? "炮 " + SkeletonGuide.value(entry.value()) + "/" + SkeletonGuide.value(entry.max())
                : dragon ? (entry.state().equals("perched") ? "栖落" : "翱翔") + " · 水晶 " + (int)entry.value() + "/2"
                : entry.name() + " " + SkeletonGuide.value(entry.value());
        CombatHud.centerFit(graphics, font, caption,
                x + label / 2 + 1, y + Math.max(0, (height - 9) / 2), label - 3);
        for (int i = 0; i < count; i++) {
            int left = x + label + 2 + span * i / count, right = x + label + 2 + span * (i + 1) / count - 1;
            boolean filled = magazine || salvo ? i >= count - (int)Math.round(entry.value() / entry.max() * count)
                    : entry.value() / entry.max() * count >= i + 1;
            int light = magazine || salvo ? i == count - 1 ? 0xffffc476 : salvo ? 0xffe87252 : 0xffd5e2e9 : theme.light();
            int dark = magazine || salvo ? i == count - 1 ? 0xffa83e35 : salvo ? 0xff9d4136 : 0xff7a8b9d : theme.dark();
            graphics.fill(left, y + 2, right, y + height - 2, filled ? dark : 0xff283234);
            if (filled) graphics.fillGradient(left + 1, y + 3, right - 1, y + height - 3, light, dark);
            if (dragon ? filled : entry.ready() && i == count - 1) {
                graphics.fill(left, y + 2, right, y + 3, theme.highlight());
                graphics.fill(left, y + height - 3, right, y + height - 2, theme.highlight());
            }
            String segMotif = magazine || salvo ? (i == count - 1 ? "finale" : "bolt")
                    : (theme.motif().equals("regeneration") && i == 1 ? "regeneration_2" : theme.motif());
            motif(graphics, (left + right) / 2, y + height / 2, Math.max(2, Math.min(4, (right - left) / 3)),
                    segMotif, filled ? light : 0xff53645c);
        }
    }

    private static final List<String> BREW_STATES = List.of("acid", "frost", "nectar");
    private static final List<String> BREW_NAMES = List.of("青萤", "凝霜", "蔷薇");
    private static final int[] BREW_TINTS = {0xff64e35b, 0xff6bcbff, 0xffff7ba9};

    private static void drawPotions(GuiGraphics graphics, Font font, int x, int y, int width, int height, Entry entry) {
        for (int i = 0; i < BREW_STATES.size(); i++) {
            int left = x + 1 + (width - 2) * i / 3;
            int right = x + 1 + (width - 2) * (i + 1) / 3 - 1;
            boolean selected = BREW_STATES.get(i).equals(entry.state());
            int light = selected ? entry.color() : mix(BREW_TINTS[i], EMPTY, .78f);
            graphics.fillGradient(left, y + 1, right, y + height - 1, light, mix(light, EMPTY, .72f));
            if (selected) {
                graphics.fill(left, y, right, y + 1, 0xffffedb4);
                graphics.fill(left, y + height - 1, right, y + height, 0xffffedb4);
            }
            resourceLabel(graphics, font, BREW_NAMES.get(i), left, y, right - left, height);
        }
    }

    static String label(Entry entry) {
        if (entry.id().equals("ender_dragon_stance"))
            return entry.name() + " · 末影水晶 " + (int)entry.value() + "/2";
        if (entry.id().equals("witch_brew")) return "当前魔药 · " + entry.name();
        if (entry.id().equals("panda_grit") || entry.id().equals("drowned_grey")
                || entry.id().equals("jockey_mount_hp") || entry.id().equals("jockey_courage")
                || entry.id().equals("rider_inertia") || entry.id().equals("ravager_momentum")
                || entry.id().equals("blaze_heat") || entry.id().equals("vindicator_fury")
                || entry.id().equals("piglin_brute_rage")) {
            String text = entry.name() + " " + Math.round(entry.value()) + "/" + Math.round(entry.max());
            String tier = switch (entry.state()) { case "cool" -> "低热"; case "hot" -> "高热"; case "overheat" -> "过热"; default -> ""; };
            if (!tier.isEmpty()) text += " " + tier;
            return entry.bonusPercent() == 0 ? text : text + " (+" + SkeletonGuide.value(entry.bonusPercent()) + "%)";
        }
        if (entry.id().equals("magma_rebirth")) {
            long seconds = Math.round(entry.max() - entry.value());
            return entry.name() + " · " + (seconds > 0 ? seconds + " 秒" : entry.enabled() ? "就绪" : "已封锁");
        }
        String text = entry.name() + " " + SkeletonGuide.value(entry.value()) + "/" + SkeletonGuide.value(entry.max());
        String tier = switch (entry.state()) { case "cool" -> "低热"; case "hot" -> "高热"; case "overheat" -> "过热"; default -> ""; };
        if (!tier.isEmpty()) text += " " + tier;
        return entry.bonusPercent() == 0 ? text : text + " (+" + SkeletonGuide.value(entry.bonusPercent()) + "%)";
    }

    private static void texture(GuiGraphics graphics, int x, int y, int width, int height, Theme theme) {
        int light = (theme.highlight() & 0xffffff) | 0x3a000000;
        for (int offset = 4; offset < width; offset += 9) {
            int center = x + offset;
            if (theme.motif().equals("momentum")) {
                graphics.fill(center - 2, y + height / 2 - 1, center, y + height / 2, light);
                graphics.fill(center, y + height / 2, center + 2, y + height / 2 + 1, light);
            } else if (theme.motif().equals("heat")) graphics.fill(center, y + Math.max(1, height / 2), center + 2, y + height - 1, light);
            else graphics.fill(center, y + 1, center + 1, y + Math.max(2, height - 1), light);
        }
    }

    private static void motif(GuiGraphics graphics, int x, int y, int size, String motif, int color) {
        switch (motif) {
            case "crystal" -> {
                for (int dy = -size; dy <= size; dy++) {
                    int half = (size - Math.abs(dy)) * 3 / 4;
                    graphics.fill(x - half, y + dy, x + half + 1, y + dy + 1, color);
                }
            }
            case "bolt" -> {
                graphics.fill(x, y - size, x + 1, y + size, color);
                graphics.fill(x - 1, y - size + 1, x + 2, y - size + 2, color);
            }
            case "finale" -> {
                graphics.fill(x - size, y, x + size + 1, y + 1, color);
                graphics.fill(x, y - size, x + 1, y + size + 1, color);
                graphics.fill(x - 1, y - 1, x + 2, y + 2, color);
            }
            case "feather" -> {
                for (int i = -size; i <= size; i++) graphics.fill(x + i, y - i, x + i + 1, y - i + 1, color);
                graphics.fill(x - 2, y - 1, x, y + 1, color); graphics.fill(x, y + 1, x + 2, y + 2, color);
            }
            case "yin" -> {
                graphics.fill(x - size, y - size, x, y + size, color);
                graphics.fill(x, y - size, x + size, y + size, 0xff252c2d);
                graphics.fill(x - 1, y - size + 1, x + 1, y, color);
                graphics.fill(x - 1, y, x + 1, y + size - 1, 0xff252c2d);
            }
            case "frost", "poison", "echo" -> {
                graphics.fill(x - size, y, x + size + 1, y + 1, color);
                graphics.fill(x, y - size, x + 1, y + size + 1, color);
                if (!motif.equals("echo")) {
                    graphics.fill(x - 2, y - 2, x - 1, y - 1, color);
                    graphics.fill(x + 2, y + 2, x + 3, y + 3, color);
                }
            }
            case "iron", "regeneration" -> {
                // Roman numeral I (top serif, bottom serif, single central vertical stem)
                graphics.fill(x - size, y - size, x + size, y - size + 1, color);
                graphics.fill(x - size, y + size - 1, x + size, y + size, color);
                graphics.fill(x - 1, y - size + 1, x + 1, y + size - 1, color);
            }
            case "regeneration_2" -> {
                // Roman numeral II (top serif, bottom serif, two parallel vertical stems for Mutant Zombie Frenzy slot 2!)
                graphics.fill(x - size, y - size, x + size, y - size + 1, color);
                graphics.fill(x - size, y + size - 1, x + size, y + size, color);
                graphics.fill(x - 2, y - size + 1, x - 1, y + size - 1, color);
                graphics.fill(x + 1, y - size + 1, x + 2, y + size - 1, color);
            }
            default -> {
                graphics.fill(x - size + 1, y - 1, x + size, y + 2, color);
                graphics.fill(x - 1, y - size + 1, x + 2, y + size, color);
            }
        }
    }

    static List<Component> tooltip(ClientStats.Snapshot state, boolean extra) {
        Entry main = primary(state);
        List<Entry> rows = extra ? extras(state) : main == null ? List.of() : List.of(main);
        List<Component> lines = new ArrayList<>();
        if (rows.isEmpty()) {
            lines.add(SkeletonGuide.text(state != null && !state.synced() ? "等待服务端同步职业资源" : "此职业没有主资源条", 0xa7b8b4));
            return lines;
        }
        for (Entry entry : rows) {
            lines.add(SkeletonGuide.text(label(entry), entry.color()));
            if (!entry.enabled()) lines.add(SkeletonGuide.text("当前被动未启用", 0xa7b8b4));
            else if (entry.ready() && !entry.id().startsWith("magma_") && !entry.id().equals("ender_dragon_stance"))
                lines.add(SkeletonGuide.text("资源条件已满足", 0xf5d785));
            boolean heat = state != null && state.resourceType().equals("heat");
            if (entry.regenPer5() > 0) lines.add(SkeletonGuide.colored((heat ? "当前升温 " : "当前恢复 ") + signed(entry.regenPer5()) + "/5秒", 0xe6e5d9));
            double decay = Math.max(Math.abs(entry.decayPer5()), Math.max(0, -entry.regenPer5()));
            if (decay > 0) lines.add(SkeletonGuide.colored((heat ? "自然散热 -" : "当前衰减 -") + SkeletonGuide.value(decay) + "/5秒", 0xe6e5d9));
            if (!entry.thresholds().isEmpty()) lines.add(SkeletonGuide.colored("分档刻度 " + String.join(" / ", entry.thresholds().stream().map(SkeletonGuide::value).toList()), 0xe6e5d9));
            if (!entry.tickSeparators().isEmpty()) lines.add(SkeletonGuide.colored("参考刻度 " + String.join(" / ", entry.tickSeparators().stream().map(SkeletonGuide::value).toList()) + "（不是强化阈值）", 0xc7cbbd));
            double remaining = remainingTicks(entry);
            if (remaining > 0) lines.add(SkeletonGuide.colored("剩余 " + SkeletonGuide.value(EngineClock.ticksToSeconds(remaining, Minecraft.getInstance().level)) + " 秒", 0xe6e5d9));
            if (!entry.summary().isEmpty()) lines.add(SkeletonGuide.colored(entry.summary(), 0xe6e5d9));
            if (!entry.details().isEmpty()) for (String line : entry.details().split("\\n")) lines.add(SkeletonGuide.colored(line, 0xbacac3));
        }
        return lines;
    }

    static void resetHudBounds() { HUD_BOUNDS.clear(); }
    static void hudBounds(double x, double y, double width, double height) { HUD_BOUNDS.add(new HudBounds(x, y, width, height)); }
    static boolean hudContains(double x, double y) { return HUD_BOUNDS.stream().anyMatch(bounds -> bounds.contains(x, y)); }

    static void hoverSimple(GuiGraphics graphics, Minecraft client, ClientStats.Snapshot state,
                            double primaryX, double primaryY, double width, double height, double extraX, double extraY,
                            double extraWidth, double extraHeight) {
        if (!CombatPanels.cursorAvailable() || SkeletonClient.skillInputHeld()) return;
        double x = client.mouseHandler.xpos() * graphics.guiWidth() / Math.max(1.0, client.getWindow().getScreenWidth());
        double y = client.mouseHandler.ypos() * graphics.guiHeight() / Math.max(1.0, client.getWindow().getScreenHeight());
        boolean extra = new HudBounds(extraX, extraY, extraWidth, extraHeight).contains(x, y);
        if (!extra && !new HudBounds(primaryX, primaryY, width, height).contains(x, y)) return;
        var tooltip = components(tooltip(state, extra), client.font, graphics.guiWidth());
        graphics.nextStratum();
        graphics.renderTooltip(client.font, tooltip, (int)x, (int)y, DefaultTooltipPositioner.INSTANCE, null);
    }

    static List<ClientTooltipComponent> components(List<Component> lines, Font font, int screenWidth) {
        int width = Math.min(320, Math.max(60, screenWidth - 24));
        return lines.stream().flatMap(line -> font.split(line, width).stream()).map(ClientTooltipComponent::create).toList();
    }

    private static Theme theme(String hero, Entry entry) {
        String motif = switch (hero) {
            case "ravager", "skeleton_horse_rider" -> "momentum";
            case "blaze" -> "heat";
            case "piglin" -> "gold";
            case "panda" -> "yin";
            case "chicken_jockey" -> "feather";
            case "stray" -> "frost";
            case "ender_dragon" -> "crystal";
            case "mutant_zombie" -> "regeneration";
            case "iron_golem" -> "iron";
            default -> "resource";
        };
        int light = entry.enabled() ? entry.color() : mix(entry.color(), 0xff5d6d65, .75f);
        int dark = mix(light, 0xff111d25, .57f), highlight = mix(light, 0xfffff1c5, .55f);
        return new Theme(dark, light, highlight, motif);
    }

    private static int nativeColor(String type) {
        return switch (type) { case "mana" -> 0xff67b8e3; case "energy" -> 0xffe4c660; case "rage" -> 0xffe77a6a;
            case "heat" -> 0xffffb34c; default -> 0xff83bdb4; };
    }
    private static int mix(int start, int end, float amount) { return ARGB.srgbLerp(amount, start, end); }
    private static double remainingTicks(Entry entry) {
        if (entry.statusKey().isEmpty()) return entry.remainingTicks();
        var client = Minecraft.getInstance();
        if (client.player == null) return 0;
        int entity = entry.targetEntity() > 0 ? entry.targetEntity() : client.player.getId();
        double remaining = entry.targetEntity() > 0 ? ClientStatusCounts.privateRemainingTicks(entity, entry.statusKey())
                : ClientStatusCounts.remainingTicks(entity, entry.statusKey());
        return Math.max(0, remaining
                - client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }
    private static Entry authorizeTarget(Entry entry) {
        if (!entry.kind().equals("target") && entry.targetEntity() <= 0) return entry;
        String key = entry.statusKey().isEmpty() ? entry.id() : entry.statusKey();
        int count = ClientStatusCounts.privateCount(entry.targetEntity(), key);
        int maximum = ClientStatusCounts.privateMaximum(entry.targetEntity(), key);
        if (count <= 0 || maximum <= 1) return null;
        return new Entry(entry.id(), entry.name(), entry.kind(), count, maximum, false, entry.color(), entry.source(),
                false, true, entry.state(), Math.min(maximum, 12), entry.thresholds(), entry.tickSeparators(),
                entry.targetEntity(), entry.targetName(), entry.targetHero(), entry.remainingTicks(), entry.durationTicks(), key,
                entry.bonusPercent(), entry.regenPer5(), entry.decayPer5(), entry.summary(), entry.details(), false);
    }
    private static String signed(double value) { return (value >= 0 ? "+" : "") + SkeletonGuide.value(value); }
    private static double number(JsonObject row, String key, double fallback) {
        double value = ClientRoster.number(row, key, fallback); return Double.isFinite(value) ? value : fallback;
    }
    private static int integer(JsonObject row, String key, int fallback) {
        return (int)Math.clamp(number(row, key, fallback), Integer.MIN_VALUE, Integer.MAX_VALUE);
    }
    private static List<Double> markers(JsonObject row, String key, double maximum) {
        if (!row.has(key) || !row.get(key).isJsonArray()) return List.of();
        List<Double> result = new ArrayList<>();
        for (var raw : row.getAsJsonArray(key)) {
            if (result.size() >= 8) break;
            if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) continue;
            double value = raw.getAsDouble();
            if (Double.isFinite(value) && value > 0 && value < maximum && !result.contains(value)) result.add(value);
        }
        result.sort(Comparator.naturalOrder());
        return List.copyOf(result);
    }
    private static int color(String value) {
        try { return 0xff000000 | Integer.parseUnsignedInt(value.replace("#", ""), 16) & 0xffffff; }
        catch (NumberFormatException ignored) { return 0xff83bdb4; }
    }
}
