package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.match.HeroRoles;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Presentation reads the server's validated snapshot, never a separate client balance table. */
public final class ClientRoster {
    public record BasicFx(String event, String hero, boolean charged, String serial) {}
    public record HeroSkill(String hero, String skill) {}
    private static final JsonObject ART = readArt();
    private ClientRoster() {}

    public static String string(JsonObject object, String key, String fallback) {
        return object != null && object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : fallback;
    }
    public static double number(JsonObject object, String key, double fallback) {
        return object != null && object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsDouble() : fallback;
    }
    public static double targetRange(JsonObject skill, JsonObject area) {
        return number(area, "range", number(skill, "targetRange", Math.max(8, SkeletonClient.attackRange())));
    }
    public static boolean flag(JsonObject object, String key) {
        return object != null && object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsBoolean();
    }
    public static JsonObject object(JsonObject parent, String key) {
        return parent != null && parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
    }
    public static JsonObject hero(String id) {
        var snapshot = ArenaCatalog.clientSnapshot();
        return snapshot.professions().getOrDefault(id, new JsonObject());
    }
    private static final List<String> BATCH_HERO_ORDER = List.of(
            // P0 Benchmark (3)
            "wither_skeleton", "stray", "spider",
            // P1 Batch 1: Core Humanoids (6)
            "skeleton", "zombie", "drowned", "zombified_piglin", "enderman", "pillager",
            // P1 Batch 2: Heavy / Brute Humanoids (6)
            "piglin", "piglin_brute", "iron_golem", "mutant_zombie", "warden", "ravager",
            // P1 Batch 3: Mounted, Arachnids & Beasts (6)
            "skeleton_horse_rider", "spider_jockey", "cave_spider", "silverfish", "panda", "killer_rabbit",
            // P1 Batch 4: Aerial & Boss Flyers (6)
            "ender_dragon", "wither", "phantom", "blaze", "ghast", "bee",
            // P1 Batch 5: Cubes, Explosives & Aquatic Sentinels (6)
            "slime", "magma_cube", "creeper", "charged_creeper", "guardian", "elder_guardian"
    );
    private static final List<String> NEW_HEROES = List.of(
            "shulker", "endermite", "breeze", "creaking", "evoker", "vex", "illusioner", "witch",
            "bogged", "parched", "vindicator", "husk", "hoglin", "zoglin", "giant", "zombie_villager",
            "camel_husk", "zombie_horse", "zombie_nautilus"
    );
    static final int GRID_COLUMNS = 6, GRID_PAGE_SIZE = 3 * GRID_COLUMNS;
    private static Map<String, JsonObject> indexedProfessions;
    private static List<String> indexedHeroes;

