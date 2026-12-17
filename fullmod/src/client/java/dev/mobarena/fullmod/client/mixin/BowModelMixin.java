package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.BowCycle;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.client.PillagerWeaponVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemModelResolver.class)
abstract class BowModelMixin {
    @ModifyVariable(method = "appendItemLayers", at = @At("STORE"), ordinal = 0)
    private Identifier mobarena$model(Identifier model, ItemStackRenderState state, ItemStack stack,
                                     ItemDisplayContext display, Level level, ItemOwner owner, int seed) {
        if (model == null || !model.getNamespace().equals("mobarena")) return model;
        String path=model.getPath(), hero=ClientRoster.heroOfModel(path);
        if (path.equals("pillager_crossbow")) hero = "pillager";
        boolean hand = display.firstPerson() || display == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || display == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        // New kits have a separate painted basic icon. In either hand all six slots
        // share one grip, including while another player is holding a cast preview.
        if ((path.startsWith("kit/") || path.startsWith("skill_icon/")) && ClientRoster.hasBasicIcon(hero)) {
            if (hand) {
                LivingEntity actor = owner == null ? null : owner.asLivingEntity();
                int frame = actor == null ? -1 : BowCycle.weaponFrame(hero, actor.getId(),
                        Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
                boolean empowered = actor != null && (PlayerActions.empowered(actor.getId()) || BowCycle.charged(actor.getId()));
                return Identifier.fromNamespaceAndPath("mobarena", ClientRoster.weaponSelector(hero, empowered, frame));
            }
            if (ClientRoster.basic(path)) return model;
        }
        // Every held Pillager slot uses the same real crossbow and the same
        // accepted magazine state. GUI skill icons retain their separate art.
        if (hero.equals("pillager") && hand && (path.startsWith("kit/") || path.startsWith("skill_icon/") || path.equals("pillager_crossbow"))) {
            LivingEntity living = owner == null ? null : owner.asLivingEntity();
            if (living == null) return Identifier.fromNamespaceAndPath("mobarena", ClientRoster.weaponSelector(hero, false, -1));
            return Identifier.fromNamespaceAndPath("mobarena", PillagerWeaponVisuals.selector(living.getId()));
        }
        if (display==ItemDisplayContext.GUI && path.startsWith("kit/")) {
            int slot=switch(ClientRoster.role(path)){case "q"->2;case "w"->3;case "e"->4;case "r"->5;case "passive"->6;default->0;};
            if (slot>0) {
                String id=ClientRoster.skillId(hero,slot,SkeletonClient.active() && hero.equals(SkeletonClient.hero()));
                if (!id.isEmpty()) return Identifier.fromNamespaceAndPath("mobarena",ClientRoster.skillSelector(hero,id,slot));
            }
        }
        if (path.startsWith("skill_icon/")) {
            String id=ClientRoster.skillOfModel(path,hero);
            if (!id.isEmpty()) return Identifier.fromNamespaceAndPath("mobarena",ClientRoster.skillSelector(hero,id,
                    (int)ClientRoster.number(ClientRoster.skill(hero,id),"slot",0)+1));
        }
        if (!ClientRoster.basic(path)) {
            if (path.startsWith("kit/") && display!=ItemDisplayContext.GUI)
                return Identifier.fromNamespaceAndPath("mobarena",ClientRoster.weaponSelector(hero,false,-1));
            return model;
        }
        if (owner == null) return Identifier.fromNamespaceAndPath("mobarena",ClientRoster.weaponSelector(hero,false,-1));
        LivingEntity living = owner.asLivingEntity();
        if (living == null) return model;
        boolean charged = PlayerActions.empowered(living.getId()) || BowCycle.charged(living.getId())
                || hero.equals("skeleton") && SkeletonClient.charged(living.getId());
        if (display.firstPerson() || display == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || display == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
            int frame = BowCycle.pose(living.getId(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)).frame();
            // The archer's string and arrow animate alongside the skeletal action.
            if (frame >= 0 && (hero.equals("skeleton") || !PlayerActions.active(living.getId())))
                return Identifier.fromNamespaceAndPath("mobarena", ClientRoster.weaponSelector(hero,charged,frame));
        }
        return Identifier.fromNamespaceAndPath("mobarena",ClientRoster.weaponSelector(hero,charged,-1));
    }
}
