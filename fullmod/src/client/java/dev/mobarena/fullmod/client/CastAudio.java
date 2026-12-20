package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.FeedbackPackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.FrameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

/** Anticipation at the caster, confirmed contact at the victim, then a quieter material resonance. */
final class CastAudio {
    private record Voice(String gather, String release, String contact, String resonance) {}
    private record Tail(int actor, LivingEntity listenerAnchor, Vec3 at, String sound, long due, float gain, float pitch) {}
    private record Benefit(int actor, int beneficiary, String skill) {}
    private record Contact(long tick, Vec3 at) {}
    private static final Map<String, Voice> VOICES = Map.ofEntries(
            Map.entry("honey", new Voice("block.beehive.exit", "entity.bee.sting", "block.honey_block.hit", "block.note_block.harp")),
            Map.entry("fire", new Voice("item.firecharge.use", "entity.blaze.shoot", "block.fire.extinguish", "block.fire.ambient")),
            Map.entry("venom", new Voice("entity.spider.ambient", "entity.spider.step", "entity.player.attack.crit", "block.brewing_stand.brew")),
            Map.entry("thunder", new Voice("block.respawn_anchor.charge", "item.trident.thunder", "entity.lightning_bolt.impact", "block.amethyst_block.resonate")),
            Map.entry("powder", new Voice("entity.creeper.primed", "entity.firework_rocket.blast", "entity.generic.explode", "block.note_block.basedrum")),
            Map.entry("tide", new Voice("item.bucket.fill", "item.trident.throw", "entity.generic.splash", "block.conduit.ambient.short")),
            Map.entry("prism", new Voice("block.amethyst_block.hit", "block.beacon.power_select", "block.glass.break", "block.amethyst_block.chime")),
            Map.entry("dragon", new Voice("entity.ender_dragon.flap", "entity.ender_dragon.shoot", "entity.dragon_fireball.explode", "block.note_block.didgeridoo")),
            Map.entry("void", new Voice("block.chorus_flower.grow", "entity.enderman.teleport", "block.respawn_anchor.deplete", "block.note_block.bit")),
            Map.entry("soul", new Voice("block.soul_sand.step", "entity.ghast.shoot", "block.soul_soil.break", "block.note_block.flute")),
            Map.entry("iron", new Voice("item.armor.equip_iron", "entity.iron_golem.attack", "block.anvil.hit", "block.bell.resonate")),
            Map.entry("fang", new Voice("entity.rabbit.jump", "entity.player.attack.sweep", "entity.player.attack.crit", "block.note_block.hat")),
            Map.entry("magma", new Voice("entity.magma_cube.squish", "entity.magma_cube.jump", "entity.generic.burn", "block.lava.pop")),
            Map.entry("earth", new Voice("block.gravel.step", "entity.player.attack.strong", "block.deepslate.break", "block.note_block.basedrum")),
            Map.entry("bamboo", new Voice("block.bamboo.step", "entity.player.attack.sweep", "block.bamboo_wood.hit", "block.note_block.xylophone")),
            Map.entry("night", new Voice("entity.phantom.flap", "entity.phantom.swoop", "entity.phantom.bite", "block.amethyst_block.chime")),
            Map.entry("gold", new Voice("item.armor.equip_gold", "entity.player.attack.sweep", "block.gilded_blackstone.break", "block.bell.use")),
            Map.entry("crossbow", new Voice("item.crossbow.loading_end", "item.crossbow.shoot", "entity.firework_rocket.blast", "block.note_block.snare")),
            Map.entry("siege", new Voice("entity.ravager.roar", "entity.ravager.attack", "block.anvil.land", "block.note_block.basedrum")),
            Map.entry("stone", new Voice("entity.silverfish.ambient", "block.stone.break", "entity.silverfish.hurt", "block.deepslate.step")),
            Map.entry("bone", new Voice("entity.skeleton.step", "entity.arrow.shoot", "entity.skeleton.hurt", "block.bone_block.break")),
            Map.entry("slime", new Voice("entity.slime.squish", "entity.slime.jump", "block.slime_block.fall", "block.slime_block.step")),
            Map.entry("web", new Voice("entity.spider.ambient", "entity.spider.step", "block.cobweb.break", "entity.player.attack.crit")),
            Map.entry("frost", new Voice("entity.stray.ambient", "entity.arrow.shoot", "block.glass.break", "block.powder_snow.step")),
            Map.entry("evocation", new Voice("entity.evoker.prepare_attack", "entity.evoker.cast_spell", "entity.evoker_fangs.attack", "block.bone_block.break")),
            Map.entry("vex", new Voice("entity.vex.charge", "entity.player.attack.sweep", "entity.player.attack.crit", "block.amethyst_block.chime")),
            Map.entry("mirror", new Voice("entity.illusioner.mirror_move", "entity.arrow.shoot", "block.glass.break", "block.amethyst_block.resonate")),
            Map.entry("brew", new Voice("block.brewing_stand.brew", "entity.witch.throw", "entity.splash_potion.break", "block.note_block.harp")),
            Map.entry("wind", new Voice("entity.breeze.inhale", "entity.breeze.shoot", "entity.breeze.wind_burst", "entity.breeze.slide")),
            Map.entry("wood", new Voice("entity.creaking.sway", "entity.creaking.attack", "block.wood.break", "entity.creaking.twitch")),
            Map.entry("sand", new Voice("block.sand.step", "entity.player.attack.sweep", "block.sand.break", "block.sand.fall")),
            Map.entry("steel", new Voice("item.armor.equip_iron", "entity.player.attack.sweep", "block.anvil.hit", "block.note_block.iron_xylophone")),
            Map.entry("rune", new Voice("block.amethyst_block.chime", "block.enchantment_table.use", "block.soul_soil.break", "block.amethyst_block.resonate")),
            Map.entry("sculk", new Voice("entity.warden.sonic_charge", "entity.warden.sonic_boom", "block.sculk_shrieker.shriek", "block.sculk_sensor.clicking")),
            Map.entry("wither", new Voice("entity.wither.ambient", "entity.wither.shoot", "entity.wither.break_block", "block.soul_sand.break")),
            Map.entry("rot", new Voice("entity.zombie.ambient", "entity.player.attack.strong", "entity.zombie.attack_iron_door", "block.rooted_dirt.break")));
    private static final Map<Long, Tail> TAILS = new LinkedHashMap<>();
    private static final LinkedHashMap<Integer, Integer> SERVER_BASICS = new LinkedHashMap<>();
    private static final Map<Benefit, Long> BENEFIT_TICKS = new LinkedHashMap<>();
    private static final Map<Long, Contact> CONTACTS = new LinkedHashMap<>();

