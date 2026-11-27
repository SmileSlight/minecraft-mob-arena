package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.BonePose.Joint;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import dev.mobarena.fullmod.visual.V6SkillArt;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.animal.bee.BeeModel;
import net.minecraft.client.model.animal.chicken.ChickenModel;
import net.minecraft.client.model.animal.equine.HorseModel;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.minecraft.client.model.animal.panda.PandaModel;
import net.minecraft.client.model.animal.rabbit.RabbitModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.monster.blaze.BlazeModel;
import net.minecraft.client.model.monster.creeper.CreeperModel;
import net.minecraft.client.model.monster.dragon.EnderDragonModel;
import net.minecraft.client.model.monster.enderman.EndermanModel;
import net.minecraft.client.model.monster.ghast.GhastModel;
import net.minecraft.client.model.monster.guardian.GuardianModel;
import net.minecraft.client.model.monster.phantom.PhantomModel;
import net.minecraft.client.model.monster.piglin.PiglinModel;
import net.minecraft.client.model.monster.piglin.ZombifiedPiglinModel;
import net.minecraft.client.model.monster.ravager.RavagerModel;
import net.minecraft.client.model.monster.silverfish.SilverfishModel;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.model.monster.slime.MagmaCubeModel;
import net.minecraft.client.model.monster.slime.SlimeModel;
import net.minecraft.client.model.monster.spider.SpiderModel;
import net.minecraft.client.model.monster.warden.WardenModel;
import net.minecraft.client.model.monster.wither.WitherBossModel;
import net.minecraft.client.model.monster.zombie.DrownedModel;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.BeeRenderState;
import net.minecraft.client.renderer.entity.state.CreeperRenderState;
import net.minecraft.client.renderer.entity.state.ChickenRenderState;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.GhastRenderState;
import net.minecraft.client.renderer.entity.state.GuardianRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.HorseRenderState;
import net.minecraft.client.renderer.entity.state.IronGolemRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PandaRenderState;
import net.minecraft.client.renderer.entity.state.PhantomRenderState;
import net.minecraft.client.renderer.entity.state.PiglinRenderState;
import net.minecraft.client.renderer.entity.state.RabbitRenderState;
import net.minecraft.client.renderer.entity.state.RavagerRenderState;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.client.renderer.entity.state.SlimeRenderState;
import net.minecraft.client.renderer.entity.state.WardenRenderState;
import net.minecraft.client.renderer.entity.state.WitherRenderState;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.client.renderer.entity.state.ZombifiedPiglinRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Humanoid costumes and optional creature rigs render on the existing avatar. */
public final class DefaultCostumes {
    private record Layer(String species, Identifier texture, float scale, float anchor, float lift,
                         boolean mounted, boolean translucent) {}
    private record Spec(String species, Identifier texture, float scale, float anchor, float lift,
                        String overlay, Identifier overlayTexture, boolean translucent, List<Layer> layers) {}
    private record BoneState(PartPose pose, PartPose bind) {
        static BoneState of(ModelPart part) { return new BoneState(part.storePose(), part.getInitialPose()); }
    }
    private record Frame(float age, float stride, float speed, float headPitch, float headYaw,
                         BonePose action, BoneState head, BoneState body, BoneState rightArm, BoneState leftArm,
                         BoneState rightLeg, BoneState leftLeg, HumanoidArm bowArm, boolean mounted, int actor) {
        Frame mounted(boolean value) {
            return new Frame(age, stride, speed, headPitch, headYaw, action, head, body,
                    rightArm, leftArm, rightLeg, leftLeg, bowArm, value, actor);
        }
    }
    private record Template(Model<? extends EntityRenderState> model, Supplier<? extends EntityRenderState> state) {}
    private record ItemOutfit(Map<String, Identifier> parts, boolean legacy) {}
    private static final String[] BONES = {"head", "body", "rightArm", "leftArm", "rightLeg", "leftLeg"};
    private static final String ARMOR_PREFIX = "hero/";
    private static final String MOUNT_PREFIX = "mount/";
    private static final JsonObject MANIFEST = readManifest();
    private static final Map<String, Spec> SPECS = new HashMap<>();
    private static final Map<String, ItemOutfit> ITEM_OUTFITS = new HashMap<>();
    private static final Map<Identifier, ItemStack> ITEMS = new HashMap<>();
    private static ArenaCatalog.Snapshot generation;
    private static EntityModelSet handModels;
    private static final Map<String, ArmModel> HANDS = new HashMap<>();
    private DefaultCostumes() {}

