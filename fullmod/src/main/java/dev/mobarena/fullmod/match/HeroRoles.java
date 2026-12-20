package dev.mobarena.fullmod.match;

import java.util.List;
import java.util.Map;
import static java.util.Map.entry;

/** 0.19.0 Plan-A redesigned draft recommendations (6 main professions x 13 tactical subclasses). */
public final class HeroRoles {
    private record Profile(String role, String specialty, List<String> lanes) {
        Profile(String role, String specialty, String... lanes) {
            this(role, specialty, List.of(lanes));
        }
    }

    private static final Map<String, Profile> PROFILES = Map.ofEntries(
            entry("bee", new Profile("辅助·增益", "双充蜜刺标记破绽，飞入花田双倍群疗唤蜂群", "support", "mid")),
            entry("blaze", new Profile("法师·战斗", "三充火球控温增伤，召唤烈焰火柱炮台协战", "mid", "bot")),
            entry("bogged", new Profile("射手·瘟疫", "毒菇封路，四层引爆禁锢", "bot", "mid")),
            entry("breeze", new Profile("法师·爆发", "涡流风幕百分百反弹飞行物，回旋风刃双风步", "mid", "jungle")),
            entry("camel_husk", new Profile("坦克·守护", "驼峰驮起残血队友无敌撤离，扬蹄定追兵", "support", "top")),
            entry("cave_spider", new Profile("刺客·游斗", "二段毒牙突扑满毒麻痹眩晕，推进毒潮唤幼蛛", "jungle", "mid")),
            entry("charged_creeper", new Profile("坦克·先锋", "磁吸聚敌，移动雷暴追击", "jungle", "support", "top")),
            entry("creaking", new Profile("坦克·突击", "背身暗影禁锢，林魇逼敌回眸", "jungle", "top")),
            entry("creeper", new Profile("法师·爆发", "黏弹追击，爆跳近身自爆", "mid", "top", "jungle")),
            entry("drowned", new Profile("辅助·开团", "三叉戟定海铺潮十格冲浪，大招雷暴连锁群疗", "support", "top")),
            entry("elder_guardian", new Profile("辅助·开团", "扇尾疲劳死光缴械，方形神殿礁牢触墙禁言", "support", "top")),
            entry("ender_dragon", new Profile("法师·变形", "空中铺火，落地碎晶回血", "top", "mid", "jungle")),
            entry("enderman", new Profile("刺客·突袭", "裂印瞬步背刺破绽，虚空十字砸岩夜庭禁闪", "mid", "jungle")),
            entry("endermite", new Profile("刺客·突袭", "钻入敌躯寄生噬甲，二段裂齿破体收割", "jungle", "mid")),
            entry("evoker", new Profile("法师·统御", "恼鬼奥术共鸣殉爆，不死图腾逆转致死", "mid", "support")),
            entry("ghast", new Profile("法师·炮台", "可反弹巨型冥火重炮，幽魂哀鸣震退虚化自保", "mid", "bot")),
            entry("giant", new Profile("坦克·守护", "巨躯拦截弹道，沉足禁绝位移", "top", "support")),
            entry("guardian", new Profile("法师·炮台", "四段聚焦射线递增，棱镜后跃闪光十六格折光", "mid", "bot")),
            entry("hoglin", new Profile("战士·突击", "蛮牙过肩挑摔把敌甩向身后，开山冲锋破阵", "jungle", "top")),
            entry("husk", new Profile("战士·重装", "流沙缓步吞噬，荒漠断绝生机", "top", "jungle")),
            entry("illusioner", new Profile("法师·爆发", "分身交叉齐射，换位引爆", "mid", "bot")),
            entry("iron_golem", new Profile("坦克·守护", "铁誓契约替队友分摊38%伤害，重拳压制刺客", "support", "top")),
            entry("killer_rabbit", new Profile("刺客·突袭", "三充兔跃撕裂动脉，十字断颈真伤斩杀全刷", "jungle", "mid")),
            entry("magma_cube", new Profile("坦克·先锋", "致死分裂三枚熔核存活重聚，三段连跳开团", "jungle", "top")),
            entry("mutant_zombie", new Profile("坦克·重装", "燃血蓄力重锤，三连跳砸裂地", "top", "jungle")),
            entry("panda", new Profile("战士·游斗", "铁腹挨打蓄满豪劲，一拳真伤崩发竹阵困龙", "top", "support")),
            entry("parched", new Profile("射手·狙击", "焦镜致盲，远距蓄力狙击", "bot", "mid")),
            entry("phantom", new Profile("刺客·突袭", "星尘催眠高空掳人拖拽，向量航线掠空轰炸", "jungle", "mid")),
            entry("piglin", new Profile("射手·赏金", "抛掷金币空中跳弹必暴破甲，黄金易物三变招", "bot", "mid")),
            entry("piglin_brute", new Profile("战士·重装", "金斧双倍碎盾，舍防免控狂战", "top", "jungle")),
            entry("pillager", new Profile("射手·重弩", "四膛霰弹贴脸轰穿，黑硝缚地烟幕封锁闪避", "bot", "mid")),
            entry("ravager", new Profile("坦克·先锋", "助跑蓄势长冲，钉墙重眩开团", "jungle", "support", "top")),
            entry("shulker", new Profile("辅助·开团", "反重力抬升敌，同心棱甲净控", "support", "top")),
            entry("silverfish", new Profile("辅助·地脉", "铺设双端蛀石暗道穿墙奇袭，潜壳抽干资源", "support", "jungle")),
            entry("skeleton", new Profile("射手·游侠", "滑步风筝穿体连射，推进箭雨破甲压阵", "bot", "mid")),
            entry("skeleton_horse_rider", new Profile("战士·突击", "驰势积蓄枪威，外圈旋矛破甲", "jungle", "top")),
            entry("slime", new Profile("坦克·守护", "双充弹掌连推刺客，粘液坠击聚拢接团队跳板", "support", "jungle", "top")),
            entry("spider", new Profile("刺客·突袭", "攀墙伏击蜕影换位爆网，双用蛛丝拉敌救友", "jungle", "mid")),
            entry("spider_jockey", new Profile("射手·布阱", "攀墙高处冷箭，多充网阱封路", "bot", "jungle")),
            entry("stray", new Profile("射手·冰墙", "滑行叠霜，四层冻结", "bot", "mid")),
            entry("vex", new Profile("刺客·突袭", "相位免疫物理，斜十字刃收割", "jungle", "mid")),
            entry("vindicator", new Profile("战士·游斗", "外刃甜点重劈，斩首刷新连环", "top", "jungle")),
            entry("warden", new Profile("坦克·先锋", "听声辨位锁敌，隔墙音爆裂阵", "top", "support", "jungle")),
            entry("witch", new Profile("辅助·增益", "三色魔药实时切换调配，腐蚀冰封群疗随心", "support", "mid")),
            entry("wither", new Profile("法师·战斗", "三首连锁黑颅汲魂，摄魂黑洞聚敌防弹骨甲", "mid", "top")),
            entry("wither_skeleton", new Profile("战士·游斗", "半秒剑格弹反，画地死斗锁死猎物场外减伤", "top", "jungle")),
            entry("zoglin", new Profile("战士·游斗", "燃血夺取攻速，双扑嗜血疯魔", "top", "jungle")),
            entry("zombie", new Profile("战士·重装", "尸瘟感染亡者化尸，吞噬尸群回血震爆", "top", "jungle")),
            entry("zombie_horse", new Profile("辅助·游走", "铁骑破阵开路，冥途全军奔袭", "support", "jungle")),
            entry("zombie_nautilus", new Profile("辅助·开团", "深海锚钩抓人，螺眼漩涡聚敌", "support", "mid")),
            entry("zombie_villager", new Profile("辅助·增益", "割血炼制秘药，越残奶量越猛", "support", "mid")),
            entry("zombified_piglin", new Profile("战士·突击", "受击立下血契，金链锁喉追杀", "top", "jungle"))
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