    private CastAudio() {}

    static boolean serverVoice(JsonObject definition, String phase) {
        if (definition == null || !definition.has("sounds")) return false;
        var sounds = definition.getAsJsonObject("sounds");
        var value = sounds.get(phase);
        if (value == null && phase.equals("release")) value = sounds.get("cast");
        if (value == null) return false;
        String id = value.isJsonObject() ? ClientRoster.string(value.getAsJsonObject(), "sound", "") : value.getAsString();
        return id.startsWith("mobarena:");
    }

    static void cue(LivingEntity owner, Wire.Cue cue, FrameProfile frames, boolean prepared) {
        var catalog = ArenaCatalog.clientSnapshot();
        String hero = CueIds.hero(catalog, cue.hero());
        var action = cue.skill() < 0 ? ClientRoster.hero(hero)
                : ClientRoster.skill(hero, CueIds.skill(catalog, hero, cue.skill()));
        // Server packets already carry the custom windup, release and tail. Do not double
        // those sounds or reconstruct a hidden caster from local animation notifications.
        if (serverVoice(action, "release")) {
            if (cue.skill() < 0) {
                if (SERVER_BASICS.size() >= 512) SERVER_BASICS.pollFirstEntry();
                SERVER_BASICS.put(owner.getId(), cue.serial());
            }
            return;
        }
        if (cue.skill() < 0) SERVER_BASICS.remove(owner.getId());
        Vec3 at = owner.position().add(0, owner.getBbHeight() * .54, 0);
        Voice voice = VOICES.get(frames.soundFamily());
        if (voice == null || !audible(owner, at)) return;
        boolean windup = cue.phase() == Wire.CUE_BASIC || cue.phase() == Wire.CUE_WINDUP;
        boolean empowered = (cue.flags() & Wire.CUE_EMPOWERED) != 0;
        if (windup || !prepared) play(voice.gather, at, .29F * gain(frames, empowered), pitch());
        if (!windup) localRelease(owner, cue.serial(), frames, empowered);
    }

    static void release(LivingEntity owner, int serial, FrameProfile frames, boolean empowered) {
        if (SERVER_BASICS.remove(owner.getId(), serial)) return;
        localRelease(owner, serial, frames, empowered);
    }

    private static void localRelease(LivingEntity owner, int serial, FrameProfile frames, boolean empowered) {
        Voice voice = VOICES.get(frames.soundFamily());
        Vec3 at = owner.position().add(0, owner.getBbHeight() * .54, 0);
        if (voice == null || !audible(owner, at)) return;
        float gain = gain(frames, empowered), pitch = pitch();
        play(voice.release, at, .34F * gain, pitch);
        tail(owner.getId(), serial, owner, at, voice, .15F * gain, pitch);
    }