    public static void init() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (!(renderer instanceof AvatarRenderer<?> avatar)) return;
            handModels = context.getModelSet();
            HANDS.clear();
            ITEM_OUTFITS.clear();
            ITEMS.clear();
            helper.register(new CostumeLayer(avatar, context.getModelSet()));
        });
    }

    public static boolean available(String hero) { return hero != null && (spec(hero) != null || itemOutfit(hero) != null); }

    private static Spec spec(String hero) {
        var snapshot = ArenaCatalog.clientSnapshot();
        if (generation != snapshot) { SPECS.clear(); ITEM_OUTFITS.clear(); ITEMS.clear(); generation = snapshot; }
        if (SPECS.containsKey(hero)) return SPECS.get(hero);
        Spec result = resolveSpec(hero);
        SPECS.put(hero, result);
        return result;
    }

    private static Spec resolveSpec(String hero) {
        if (hero == null) return null;
        JsonObject configured = ClientRoster.object(ClientRoster.object(ClientRoster.hero(hero), "presentation"), "appearance");
        if (configured.has("parts")) return null;
        String model = ClientRoster.string(configured, "model", hero);
        JsonObject base = ClientRoster.object(ClientRoster.object(MANIFEST, "outfits"), model);
        if (model.equals(hero) && configured.size() == (configured.has("model") ? 1 : 0)
                && HumanoidCostumes.has(hero)) return humanoid(hero);
        if (base.size() == 0) return null;
        String species = ClientRoster.string(base, "model", model);
        String texture = ClientRoster.string(configured, "texture", ClientRoster.string(base, "texture", ""));
        Identifier id = Identifier.tryParse(texture);
        if (id == null) return null;
        float scale = (float) safeNumber(configured, base, "scale", 1, .05, 4);
        float anchor = (float) safeNumber(configured, base, "anchorPixels", 24, -64, 128);
        float lift = (float) safeNumber(configured, base, "heightOffset", 0, -3, 3);
        String overlay = ClientRoster.string(base, "overlayModel", "");
        Identifier overlayTexture = Identifier.tryParse(ClientRoster.string(base, "overlayTexture", ""));
        var layers = new java.util.ArrayList<Layer>();
        var layerSource = configured.has("layers") ? configured.get("layers") : base.get("layers");
        if (layerSource != null && layerSource.isJsonArray()) {
            for (var value : layerSource.getAsJsonArray()) {
                if (layers.size() >= 8 || !value.isJsonObject()) break;
                var layer = value.getAsJsonObject();
                Identifier textureId = Identifier.tryParse(ClientRoster.string(layer, "texture", ""));
                if (textureId == null) continue;
                layers.add(new Layer(ClientRoster.string(layer, "model", "skeleton"), textureId,
                        (float) safeNumber(layer, layer, "scale", 1, .05, 4),
                        (float) safeNumber(layer, layer, "anchorPixels", 24, -64, 128),
                        (float) safeNumber(layer, layer, "heightOffset", 0, -3, 3),
                        ClientRoster.flag(layer, "mounted"), ClientRoster.flag(layer, "translucent")));
            }
        }
        return new Spec(species, id, scale, anchor, lift, overlay, overlayTexture,
                ClientRoster.flag(base, "translucent"), List.copyOf(layers));
    }

    private static Spec humanoid(String hero) {
        String mountStyle = switch (hero) {
            case "skeleton_horse_rider" -> "skeleton_horse_mount";
            case "spider_jockey" -> "spider_mount";
            case "chicken_jockey" -> "chicken_mount";
            default -> "";
        };
        List<Layer> layers = mountStyle.isEmpty() ? List.of() : List.of(new Layer(MOUNT_PREFIX + mountStyle,
                HumanoidCostumes.texture(mountStyle), 1, 24, 0, false, false));
        return new Spec(ARMOR_PREFIX + hero, HumanoidCostumes.texture(hero), 1, 24, 0,
                "", null, false, layers);
    }

    private static Spec activeForm(Spec spec, int entity) {
        if (spec == null || !spec.species.equals(ARMOR_PREFIX + "ender_dragon") || ClientHover.active(entity)) return spec;
        return GROUNDED_DRAGON;
    }

    static Identifier hudPortrait(String hero, int entity) {
        Spec active = activeForm(spec(hero), entity);
        if (active == null || !active.species.startsWith(ARMOR_PREFIX)) return null;
        return CostumePortrait.texture(active.species.substring(ARMOR_PREFIX.length()));
    }

    private static final Spec GROUNDED_DRAGON = new Spec(ARMOR_PREFIX + "ender_dragon_grounded",
            HumanoidCostumes.texture("ender_dragon_grounded"), 1, 24, 0, "", null, false, List.of());

    private static ItemOutfit itemOutfit(String hero) {
        if (hero == null) return null;
        // spec() also invalidates both caches when a server catalog generation changes.
        spec(hero);
        if (ITEM_OUTFITS.containsKey(hero)) return ITEM_OUTFITS.get(hero);
        JsonObject appearance = ClientRoster.object(ClientRoster.object(ClientRoster.hero(hero), "presentation"), "appearance");
        Map<String, Identifier> parts = new HashMap<>();
        boolean legacy = !appearance.has("parts");
        if (!legacy) {
            JsonObject requested = ClientRoster.object(appearance, "parts");
            for (String bone : BONES) {
                Identifier id = selector(ClientRoster.string(requested, bone, ""));
                if (id != null && itemExists(id)) parts.put(bone, id);
            }
        } else {
            String costume = ClientRoster.costume(hero);
            if (!costume.isEmpty()) {
                String prefix = "outfit/" + ClientRoster.assetKey(costume) + "/";
                parts.put("body", selector(prefix + "body"));
                parts.put("leftArm", selector(prefix + "left"));
                parts.put("rightArm", selector(prefix + "right"));
            }
        }
        ItemOutfit result = parts.containsKey("body") && (legacy || parts.containsKey("head"))
                ? new ItemOutfit(Map.copyOf(parts), legacy) : null;
        ITEM_OUTFITS.put(hero, result);
        return result;
    }

    private static Identifier selector(String path) {
        if (path.isEmpty()) return null;
        return Identifier.tryParse(path.contains(":") ? path : "mobarena:" + path);
    }

    private static boolean itemExists(Identifier id) {
        return Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath(id.getNamespace(),
                "items/" + id.getPath() + ".json")).isPresent();
    }

    private static ItemStackRenderState itemModel(Identifier id) {
        ItemStack stack = ITEMS.computeIfAbsent(id, key -> {
            ItemStack item = new ItemStack(Items.PAPER);
            item.set(DataComponents.ITEM_MODEL, key);
            return item;
        });
        ItemStackRenderState model = new ItemStackRenderState();
        var mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForTopItem(model, stack, ItemDisplayContext.NONE, mc.level, null, 0);
        return model;
    }

    private static double safeNumber(JsonObject overrides, JsonObject defaults, String key, double fallback, double min, double max) {
        try {
            double value = ClientRoster.number(overrides, key, ClientRoster.number(defaults, key, fallback));
            return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
        } catch (RuntimeException ignored) { return fallback; }
    }

    private static final class CostumeLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
        private final EntityModelSet models;
        private final Map<String, NativeRig> rigs = new HashMap<>();

        CostumeLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityModelSet models) {
            super(parent);
            this.models = models;
        }

        @Override public void submit(PoseStack stack, SubmitNodeCollector collector, int light,
                                     AvatarRenderState avatar, float yaw, float pitch) {
            if (!HeroAppearance.disguised(avatar)) return;
            String hero = HeroAppearance.all().get(avatar.id);
            if (hero == null) return;
            Spec spec = activeForm(spec(hero), avatar.id);
            if (spec == null) {
                ItemOutfit outfit = itemOutfit(hero);
                if (outfit != null) submitItems(outfit, stack, collector, light, avatar);
                return;
            }
            PlayerModel player = getParentModel();
            boolean humanoid = spec.species.startsWith(ARMOR_PREFIX);
            boolean seated = humanoid && !spec.layers.isEmpty() && (!hero.equals("skeleton_horse_rider")
                    || !SkeletonVisuals.hasStatus(avatar.id, "horse_dismounted_v6"));
            HumanoidArm bowArm = spec.species.equals(ARMOR_PREFIX + "skeleton")
                    && ClientRoster.basic(SkeletonClient.model(avatar.getMainHandItemStack())) ? avatar.mainArm : null;
            Frame frame = new Frame(avatar.ageInTicks, avatar.walkAnimationPos, avatar.walkAnimationSpeed,
                    avatar.xRot, avatar.yRot, PlayerActions.rigSample(avatar.id), BoneState.of(player.head), BoneState.of(player.body),
                    BoneState.of(player.rightArm), BoneState.of(player.leftArm), BoneState.of(player.rightLeg), BoneState.of(player.leftLeg),
                    bowArm, seated, avatar.id);
            stack.pushPose();
            // Preserve the feet pivot while fitting even the dragon's original mesh to a player-sized visual rig.
            stack.translate(0, 1.5F - spec.lift, 0);
            stack.scale(spec.scale, spec.scale, spec.scale);
            stack.translate(0, -spec.anchor / 16, 0);
            NativeRig rig = rigs.computeIfAbsent(spec.species, id -> new NativeRig(template(models, id)));
            int overlay = net.minecraft.client.renderer.entity.LivingEntityRenderer.getOverlayCoords(avatar, 0);
            collector.submitModel(rig, frame, stack, spec.translucent ? RenderTypes.entityTranslucent(spec.texture)
                    : RenderTypes.entityCutoutNoCull(spec.texture), light, overlay, -1, null, avatar.outlineColor, null);
            if (!spec.overlay.isEmpty() && spec.overlayTexture != null) {
                NativeRig outer = rigs.computeIfAbsent(spec.overlay, id -> new NativeRig(template(models, id)));
                collector.submitModel(outer, frame, stack, spec.overlay.equals("slime_outer") ? RenderTypes.entityTranslucent(spec.overlayTexture)
                        : RenderTypes.entityCutoutNoCull(spec.overlayTexture), light, overlay, -1, null, avatar.outlineColor, null);
            }
            stack.popPose();
            if (humanoid && !seated) return;
            for (Layer layer : spec.layers) {
                stack.pushPose();
                stack.translate(0, 1.5F - layer.lift, 0);
                stack.scale(layer.scale, layer.scale, layer.scale);
                stack.translate(0, -layer.anchor / 16, 0);
                NativeRig piece = rigs.computeIfAbsent(layer.species, id -> new NativeRig(template(models, id)));
                collector.submitModel(piece, frame.mounted(layer.mounted), stack,
                        layer.translucent ? RenderTypes.entityTranslucent(layer.texture) : RenderTypes.entityCutoutNoCull(layer.texture),
                        light, overlay, -1, null, avatar.outlineColor, null);
                stack.popPose();
            }
        }

        private void submitItems(ItemOutfit outfit, PoseStack stack, SubmitNodeCollector collector, int light,
                                 AvatarRenderState avatar) {
            PlayerModel player = getParentModel();
            int overlay = net.minecraft.client.renderer.entity.LivingEntityRenderer.getOverlayCoords(avatar, 0);
            for (String name : BONES) {
                Identifier selector = outfit.parts.get(name);
                if (selector == null) continue;
                ModelPart bone = switch (name) {
                    case "head" -> player.head; case "body" -> player.body;
                    case "rightArm" -> player.rightArm; case "leftArm" -> player.leftArm;
                    case "rightLeg" -> player.rightLeg; default -> player.leftLeg;
                };
                stack.pushPose();
                bone.translateAndRotate(stack);
                if (outfit.legacy) {
                    PartPose bind = bone.getInitialPose();
                    // Legacy three-part artwork is authored about feet + .9 rather than a shoulder pivot.
                    stack.translate(-bind.x() / 16, .601F - bind.y() / 16, -bind.z() / 16);
                }
                stack.scale(-1, -1, 1);
                itemModel(selector).submit(stack, collector, light, overlay, avatar.outlineColor);
                stack.popPose();
            }
        }
    }

    private static final class NativeRig extends Model<Frame> {
        private final Template template;
        private final Function<String, ModelPart> part;

        NativeRig(Template template) {
            super(template.model.root(), RenderTypes::entityCutoutNoCull);
            this.template = template;
            part = root.createPartLookup();
        }

        @Override public void setupAnim(Frame frame) {
            if (template.model instanceof CostumeMountModel) {
                animateMount(frame);
                return;
            }
            EntityRenderState state = template.state.get();
            state.ageInTicks = frame.age;
            if (state instanceof LivingEntityRenderState living) {
                living.pose = Pose.STANDING;
                living.scale = 1;
                living.ageScale = 1;
                living.xRot = frame.headPitch;
                living.yRot = frame.headYaw;
                living.walkAnimationPos = frame.stride;
                living.walkAnimationSpeed = frame.speed;
            }
            if (state instanceof HumanoidRenderState humanoid) {
                humanoid.mainArm = HumanoidArm.RIGHT;
                humanoid.rightArmPose = HumanoidModel.ArmPose.EMPTY;
                humanoid.leftArmPose = HumanoidModel.ArmPose.EMPTY;
                humanoid.attackArm = HumanoidArm.RIGHT;
                humanoid.speedValue = 1;
            }
            if (state instanceof BeeRenderState bee) bee.hasStinger = true;
            if (state instanceof PhantomRenderState phantom) phantom.flapTime = frame.age;
            if (state instanceof EnderDragonRenderState dragon) dragon.flapTime = frame.age * .03F;
            if (state instanceof GuardianRenderState guardian) { guardian.spikesAnimation = .3F; guardian.tailAnimation = frame.age * .4F; }
            if (state instanceof SlimeRenderState slime) slime.size = 1;
            setupNative(template.model, state);
            if (template.model instanceof HumanoidModel<?>) {
                copy("head", frame.head); copy("hat", frame.head); copy("body", frame.body);
                copy("right_arm", frame.rightArm); copy("left_arm", frame.leftArm);
                if (frame.bowArm != null && template.model instanceof CostumeModel) {
                    boolean left = frame.bowArm == HumanoidArm.LEFT;
                    ModelPart forearm = part.apply(left ? "left_forearm" : "right_forearm");
                    if (forearm != null) {
                        ModelPart shoulder = part.apply(left ? "left_arm" : "right_arm");
                        forearm.xRot = SkeletonArcherCostume.forearmPitch(shoulder.xRot);
                    }
                }
                if (frame.mounted) {
                    seated("right_leg", .29F); seated("left_leg", -.29F);
                } else {
                    copy("right_leg", frame.rightLeg); copy("left_leg", frame.leftLeg);
                }
                if (template.model instanceof CostumeModel) {
                    HumanoidCostumes.animate(root, frame.age, frame.action);
                    V6SkillArt.poseCostume(root, frame.actor, frame.action.weight());
                }
                return;
            }
            BonePose pose = frame.action;
            float weight = pose.weight();
            add("head", pose.head(), weight); add("center_head", pose.head(), weight);
            add("body", pose.body(), weight); add("body0", pose.body(), weight); add("ribcage", pose.body(), weight);
            add("right_arm", pose.rightArm(), weight); add("left_arm", pose.leftArm(), weight);
            add("right_leg", pose.rightLeg(), weight); add("left_leg", pose.leftLeg(), weight);
            add("right_front_leg", pose.rightArm(), weight); add("left_front_leg", pose.leftArm(), weight);
            add("right_hind_leg", pose.rightLeg(), weight); add("left_hind_leg", pose.leftLeg(), weight);
            add("right_wing", pose.rightArm(), weight * .6F); add("left_wing", pose.leftArm(), weight * .6F);
            add("right_wing_base", pose.rightArm(), weight * .6F); add("left_wing_base", pose.leftArm(), weight * .6F);
            add("right_head", pose.rightArm(), weight * .25F); add("left_head", pose.leftArm(), weight * .25F);
            add("front_legs", pose.rightArm(), weight * .6F); add("back_legs", pose.rightLeg(), weight * .6F);
            add("tail0", pose.leftArm(), weight * .35F); add("tail_base", pose.body(), weight * .6F);
            add("tentacle0", pose.rightArm(), weight * .45F); add("tentacle2", pose.leftArm(), weight * .45F);
            ModelPart jaw = part.apply("jaw");
            if (jaw != null) jaw.xRot += .65F * weight;
            // Non-humanoid rigs still express the same pose: slab compression, fins, rods and chitin segments.
            float wave = weight * .08F;
            for (int i = 0; i < 8; i++) {
                ModelPart cube = part.apply("cube" + i);
                if (cube != null) cube.y -= i * wave;
                ModelPart segment = part.apply("segment" + i);
                if (segment != null) { segment.yRot += pose.body().yaw() * weight * .35F; segment.xRot += pose.body().pitch() * weight * .25F; }
                ModelPart rod = part.apply("part" + i);
                if (rod != null) rod.zRot += (i % 2 == 0 ? -1 : 1) * pose.rightArm().roll() * weight * .35F;
            }
        }

        private void animateMount(Frame frame) {
            resetPose();
            float stride = frame.stride * .76F;
            float speed = Math.clamp(frame.speed, 0, 1);
            float swing = wave(stride) * speed * .62F;
            pitch("left_front_leg", swing);
            pitch("right_front_leg", -swing);
            pitch("left_hind_leg", -swing);
            pitch("right_hind_leg", swing);
            for (int index = 0; index < 4; index++) {
                float gait = stride + index * 1.42F;
                spiderLeg("spider_leg_left_" + index, 1, gait, speed);
                spiderLeg("spider_leg_right_" + index, -1, gait + (float) Math.PI, speed);
            }
            pitch("neck", Math.abs(swing) * .16F);
            pitch("head", wave(frame.age * .16F) * .07F + Math.abs(swing) * .13F);
            ModelPart tail = part.apply("tail_base");
            if (tail != null) tail.yRot += wave(frame.age * .13F) * .11F + swing * .29F;
        }

        private void spiderLeg(String name, int side, float gait, float speed) {
            ModelPart leg = part.apply(name);
            if (leg == null) return;
            leg.yRot += side * wave(gait) * speed * .24F;
            leg.zRot += -side * Math.max(0, wave(gait + 1.57F)) * speed * .22F;
        }

        private void pitch(String name, float amount) {
            ModelPart target = part.apply(name);
            if (target != null) target.xRot += amount;
        }

        private static float wave(float angle) { return (float) Math.sin(angle); }

        private void copy(String name, BoneState source) {
            ModelPart target = part.apply(name);
            if (target == null) return;
            PartPose from = source.pose, bind = target.getInitialPose();
            target.setPos(bind.x() + from.x() - source.bind.x(), bind.y() + from.y() - source.bind.y(),
                    bind.z() + from.z() - source.bind.z());
            target.setRotation(from.xRot(), from.yRot(), from.zRot());
        }
        private void seated(String name, float yaw) {
            ModelPart leg = part.apply(name);
            if (leg != null) leg.setRotation(-1.4137F, yaw, yaw * .4F);
        }
        private void add(String name, Joint pose, float weight) {
            ModelPart target = part.apply(name);
            if (target != null) pose.apply(target, weight);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setupNative(Model model, EntityRenderState state) { model.setupAnim(state); }

    private static ModelPart bake(EntityModelSet models, ModelLayerLocation layer) { return models.bakeLayer(layer); }

    private static Template template(EntityModelSet models, String species) {
        if (species.startsWith(ARMOR_PREFIX))
            return new Template(new CostumeModel(HumanoidCostumes.bake(species.substring(ARMOR_PREFIX.length()))),
                    HumanoidRenderState::new);
        if (species.startsWith(MOUNT_PREFIX))
            return new Template(new CostumeMountModel(HumanoidCostumes.bake(species.substring(MOUNT_PREFIX.length()))),
                    EntityRenderState::new);
        return switch (species) {
            case "skeleton" -> new Template(new SkeletonModel<>(bake(models, ModelLayers.SKELETON)), SkeletonRenderState::new);
            case "stray" -> new Template(new SkeletonModel<>(bake(models, ModelLayers.STRAY)), SkeletonRenderState::new);
            case "stray_outer" -> new Template(new SkeletonModel<>(bake(models, ModelLayers.STRAY_OUTER_LAYER)), SkeletonRenderState::new);
            case "wither_skeleton" -> new Template(new SkeletonModel<>(bake(models, ModelLayers.WITHER_SKELETON)), SkeletonRenderState::new);
            case "zombie" -> new Template(new ZombieModel<>(bake(models, ModelLayers.ZOMBIE)), ZombieRenderState::new);
            case "drowned" -> new Template(new DrownedModel(bake(models, ModelLayers.DROWNED)), ZombieRenderState::new);
            case "drowned_outer" -> new Template(new DrownedModel(bake(models, ModelLayers.DROWNED_OUTER_LAYER)), ZombieRenderState::new);
            case "piglin" -> new Template(new PiglinModel(bake(models, ModelLayers.PIGLIN)), PiglinRenderState::new);
            case "piglin_brute" -> new Template(new PiglinModel(bake(models, ModelLayers.PIGLIN_BRUTE)), PiglinRenderState::new);
            case "zombified_piglin" -> new Template(new ZombifiedPiglinModel(bake(models, ModelLayers.ZOMBIFIED_PIGLIN)), ZombifiedPiglinRenderState::new);
            case "enderman" -> new Template(new EndermanModel<>(bake(models, ModelLayers.ENDERMAN)), EndermanRenderState::new);
            case "creeper" -> new Template(new CreeperModel(bake(models, ModelLayers.CREEPER)), CreeperRenderState::new);
            case "ender_dragon" -> new Template(new EnderDragonModel(bake(models, ModelLayers.ENDER_DRAGON)), EnderDragonRenderState::new);
            case "wither" -> new Template(new WitherBossModel(bake(models, ModelLayers.WITHER)), WitherRenderState::new);
            case "warden" -> new Template(new WardenModel(bake(models, ModelLayers.WARDEN)), WardenRenderState::new);
            case "elder_guardian" -> new Template(new GuardianModel(bake(models, ModelLayers.ELDER_GUARDIAN)), GuardianRenderState::new);
            case "guardian" -> new Template(new GuardianModel(bake(models, ModelLayers.GUARDIAN)), GuardianRenderState::new);
            case "spider" -> new Template(new SpiderModel(bake(models, ModelLayers.SPIDER)), LivingEntityRenderState::new);
            case "cave_spider" -> new Template(new SpiderModel(bake(models, ModelLayers.CAVE_SPIDER)), LivingEntityRenderState::new);
            case "silverfish" -> new Template(new SilverfishModel(bake(models, ModelLayers.SILVERFISH)), EntityRenderState::new);
            case "bee" -> new Template(new BeeModel(bake(models, ModelLayers.BEE)), BeeRenderState::new);
            case "magma_cube" -> new Template(new MagmaCubeModel(bake(models, ModelLayers.MAGMA_CUBE)), SlimeRenderState::new);
            case "blaze" -> new Template(new BlazeModel(bake(models, ModelLayers.BLAZE)), LivingEntityRenderState::new);
            case "phantom" -> new Template(new PhantomModel(bake(models, ModelLayers.PHANTOM)), PhantomRenderState::new);
            case "iron_golem" -> new Template(new IronGolemModel(bake(models, ModelLayers.IRON_GOLEM)), IronGolemRenderState::new);
            case "panda" -> new Template(new PandaModel(bake(models, ModelLayers.PANDA)), PandaRenderState::new);
            case "ghast" -> new Template(new GhastModel(bake(models, ModelLayers.GHAST)), GhastRenderState::new);
            case "slime" -> new Template(new SlimeModel(bake(models, ModelLayers.SLIME)), SlimeRenderState::new);
            case "slime_outer" -> new Template(new SlimeModel(bake(models, ModelLayers.SLIME_OUTER)), SlimeRenderState::new);
            case "ravager" -> new Template(new RavagerModel(bake(models, ModelLayers.RAVAGER)), RavagerRenderState::new);
            case "chicken" -> new Template(new ChickenModel(bake(models, ModelLayers.CHICKEN)), ChickenRenderState::new);
            case "skeleton_horse" -> new Template(new HorseModel(bake(models, ModelLayers.SKELETON_HORSE)), HorseRenderState::new);
            case "horse" -> new Template(new HorseModel(bake(models, ModelLayers.HORSE)), HorseRenderState::new);
            case "rabbit" -> new Template(new RabbitModel(bake(models, ModelLayers.RABBIT)), RabbitRenderState::new);
            default -> throw new IllegalArgumentException("Unknown cosmetic species: " + species);
        };
    }

    private static final class CostumeModel extends HumanoidModel<HumanoidRenderState> {
        CostumeModel(ModelPart root) { super(root); }
    }

    private static final class CostumeMountModel extends Model<EntityRenderState> {
        CostumeMountModel(ModelPart root) { super(root, RenderTypes::entityCutoutNoCull); }
    }

    public static boolean hand(PoseStack stack, SubmitNodeCollector collector, int light, HumanoidArm arm) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || handModels == null || !mc.player.isAlive() || mc.player.isInvisible()
                || mc.player.isSpectator()) return false;
        String hero = HeroAppearance.all().get(mc.player.getId());
        Spec spec = hero == null ? null : activeForm(spec(hero), mc.player.getId());
        if (spec == null) {
            ItemOutfit outfit = hero == null ? null : itemOutfit(hero);
            if (outfit == null) return false;
            Identifier selector = outfit.parts.get(arm == HumanoidArm.RIGHT ? "rightArm" : "leftArm");
            if (selector == null) return true;
            stack.pushPose();
            if (outfit.legacy) stack.translate(0, .601F, 0);
            else stack.translate(arm == HumanoidArm.RIGHT ? -5F / 16 : 5F / 16, 2F / 16, 0);
            stack.scale(-1, -1, 1);
            itemModel(selector).submit(stack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            stack.popPose();
            return true;
        }
        String key = spec.species + "/" + arm;
        ArmModel model = HANDS.computeIfAbsent(key, ignored -> new ArmModel(template(handModels, spec.species), arm));
        if (!model.available) return true;
        stack.pushPose();
        float scale = Math.clamp(spec.scale, .4F, 1.1F);
        stack.scale(scale, scale, scale);
        collector.submitModel(model, arm, stack, RenderTypes.entityCutoutNoCull(spec.texture), light,
                OverlayTexture.NO_OVERLAY, -1, null, 0, null);
        stack.popPose();
        return true;
    }

    private static final class ArmModel extends Model<HumanoidArm> {
        final boolean available;
        ArmModel(Template template, HumanoidArm arm) {
            super(handPart(template.model.root(), arm), RenderTypes::entityCutoutNoCull);
            available = !root.isEmpty();
        }
        @Override public void setupAnim(HumanoidArm arm) {
            resetPose();
            root.setPos(arm == HumanoidArm.RIGHT ? -5 : 5, 2, 0);
            root.setRotation(0, 0, 0);
            root.visible = true;
        }
    }

    private static ModelPart handPart(ModelPart root, HumanoidArm arm) {
        var lookup = root.createPartLookup();
        String side = arm == HumanoidArm.RIGHT ? "right" : "left";
        for (String name : new String[] {side + "_arm", side + "_front_leg", side + "_wing_base", side + "_wing",
                "front_legs", arm == HumanoidArm.RIGHT ? "tentacle0" : "tentacle2"}) {
            ModelPart found = lookup.apply(name);
            if (found != null) return found;
        }
        // Cube/eye casters use their authored 3D weapon grip; no fabricated humanoid arm is added.
        return new ModelPart(java.util.List.of(), Map.of());
    }

    private static JsonObject readManifest() {
        var stream = DefaultCostumes.class.getResourceAsStream("/assets/mobarena/default_outfits.json");
        if (stream == null) return new JsonObject();
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException exception) { throw new IllegalStateException("Cannot load default outfits", exception); }
    }
}
