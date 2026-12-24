package dev.mobarena.fullmod.match;

import dev.mobarena.fullmod.match.MatchItems.Item;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

/** Shared by the shop and bots. The server rechecks each order against its own inventory. */
public final class MatchBuilds {
    private MatchBuilds() {}

    public record Advice(String style, List<Item> core, List<Item> parts, List<Item> alternatives,
                         Item target, Item selection) {}

    // The second entry is footwear. The first alternative becomes a sixth legendary on bot lane.
    private record Route(String style, String core, String alternatives) {}

    private static Route support(String hero) {
        return switch (hero) {
            case "bee" -> new Route("花田群疗", "moonstone lucidity ardent redemption dawncore dreammaker",
                    "mikael flowing shurelya");
            case "witch", "zombie_villager" -> new Route("药剂救援", "moonstone lucidity flowing mikael redemption dreammaker",
                    "ardent dawncore shurelya");
            case "drowned" -> new Route("暗海斩杀",
                    "umbral swift youmuu edge_night serylda bloodsong", "serpent guardian_angel eclipse");
            case "zombie_nautilus", "elder_guardian" -> new Route("潮汐开团",
                    "locket mercury mandate zeke redemption sleigh", "vow mikael abyssal");
            case "shulker", "slime", "warden" -> new Route("控场保护",
                    "locket lucidity zeke vow abyssal sleigh", "randuin redemption kaenic");
            case "evoker", "guardian", "ghast" -> new Route("远程压制",
                    "mandate sorcerer liandry rylai horizon zaz", "shurelya morello zhonya");
            case "silverfish", "creeper", "vex", "cave_spider", "blaze", "magma_cube" -> new Route("游走控场",
                    "rylai swift shurelya liandry zhonya zaz", "abyssal locket morello");
            case "zombie_horse", "camel_husk", "iron_golem", "giant" -> new Route("护送后排",
                    "vow steelcaps locket redemption zeke celestial", "kaenic mikael randuin");
            default -> switch (HeroRoles.profession(hero)) {
                case "射手", "刺客" -> new Route("侦察破甲", "umbral swift youmuu edge_night serylda bloodsong",
                        "serpent guardian_angel eclipse");
                case "法师" -> new Route("消耗减速", "rylai sorcerer liandry morello zhonya zaz",
                        "shurelya horizon banshee");
                case "战士" -> new Route("突进缠斗", "cleaver steelcaps locket vow zeke bloodsong",
                        "deadman randuin kaenic");
                default -> new Route("先手开团", "locket mercury zeke vow deadman celestial",
                        "randuin thornmail redemption");
            };
        };
    }

