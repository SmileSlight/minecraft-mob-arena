package dev.mobarena.core;

import com.google.gson.JsonParser;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.platform.MobPlatformPlugin;
import dev.mobarena.platform.display.PacketDisplayRenderer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Public, non-persistent cast art. Only the combat engine decides movement, hits and expiry. */
final class CastVisuals implements AutoCloseable {
    private static final int DISPLAY_LIMIT = 160;
    private record Bounds(float x, float y, float z) {
        static Bounds read(com.google.gson.JsonArray values) {
            if (values == null) return new Bounds(1, 1, 1.1f);
            if (values.size() != 6) throw new IllegalArgumentException("Cast bounds need min and max for three axes");
            float[] extent = new float[3];
            for (int axis = 0; axis < 3; axis++) {
                float low = values.get(axis).getAsFloat(), high = values.get(axis + 3).getAsFloat();
                if (!Float.isFinite(low) || !Float.isFinite(high) || low > high || low < -4 || high > 4)
                    throw new IllegalArgumentException("Invalid cast model bounds");
                extent[axis] = Math.max(Math.abs(low), Math.abs(high));
            }
            return new Bounds(extent[0], extent[1], extent[2]);
        }
    }
    private record Profile(boolean grounded, String motion, float lift, float x, float y, float z, Bounds bounds) {
        static Profile read(com.google.gson.JsonObject value) {
            if (value == null || value.isEmpty()) return null;
            String motion = value.has("motion") ? value.get("motion").getAsString() : "pulse";
            if (!java.util.Set.of("pulse", "rise", "orbit", "thrust", "wing", "coil", "shatter", "bloom").contains(motion))
                throw new IllegalArgumentException("Unknown cast motion " + motion);
            var scale = value.has("scale") ? value.getAsJsonArray("scale") : null;
            if (scale != null && scale.size() != 3) throw new IllegalArgumentException("Cast scale needs three axes");
            float x = scale == null ? 1 : scale.get(0).getAsFloat();
            float y = scale == null ? 1 : scale.get(1).getAsFloat();
            float z = scale == null ? 1 : scale.get(2).getAsFloat();
            float lift = value.has("lift") ? value.get("lift").getAsFloat() : 0;
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z) || !Float.isFinite(lift)
                    || x < .2 || x > 2 || y < .2 || y > 2 || z < .2 || z > 2 || lift < 0 || lift > 1)
                throw new IllegalArgumentException("Cast profile is outside its cosmetic bounds");
            return new Profile(value.has("grounded") && value.get("grounded").getAsBoolean(), motion, lift, x, y, z,
                    Bounds.read(value.getAsJsonArray("bounds")));
        }
    }
    private record Asset(String shape, ItemStack item, Profile profile) {}

    private final Map<String, Map<String, Asset>> professions = new HashMap<>();
    private final List<Handle> active = new ArrayList<>();
    private final Map<UUID, LifecycleScope> owners = new HashMap<>();
    private final PacketDisplayRenderer renderer;
    private final LifecycleScope scope;
    private int displays;
    private long now;

    CastVisuals(MobCorePlugin plugin) {
        renderer = MobPlatformPlugin.require(plugin).displays();
        scope = plugin.loop().scope().child("cast-visuals");
        try (var stream = Objects.requireNonNull(plugin.getResource("cast-models.json"));
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(entry -> {
                String profession = entry.getKey();
                var theme = entry.getValue().getAsJsonObject();
                Material material = Objects.requireNonNull(Material.matchMaterial(theme.get("item").getAsString()));
                Map<String, Asset> shapes = new HashMap<>(), skills = new HashMap<>();
                theme.getAsJsonObject("skills").entrySet().forEach(skill -> {
                    String shape = skill.getValue().getAsString();
                    skills.put(skill.getKey(), shapes.computeIfAbsent(shape, name -> {
                        ItemStack item = new ItemStack(material);
                        item.editMeta(meta -> {
                            var data = meta.getCustomModelDataComponent();
                            data.setStrings(List.of("mobarena:" + profession + "/" + name));
                            meta.setCustomModelDataComponent(data);
                        });
                        var profiles = theme.getAsJsonObject("profiles");
                        return new Asset(name, item, Profile.read(profiles == null ? null : profiles.getAsJsonObject(name)));
                    }));
                });
                professions.put(profession, skills);
            });
        } catch (IOException ex) {
            throw new IllegalStateException("读取技能展示模型失败", ex);
        }
    }

    Handle start(Player owner, String profession, String id, Model.Skill skill,
                 Location anchor, Vector direction, long tick) {
        Asset asset = professions.getOrDefault(profession, Map.of()).get(id);
        if (asset == null || (!skill.trigger().equals("cast") && !skill.trigger().equals("variant")))
            return Handle.EMPTY;
        boolean stakes = asset.shape().equals("palisade") && skill.area() != null && skill.area().shape().equals("ring");
        int count = stakes ? (skill.area().centerRadius() > 0 ? 3 : 2) : 1;
        if (displays + count > DISPLAY_LIMIT || !loaded(anchor)) return Handle.EMPTY;
        Handle handle = new Handle(this, owner.getUniqueId(), asset, skill.area(), anchor, direction, tick, count);
        if (!handle.modeled()) return Handle.EMPTY;
        active.add(handle);
        displays += count;
        return handle;
    }

    void tick(long tick) {
        now = tick;
        for (var it = active.iterator(); it.hasNext();) {
            Handle handle = it.next();
            handle.age = tick - handle.born;
            if (tick >= handle.expires || !handle.pieces[0].alive()) {
                handle.remove();
                it.remove();
            } else if (handle.profile != null && !handle.closed && handle.age % 2 == 0) {
                handle.frame(0, handle.flash && tick >= handle.expires - 3 ? .12f : 1, 1, 2);
            } else if (handle.flash && tick - handle.born == 1) {
                handle.frame(0, 1, 1, 3);
            } else if (handle.flash && tick == handle.expires - 3) {
                handle.frame(0, .12f, 1, 3);
            }
        }
    }

    void clear(UUID owner) {
        active.removeIf(handle -> {
            if (!owner.equals(handle.owner)) return false;
            handle.remove();
            return true;
        });
        LifecycleScope previous = owners.remove(owner);
        if (previous != null) previous.close();
    }

    @Override public void close() {
        active.forEach(Handle::remove);
        active.clear();
        owners.values().forEach(LifecycleScope::close);
        owners.clear();
        scope.close();
    }

    private static boolean loaded(Location at) {
        return at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    static final class Handle implements AutoCloseable {
        static final Handle EMPTY = new Handle();
        private final CastVisuals service;
        private final UUID owner;
        private final String shape;
        private final Profile profile;
        private final Model.Area area;
        private final long born;
        private final boolean flash, mobile, stakes, grounded;
        private final float width, height, depth, forward, cullingDrop, cullingWidth, cullingHeight;
        private final PacketDisplayRenderer.Handle[] pieces;
        private Location lastPosition;
        private float yaw, spin;
        private long expires;
        private long age;
        private boolean closed, removed;

        private Handle() {
            service = null; owner = null; shape = ""; profile = null; area = null; born = 0;
            flash = mobile = stakes = grounded = false;
            width = height = depth = forward = cullingDrop = cullingWidth = cullingHeight = 0;
            pieces = new PacketDisplayRenderer.Handle[0];
        }

        private Handle(CastVisuals service, UUID owner, Asset asset, Model.Area area,
                       Location anchor, Vector direction, long born, int count) {
            this.service = service;
            this.owner = owner;
            this.shape = asset.shape();
            this.profile = java.util.Set.of("boomerang", "palisade").contains(shape) ? null : asset.profile();
            this.area = area;
            this.born = born;
            flash = area == null || area.duration() <= 1;
            mobile = area != null && (area.anchor().equals("path") || area.anchor().equals("projectile"));
            stakes = count >= 2;
            grounded = !mobile && (profile != null ? profile.grounded() : switch (shape) {
                case "rift", "seal", "reef", "web", "bloom", "fault", "burst", "palisade" -> true;
                default -> false;
            });
            boolean line = area != null && area.shape().equals("line") && !mobile;
            if (stakes && area != null) {
                width = depth = (float)((area.radius() + area.innerRadius()) / 2 * 16 / 21);
                height = 1.55f;
            } else if (line && shape.equals("beam")) {
                width = height = (float)Math.clamp(area.radius() * 3, .8, 4);
                depth = (float)Math.clamp(area.length(), .8, 24);
            } else {
                float span = grounded && area != null && !line
                        ? (float)Math.clamp(area.radius() * 1.8, 1.3, 8) : 1.35f;
                if (mobile) span = (float)Math.clamp(area.radius() * 1.6, .85, 2.5);
                if (shape.equals("boomerang")) span *= .75f;
                width = depth = span;
                height = grounded ? 1.15f : span;
            }
            forward = line ? (float)Math.min(area.length() * .5, 12)
                    : area != null && area.shape().equals("cone") && !mobile ? (float)(area.length() * .45) : 0;
            if (profile == null || stakes) {
                cullingDrop = 0;
                cullingWidth = stakes ? width * 3.1f : Math.max(width, depth) * 1.8f;
                cullingHeight = Math.max(2, height * 2);
            } else {
                float bx = profile.bounds().x() * width * profile.x() * 1.18f;
                float by = profile.bounds().y() * height * profile.y() * 1.1f;
                float bz = profile.bounds().z() * depth * profile.z() * 1.18f;
                float vertical = by + bx * .1f;
                // Display boxes begin at the entity's feet; offset the origin, not the visible mesh.
                cullingDrop = vertical + .22f;
                cullingWidth = (float)Math.hypot(bx + by * .1f, bz) * 2 + .32f;
                cullingHeight = cullingDrop + vertical + profile.lift() + .07f;
            }
            expires = born + (flash ? 9 : area.duration() + 5);
            yaw = heading(direction);
            Location at = position(anchor, direction);
            if (!loaded(at)) {
                pieces = new PacketDisplayRenderer.Handle[0];
                return;
            }
            lastPosition = at;
            var allocated = new PacketDisplayRenderer.Handle[count];
            LifecycleScope ownerScope = service.owners.computeIfAbsent(owner,
                    ignored -> service.scope.child("actor-" + owner));
            var audience = PacketDisplayRenderer.Audience.nearby(org.bukkit.Bukkit.getEntity(owner), true, 48);
            for (int i = 0; i < count; i++) {
                ItemStack model = asset.item();
                if (stakes && i == 2) {
                    model = model.clone();
                    model.editMeta(meta -> {
                        var data = meta.getCustomModelDataComponent();
                        data.setStrings(List.of("mobarena:skeleton/palisade_core"));
                        meta.setCustomModelDataComponent(data);
                    });
                }
                allocated[i] = service.renderer.item(ownerScope, at, model, audience);
                if (!allocated[i].alive()) {
                    for (var piece : allocated) if (piece != null) piece.close();
                    pieces = new PacketDisplayRenderer.Handle[0];
                    return;
                }
                allocated[i].settings(PacketDisplayRenderer.Settings.defaults().brightness(13, 13)
                        .viewRange(.8f).culling(cullingWidth, cullingHeight).teleportDuration(2));
                allocated[i].transform(transform(i, flash ? .45f : 1,
                        stakes && area.delay() > 0 ? .035f : 1), 0);
            }
            pieces = allocated;
        }

        boolean modeled() { return pieces.length > 0 && !removed && pieces[0].alive(); }

        boolean replacesOutline() { return modeled() && (stakes || shape.equals("boomerang")); }

        java.util.Set<Player> stakeViewers() {
            return stakes && modeled() ? pieces[0].viewers() : java.util.Set.of();
        }

        void dismiss() {
            if (modeled()) remove();
        }

        private Location position(Location anchor, Vector direction) {
            double dy = mobile ? .5 : grounded ? .035 : area == null || area.anchor().equals("lock") ? 1.1 : .8;
            if (area != null && area.originHeight() >= 0) dy = 0;
            Location at = anchor.clone().add(direction.getX()*forward, dy - cullingDrop, direction.getZ()*forward);
            at.setYaw(0);
            at.setPitch(0);
            return at;
        }

        private static float heading(Vector direction) {
            return (float)Math.atan2(direction.getX(), direction.getZ());
        }

        private Transformation transform(int index, float scale, float growth) {
            if (stakes && index == 2) {
                float diameter = (float)(area.centerRadius()*2);
                return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(diameter*scale,
                        1.9f*growth, diameter*scale), new Quaternionf());
            }
            float angle = stakes ? index * (float)(Math.PI / 7) : yaw + spin;
            float mx = 1, my = 1, mz = 1, lift = 0, thrust = 0, roll = 0;
            if (profile != null && !stakes) {
                mx = profile.x(); my = profile.y(); mz = profile.z(); lift = profile.lift();
                float wave = (float)Math.sin(age * .45);
                switch (profile.motion()) {
                    case "pulse" -> { mx *= 1 + .065f * wave; mz *= 1 + .065f * wave; my *= 1 + .09f * wave; }
                    case "rise" -> { float rise = Math.min(1, age / 6f); my *= .3f + .7f * rise; lift -= .18f * (1 - rise); }
                    case "orbit" -> { angle += age * .15f; lift += .03f * (float)Math.sin(age * .3); }
                    case "thrust" -> thrust = .14f * (float)Math.sin(Math.min(1, age / 8f) * Math.PI);
                    case "wing" -> { mx *= 1 + .11f * wave; my *= 1 - .05f * wave; roll = .09f * wave; }
                    case "coil" -> { angle += age * .12f; my *= .85f + .15f * (float)Math.cos(age * .4); }
                    case "shatter" -> { float spread = (age % 12) / 12f; mx *= 1 + .18f * spread; mz *= 1 + .18f * spread; my *= 1 - .08f * spread; }
                    case "bloom" -> { float open = .68f + .32f * Math.min(1, age / 7f); mx *= open; mz *= open; lift += .03f * (float)Math.sin(age * .35); }
                    default -> { }
                }
            }
            return new Transformation(new Vector3f((float)Math.sin(yaw)*thrust, lift + cullingDrop, (float)Math.cos(yaw)*thrust),
                    new Quaternionf().rotationY(angle).rotateZ(roll),
                    new Vector3f(width*scale*mx, height*scale*growth*my, depth*scale*mz), new Quaternionf());
        }

        private void frame(int index, float scale, float growth, int duration) {
            pieces[index].transform(transform(index, scale, growth), duration);
        }

        void pose(Location anchor, Vector direction, long age) {
            if (!modeled() || closed || flash) return;
            if (stakes) {
                // The two interleaved groups finish surfacing when the ring starts dealing damage.
                for (int i = 0; i < pieces.length; i++) {
                    int rise = Math.min(area.delay() - 1, 6 - 2*i);
                    if (area.delay() > 0 && age == area.delay() - rise)
                        frame(i, 1, 1, Math.max(0, rise));
                }
                return;
            }
            if (mobile || area.anchor().equals("follow") || area.anchor().equals("lock")) {
                Location at = position(anchor, direction);
                if (!loaded(at)) {
                    close();
                    return;
                }
                var display = pieces[0];
                if (lastPosition.distanceSquared(at) > .0001) {
                    display.move(at);
                    lastPosition = at;
                }
                float nextYaw = heading(direction);
                if (shape.equals("boomerang") && age % 3 == 1) {
                    spin = age * .52f;
                    frame(0, 1, 1, 3);
                } else if (Math.abs(nextYaw - yaw) > .04) {
                    yaw = nextYaw;
                    frame(0, 1, 1, 2);
                }
            }
        }

        @Override public void close() {
            if (!modeled() || closed || flash) return;
            closed = true;
            if (stakes) {
                for (int i = 0; i < pieces.length; i++) frame(i, 1, .035f, 3 + i);
                expires = service.now + 2 + pieces.length;
            } else {
                // A projectile blocked this tick must not linger alongside the far side of the wall.
                remove();
            }
        }

        private void remove() {
            if (removed) return;
            for (var piece : pieces) piece.close();
            service.displays -= pieces.length;
            removed = true;
        }
    }
}
