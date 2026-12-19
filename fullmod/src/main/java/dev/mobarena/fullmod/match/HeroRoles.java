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
            entry("bee", new Profile("辅助·软辅", "飞进花圃，撑盾补血", "support", "mid")),
            entry("blaze", new Profile("法师·炮台", "过载耗炉棒，再喷火浪", "mid", "bot")),
            entry("bogged", new Profile("射手·毒伤", "棘箭续毒，三层开大", "bot", "mid")),
            entry("breeze", new Profile("法师·游击", "风暴击飞，再次穿阵", "mid", "jungle")),
            entry("camel_husk", new Profile("坦克·硬辅", "行帐随身，沿途送盾", "support", "top")),
            entry("cave_spider", new Profile("刺客·毒伤", "毒满四层，疾行再咬", "jungle", "mid")),
            entry("charged_creeper", new Profile("坦克·开团", "突进感电，放电眩晕", "jungle", "top", "support")),
            entry("creeper", new Profile("坦克·法伤", "喷烟致盲，引爆补火药", "top", "jungle")),
            entry("creaking", new Profile("坦克·伏击", "直视减速，转身恐惧", "jungle", "top")),
            entry("drowned", new Profile("辅助·软辅", "潮中引雷，末击救人", "support", "top")),
            entry("elder_guardian", new Profile("辅助·硬辅", "触礁降攻速，死光缴械", "support", "top")),
            entry("ender_dragon", new Profile("法师·变形", "龙息留晶，翼岚击飞", "mid", "top", "jungle")),
            entry("enderman", new Profile("刺客·突袭", "背刺耗印，换人连刺", "mid", "jungle")),
            entry("endermite", new Profile("刺客·追猎", "敌人贴墙，普攻蚀甲", "jungle", "mid")),
            entry("evoker", new Profile("法师·召唤", "普攻刻印，恼鬼追击", "mid", "support")),
            entry("ghast", new Profile("法师·爆发", "魂火命中缩短魂阵冷却", "mid", "bot")),
            entry("giant", new Profile("坦克·重装", "踏入足印，重掌降攻速", "top", "support")),
            entry("guardian", new Profile("法师·持续", "锁定四轮，站定禁锢", "mid", "bot")),
            entry("hoglin", new Profile("战士·冲阵", "墙边撞晕，破甲钳制", "jungle", "top")),
            entry("husk", new Profile("战士·消耗", "普攻重伤，流沙禁锢", "top", "jungle")),
            entry("illusioner", new Profile("射手·幻术", "压低攻速，镜阵禁锢", "bot", "mid")),
            entry("iron_golem", new Profile("坦克·硬辅", "负伤震击，护友自疗", "support", "top")),
            entry("killer_rabbit", new Profile("刺客·收割", "蹬踏裂口，借力再扑", "jungle", "mid")),
            entry("magma_cube", new Profile("坦克·先锋", "点燃再砸，重燃熔核", "jungle", "top")),
            entry("mutant_zombie", new Profile("坦克·突阵", "双层狂化，蓄满再砸", "top", "jungle")),
            entry("panda", new Profile("战士·反击", "挨打蓄劲，喷嚏护友", "top", "support")),
            entry("parched", new Profile("射手·狙击", "远射虚弱，日蚀缴械", "bot", "mid")),
            entry("phantom", new Profile("刺客·游走", "标记再催眠，俯冲破梦", "jungle", "mid")),
            entry("piglin", new Profile("射手·战术", "悬赏破甲，赚金连射", "bot", "mid")),
            entry("piglin_brute", new Profile("战士·破阵", "挥斧碎盾，高怒封被动", "top", "jungle")),
            entry("pillager", new Profile("射手·爆发", "空仓滑步，补回两发", "bot", "mid")),
            entry("ravager", new Profile("坦克·硬辅", "撞墙眩晕，咆哮恐惧", "support", "jungle", "top")),
            entry("shulker", new Profile("辅助·硬辅", "星螺减速，击飞送盾", "support", "top")),
            entry("silverfish", new Profile("辅助·干扰", "啃咬致枯竭，地陷聚敌", "support", "jungle")),
            entry("skeleton", new Profile("射手·持续", "游射回镖命中得盾", "bot", "mid")),
            entry("skeleton_horse_rider", new Profile("战士·突进", "远掷提速，矛尖破甲", "jungle", "top")),
            entry("slime", new Profile("坦克·硬辅", "拾回凝胶，弹掌推人", "support", "jungle", "top")),
            entry("spider", new Profile("刺客·伏击", "伏击标记，双网缠敌", "jungle", "mid")),
            entry("spider_jockey", new Profile("射手·控制", "网箭减速，折返禁锢", "bot", "jungle")),
            entry("stray", new Profile("射手·消耗", "吹到墙边，寒矢定身", "bot", "mid")),
            entry("vex", new Profile("刺客·穿阵", "虚化接交剪，提升攻速", "jungle", "mid")),
            entry("vindicator", new Profile("战士·斩杀", "正面嘲讽，背身破甲", "top", "jungle")),
            entry("warden", new Profile("坦克·控制", "两层声纹，撼地得盾", "top", "support", "jungle")),
            entry("witch", new Profile("辅助·软辅", "下毒接普攻，加快配药", "support", "mid")),
            entry("wither", new Profile("法师·消耗", "续上凋零，曲终恐惧", "mid", "top")),
            entry("wither_skeleton", new Profile("战士·决斗", "凋零未消，残血处决", "top", "jungle")),
            entry("zoglin", new Profile("战士·狂战", "战吼耗血，撕咬夺回", "top", "jungle")),
            entry("zombie", new Profile("战士·重装", "尸噬破甲，尸群围攻", "top", "jungle")),
            entry("zombie_horse", new Profile("战士·疾行", "留足能量，践踏再冲", "jungle", "top")),
            entry("zombie_nautilus", new Profile("法师·控场", "站在阵内，穿潮封位移", "mid", "support")),
            entry("zombie_villager", new Profile("辅助·软辅", "失血越多，药效越强", "support", "mid")),
            entry("zombified_piglin", new Profile("战士·追击", "受击记仇，金链拉回", "top", "jungle"))
    );
    private static final Profile OTHER = new Profile("自由", "自由选择分路");

    private HeroRoles() {}

    private static Profile profile(String heroId) {
        return heroId == null ? OTHER : PROFILES.getOrDefault(heroId, OTHER);
    }

    public static List<String> lanes(String heroId) {
        return profile(heroId).lanes();
    }

    /** Single-lane recommendations keep dedicated supports, including tank initiators, in support builds. */
    public static String bridgeRole(String heroId) {
        return lanes(heroId).indexOf("support") == 0 ? "support" : "mid";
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
