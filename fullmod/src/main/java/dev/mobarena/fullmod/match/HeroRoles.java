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
            entry("bee", new Profile("辅助·游走", "采花成长酿巢治疗，连环蜜刺与狂乱花粉", "support", "mid")),
            entry("blaze", new Profile("法师·战斗", "十二炉棒环身控温，火幕拉线与吸火护盾", "mid", "top")),
            entry("bogged", new Profile("射手·收割", "伪装现身提速，穿透毒针叠层引爆", "bot", "jungle")),
            entry("breeze", new Profile("法师·爆发", "风弹弹射凌空俯冲，风幕拦截与飓风走廊", "mid", "jungle")),
            entry("camel_husk", new Profile("坦克·守护", "载友同乘分担伤害，长冲与沙暴开路", "support", "top")),
            entry("cave_spider", new Profile("刺客·游斗", "叠毒高频双牙噬咬，墙间绊丝与凝视眩晕", "jungle", "mid")),
            entry("charged_creeper", new Profile("战士·重装", "叠雷链电与冲撞眩晕，创口复咬与瘫痪防御塔", "top", "jungle")),
            entry("creaking", new Profile("坦克·突击", "暗藏树心异地重塑，视线判定禁锢与恐惧", "jungle", "top")),
            entry("creeper", new Profile("法师·潜伏", "假身与视野外恐惧，多目标汲血与越墙风暴", "jungle", "mid", "support")),
            entry("drowned", new Profile("辅助·刺客", "灰血回复与伪装潜游，鱼叉拖拽与处决分赏", "support", "mid")),
            entry("elder_guardian", new Profile("辅助·控场", "挖掘疲劳延迟普攻，神殿礁墙与深渊凝滞", "support", "top")),
            entry("ender_dragon", new Profile("法师·变形", "空陆双态切换作战，末影水晶回复并增伤", "top", "mid", "jungle")),
            entry("enderman", new Profile("刺客·突袭", "裂隙印记瞬移背刺，残影折返与缚地夜庭", "mid", "jungle")),
            entry("endermite", new Profile("刺客·突袭", "钻躯寄生减伤噬甲，折射骨针与瞬移背刺", "jungle", "mid")),
            entry("evoker", new Profile("法师·统御", "统御剑侍穿刺挥斩，地脊尖牙与不死图腾", "mid", "support")),
            entry("ghast", new Profile("法师·炮台", "反弹重火球与共鸣冥钟，原地超远高空炮击", "mid", "bot")),
            entry("giant", new Profile("坦克·守护", "举门拦截正面弹道，造山爆石与三重地震", "top", "support")),
            entry("guardian", new Profile("法师·炮台", "部署海晶棱镜折射射线，叠层引爆真实伤害", "mid", "bot")),
            entry("hoglin", new Profile("战士·突击", "破甲撕咬与獠牙顶推，过肩背摔与折返冲锋", "jungle", "top")),
            entry("husk", new Profile("战士·重装", "重伤光环窃取治疗，流沙与沙城控场", "top", "jungle")),
            entry("illusioner", new Profile("射手·灵动", "滑步叠加插刃撕裂，黑箱护送友军", "bot", "mid")),
            entry("iron_golem", new Profile("坦克·守护", "铁域拦截位移，远距天降护盾击飞", "support", "top")),
            entry("killer_rabbit", new Profile("刺客·突袭", "击破动脉破绽，三层飞扑锁喉处决", "jungle", "mid")),
            entry("magma_cube", new Profile("坦克·先锋", "致死分裂三核重聚，蓄力弹射连震", "jungle", "top")),
            entry("mutant_zombie", new Profile("坦克·重装", "倒地狂暴再战，擒抛活体与崩冲", "top", "jungle")),
            entry("panda", new Profile("战士·游斗", "承伤积攒豪劲崩拳，翠竹擂台困敌", "top", "support")),
            entry("parched", new Profile("射手·爆发", "新目标首击增伤，跳弹与扇形弹幕", "bot")),
            entry("phantom", new Profile("刺客·突袭", "猎印标记虚弱落单敌人，永夜空袭", "jungle", "mid")),
            entry("piglin", new Profile("射手·赏金", "抛币折射必暴，消耗金粒易物与连射", "bot", "mid")),
            entry("piglin_brute", new Profile("战士·重装", "碎盾反噬真实伤害，高怒狂战与免控续时", "top", "jungle")),
            entry("pillager", new Profile("射手·重弩", "四发散射重弩，烟幕控域与四炮架枪狙击", "bot", "mid")),
            entry("ravager", new Profile("坦克·先锋", "移动攒势撞墙重晕，贴墙恐惧与双兽合围", "jungle", "support", "top")),
            entry("shulker", new Profile("辅助·控场", "遥控离体壳核，浮空控场与友军折跃召回", "support", "mid")),
            entry("silverfish", new Profile("辅助·地脉", "潜地听声破土控敌，穿墙暗道与资源抽爆", "support", "jungle")),
            entry("skeleton", new Profile("射手·游侠", "远射加速，接镖减冷与架弓反弦回射", "bot", "mid")),
            entry("skeleton_horse_rider", new Profile("战士·突击", "移速转攻击，移动旋戟与幽冥百骑越墙", "jungle", "top")),
            entry("slime", new Profile("坦克·守护", "斥掌推敌撞击眩晕，铺设越墙弹床", "support", "jungle", "top")),
            entry("spider", new Profile("刺客·突袭", "攀墙伏击蜕壳换位，蛛丝拉敌护友", "jungle", "mid")),
            entry("spider_jockey", new Profile("射手·骑射", "人蛛双生命移动射击，摆荡与攀墙狙击", "bot", "jungle")),
            entry("stray", new Profile("射手·狙击", "蓄力冰枪引爆三层霜棘，永冬锁链蔓延", "bot", "mid")),
            entry("vex", new Profile("刺客·突袭", "穿墙出墙附带沉默，潜入敌影破影斩击", "jungle", "mid")),
            entry("vindicator", new Profile("战士·重装", "五层流血触发血怒，真实伤害断头连斩", "top", "jungle")),
            entry("warden", new Profile("坦克·先锋", "隔墙感知叠加声纹，穿墙音爆真实伤害", "top", "support", "jungle")),
            entry("witch", new Profile("辅助·炼金", "毒霜甘露三滩炼金反应，巫毒坩埚增幅", "support", "mid")),
            entry("wither", new Profile("法师·战斗", "双副首自动追射，吸魂成长与黑日领域", "mid", "top")),
            entry("wither_skeleton", new Profile("战士·游斗", "凋零重伤回复，剑挡反晕与死斗场处决", "top", "jungle")),
            entry("zoglin", new Profile("战士·游斗", "自我狂暴顺劈吸血，吼停撞墙与锁血不灭", "top", "jungle")),
            entry("zombie", new Profile("战士·重装", "阵亡留墓唤尸推进，吞尸回血与融合尸王", "top", "jungle")),
            entry("zombie_horse", new Profile("辅助·游走", "蹄印加速，鬼鞍救友接引与全队冥途冲锋", "support", "jungle")),
            entry("zombie_nautilus", new Profile("辅助·开团", "普攻禁锢，巨锚勾墙减冷与追踪潜流击飞", "support", "top")),
            entry("zombie_villager", new Profile("辅助·战略", "金果尸化复活，绿宝石强化成装与洪钟反隐", "support", "mid")),
            entry("zombified_piglin", new Profile("战士·突击", "受袭触发血债通缉，狂奔追击与击杀分赏", "top", "jungle"))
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
