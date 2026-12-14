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
            entry("bee", new Profile("辅助·软辅", "花圃治疗，振翅救援", "support", "mid")),
            entry("blaze", new Profile("法师·炮台", "蓄热连射，排热自保", "mid", "bot")),
            entry("cave_spider", new Profile("刺客·毒伤", "毒网追猎，瓦解回复", "jungle", "mid")),
            entry("charged_creeper", new Profile("坦克·开团", "感电突进，交雷聚敌", "jungle", "top", "support")),
            entry("creeper", new Profile("坦克·法伤", "蓄爆逼位，十字封路", "top", "jungle")),
            entry("drowned", new Profile("辅助·软辅", "拖拽留人，潮盾净化", "support", "top")),
            entry("elder_guardian", new Profile("辅助·硬辅", "围礁封路，漩眼聚敌", "support", "top")),
            entry("ender_dragon", new Profile("法师·变形", "空中烧灼，落地搏杀", "top", "mid", "jungle")),
            entry("enderman", new Profile("刺客·突袭", "印记闪击，虚影折返", "mid", "jungle")),
            entry("ghast", new Profile("法师·爆发", "真假火弹，远距轰炸", "mid", "bot")),
            entry("guardian", new Profile("法师·持续", "聚焦破抗，折射追击", "mid", "bot")),
            entry("iron_golem", new Profile("坦克·硬辅", "铁腕钳制，拦截护卫", "support", "top")),
            entry("killer_rabbit", new Profile("刺客·收割", "扑咬裂伤，残血追斩", "jungle", "mid")),
            entry("magma_cube", new Profile("坦克·先锋", "越墙点燃，重砸留人", "jungle", "top")),
            entry("mutant_zombie", new Profile("坦克·突阵", "投石起手，连续跳砸", "top", "jungle")),
            entry("panda", new Profile("战士·反击", "翻滚击飞，架势反震", "top", "support")),
            entry("phantom", new Profile("刺客·游走", "越墙催眠，俯冲破梦", "jungle", "mid")),
            entry("piglin", new Profile("射手·战术", "悬赏破甲，易物变招", "bot", "mid")),
            entry("piglin_brute", new Profile("战士·破阵", "碎盾破甲，狂怒强冲", "top", "jungle")),
            entry("pillager", new Profile("射手·爆发", "四发换膛，烟幕架炮", "bot", "mid")),
            entry("ravager", new Profile("坦克·硬辅", "蓄势奔袭，撞墙合围", "jungle", "support", "top")),
            entry("silverfish", new Profile("辅助·干扰", "贴墙隐蔽，抽取资源", "support", "jungle")),
            entry("skeleton", new Profile("射手·持续", "折返消耗，架弓反制", "bot", "mid")),
            entry("skeleton_horse_rider", new Profile("战士·突进", "策马蓄势，冲阵带离", "jungle", "top")),
            entry("slime", new Profile("坦克·硬辅", "跃击开团，弹掌拆阵", "support", "jungle", "top")),
            entry("spider", new Profile("刺客·伏击", "假身诱敌，血网缚足", "jungle", "mid")),
            entry("spider_jockey", new Profile("射手·控制", "封路缚网，追击连射", "bot", "jungle")),
            entry("stray", new Profile("射手·消耗", "远距霜矢，冰墙分割", "bot", "mid")),
            entry("warden", new Profile("坦克·控制", "循声强拽，贯岩音爆", "top", "support", "jungle")),
            entry("wither", new Profile("法师·消耗", "凋零侵蚀，三首齐射", "mid", "top")),
            entry("wither_skeleton", new Profile("战士·决斗", "重伤压制，卸刃反斩", "top", "jungle")),
            entry("zombie", new Profile("战士·重装", "低血续战，尸潮压线", "top", "jungle")),
            entry("zombified_piglin", new Profile("战士·追击", "血仇加速，金链索敌", "top", "jungle"))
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
