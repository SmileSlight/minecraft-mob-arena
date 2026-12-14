package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Server-thread only. Contacts belong to the world, parties belong to the current login session. */
final class HubSocial {
    private static final int PARTY_SIZE = 5;
    private static final int MAX_FRIENDS = 100, MAX_REQUESTS = 24, MAX_INVITES = 8;
    private static final long SECOND = 1_000_000_000L;
    private static final long INVITE_LIFE = 60 * SECOND;
    private static MinecraftServer server;
    private static Contacts contacts;

    // Every member indexes the same insertion-ordered party. The first member is always the leader.
    private static final Map<UUID, LinkedHashSet<UUID>> PARTIES = new HashMap<>();
    private record Pair(UUID from, UUID to) {}
    private static final Map<Pair, Long> INVITES = new HashMap<>();
    private static final Map<Pair, Long> FRIEND_COOLDOWN = new HashMap<>();
    private static final Map<Pair, Long> INVITE_COOLDOWN = new HashMap<>();
    private static final Map<UUID, Long> LEADERSHIP_COOLDOWN = new HashMap<>();
    private static final Map<UUID, ArrayDeque<Long>> OUTBOX = new HashMap<>();
    private static final Set<UUID> REFRESH = new HashSet<>();
    private static long nextSweep;

    private HubSocial() {}

    private static final class Person {
        String name;
        final Set<UUID> friends = new LinkedHashSet<>();
        final Set<UUID> incoming = new LinkedHashSet<>();
        final Set<UUID> outgoing = new LinkedHashSet<>();

        Person(String name) { this.name = name; }
        boolean empty() { return friends.isEmpty() && incoming.isEmpty() && outgoing.isEmpty(); }
    }

