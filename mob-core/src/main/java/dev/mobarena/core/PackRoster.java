package dev.mobarena.core;

import com.google.gson.JsonObject;
import org.bukkit.Bukkit;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Use the same enabled packs, resource filters and priority as Mojang's server data manager. */
final class PackRoster {
    private static final Pattern ENTRY = Pattern.compile(
            "[^:]+:mobarena/(professions|buffs|visuals|models)/([a-z0-9][a-z0-9_-]{0,47})\\.json");
    private static final int MAX_TOTAL = 8 * 1024 * 1024;
    private final Object server;
    private final Method resources, list, open;

    // Paper 1.21.4 exposes tag and function APIs, but no public API to read arbitrary JSON
    // resources. Keep the three Mojang-mapped lookups here, outside every gameplay callback.
    PackRoster() throws ReflectiveOperationException {
        var craft = Bukkit.getServer();
        server = craft.getClass().getMethod("getServer").invoke(craft);
        resources = Class.forName("net.minecraft.server.MinecraftServer").getMethod("getResourceManager");
        list = Class.forName("net.minecraft.server.packs.resources.ResourceManager")
                .getMethod("listResources", String.class, Predicate.class);
        open = Class.forName("net.minecraft.server.packs.resources.Resource").getMethod("open");
    }

    JsonObject merge(JsonObject local, JsonObject stock) throws IOException {
        var out = local.deepCopy();
        Map<String, String> claimed = new HashMap<>();
        int total = 0;
        try {
            var manager = resources.invoke(server);
            Predicate<Object> accepted = id -> ENTRY.matcher(id.toString()).matches();
            Map<?, ?> resolved = (Map<?, ?>) list.invoke(manager, "mobarena", accepted);
            if (resolved.size() > 1536) throw new IOException("数据包职业条目过多");
            for (var row : resolved.entrySet()) {
                String path = row.getKey().toString();
                var parts = ENTRY.matcher(path);
                if (!parts.matches()) continue;
                String group = parts.group(1), id = parts.group(2);
                String other = claimed.put(group + "/" + id, path);
                if (other != null) throw new IOException("两个命名空间占用同一职业目录 ID：" + other + "，" + path);
                try (InputStream in = (InputStream) open.invoke(row.getValue())) {
                    byte[] bytes = in.readNBytes(Math.min(MAX_TOTAL - total, 1024 * 1024) + 1);
                    total += bytes.length;
                    if (total > MAX_TOTAL || bytes.length > 1024 * 1024)
                        throw new IOException("数据包职业资源超出大小限制：" + path);
                    try (var text = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
                        overlay(out, stock, group, id, CatalogReader.object(text, path));
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IOException("无法读取 Paper 1.21.4 的服务端数据包资源", e);
        }
        return out;
    }

    static void overlay(JsonObject local, JsonObject stock, String group, String id, JsonObject entry) {
        if (!local.has(group)) local.add(group, new JsonObject());
        var live = local.getAsJsonObject(group);
        var prior = stock.getAsJsonObject(group).get(id);
        var current = live.get(id);
        // A deleted built-in and an explicit local edit both take precedence. New pack-only
        // definitions live in memory, so disabling the pack removes them on the next reload.
        if (java.util.Objects.equals(current, prior)) live.add(id, entry);
    }
}