    static boolean feedback(FeedbackPackets.Event event, Minecraft mc) {
        // One takedown can refund Q and E together. Both HUD amounts remain valid but share one audible chime.
        if (event.kind().equals("cooldown") && event.hero().equals("enderman") && event.skill().equals("rift_return")) {
            var key = new Benefit(event.actor(), event.beneficiary(), event.skill());
            if (BENEFIT_TICKS.size() >= 256 && !BENEFIT_TICKS.containsKey(key))
                BENEFIT_TICKS.remove(BENEFIT_TICKS.keySet().iterator().next());
            Long previous = BENEFIT_TICKS.put(key, event.tick());
            return previous != null && previous == event.tick();
        }
        if (!(event.kind().equals("hit") || event.kind().equals("cast") || event.kind().equals("basic"))) return false;
        var definition = event.basic() ? ClientRoster.hero(event.hero()) : ClientRoster.skill(event.hero(), event.skill());
        if (event.kind().equals("hit")) {
            if (serverVoice(definition, "hit") || serverVoice(definition, "impact")) return true;
        } else if (serverVoice(definition, "release")) return true;
        FrameProfile frames = FrameProfile.of(event.basic() ? ClientRoster.object(definition, "weapon") : definition);
        if (frames == null || frames.windupSource().equals("trigger")) return false;
        Voice voice = VOICES.get(frames.soundFamily());
        if (voice == null) return false;
        if (!event.kind().equals("hit")) return true;
        if (!(ClientHitFeedback.entity(mc, event.target(), event.targetUuid()) instanceof LivingEntity target)) return true;
        Vec3 at = new Vec3(event.x(), event.y() + .45, event.z());
        long strike = (long)event.actor() << 32 | Integer.toUnsignedLong(event.serial());
        Contact contact = CONTACTS.get(strike);
        boolean accented = event.tier().equals("execute") || event.detail().equals("critical");
        // Closely grouped victims share one impact sound, while each still receives its own flash, number and reaction.
        if (contact != null && contact.tick == event.tick() && contact.at.distanceToSqr(at) < 6.25
                && !accented && target != mc.player) return true;
        if (CONTACTS.size() >= 256 && !CONTACTS.containsKey(strike)) CONTACTS.remove(CONTACTS.keySet().iterator().next());
        CONTACTS.put(strike, new Contact(event.tick(), at));
        float gain = gain(frames, event.basic() && !event.tier().equals("light")), pitch = pitch();
        play(voice.contact, at, .46F * gain, pitch);
        if (accented) play("entity.player.attack.crit", at, .39F, pitch * 1.14F);
        tail(event.actor(), event.serial(), target, at, voice, .23F * gain, pitch);
        return true;
    }

    private static void tail(int actor, int serial, LivingEntity anchor, Vec3 at, Voice voice, float gain, float pitch) {
        long key = (long)actor << 32 | Integer.toUnsignedLong(serial);
        if (TAILS.size() >= 128 && !TAILS.containsKey(key)) TAILS.remove(TAILS.keySet().iterator().next());
        TAILS.put(key, new Tail(actor, anchor, at, voice.resonance, MatchClient.gameTime(anchor.level().getGameTime()) + dev.mobarena.fullmod.engine.EngineClock.legacyTicksToEngine(3, anchor.level()), gain, .80F * pitch));
    }

    static void tick() {
        if (TAILS.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) { clear(); return; }
        TAILS.values().removeIf(tail -> {
            if (mc.level != tail.listenerAnchor.level() || tail.listenerAnchor.isRemoved()) return true;
            if (MatchClient.gameTime(mc.level.getGameTime()) < tail.due) return false;
            if (audible(tail.listenerAnchor, tail.at)) play(tail.sound, tail.at, tail.gain, tail.pitch);
            return true;
        });
    }

    private static float gain(FrameProfile frame, boolean empowered) {
        if (empowered) return 1.15F;
        return switch (frame.feedbackTier()) {
            case "light", "utility" -> .68F; case "heavy" -> 1.15F; case "control" -> .96F; default -> .86F;
        };
    }
    private static float pitch() { return .92F + Minecraft.getInstance().level.random.nextFloat() * .16F; }
    private static boolean audible(LivingEntity entity, Vec3 at) {
        var mc = Minecraft.getInstance();
        return mc.level != null && mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0
                && CombatVisibility.feedback(mc, entity) && CombatVisibility.region(mc, at);
    }
    private static void play(String id, Vec3 at, float volume, float pitch) {
        var mc = Minecraft.getInstance();
        var key = Identifier.withDefaultNamespace(id);
        if (BuiltInRegistries.SOUND_EVENT.containsKey(key))
            mc.level.playLocalSound(at.x, at.y, at.z, BuiltInRegistries.SOUND_EVENT.getValue(key), SoundSource.PLAYERS, volume, pitch, false);
    }
    static void clear() { TAILS.clear(); SERVER_BASICS.clear(); BENEFIT_TICKS.clear(); CONTACTS.clear(); }
    static void clear(int actor) {
        SERVER_BASICS.remove(actor);
        TAILS.values().removeIf(value -> value.actor == actor || value.listenerAnchor.getId() == actor);
        BENEFIT_TICKS.keySet().removeIf(key -> key.actor == actor || key.beneficiary == actor);
        CONTACTS.keySet().removeIf(key -> (int)(key >>> 32) == actor);
    }
}