    private static Route route(String hero, String lane) {
        if ("support".equals(lane)) return support(hero);
        boolean jungle = "jungle".equals(lane);
        return switch (hero) {
            case "skeleton", "spider_jockey" -> new Route("持续暴击",
                    "kraken berserker phantom_dancer infinity dominik bloodthirster", "collector scimitar guardian_angel");
            case "piglin" -> new Route("赏金收割",
                    "collector berserker rapidfire infinity dominik bloodthirster", "kraken scimitar guardian_angel");
            case "pillager" -> new Route("穿甲狙击",
                    "collector lucidity infinity dominik bloodthirster guardian_angel", "youmuu scimitar edge_night");
            case "parched" -> new Route("双铳弹幕",
                    "collector lucidity youmuu dominik infinity bloodthirster", "guardian_angel scimitar edge_night");
            case "stray" -> new Route("冰矛消耗",
                    "eclipse lucidity youmuu serylda edge_night bloodthirster", "guardian_angel scimitar axiom");
            case "bogged" -> new Route("毒针穿透",
                    "kraken berserker guinsoo hurricane terminus ruined_king", "wits_end scimitar guardian_angel");
            case "illusioner" -> new Route("幻步叠刃",
                    "ruined_king berserker hurricane guinsoo terminus bloodthirster", "guardian_angel scimitar wits_end");
            case "evoker", "ghast" -> new Route("远程爆发",
                    "luden sorcerer horizon shadowflame deathcap void_staff", "zhonya banshee morello");
            case "guardian" -> new Route("持续射线",
                    "seraph sorcerer horizon liandry deathcap void_staff", "zhonya morello banshee");
            case "breeze" -> new Route("追风游击",
                    "luden sorcerer stormsurge cosmic deathcap void_staff", "zhonya banshee shadowflame");
            case "blaze", "wither" -> new Route("持续灼烧",
                    "liandry sorcerer rylai shadowflame void_staff deathcap", "zhonya morello banshee");
            case "bee", "witch", "zombie_villager" -> new Route("法术续航",
                    "blackfire lucidity moonstone liandry redemption deathcap", "zhonya flowing mikael");
            case "zombie_nautilus", "elder_guardian", "shulker" -> new Route("潮汐缠斗",
                    "roa mercury liandry abyssal zhonya riftmaker", "rylai visage frozen_heart");
            case "drowned" -> jungle
                    ? new Route("暗海游猎", "youmuu swift profane opportunity serylda edge_night",
                            "guardian_angel axiom serpent")
                    : new Route("暗海刺杀", "voltaic lucidity youmuu axiom serylda edge_night",
                            "guardian_angel serpent eclipse");
            case "ender_dragon" -> "mid".equals(lane)
                    ? new Route("龙息爆发", "luden sorcerer shadowflame horizon deathcap void_staff",
                            "zhonya banshee morello")
                    : new Route("变形缠斗", "roa mercury liandry riftmaker zhonya abyssal",
                            "cosmic jaksho visage");
            case "creeper" -> new Route("伏击吸魂",
                    "liandry sorcerer zhonya shadowflame void_staff deathcap", "banshee rylai cosmic");
            case "vex" -> new Route("突进爆破",
                    "rocketbelt sorcerer stormsurge shadowflame deathcap void_staff", "zhonya banshee cosmic");
            case "cave_spider", "silverfish" -> new Route("法术游猎",
                    "nashor sorcerer riftmaker lich_bane deathcap zhonya", "void_staff banshee morello");
            case "enderman", "phantom", "killer_rabbit", "spider", "endermite" -> jungle
                    ? new Route("游走收割", "youmuu swift profane opportunity serylda edge_night",
                            "guardian_angel axiom serpent")
                    : new Route("穿甲突袭", "voltaic lucidity youmuu axiom serylda edge_night",
                            "guardian_angel serpent eclipse");
            case "charged_creeper" -> new Route("雷爪缠斗",
                    "trinity mercury sundered visage sterak deadman", "titanic thornmail jaksho");
            case "magma_cube", "slime", "warden" -> new Route("法伤开团",
                    "sunfire mercury liandry abyssal randuin jaksho", "riftmaker thornmail visage");
            case "mutant_zombie", "ravager", "giant", "iron_golem", "creaking", "camel_husk" -> new Route("重装先锋",
                    "heartsteel steelcaps titanic kaenic randuin jaksho", "thornmail warmog deadman");
            case "zombie", "panda", "husk", "zoglin" -> new Route("近战续航",
                    "sundered mercury cleaver sterak visage dance", "titanic thornmail jaksho");
            case "skeleton_horse_rider", "zombie_horse", "hoglin" -> new Route("疾驰追击",
                    "trinity swift deadman sundered sterak force_nature", "cleaver randuin dance");
            case "vindicator", "piglin_brute" -> new Route("破甲终结",
                    "cleaver steelcaps stride sterak dance guardian_angel", "sundered force_nature visage");
            case "zombified_piglin", "wither_skeleton" -> new Route("单挑压制",
                    "eclipse mercury ravenous shojin dance sterak", "cleaver guardian_angel hullbreaker");
            default -> new Route("攻防兼备",
                    "trinity steelcaps sundered cleaver dance sterak", "visage randuin guardian_angel");
        };
    }

    private static String starter(String hero, String lane) {
        String role = HeroRoles.profession(hero);
        if ("support".equals(lane)) return "atlas";
        if ("jungle".equals(lane)) return switch (role) {
            case "坦克", "辅助" -> "pet_green";
            case "刺客" -> "pet_blue";
            default -> "pet_red";
        };
        return switch (hero) {
            case "guardian" -> "tear";
            case "creeper", "vex", "cave_spider", "silverfish", "blaze" -> "dark_seal";
            case "zombie_horse", "drowned" -> "doran_blade";
            case "zombie_nautilus", "elder_guardian", "shulker" -> "doran_shield";
            default -> switch (role) {
                case "法师", "辅助" -> "doran_ring";
                case "坦克" -> "doran_shield";
                default -> "doran_blade";
            };
        };
    }

