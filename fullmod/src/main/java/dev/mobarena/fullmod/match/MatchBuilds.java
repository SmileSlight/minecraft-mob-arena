package dev.mobarena.fullmod.match;

import dev.mobarena.fullmod.match.MatchItems.Item;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Advice only. Both purchases and recipe credits are still checked against the server inventory. */
public final class MatchBuilds {
    private MatchBuilds() {}

    public record Advice(String style, List<Item> core, List<Item> parts, List<Item> alternatives,
                         Item target, Item selection) {}

    private record Route(String style, String core, String alternatives) {}

    private static Route route(String hero, String lane) {
        boolean jungle = "jungle".equals(lane), support = "support".equals(lane);
        if (support) {
            switch (hero) {
                case "bee", "drowned" -> {
                    return new Route("治疗与护盾", "bloom courier shell lantern altar bramble", "drums waystone beacon");
                }
                case "silverfish" -> {
                    return new Route("游走控场", "beacon courier rime waystone lantern haven", "quartz orbit frostguard");
                }
                case "elder_guardian" -> {
                    return new Route("控场援护", "waystone reef lantern rime beacon haven", "bastion scale drums");
                }
            }
            if ("坦克".equals(HeroRoles.profession(hero)) || "战士".equals(HeroRoles.profession(hero)))
                return new Route("开团与保护", "waystone march bastion drums frostguard scale", "lantern oak beacon");
        }
        return switch (hero) {
            case "skeleton", "spider_jockey" -> jungle
                    ? new Route("追猎连射", "quiver runner bloodmoon sunwing falcon siege", "crosswind hound rally")
                    : new Route("持续暴击", "sunwing runner falcon bloodmoon crosswind siege", "quiver duelist hound");
            case "piglin" -> new Route("破甲连射", "quiver runner siege sunwing falcon harvest", "night crosswind hound");
            case "pillager" -> new Route("单发爆发", "night gale siege falcon harvest tempest", "duelist hound rally");
            case "stray" -> new Route("穿甲消耗", "night courier quiver sunwing falcon siege", "tempest harvest hound");
            case "blaze", "wither" -> new Route("法穿消耗", "prism tide orbit comet eclipse thorn", "mist meteor rime");
            case "ghast" -> new Route("远程爆发", "river tide prism comet ink orbit", "moonpool mist meteor");
            case "guardian" -> new Route("持续施法", "river tide ink orbit prism comet", "moonpool eclipse meteor");
            case "bee", "drowned" -> new Route("法强与续航", "river tide bloom prism shell comet", "altar lantern rime");
            case "ender_dragon" -> "mid".equals(lane)
                    ? new Route("龙息爆发", "river tide thorn prism comet ink", "rime meteor eclipse")
                    : new Route("变形缠斗", "rime reef thorn eclipse meteor mantle", "moonpool prism bastion");
            case "cave_spider", "silverfish" -> new Route("法术游猎", "thorn tide prism orbit ink eclipse", "rime meteor mist");
            case "enderman", "phantom", "killer_rabbit", "spider" -> jungle
                    ? new Route("游走收割", "tempest gale night harvest siege hound", "rally bloodmoon duelist")
                    : new Route("穿甲突袭", "night courier siege tempest harvest hound", "duelist rally bloodmoon");
            case "creeper", "charged_creeper", "magma_cube", "slime", "warden", "elder_guardian" -> jungle
                    ? new Route("追击开团", "rime march quartz bastion frostguard root", "scale thorn beacon")
                    : new Route("法伤前排", "bastion reef rime root thorn anvil", "mantle haven frostguard");
            case "mutant_zombie", "ravager", "iron_golem" -> new Route("重装突进",
                    "bastion march thornmail scale palisade frostguard", "anvil mantle quartz");
            case "zombie", "panda" -> new Route("近战续航", "harvest march rally bastion thornmail haven", "root duelist hound");
            default -> jungle
                    ? new Route("疾行破阵", "rally gale tempest harvest thornmail hound", "bastion night duelist")
                    : new Route("近战压制", "rally march harvest duelist hound night", "thornmail bastion tempest");
        };
    }

    private static boolean boots(Item item) {
        return item != null && item.category().equals("鞋靴");
    }

    private static List<Item> items(String ids) {
        return java.util.Arrays.stream(ids.split(" ")).map(MatchItems::find).toList();
    }

    public static Advice recommend(String hero, String lane, List<String> owned, int gold, int wards) {
        Route path = route(hero, lane);
        var core = new ArrayList<>(items(path.core));
        boolean room = owned.contains("");
        boolean hasBoots = false;
        for (String id : owned) {
            Item item = MatchItems.find(id);
            if (!boots(item)) continue;
            hasBoots = true;
            // Don't keep recommending a second, mutually exclusive pair.
            if (!item.parts().isEmpty()) core.set(1, item);
        }

        // Prefer combining usable components once slots run out, even for an off-build purchase.
        var alternatives = items(path.alternatives).stream().filter(i -> !owned.contains(i.id())).toList();
        Item target = null;
        var choices = new ArrayList<>(core);
        choices.addAll(alternatives);
        for (Item item : choices) {
            if (owned.contains(item.id())) continue;
            if (room || !MatchItems.recipe(item, owned).consumed().isEmpty()) { target = item; break; }
        }

        var missing = new LinkedHashSet<Item>();
        if (target != null && room) {
            var recipe = MatchItems.recipe(target, owned);
            var required = new ArrayList<>(target.parts());
            for (int slot : recipe.consumed()) required.remove(owned.get(slot));
            if (!required.isEmpty()) missing.add(MatchItems.find(required.getFirst()));
            if (!hasBoots && !recipe.consumed().isEmpty()) missing.add(MatchItems.find("boots"));
            for (String id : required) missing.add(MatchItems.find(id));
            if (!hasBoots) missing.add(MatchItems.find("boots"));
        }
        boolean ward = wards < MatchItems.WARD_LIMIT;
        var parts = new ArrayList<>(missing.stream().limit(ward ? 2 : 3).toList());
        if (ward) parts.add(MatchItems.find(MatchItems.CONTROL_WARD));
        Item selection = target;
        if (selection == null || gold < MatchItems.cost(selection, owned)) {
            for (Item part : parts) {
                if (part.price() <= gold && !part.id().equals(MatchItems.CONTROL_WARD)) { selection = part; break; }
            }
        }
        if (selection == null) selection = parts.isEmpty() ? core.getFirst() : parts.getFirst();
        return new Advice(path.style, List.copyOf(core), List.copyOf(parts), alternatives, target, selection);
    }
}