    public static List<String> visibleHeroes() {
        var professions = ArenaCatalog.clientSnapshot().professions();
        // Each synchronized snapshot owns an immutable map. Draft renders every frame.
        if (professions != indexedProfessions) {
            indexedHeroes = orderedHeroes(professions);
            indexedProfessions = professions;
        }
        return indexedHeroes;
    }
    static List<String> orderedHeroes(Map<String, JsonObject> professions) {
        var ids = new LinkedHashSet<>(BATCH_HERO_ORDER);
        ids.addAll(NEW_HEROES);
        ids.addAll(professions.keySet()); // Preserve additional server-defined heroes.
        ids.removeIf(id -> !professions.containsKey(id) || flag(professions.get(id), "hidden"));
        return List.copyOf(ids);
    }
    static boolean matches(String id, String lane, String profession, boolean newOnly) {
        return (!newOnly || NEW_HEROES.contains(id))
                && (lane.isEmpty() || lane.equals("auto") || HeroRoles.lanes(id).contains(lane))
                && (profession.isEmpty() || profession.equals(HeroRoles.profession(id)));
    }
    static int pageCount(int count, int perPage) {
        return Math.max(1, Math.ceilDiv(count, perPage));
    }
    static String activeSlot(String hero, int slot, Wire.HeroState meta) {
        if (meta == null || !meta.hero().equals(hero)) return "";
        return switch (slot) { case 2 -> meta.activeQ(); case 3 -> meta.activeW();
            case 4 -> meta.activeE(); case 5 -> meta.activeR(); default -> ""; };
    }
    public static String skillId(String hero, int slot, boolean current) {
        String selected = current ? activeSlot(hero, slot, SkeletonClient.heroState()) : "";
        if (!selected.isEmpty()) return selected;
        if (slot == 6) {
            String passive = string(hero(hero), "passiveId", "");
            if (!passive.isEmpty() && object(hero(hero), "skills").has(passive)) return passive;
        }
        int index = slot == 6 ? 0 : slot - 1;
        for (var entry : object(hero(hero), "skills").entrySet()) {
            JsonObject skill = entry.getValue().getAsJsonObject();
            if ((int)number(skill, "slot", -1) == index && (index==0 || string(skill,"trigger","cast").equals("cast"))) return entry.getKey();
        }
        return "";
    }
    public static JsonObject skill(String hero, String id) { return object(object(hero(hero), "skills"), id); }
    public static String name(String hero) { return string(hero(hero), "name", hero); }
    public static String assetKey(String id) { return id.replace(':','/'); }
    private static boolean knownHero(String id) {
        return ArenaCatalog.clientSnapshot().professions().containsKey(id) || object(ART,"weapons").has(id);
    }
    public static BasicFx parseBasic(String kind) {
        int split = kind.indexOf(':');
        String event = split < 0 ? kind : kind.substring(0, split);
        String payload = split < 0 ? "skeleton" : kind.substring(split + 1);
        boolean charged = false;
        int variant = payload.indexOf('|');
        if (variant >= 0) {
            String[] fields = payload.substring(variant + 1).split("\\|", -1);
            charged = fields[fields.length - 1].equals("charged");
            String serial = fields[0].equals("charged") ? "" : fields[0];
            return new BasicFx(event, payload.substring(0, variant), charged, serial);
        }
        // A configured hero such as example:charged takes precedence over the optional variant suffix.
        if (!knownHero(payload) && payload.endsWith(":charged")) {
            payload = payload.substring(0, payload.length() - ":charged".length());
            charged = true;
        }
        return new BasicFx(event, payload, charged, "");
    }
    public static HeroSkill parseHeroSkill(String payload) {
        int split = payload.indexOf('|');
        if (split > 0 && split < payload.length() - 1)
            return new HeroSkill(payload.substring(0, split), payload.substring(split + 1));
        String selected = "";
        for (String id : ArenaCatalog.clientSnapshot().professions().keySet()) {
            if (payload.startsWith(id + ":") && id.length() > selected.length()) selected = id;
        }
        if (selected.isEmpty()) for (String id : object(ART,"weapons").keySet()) {
            if (payload.startsWith(id + ":") && id.length() > selected.length()) selected = id;
        }
        return selected.isEmpty() ? null : new HeroSkill(selected, payload.substring(selected.length() + 1));
    }
    private static boolean itemExists(String selector) {
        return Minecraft.getInstance().getResourceManager().getResource(
                Identifier.fromNamespaceAndPath("mobarena", "items/" + selector + ".json")).isPresent();
    }
    public static String heroOfModel(String model) {
        if (model.startsWith("kit/") || model.startsWith("skill_icon/")) {
            String path=model.substring(model.indexOf('/')+1), found="", selected="skeleton";
            for(String id:ArenaCatalog.clientSnapshot().professions().keySet()) {
                String prefix=assetKey(id)+"/";
                if(path.startsWith(prefix) && prefix.length()>found.length()){found=prefix;selected=id;}
            }
            return selected;
        }
        return "skeleton";
    }
    public static String skillOfModel(String model,String hero) {
        String prefix="skill_icon/"+assetKey(hero)+"/";
        if(!model.startsWith(prefix)) return "";
        String path=model.substring(prefix.length());
        for(var id:object(hero(hero),"skills").keySet()) if(assetKey(id).equals(path)) return id;
        return "";
    }
    public static String artHero(String hero) {
        if(object(ART,"weapons").has(hero)) return hero;
        if(Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath("mobarena","items/weapon/"+assetKey(hero)+"/idle.json")).isPresent()) return hero;
        String model=string(object(hero(hero),"weapon"),"model","").replace("minecraft:","");
        return switch(model) {
            case "bow"->"skeleton";case "rotten_flesh"->"zombie";case "gunpowder"->"creeper";case "dragon_breath"->"ender_dragon";
            case "wither_skeleton_skull"->"wither";case "prismarine_shard"->"guardian";case "echo_shard"->"warden";
            case "stone_sword"->"wither_skeleton";case "trident"->"drowned";case "golden_sword"->"zombified_piglin";
            case "spider_eye"->"spider";case "fermented_spider_eye"->"cave_spider";case "flint"->"silverfish";
            case "honeycomb"->"bee";case "magma_cream"->"magma_cube";case "blaze_rod"->"blaze";case "golden_axe"->"piglin_brute";
            case "phantom_membrane"->"phantom";case "iron_ingot"->"iron_golem";case "bamboo"->"panda";case "ender_pearl"->"enderman";
            case "crossbow"->"piglin";case "ghast_tear"->"ghast";case "slime_ball"->"slime";default->ranged(hero)?"skeleton":"iron_golem";
        };
    }
    public static String portrait(String hero) {
        String requested = "portrait/" + assetKey(hero);
        if (itemExists(requested)) return requested;
        return "portrait/"+assetKey(artHero(hero));
    }
    private static boolean completeCostume(String id) {
        String prefix = "outfit/" + assetKey(id) + "/";
        return itemExists(prefix + "body") && itemExists(prefix + "left") && itemExists(prefix + "right");
    }
    public static String costume(String hero) {
        if(completeCostume(hero)) return hero;
        var definition=hero(hero);
        if(definition.has("skins")) for(var skin:definition.getAsJsonArray("skins")) {
            if(skin.isJsonPrimitive() && completeCostume(skin.getAsString())) return skin.getAsString();
        }
        return "";
    }
    public static String weaponSelector(String hero, boolean charged, int frame) {
        String variant = frame < 0 ? charged ? "charged" : "idle" : (charged ? "charged_" : "") + "attack_" + frame;
        String requested = "weapon/" + assetKey(hero) + "/" + variant;
        if (itemExists(requested)) return requested;
        String fallback = "weapon/" + assetKey(artHero(hero)) + "/";
        if (itemExists(fallback + variant)) return fallback + variant;
        if (charged && itemExists(fallback + "charged")) return fallback + "charged";
        if (itemExists(fallback + "idle")) return fallback + "idle";
        return "weapon/" + (ranged(hero) ? "skeleton" : "iron_golem") + "/idle";
    }
    public static String skillSelector(String hero,String id,int slot) {
        String requested="skill_icon/"+assetKey(hero)+"/"+assetKey(id);
        if(itemExists(requested)) return requested;
        String art=artHero(hero), role=switch(slot){case 2->"q";case 3->"w";case 4->"e";case 5->"r";default->"passive";};
        String fallback=string(object(object(ART,"skillSlots"),art),role,"");
        return fallback.isEmpty()?"kit/"+assetKey(art)+"/basic":"skill_icon/"+assetKey(art)+"/"+assetKey(fallback);
    }
    public static String projectileSelector(String hero, boolean charged) {
        String variant = charged ? "charged" : "normal";
        String requested = "basic_projectile/" + assetKey(hero) + "/" + variant;
        if (itemExists(requested)) return requested;
        String fallback = "basic_projectile/" + assetKey(artHero(hero)) + "/" + variant;
        return itemExists(fallback) ? fallback : "basic_projectile/skeleton/" + variant;
    }
    public static String role(String model) {
        if (model.startsWith("kit/")) return model.substring(model.lastIndexOf('/') + 1);
        return model;
    }
    public static boolean basic(String model) { return role(model).equals("basic"); }
    public static boolean hasBasicIcon(String hero) {
        return flag(object(object(ART, "weapons"), hero), "basicIcon");
    }
    public static String weaponFamily(String hero, boolean charged) {
        JsonObject weapon = object(object(ART, "weapons"), artHero(hero));
        return string(weapon, charged ? "empoweredFamily" : "family", "fist");
    }
    public static boolean bow(String hero) { return weaponFamily(hero, false).equals("bow"); }
    public static boolean ranged(String hero) { return string(object(hero(hero), "weapon"), "mode", "melee").equals("ranged"); }
    /** The dragon's configured weapon is its ground weapon. Use the server's stance, independent of visual effects. */
    public static boolean ranged(String hero, int actor) {
        return "ender_dragon".equals(hero) ? dragonRanged(ClientStatusCounts.count(actor, "dragon_grounded")) : ranged(hero);
    }
    static boolean dragonRanged(int groundedStacks) { return groundedStacks <= 0; }
    public static JsonObject castProfile(String hero, String skill) {
        String motif = string(object(object(ART, "castBindings"), hero), skill, "");
        return object(object(ART, "castProfiles"), motif);
    }
    public static boolean castModel(String hero, String skill) {
        return object(object(ART, "castBindings"), hero).has(skill)
                || itemExists("fx/cast/" + assetKey(hero) + "/" + assetKey(skill));
    }
    public static boolean statusModel(String id) {
        if (ART.has("statusIds")) for (var value:ART.getAsJsonArray("statusIds")) if (value.getAsString().equals(id)) return true;
        return itemExists("fx/status/" + assetKey(id));
    }
    public static String statusIcon(String id) {
        String selector = "status_icon/" + assetKey(id);
        return itemExists(selector) ? selector : "";
    }
    private static JsonObject readArt() {
        var stream = ClientRoster.class.getResourceAsStream("/assets/mobarena/arena_art.json");
        if (stream == null) return new JsonObject();
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Cannot load MobArena artwork bindings", exception);
        }
    }
}
