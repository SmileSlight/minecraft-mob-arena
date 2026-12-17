package dev.mobarena.fullmod.match;

import java.util.List;
import java.util.Set;

/** Shared display values. Only the server can award or spend permanent gold. */
public final class HubCatalog {
    public static final int WIN_GOLD = 200;
    public static final int LOSS_GOLD = 120;
    public static final int STAR_GOLD = 40;
    public static final int FIRST_WIN_GOLD = 300;
    public static final int PARKOUR_GOLD = 50;
    public static final int WEEKLY_CAP = 7000;
    public static final int BLIND_PRICE = 500;
    public static final int MASTERY_MAX = 5;
    private static final int[] MASTERY_GAMES = {0, 1, 3, 7, 15, 30};

    /** Top, jungle, mid, bot and support. These heroes stay permanently available. */
    public static final Set<String> STARTERS = Set.of("zombie", "ravager", "ghast", "skeleton", "bee");
    private static final Set<String> BASIC = Set.of("piglin_brute", "creeper", "iron_golem", "guardian",
            "spider", "slime", "stray", "zombified_piglin",
            "giant", "vindicator", "husk", "bogged", "hoglin");
    private static final Set<String> ADVANCED = Set.of("ender_dragon", "enderman", "phantom", "pillager",
            "piglin", "skeleton_horse_rider", "spider_jockey", "silverfish", "mutant_zombie", "elder_guardian",
            "shulker", "breeze", "evoker", "illusioner", "vex", "zombie_nautilus");

    public static final List<String> SKINS = List.of("default", "chroma", "epic", "legend");
    public record Frame(String id, String name, int primary, int secondary) {}
    public static final List<Frame> FRAMES = List.of(
            new Frame("default", "启程", 0x879bad, 0xc6d5df),
            new Frame("sunrise", "曦光王冠", 0xf5aa36, 0xffefaa),
            new Frame("tide", "潮汐之眼", 0x158eb8, 0x8bffed),
            new Frame("thorn", "夜棘玫瑰", 0xc73567, 0xffa396),
            new Frame("pearl", "末影星环", 0x8c53dd, 0x79ffe1),
            new Frame("jade", "翠竹听风", 0x389579, 0xd5ff9c),
            new Frame("ember", "熔火锻炉", 0xf55520, 0xffde76),
            new Frame("frost", "霜羽之誓", 0x73bbf5, 0xe3ffff),
            new Frame("storm", "雷霆律动", 0x7466f0, 0xffdc5f),
            new Frame("honey", "琥珀蜂巢", 0xd98426, 0xffeb85),
            new Frame("moon", "月白流银", 0x89a4c7, 0xf6f3ff),
            new Frame("orchid", "紫晶花庭", 0xa365dd, 0xffb0ea),
            new Frame("reef", "珊瑚绮梦", 0xec8277, 0x8ef3ea),
            new Frame("sculk", "幽匿回声", 0x1e7487, 0x66ffca),
            new Frame("dusk", "长夜余晖", 0xbd4ca1, 0xffbd77),
            new Frame("obsidian", "曜石龙鳞", 0x8450ab, 0xe2c6ff),
            new Frame("aurora", "极光之翼", 0x477eed, 0xa1ffab));

    private HubCatalog() {}

    public static Frame frame(String id) {
        for (var frame : FRAMES) if (frame.id().equals(id)) return frame;
        return FRAMES.getFirst();
    }

    public static int heroPrice(String hero) {
        if (STARTERS.contains(hero)) return 0;
        if (BASIC.contains(hero)) return 1500;
        return ADVANCED.contains(hero) ? 7000 : 4500;
    }

    public static int skinPrice(String skin) {
        return switch (skin) {
            case "chroma" -> 3500;
            case "epic" -> 13500;
            case "legend" -> 25000;
            default -> 0;
        };
    }

    public static String skinName(String skin) {
        return switch (skin) {
            case "chroma" -> "炫彩";
            case "epic" -> "史诗";
            case "legend" -> "传说";
            default -> "原初";
        };
    }

    public static int masteryThreshold(int level) {
        return MASTERY_GAMES[Math.clamp(level, 0, MASTERY_MAX)];
    }

    public static int mastery(int games) {
        int level = 0;
        while (level < MASTERY_MAX && games >= MASTERY_GAMES[level + 1]) level++;
        return level;
    }
}
