package dev.mobarena.fullmod.match;

import java.util.List;
import java.util.Map;
import static java.util.Map.entry;

/** Draft recommendations only. A hero's lane preferences never restrict a flex pick. */
public final class HeroRoles {
    private record Profile(String role, String specialty, List<String> lanes) {
        Profile(String role, String specialty, String... lanes) {
            this(role, specialty, List.of(lanes));
        }
    }

    private static final Map<String, Profile> PROFILES = Map.ofEntries(
            entry("bee", new Profile("辅助·软辅", "花圃群疗，尾针护友", "support", "mid")),
            entry("blaze", new Profile("法师·炮台", "高热增伤，喷火破抗", "mid", "bot")),
            entry("cave_spider", new Profile("刺客·毒伤", "毒网追猎，满毒重伤", "jungle", "mid")),
            entry("charged_creeper", new Profile("坦克·开团", "突进感电，雷阵聚敌", "jungle", "top", "support")),
            entry("creeper", new Profile("坦克·法伤", "蓄爆逼位，增压破抗", "top", "jungle")),
            entry("drowned", new Profile("辅助·软辅", "掷锚牵敌，潮盾群疗", "support", "top")),
            entry("elder_guardian", new Profile("辅助·硬辅", "礁牢封路，漩涡群疗", "support", "top")),
            entry("ender_dragon", new Profile("法师·变形", "龙息裂晶，落地撕咬", "mid", "top", "jungle")),
            entry("enderman", new Profile("刺客·突袭", "闪身背刺，留影折返", "mid", "jungle")),
            entry("ghast", new Profile("法师·爆发", "引燃破抗，魂火三连", "mid", "bot")),
            entry("guardian", new Profile("法师·持续", "移动引导，棱光折射", "mid", "bot")),
            entry("iron_golem", new Profile("坦克·硬辅", "举盾拦弹，铁腕压制", "support", "top")),
            entry("killer_rabbit", new Profile("刺客·收割", "连扑撕咬，残血处决", "jungle", "mid")),
            entry("magma_cube", new Profile("坦克·先锋", "双跃点燃，重砸眩晕", "jungle", "top")),
            entry("mutant_zombie", new Profile("坦克·突阵", "投石眩晕，三连跳砸", "top", "jungle")),
            entry("panda", new Profile("战士·反击", "蓄劲回血，竹阵反击", "top", "support")),
            entry("phantom", new Profile("刺客·游走", "星尘催眠，俯冲破梦", "jungle", "mid")),
            entry("piglin", new Profile("射手·战术", "金粒易物，悬赏连射", "bot", "mid")),
            entry("piglin_brute", new Profile("战士·破阵", "碎盾积怒，冲锋破阵", "top", "jungle")),
            entry("pillager", new Profile("射手·爆发", "烟幕显形，末弹暴击", "bot", "mid")),
            entry("ravager", new Profile("坦克·硬辅", "撞墙眩晕，双兽夹击", "support", "jungle", "top")),
            entry("silverfish", new Profile("辅助·干扰", "吸能沉默，虫群护友", "support", "jungle")),
            entry("skeleton", new Profile("射手·持续", "远射加速，架弓反击", "bot", "mid")),
            entry("skeleton_horse_rider", new Profile("战士·突进", "满势破甲，冲锋携敌", "jungle", "top")),
            entry("slime", new Profile("坦克·硬辅", "弹床护友，分裂跳砸", "support", "jungle", "top")),
            entry("spider", new Profile("刺客·伏击", "蛛丝救援，假身伏击", "jungle", "mid")),
            entry("spider_jockey", new Profile("射手·控制", "网箭禁锢，追猎连射", "bot", "jungle")),
            entry("stray", new Profile("射手·消耗", "霜箭减速，冰墙分割", "bot", "mid")),
            entry("warden", new Profile("坦克·控制", "声纹索敌，音爆穿墙", "top", "support", "jungle")),
            entry("wither", new Profile("法师·消耗", "凋零回血，三首齐射", "mid", "top")),
            entry("wither_skeleton", new Profile("战士·决斗", "环斩回血，格挡反击", "top", "jungle")),
            entry("zombie", new Profile("战士·重装", "残血续战，尸潮压线", "top", "jungle")),
            entry("zombified_piglin", new Profile("战士·追击", "金链索敌，击杀返能", "top", "jungle"))
    );
    private static final Profile OTHER = new Profile("自由", "自由选择分路");

    private HeroRoles() {}

    private static Profile profile(String heroId) {
        return heroId == null ? OTHER : PROFILES.getOrDefault(heroId, OTHER);
    }

    public static List<String> lanes(String heroId) {
        return profile(heroId).lanes();
    }

    public static String role(String heroId) {
        return profile(heroId).role();
    }

    public static String profession(String heroId) {
        String role = role(heroId);
        int suffix = role.indexOf('·');
        return suffix == -1 ? role : role.substring(0, suffix);
    }

    public static String specialty(String heroId) {
        return profile(heroId).specialty();
    }

    public static String laneName(String key) {
        if (key == null) return "补位";
        return switch (key) {
            case "top" -> "上路";
            case "jungle" -> "打野";
            case "mid" -> "中路";
            case "bot" -> "下路";
            case "support" -> "辅助";
            default -> "补位";
        };
    }
}