    private static List<Item> items(String ids) {
        return Arrays.stream(ids.split(" ")).map(MatchItems::find).toList();
    }

    public static Advice recommend(String hero, String lane, List<String> owned, int gold, int wards) {
        return recommend(hero, lane, owned, gold, wards, "", false, false);
    }

    public static Advice recommend(String hero, String lane, List<String> owned, int gold, int wards,
                                   String boots, boolean bootSlot) {
        return recommend(hero, lane, owned, gold, wards, boots, bootSlot, false);
    }

    public static Advice recommend(String hero, String lane, List<String> owned, int gold, int wards,
                                   String boots, boolean bootSlot, boolean petDone) {
        var inventory = new ArrayList<>(owned);
        if (bootSlot) inventory.add(boots);
        Route path = route(hero, lane);
        var core = new ArrayList<>(items(path.core));
        var variants = new ArrayList<>(items(path.alternatives));
        String footwear = inventory.stream().filter(MatchItems::boot).findFirst().orElse("");
        if (!footwear.isEmpty() && !"boots".equals(footwear)) core.set(1, MatchItems.find(footwear));
        // The automatic stages aren't purchases. Retain a player's own final evolution.
        String wage = inventory.stream().filter(MatchItems::support).findFirst().orElse("");
        if ("support".equals(lane) && !wage.isEmpty() && !"bounty_world".equals(wage))
            core.set(core.size() - 1, MatchItems.find(wage));

        var order = new ArrayList<Item>();
        boolean opening = inventory.stream().allMatch(String::isEmpty);
        if ("support".equals(lane)) {
            if ("bounty_world".equals(wage)) order.add(core.getLast());
            else if (wage.isEmpty()) order.add(MatchItems.find("atlas"));
        } else if ("jungle".equals(lane)) {
            if (!petDone && inventory.stream().noneMatch(MatchItems::pet)) order.add(MatchItems.find(starter(hero, lane)));
        } else if (opening) order.add(MatchItems.find(starter(hero, lane)));

        order.addAll(core);
        if (bootSlot) {
            // The six-card row now shows six legendaries. Boots keep their place in purchase order.
            core.remove(1);
            core.add(variants.removeFirst());
            order.add(core.getLast());
        }
        var alternatives = variants.stream().filter(i -> !inventory.contains(i.id())).toList();
        order.addAll(alternatives);
        Item target = null;
        for (var item : order) {
            if (!inventory.contains(item.id()) && MatchItems.restriction(item.id(), inventory, lane).isEmpty()) {
                target = item;
                break;
            }
        }

        var options = new LinkedHashSet<Item>();
        if (target != null) {
            var recipe = MatchItems.recipe(target, inventory);
            var required = new ArrayList<>(target.parts());
            for (int slot : recipe.consumed()) required.remove(inventory.get(slot));
            if (!core.contains(target) && !alternatives.contains(target)) options.add(target);
            if (footwear.isEmpty() && !recipe.consumed().isEmpty() && !MatchItems.support(target.id()))
                options.add(MatchItems.find("boots"));
            for (String id : required) options.add(MatchItems.find(id));
            if (footwear.isEmpty() && !target.parts().isEmpty()) options.add(MatchItems.find("boots"));
        }
        options.removeIf(item -> !MatchItems.restriction(item.id(), inventory, lane).isEmpty());
        boolean ward = wards < MatchItems.WARD_LIMIT;
        Item selection = target;
        if (target != null && MatchItems.cost(target, inventory) > gold) {
            for (var part : options) {
                if (MatchItems.cost(part, inventory) <= gold) { selection = part; break; }
            }
        }
        var parts = new ArrayList<Item>(3);
        if (options.contains(selection)) parts.add(selection);
        for (var part : options) if (parts.size() < (ward ? 2 : 3) && !parts.contains(part)) parts.add(part);
        if (ward) parts.add(MatchItems.find(MatchItems.CONTROL_WARD));
        if (selection == null) selection = parts.isEmpty() ? core.getFirst() : parts.getFirst();
        return new Advice(path.style, List.copyOf(core), List.copyOf(parts), alternatives, target, selection);
    }
}
