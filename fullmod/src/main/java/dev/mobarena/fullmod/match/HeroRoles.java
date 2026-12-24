package dev.mobarena.fullmod.match;

import java.util.List;
import java.util.Map;
import static java.util.Map.entry;

/** Draft roles and preferred lanes, in descending priority. */
public final class HeroRoles {
    private record Profile(String role, String specialty, List<String> lanes) {
        Profile(String role, String specialty, String... lanes) {
            this(role, specialty, List.of(lanes));
        }
    }

    private static final Map<String, Profile> PROFILES = Map.ofEntries(
            entry("bee", new Profile("辅助·游走", "采花酿巢连环蜜刺定身，狂乱花粉乱阵", "support", "mid")),
            entry("blaze", new Profile("法师·战斗", "十二炉棒环身控温，火幕拉线与吸火护盾", "mid", "top")),
            entry("bogged", new Profile("射手·收割", "潜伏破隐连吹毒针，五层毒孢引爆蔓延", "bot", "jungle")),
            entry("breeze", new Profile("法师·爆发", "风弹火箭跳凌空俯冲，涡流风墙蓄弹反射", "mid", "jungle")),
            entry("camel_husk", new Profile("坦克·守护", "双峰战鞍同乘走射分伤，长冲沙暴开团", "support", "top")),
            entry("cave_spider", new Profile("刺客·游斗", "双生毒牙高频追击，墙间绊丝与凝视石化", "jungle", "mid")),
            entry("charged_creeper", new Profile("战士·重装", "叠雷链电奔雷撞晕，复咬回血雷神破阵", "top", "jungle")),
            entry("creaking", new Profile("坦克·突击", "暗藏树心异地重塑，背身盘根林魇恐惧", "jungle", "top")),
            entry("creeper", new Profile("法师·潜伏", "静默假身视野外恐惧，汲血与穿墙风暴", "jungle", "mid", "support")),
            entry("drowned", new Profile("辅助·刺客", "灰血潜潮蓄力钩矛，残影晕人与斩杀连刷", "support", "mid")),
            entry("elder_guardian", new Profile("辅助·控场", "挖掘疲劳延迟普攻，深渊凝滞减速弹道", "support", "top")),
            entry("ender_dragon", new Profile("法师·变形", "翱翔火球与栖落撕咬切换，水晶回能增伤", "top", "mid", "jungle")),
            entry("enderman", new Profile("刺客·突袭", "裂隙印记瞬移背刺，残影折返夜庭禁闪", "mid", "jungle")),
            entry("endermite", new Profile("刺客·突袭", "钻躯寄生免伤噬甲，折射骨针双段撕咬", "jungle", "mid")),
            entry("evoker", new Profile("法师·统御", "召唤恼鬼剑侍联动挥斩，尖牙禁锢图腾", "mid", "support")),
            entry("ghast", new Profile("法师·炮台", "可对轰重火球引爆丧钟，原地超远架炮", "mid", "bot")),
            entry("giant", new Profile("坦克·守护", "造山碎岩霰弹眩晕，黑曜岩门毁灭弹道", "top", "support")),
            entry("guardian", new Profile("法师·炮台", "部署海晶棱镜折射射线，聚变光束真伤", "mid", "bot")),
            entry("hoglin", new Profile("战士·突击", "獠牙过肩背摔撞墙，顶推与折返双冲锋", "jungle", "top")),
            entry("husk", new Profile("战士·重装", "重伤光环窃取敌疗，流沙漩涡遮蔽沙城", "top", "jungle")),
            entry("illusioner", new Profile("射手·灵动", "滑步走射叠刃撕裂，命运黑箱救投友军", "bot", "mid")),
            entry("iron_golem", new Profile("坦克·守护", "坚定铁域拦截突进，跨距守护天降击飞", "support", "top")),
            entry("killer_rabbit", new Profile("刺客·突袭", "四向动脉破绽真伤，三充飞扑锁喉处决", "jungle", "mid")),
            entry("magma_cube", new Profile("坦克·先锋", "致死分裂三核重聚，蓄力弹射熔渊连震", "jungle", "top")),
            entry("mutant_zombie", new Profile("坦克·重装", "倒地不死狂暴追击，活体擒抛霸体崩冲", "top", "jungle")),
            entry("panda", new Profile("战士·游斗", "承伤蓄满豪劲真伤崩拳，翠竹擂台困斗", "top", "support")),
            entry("parched", new Profile("射手·爆发", "换靶印记一铳双雕跳弹，焦土弹幕压阵", "bot")),
            entry("phantom", new Profile("刺客·突袭", "锁定残血孤立猎印，全场致盲夜袭掠夺", "jungle", "mid")),
            entry("piglin", new Profile("射手·赏金", "抛币悬赏跳弹必暴破甲，易物连发清算", "bot", "mid")),
            entry("piglin_brute", new Profile("战士·重装", "金斧碎盾转化真伤，免控战吼普攻续时", "top", "jungle")),
            entry("pillager", new Profile("射手·重弩", "四膛重弩散射终章礼炮，烟幕致盲缚地", "bot", "mid")),
            entry("ravager", new Profile("坦克·先锋", "奔行积蓄摧城冲势，钉墙重眩双兽合围", "jungle", "support", "top")),
            entry("shulker", new Profile("辅助·控场", "离体紫晶壳核发令，失重折跃奇点聚敌", "support", "mid")),
            entry("silverfish", new Profile("辅助·地脉", "潜地听声凿通穿墙暗道，引爆已损法力", "support", "jungle")),
            entry("skeleton", new Profile("射手·游侠", "远射接住回旋骨镖减冷却，格挡推进箭雨", "bot", "mid")),
            entry("skeleton_horse_rider", new Profile("战士·突击", "移速转化攻击力，移动旋戟雷阵全伤吸血", "jungle", "top")),
            entry("slime", new Profile("坦克·守护", "双充斥掌撞墙撞人双晕，聚敌团队弹床", "support", "jungle", "top")),
            entry("spider", new Profile("刺客·突袭", "攀墙伏击蜕壳换位，蛛丝拉敌救友双网", "jungle", "mid")),
            entry("spider_jockey", new Profile("射手·骑射", "人蛛双血条移动走射，蛛丝摆荡峭壁狙击", "bot", "jungle")),
            entry("stray", new Profile("射手·狙击", "蓄力冰枪引爆三层霜棘，永冬锁链蔓延", "bot", "mid")),
            entry("vex", new Profile("刺客·突袭", "灵体穿墙破墙沉默，倒悬躲技附影夺魂", "jungle", "mid")),
            entry("vindicator", new Profile("战士·重装", "五层流血触发血怒，真伤断头击杀连斩", "top", "jungle")),
            entry("warden", new Profile("坦克·先锋", "隔墙听声叠三层声纹，穿墙音爆致盲真伤", "top", "support", "jungle")),
            entry("witch", new Profile("辅助·炼金", "毒霜甘露三滩炼金反应，巫毒坩埚增幅", "support", "mid")),
            entry("wither", new Profile("法师·战斗", "双副首自动连射集魂，破障蓝颅凋零升华", "mid", "top")),
            entry("wither_skeleton", new Profile("战士·游斗", "卸刃格挡定身反晕，画地死斗隔绝场外", "top", "jungle")),
            entry("zoglin", new Profile("战士·游斗", "自我狂暴追咬，清醒咆哮撞墙不灭怒火", "top", "jungle")),
            entry("zombie", new Profile("战士·重装", "积攒腐墓唤喰尸鬼群，吞尸融合尸王", "top", "jungle")),
            entry("zombie_horse", new Profile("辅助·游走", "蹄印加速鬼鞍拉救队友，冥途大道冲锋", "support", "jungle")),
            entry("zombie_nautilus", new Profile("辅助·开团", "普攻禁锢钩墙巨锚，旋壳冲撞追踪潜流", "support", "top")),
            entry("zombie_villager", new Profile("辅助·战略", "金果救赎垂死复活，绿宝石附魔警世钟", "support", "mid")),
            entry("zombified_piglin", new Profile("战士·突击", "血债通缉护友追杀，索命金链金剑风暴", "top", "jungle"))
    );
    private static final Profile OTHER = new Profile("自由", "自由选择分路");

    private HeroRoles() {}

    private static Profile profile(String heroId) {
        return heroId == null ? OTHER : PROFILES.getOrDefault(heroId, OTHER);
    }

    public static List<String> lanes(String heroId) {
        return profile(heroId).lanes();
    }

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
