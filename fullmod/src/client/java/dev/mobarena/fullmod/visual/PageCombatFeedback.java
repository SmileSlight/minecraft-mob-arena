package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.ClientHitFeedback;
import dev.mobarena.fullmod.client.ClientRoster;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.util.LinkedHashMap;
import java.util.Map;

/** Caster-local art uses sockets. Confirmed effects keep the server event's contact point. */
final class PageCombatFeedback {
    private static final JsonObject EMPTY = new JsonObject();
    private static final JsonObject ATTACK = role("attack"), CONTROL = role("control"), BENEFIT = role("benefit");
    private static final Map<String,JsonObject> BASIC = new LinkedHashMap<>();
    private static final Map<Long,Vec3> BENEFICIARIES = new LinkedHashMap<>();

    private PageCombatFeedback() {}

    static void clear() { BASIC.clear(); BENEFICIARIES.clear(); }

    private static JsonObject role(String role) {
        var rule = new JsonObject();
        rule.addProperty("_groundRole",role);
        return rule;
    }

    static JsonObject basicStyle(String hero) {
        if (SixHeroVisuals.hero(hero)) {
            String passive = ClientRoster.string(ClientRoster.hero(hero), "passiveId", "");
            return NativeSkillScenes.groundStyle(NativeSkillScenes.profile(hero, passive));
        }
        if (ExpansionScenes.handles(hero))
            return NativeSkillScenes.groundStyle(NativeSkillScenes.profile(hero, "passive"));
        JsonObject weapon = ClientRoster.object(ClientRoster.hero(hero),"weapon");
        JsonObject profile = ClientRoster.object(ClientRoster.object(weapon,"presentation"),"frameProfile");
        if (profile.isEmpty()) return EMPTY;
        String family = ClientRoster.string(profile, "soundFamily", "");
        return BASIC.computeIfAbsent(family, key -> {
            String color = switch(key) {
                case "fire", "magma" -> "#E89C66";
                case "wither" -> "#FF4500";
                case "honey", "bamboo" -> "#DEC58A";
                case "powder", "earth", "fang" -> "#C7AA88";
                case "venom" -> "#7AD598";
                case "prism", "tide", "thunder" -> "#89CDDB";
                case "void", "dragon", "soul" -> "#BC9DD2";
                default -> "#C6C6BC";
            };
            JsonObject style = new JsonObject();
            style.addProperty("attack",color); style.addProperty("role","attack");
            style.addProperty("pattern","ripple");
            return style;
        });
    }

    static JsonObject style(ClientHitFeedback.Visual visual) {
        var event = visual.event();
        return event.basic() ? basicStyle(event.hero()) : event.skill().isEmpty() ? EMPTY
                : NativeSkillScenes.groundStyle(NativeSkillScenes.profile(event.hero(),event.skill()));
    }

    static void contact(GpuSkillFx.Geometry g, ClientHitFeedback.Visual visual, JsonObject style, Vec3 floor,
                        double progress, float partial) {
        var event = visual.event();
        JsonObject ink = switch (event.kind()) {
            case "hit", "wall_slam", "landing" -> ATTACK;
            case "control" -> CONTROL;
            case "heal" -> BENEFIT;
            default -> null;
        };
        if (ink == null || style.isEmpty() || event.kind().equals("control") && event.amount() <= 0) return;
        var mc = Minecraft.getInstance();
        if (ink == BENEFIT) {
            Entity recipient = ClientHitFeedback.entity(mc,event.beneficiary(),event.beneficiaryUuid());
            if (event.amount() <= 0 || recipient == null) return;
            // The packet's floor for a benefit points to its cause; pin its actual recipient instead.
            if (BENEFICIARIES.size() >= 256 && !BENEFICIARIES.containsKey(event.id()))
                BENEFICIARIES.remove(BENEFICIARIES.keySet().iterator().next());
            floor = BENEFICIARIES.computeIfAbsent(event.id(), id -> recipient.getPosition(partial));
        }
        double age = progress * (visual.end()-visual.start()) / 50_000_000.0;
        PageSkillDecals.draw(g,style,ink,"impact",floor,new Vec3(event.dx(),0,event.dz()),
                null,-1,age,progress,null,partial);
    }
}