    // Store each friendship only once and rebuild both directions, including the outgoing request index.
    private record Row(UUID id, String name, List<UUID> friends, List<UUID> requests) {
        static final Codec<Row> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Row::id),
                Codec.STRING.fieldOf("name").forGetter(Row::name),
                UUIDUtil.CODEC.listOf().fieldOf("friends").forGetter(Row::friends),
                UUIDUtil.CODEC.listOf().fieldOf("requests").forGetter(Row::requests)
        ).apply(i, Row::new));
    }

    private static final class Contacts extends SavedData {
        static final SavedDataType<Contacts> TYPE = new SavedDataType<>("mobarena_social",
                () -> new Contacts(List.of()), Row.CODEC.listOf().fieldOf("players")
                .xmap(Contacts::new, Contacts::rows).codec(), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
        final Map<UUID, Person> people = new HashMap<>();

        Contacts(List<Row> rows) {
            for (Row row : rows) people.put(row.id, new Person(row.name));
            for (Row row : rows) {
                var self = people.get(row.id);
                for (UUID id : row.friends) {
                    var other = people.get(id);
                    if (other == null || self == other) continue;
                    self.friends.add(id);
                    other.friends.add(row.id);
                }
            }
            for (Row row : rows) {
                var self = people.get(row.id);
                for (UUID id : row.requests) {
                    var other = people.get(id);
                    if (other == null || self == other || self.friends.contains(id) || self.outgoing.contains(id)) continue;
                    self.incoming.add(id);
                    other.outgoing.add(row.id);
                }
            }
        }

        private List<Row> rows() {
            return people.entrySet().stream().filter(e -> !e.getValue().empty())
                    .sorted(Map.Entry.comparingByKey()).map(e -> {
                        Person person = e.getValue();
                        return new Row(e.getKey(), person.name,
                                person.friends.stream().filter(id -> e.getKey().compareTo(id) < 0).toList(),
                                List.copyOf(person.incoming));
                    }).toList();
        }
    }

    private static Contacts book() {
        // SERVER_STARTING may precede overworld creation. Load on the first actual connection.
        if (contacts == null) contacts = server.overworld().getDataStorage().computeIfAbsent(Contacts.TYPE);
        return contacts;
    }

    static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, running) -> {
            if (running != server) return;
            ServerPlayer player = handler.player;
            var person = book().people.get(player.getUUID());
            if (person != null) {
                String name = player.getScoreboardName();
                if (!person.name.equals(name)) {
                    person.name = name;
                    book().setDirty();
                }
                REFRESH.addAll(person.friends);
                REFRESH.addAll(person.outgoing);
                REFRESH.addAll(person.incoming);
                if (!person.incoming.isEmpty())
                    player.sendSystemMessage(Component.literal("社交 · 你有 " + person.incoming.size() + " 条待处理的好友申请"));
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(running -> {
            if (running != server) return;
            long now = System.nanoTime();
            if (now >= nextSweep) {
                nextSweep = now + SECOND;
                // HubServer only writes snapshots for players currently on this screen.
                for (var player : running.getPlayerList().getPlayers()) REFRESH.add(player.getUUID());
                FRIEND_COOLDOWN.values().removeIf(until -> now >= until);
                INVITE_COOLDOWN.values().removeIf(until -> now >= until);
                LEADERSHIP_COOLDOWN.values().removeIf(until -> now >= until);
                OUTBOX.values().removeIf(q -> q.isEmpty() || now - q.getLast() >= 10 * SECOND);
                INVITES.entrySet().removeIf(e -> {
                    Pair pair = e.getKey();
                    if (now < e.getValue() && available(pair.to) && available(pair.from)) return false;
                    changed(pair);
                    return true;
                });
            }
            if (!REFRESH.isEmpty()) {
                var affected = Set.copyOf(REFRESH);
                REFRESH.clear();
                for (UUID id : affected) {
                    var viewer = online(id);
                    if (viewer != null) HubServer.refreshSocial(viewer);
                }
            }
        });
    }

    static void start(MinecraftServer running) {
        stop();
        server = running;
        nextSweep = System.nanoTime();
    }

    static void stop() {
        // SavedData remains in the overworld storage for Minecraft's final save.
        server = null;
        contacts = null;
        PARTIES.clear();
        INVITES.clear();
        FRIEND_COOLDOWN.clear();
        INVITE_COOLDOWN.clear();
        LEADERSHIP_COOLDOWN.clear();
        OUTBOX.clear();
        REFRESH.clear();
        nextSweep = 0;
    }

    static void disconnect(ServerPlayer p) {
        if (server == null) return;
        UUID id = p.getUUID();
        var current = server.getPlayerList().getPlayer(id);
        if (current != null && current != p) return;
        removeMember(id, p.getScoreboardName() + " 已离线");
        clearInvites(id);
        var person = contacts == null ? null : contacts.people.get(id);
        if (person != null) {
            REFRESH.addAll(person.friends);
            REFRESH.addAll(person.incoming);
            REFRESH.addAll(person.outgoing);
        }
        REFRESH.remove(id);
    }

    /** Explicitly returning to practice ends party membership. Entering a match only locks it. */
    static void leaveHub(ServerPlayer p) {
        removeMember(p.getUUID(), p.getScoreboardName() + " 已离开大厅");
        clearInvites(p.getUUID());
    }

    private static ServerPlayer online(UUID id) {
        var p = server == null ? null : server.getPlayerList().getPlayer(id);
        return p == null || p.hasDisconnected() ? null : p;
    }

    private static boolean available(UUID id) {
        var p = online(id);
        return p != null && p.isAlive() && !p.isSpectator() && MatchRooms.room(p) == null && HubServer.inside(p);
    }

    private static boolean locked(UUID id) {
        var group = PARTIES.get(id);
        return group == null ? !available(id) : !group.stream().allMatch(HubSocial::available);
    }

    static List<ServerPlayer> party(ServerPlayer p) {
        var group = PARTIES.get(p.getUUID());
        if (group == null) return List.of(p);
        return group.stream().map(HubSocial::online).filter(java.util.Objects::nonNull).toList();
    }

    private static void changed(Pair pair) {
        REFRESH.add(pair.from);
        REFRESH.add(pair.to);
    }

    private static void tell(UUID id, String message) {
        var player = online(id);
        if (player != null) player.sendSystemMessage(Component.literal("社交 · " + message));
        REFRESH.add(id);
    }

    private static String name(UUID id) {
        var p = online(id);
        if (p != null) return p.getScoreboardName();
        var person = book().people.get(id);
        return person == null ? "离线玩家" : person.name;
    }

    static void write(ServerPlayer p, JsonObject json) {
        UUID self = p.getUUID();
        var group = PARTIES.get(self);
        json.addProperty("self", self.toString());
        json.addProperty("frame", HubEconomy.frame(p));
        json.addProperty("leader", group == null ? "" : group.getFirst().toString());
        json.addProperty("socialLocked", locked(self));
        Person person = book().people.getOrDefault(self, new Person(p.getScoreboardName()));
        long now = System.nanoTime();
        Map<UUID, JsonObject> rows = new HashMap<>();
        java.util.function.Function<UUID, JsonObject> row = key -> rows.computeIfAbsent(key, id -> {
            var player = online(id);
            var theirGroup = PARTIES.get(id);
            var result = new JsonObject();
            result.addProperty("uuid", id.toString());
            result.addProperty("name", name(id));
            result.addProperty("online", player != null);
            if (player != null) result.addProperty("frame", HubEconomy.frame(player));
            result.addProperty("inRoom", player != null && MatchRooms.room(player) != null);
            result.addProperty("inHub", player != null && HubServer.inside(player));
            result.addProperty("friend", person.friends.contains(id));
            result.addProperty("pending", person.incoming.contains(id) ? "in" : person.outgoing.contains(id) ? "out" : "");
            result.addProperty("inParty", theirGroup != null);
            result.addProperty("captain", theirGroup != null && theirGroup.getFirst().equals(id));
            result.addProperty("invited", INVITES.getOrDefault(new Pair(self, id), now) > now);
            long remaining = INVITES.getOrDefault(new Pair(id, self), now) - now;
            result.addProperty("expires", Math.max(0, (remaining + SECOND - 1) / SECOND));
            return result;
        });
        var friends = new JsonArray();
        person.friends.stream().sorted(Comparator.comparing((UUID id) -> online(id) == null)
                .thenComparing(HubSocial::name, String.CASE_INSENSITIVE_ORDER)).forEach(id -> friends.add(row.apply(id)));
        var requests = new JsonArray();
        person.incoming.forEach(id -> requests.add(row.apply(id)));
        var sent = new JsonArray();
        person.outgoing.forEach(id -> sent.add(row.apply(id)));
        var party = new JsonArray();
        if (group != null) group.forEach(id -> party.add(row.apply(id)));
        var invites = new JsonArray();
        INVITES.forEach((pair, deadline) -> {
            if (pair.to.equals(self) && deadline > now) invites.add(row.apply(pair.from));
        });
        // Bound the browser portion of the shared 131072-character packet. Contacts remain available offline.
        var players = new JsonArray();
        server.getPlayerList().getPlayers().stream().filter(player -> player != p && !player.hasDisconnected())
                .sorted(Comparator.comparing(ServerPlayer::getScoreboardName, String.CASE_INSENSITIVE_ORDER))
                .limit(128).forEach(player -> players.add(row.apply(player.getUUID())));
        json.add("friends", friends);
        json.add("requests", requests);
        json.add("sent", sent);
        json.add("party", party);
        json.add("invites", invites);
        json.add("online", players);
    }

    static String action(ServerPlayer p, String action, String value) {
        UUID self = p.getUUID();
        if (online(self) != p || !HubServer.inside(p) || MatchRooms.room(p) != null) return "请先返回大厅";
        if (action == null || value == null || action.length() > 20 || value.length() > 96) return "操作无效";
        if (action.equals("social_leave")) {
            if (!PARTIES.containsKey(self)) return "你还没有加入队伍";
            if (locked(self)) return "请等待所有队员回到大厅";
            removeMember(self, p.getScoreboardName() + " 已离队");
            return "已退出队伍";
        }
        UUID target;
        try {
            if (value.length() != 36) return "请选择有效的玩家";
            target = UUID.fromString(value);
            if (!target.toString().equalsIgnoreCase(value)) return "请选择有效的玩家";
        } catch (IllegalArgumentException ignored) {
            return "请选择有效的玩家";
        }
        if (self.equals(target)) return "无法对自己执行此操作";
        Pair pair = new Pair(self, target);
        return switch (action) {
            case "social_add", "social_accept", "social_decline", "social_cancel", "social_remove" ->
                    friends(pair, action);
            case "social_invite", "social_join", "social_reject", "social_kick", "social_leader" ->
                    locked(self) ? "请等待所有队员回到大厅" : team(pair, action);
            default -> "未知的社交操作";
        };
    }

    private static boolean canSend(Pair pair, Map<Pair, Long> cooldown, long now) {
        if (cooldown.getOrDefault(pair, now) > now) return false;
        var queue = OUTBOX.computeIfAbsent(pair.from, id -> new ArrayDeque<>());
        while (!queue.isEmpty() && now - queue.getFirst() >= 10 * SECOND) queue.removeFirst();
        if (queue.size() >= 4) return false;
        queue.addLast(now);
        cooldown.put(pair, now + INVITE_LIFE);
        return true;
    }

    private static String friends(Pair pair, String action) {
        var people = book().people;
        UUID self = pair.from, target = pair.to;
        var me = people.getOrDefault(self, new Person(name(self)));
        var them = people.getOrDefault(target, new Person(name(target)));
        String result;
        switch (action) {
            case "social_add", "social_accept" -> {
                if (me.friends.contains(target)) return "你们已经是好友了";
                if (me.outgoing.contains(target)) return "好友申请已发出";
                if (me.friends.size() >= MAX_FRIENDS || them.friends.size() >= MAX_FRIENDS)
                    return "一方的好友已满";
                if (me.incoming.remove(target)) {
                    them.outgoing.remove(self);
                    me.friends.add(target);
                    them.friends.add(self);
                    tell(target, me.name + " 已通过你的好友申请");
                    result = "你与 " + them.name + " 已成为好友";
                } else {
                    if (action.equals("social_accept")) return "该好友申请已失效";
                    if (online(target) == null) return "对方已离线";
                    if (me.outgoing.size() >= MAX_REQUESTS || them.incoming.size() >= MAX_REQUESTS)
                        return "待处理申请已满，请稍后再试";
                    if (!canSend(pair, FRIEND_COOLDOWN, System.nanoTime())) return "好友申请过于频繁，请稍后再试";
                    me.outgoing.add(target);
                    them.incoming.add(self);
                    tell(target, me.name + " 想添加你为好友，请在社交面板查看");
                    result = "已向 " + them.name + " 发送好友申请";
                }
            }
            case "social_decline" -> {
                if (!me.incoming.remove(target)) return "该好友申请已失效";
                them.outgoing.remove(self);
                result = "已拒绝好友申请";
            }
            case "social_cancel" -> {
                if (!me.outgoing.remove(target)) return "该好友申请已失效";
                them.incoming.remove(self);
                result = "已撤回好友申请";
            }
            case "social_remove" -> {
                if (!me.friends.remove(target)) return "对方不在你的好友列表中";
                them.friends.remove(self);
                result = "已删除好友 " + them.name;
            }
            default -> { return "无效的好友操作"; }
        }
        if (me.empty()) people.remove(self); else people.put(self, me);
        if (them.empty()) people.remove(target); else people.put(target, them);
        book().setDirty();
        changed(pair);
        return result;
    }

    private static String team(Pair pair, String action) {
        UUID self = pair.from, target = pair.to;
        var group = PARTIES.get(self);
        long now = System.nanoTime();
        if (action.equals("social_join") || action.equals("social_reject")) {
            Long expiry = INVITES.remove(new Pair(target, self));
            if (expiry == null || expiry <= now) return "组队邀请已失效";
            changed(pair);
            if (action.equals("social_reject")) {
                tell(target, name(self) + " 拒绝了组队邀请");
                return "已拒绝组队邀请";
            }
            if (group != null) return "请先退出当前队伍";
            if (locked(target)) return "对方已离开大厅或进入了房间";
            var theirs = PARTIES.get(target);
            if (theirs != null && !theirs.getFirst().equals(target)) return "对方已不再是队长";
            if (theirs != null && theirs.size() >= PARTY_SIZE) return "该队伍已满";
            if (theirs == null) {
                theirs = new LinkedHashSet<>();
                theirs.add(target);
                PARTIES.put(target, theirs);
            }
            clearInvites(self);
            for (UUID id : theirs) tell(id, name(self) + " 加入队伍");
            theirs.add(self);
            PARTIES.put(self, theirs);
            if (theirs.size() == PARTY_SIZE) clearInvites(target);
            else removeInvitesIf(invite -> invite.to.equals(target));
            return "已加入 " + name(target) + " 的队伍";
        }
        if (group != null && !group.getFirst().equals(self)) return "只有队长可以执行此操作";
        if (action.equals("social_invite")) {
            if (!available(target)) return "对方当前不在大厅";
            if (PARTIES.containsKey(target)) return "对方已加入队伍";
            if (group != null && group.size() >= PARTY_SIZE) return "队伍已满";
            if (INVITES.getOrDefault(pair, now) > now) return "邀请已发出，请等待回应";
            if (INVITES.keySet().stream().filter(i -> i.to.equals(target)).count() >= MAX_INVITES
                    || INVITES.keySet().stream().filter(i -> i.from.equals(self)).count() >= MAX_INVITES)
                return "待处理邀请已满，请稍后再试";
            if (!canSend(pair, INVITE_COOLDOWN, now)) return "组队邀请过于频繁，请稍后再试";
            INVITES.put(pair, now + INVITE_LIFE);
            tell(target, name(self) + " 邀请你组队，请在 60 秒内打开社交面板回应");
            changed(pair);
            return "已邀请 " + name(target) + " 组队";
        }
        if (group == null || !group.contains(target)) return "对方不在你的队伍中";
        if (action.equals("social_kick")) {
            removeMember(target, name(target) + " 已离队");
            tell(target, "你已被移出队伍");
            return "已移出该队员";
        }
        // Repeated transfers would otherwise let two members flood everyone else's chat.
        if (LEADERSHIP_COOLDOWN.getOrDefault(self, now) > now) return "队长转让过于频繁，请稍后再试";
        LEADERSHIP_COOLDOWN.put(target, now + 3 * SECOND);
        clearInvites(self);
        group.addFirst(target);
        for (UUID member : group) tell(member, name(target) + " 现在是队长");
        return "已转让队长";
    }

    private static void clearInvites(UUID id) {
        removeInvitesIf(pair -> pair.from.equals(id) || pair.to.equals(id));
    }

    private static void removeInvitesIf(java.util.function.Predicate<Pair> matches) {
        INVITES.keySet().removeIf(pair -> {
            if (!matches.test(pair)) return false;
            changed(pair);
            return true;
        });
    }

    private static void removeMember(UUID id, String message) {
        var group = PARTIES.remove(id);
        if (group == null) return;
        boolean leader = group.getFirst().equals(id);
        group.remove(id);
        clearInvites(id);
        REFRESH.add(id);
        if (group.size() == 1) {
            UUID last = group.getFirst();
            PARTIES.remove(last);
            clearInvites(last);
            tell(last, message + "，队伍已解散");
        } else {
            String next = leader ? "，" + name(group.getFirst()) + " 接任队长" : "";
            for (UUID member : group) tell(member, message + next);
        }
    }
}
