package dev.mobarena.core;

import com.google.gson.JsonParser;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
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
    private static final Display.Brightness LIGHT = new Display.Brightness(13, 13);
    private record Asset(String shape, ItemStack item) {}

    private final Map<String, Map<String, Asset>> professions = new HashMap<>();
    private final List<Handle> active = new ArrayList<>();
    private int displays;
    private long now;

    CastVisuals(MobCorePlugin plugin) {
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
                        return new Asset(name, item);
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
            if (tick >= handle.expires || !handle.pieces[0].isValid()) {
                handle.remove();
                it.remove();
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
    }

    @Override public void close() {
        active.forEach(Handle::remove);
        active.clear();
    }

    private static boolean loaded(Location at) {
        return at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    static final class Handle implements AutoCloseable {
        static final Handle EMPTY = new Handle();
        private final CastVisuals service;
        private final UUID owner;
        private final String shape;
        private final Model.Area area;
        private final long born;
        private final boolean flash, mobile, stakes, grounded;
        private final float width, height, depth, forward;
        private final ItemDisplay[] pieces;
        private float yaw, spin;
        private long expires;
        private boolean closed, removed;

        private Handle() {
            service = null; owner = null; shape = ""; area = null; born = 0;
            flash = mobile = stakes = grounded = false;
            width = height = depth = forward = 0;
            pieces = new ItemDisplay[0];
        }

        private Handle(CastVisuals service, UUID owner, Asset asset, Model.Area area,
                       Location anchor, Vector direction, long born, int count) {
            this.service = service;
            this.owner = owner;
            this.shape = asset.shape();
            this.area = area;
            this.born = born;
            flash = area == null || area.duration() <= 1;
            mobile = area != null && (area.anchor().equals("path") || area.anchor().equals("projectile"));
            stakes = count >= 2;
            grounded = !mobile && switch (shape) {
                case "rift", "seal", "reef", "web", "bloom", "fault", "burst", "palisade" -> true;
                default -> false;
            };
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
            expires = born + (flash ? 9 : area.duration() + 5);
            yaw = heading(direction);
            Location at = position(anchor, direction);
            if (!loaded(at)) {
                pieces = new ItemDisplay[0];
                return;
            }
            pieces = new ItemDisplay[count];
            for (int i = 0; i < count; i++) {
                final int index = i;
                pieces[i] = at.getWorld().spawn(at, ItemDisplay.class, display -> {
                    display.setPersistent(false);
                    display.setGravity(false);
                    display.setInvulnerable(true);
                    display.setSilent(true);
                    display.setBrightness(LIGHT);
                    display.setViewRange(.8f);
                    display.setDisplayWidth(stakes ? width * 3.1f : Math.max(width, depth) * 1.8f);
                    display.setDisplayHeight(Math.max(2, height * 2));
                    display.setTeleportDuration(1);
                    display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                    ItemStack model = asset.item();
                    if (stakes && index == 2) {
                        model = model.clone();
                        model.editMeta(meta -> {
                            var data = meta.getCustomModelDataComponent();
                            data.setStrings(List.of("mobarena:skeleton/palisade_core"));
                            meta.setCustomModelDataComponent(data);
                        });
                    }
                    display.setItemStack(model);
                    display.setTransformation(transform(index, flash ? .45f : 1, stakes && area.delay() > 0 ? .035f : 1));
                });
            }
        }

        boolean modeled() { return pieces.length > 0 && !removed; }

        boolean replacesOutline() { return modeled() && (stakes || shape.equals("boomerang")); }

        java.util.Set<Player> stakeViewers() {
            return stakes && modeled() ? pieces[0].getTrackedBy() : java.util.Set.of();
        }

        void dismiss() {
            if (modeled()) remove();
        }

        private Location position(Location anchor, Vector direction) {
            double dy = mobile ? .5 : grounded ? .035 : area == null || area.anchor().equals("lock") ? 1.1 : .8;
            if (area != null && area.originHeight() >= 0) dy = 0;
            Location at = anchor.clone().add(direction.getX()*forward, dy, direction.getZ()*forward);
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
            return new Transformation(new Vector3f(), new Quaternionf().rotationY(angle),
                    new Vector3f(width*scale, height*scale*growth, depth*scale), new Quaternionf());
        }

        private void frame(int index, float scale, float growth, int duration) {
            ItemDisplay display = pieces[index];
            display.setInterpolationDuration(duration);
            display.setInterpolationDelay(0);
            display.setTransformation(transform(index, scale, growth));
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
                ItemDisplay display = pieces[0];
                if (display.getLocation().distanceSquared(at) > .0001) display.teleport(at);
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
            for (var piece : pieces) piece.remove();
            service.displays -= pieces.length;
            removed = true;
        }
    }
}
