package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.HubCatalog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

import static dev.mobarena.fullmod.client.ClientRoster.flag;
import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** Private friendship requests, invitations and five-player party in the royal hub. */
public final class HubSocialScreen extends Screen {
    private static final int WIDTH = 638, HEIGHT = 388, PAGE_SIZE = 6, CAPACITY = 5;
    private static final int TEXT = 0xfff5f1df, GOLD = 0xfff1d293, BRASS = 0xff957b51;
    private static final int DIM = 0xffa4b8ce, LINE = 0xff29445c, SKY = 0xff86d9ff;
    private static final int MINT = 0xff6ce7c7, ROSE = 0xffffaaa1, INK = 0xff091423;

    private enum Tab {
        ONLINE("online", "在线玩家", "暂无其他玩家在线"),
        FRIENDS("friends", "好友", "点击在线玩家的名字，发送好友申请"),
        REQUESTS("requests", "好友申请", "暂时没有新的好友申请"),
        SENT("sent", "已发送", "没有等待对方确认的申请"),
        INVITES("invites", "组队邀请", "暂时没有组队邀请");

        final String key, name, empty;
        Tab(String key, String name, String empty) {
            this.key = key;
            this.name = name;
            this.empty = empty;
        }
    }

    private record Player(String id, UUID profile, String name, HubCatalog.Frame border, boolean online,
                          boolean friend, String pending, boolean inParty, boolean inRoom, boolean inHub,
                          boolean invited, int expires) {
        Player(JsonObject p) {
            this(string(p, "uuid", ""), UUID.fromString(string(p, "uuid", "")), string(p, "name", ""),
                    HubCatalog.frame(string(p, "frame", "default")), flag(p, "online"), flag(p, "friend"),
                    string(p, "pending", ""), flag(p, "inParty"), flag(p, "inRoom"), flag(p, "inHub"),
                    flag(p, "invited"), (int)number(p, "expires", 0));
        }
    }

    private record Action(int x, int y, int w, int h, Runnable run) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private record Confirm(String prompt, String action, String id) {}

    private final EnumMap<Tab, List<Player>> pages = new EnumMap<>(Tab.class);
    private final List<Action> actions = new ArrayList<>();
    private List<Player> party = List.of();
    private Tab tab = Tab.ONLINE;
    private Confirm confirm;
    private String self = "", leader = "", focus = "", message = "", lastMessage = "", hint = "";
    private boolean locked;
    private long messageUntil, snapshotTime;
    private HubCatalog.Frame selfFrame;
    private int page, left, top;
    private float scale;
    private double mx, my;

    public HubSocialScreen(JsonObject snapshot) {
        super(Component.literal("王城社交"));
        update(snapshot);
        if (!HubItemActions.consumePlayerPicker() && focus.isEmpty()) {
            if (!pages.get(Tab.INVITES).isEmpty()) tab = Tab.INVITES;
            else if (!pages.get(Tab.REQUESTS).isEmpty()) tab = Tab.REQUESTS;
        }
    }

    public void update(JsonObject snapshot) {
        snapshotTime = System.nanoTime();
        self = string(snapshot, "self", "");
        selfFrame = HubCatalog.frame(string(snapshot, "frame", "default"));
        leader = string(snapshot, "leader", "");
        locked = flag(snapshot, "socialLocked");
        party = read(snapshot, "party", true);
        for (var section : Tab.values()) pages.put(section, read(snapshot, section.key, false));
        String target = string(snapshot, "focus", "");
        if (!target.isBlank() && !target.equals(focus)) {
            focus = target;
            List<Player> online = pages.get(Tab.ONLINE);
            for (int i = 0; i < online.size(); i++) {
                if (!online.get(i).id.equals(target)) continue;
                tab = Tab.ONLINE;
                page = i / PAGE_SIZE;
                break;
            }
        }
        page = Math.clamp(page, 0, pageCount() - 1);
        if (confirm != null && !stillValid(confirm)) confirm = null;
        String notice = string(snapshot, "message", "");
        if (!notice.isBlank() && !notice.equals(lastMessage)) {
            message = notice;
            messageUntil = System.nanoTime() + 4_000_000_000L;
        }
        lastMessage = notice;
    }

    private List<Player> read(JsonObject snapshot, String key, boolean includeSelf) {
        var result = new ArrayList<Player>();
        if (snapshot.has(key) && snapshot.get(key).isJsonArray()) {
            for (var item : snapshot.getAsJsonArray(key)) {
                if (!item.isJsonObject()) continue;
                try {
                    Player player = new Player(item.getAsJsonObject());
                    if (includeSelf || !player.id.equals(self)) result.add(player);
                } catch (IllegalArgumentException invalidProfile) {
                    // Ignore an invalid entry instead of opening a broken social screen.
                }
            }
        }
        return result;
    }

    private boolean stillValid(Confirm request) {
        return switch (request.action) {
            case "social_remove" -> pages.get(Tab.FRIENDS).stream().anyMatch(p -> p.id.equals(request.id));
            case "social_leave" -> !locked && !leader.isEmpty();
            default -> !locked && leader.equals(self) && party.stream().anyMatch(p -> p.id.equals(request.id));
        };
    }

    private int pageCount() { return Math.max(1, (pages.get(tab).size() + PAGE_SIZE - 1) / PAGE_SIZE); }

    @Override protected void init() {
        scale = Math.min(1.5f, Math.min((width - 8f) / WIDTH, (height - 8f) / HEIGHT));
        left = Math.round((width - WIDTH * scale) / 2);
        top = Math.round((height - HEIGHT * scale) / 2);
        actions.clear();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() {
        if (confirm != null) {
            confirm = null;
            actions.clear();
        } else minecraft.setScreen(null);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (confirm != null) return true;
        if (event.key() == GLFW.GLFW_KEY_PAGE_DOWN || event.key() == GLFW.GLFW_KEY_PAGE_UP) {
            turn(event.key() == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1);
            return true;
        }
        return super.keyPressed(event);
    }

    private void turn(int step) {
        page = Math.clamp(page + step, 0, pageCount() - 1);
        actions.clear();
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (confirm == null && vertical != 0 && pageCount() > 1) turn(vertical < 0 ? 1 : -1);
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        // An accepted request may already have moved the next name under the pointer.
        if (doubleClick) return true;
        for (var action : actions) {
            if (!action.contains((event.x() - left) / scale, (event.y() - top) / scale)) continue;
            actions.clear();
            action.run.run();
            return true;
        }
        return false;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        actions.clear();
        hint = "";
        mx = (mouseX - left) / scale;
        my = (mouseY - top) / scale;
        g.fill(0, 0, width, height, 0xb3020812);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        frame(g);
        directory(g);
        team(g);
        if (confirm != null) dialog(g);
        else {
            boolean notice = System.nanoTime() < messageUntil;
            String text = notice ? message : hint.isEmpty() ? advice() : hint;
            label(g, fit(text, 392), 21, 362, notice ? GOLD : DIM);
        }
        g.pose().popMatrix();
    }

    private void frame(GuiGraphics g) {
        g.fillGradient(0, 0, WIDTH, HEIGHT, 0xff112843, 0xff050e1b);
        g.fillGradient(4, 4, WIDTH - 4, 47, 0xff214260, INK);
        g.fillGradient(4, 345, WIDTH - 4, HEIGHT - 4, INK, 0xff122d47);
        g.renderOutline(0, 0, WIDTH, HEIGHT, BRASS);
        g.renderOutline(3, 3, WIDTH - 6, HEIGHT - 6, 0xff534e45);
        for (int y : new int[]{47, 344}) {
            g.fill(4, y, WIDTH - 4, y + 1, LINE);
            g.fill(237, y, 401, y + 1, BRASS);
            diamond(g, 319, y, 4, GOLD);
            diamond(g, 237, y, 2, BRASS);
            diamond(g, 401, y, 2, BRASS);
        }
        MatchArt.icon(g, "blue", 18, 9, 32);
        g.pose().pushMatrix();
        g.pose().translate(56, 18);
        g.pose().scale(1.55f, 1.55f);
        label(g, "王城社交", 0, 0, TEXT);
        g.pose().popMatrix();
        String username = minecraft.player == null ? "" : minecraft.player.getName().getString();
        label(g, fit(username, 153), 136, 21, SKY);
        int waiting = pages.get(Tab.REQUESTS).size() + pages.get(Tab.INVITES).size();
        if (waiting > 0) {
            String note = "待处理   " + waiting;
            label(g, note, 582 - font.width(note), 21, GOLD);
        }
        button(g, "×", 596, 13, 24, 23, TEXT, true, this::onClose);
        g.fill(419, 57, 420, 334, LINE);
        button(g, "返回主菜单", 431, 352, 88, 27, TEXT, true, () -> MatchClient.send("hub", "menu"));
        button(g, "对战大厅", 527, 352, 94, 27, GOLD, true, () -> MatchClient.send("hub", "battle"));
    }

    private void directory(GuiGraphics g) {
        for (var section : Tab.values()) {
            int x = 17 + section.ordinal() * 78;
            int count = pages.get(section).size();
            boolean active = tab == section;
            boolean attention = (section == Tab.INVITES || section == Tab.REQUESTS) && count > 0;
            boolean hover = over(x, 55, 77, 26);
            if (active || hover)
                g.fillGradient(x, 55, x + 77, 81, 0xff122943, active ? 0xff2b536e : 0xff203f5b);
            g.fill(x, 80, x + 77, 81, active ? GOLD : hover ? SKY : LINE);
            String name = section.name + (count > 0 ? " " + count : "");
            center(g, fit(name, 73), x + 38, 64, active || attention ? GOLD : hover ? TEXT : DIM);
            actions.add(new Action(x, 55, 77, 26, () -> { tab = section; page = 0; }));
        }
        List<Player> entries = pages.get(tab);
        if (entries.isEmpty()) {
            MatchArt.icon(g, tab == Tab.INVITES ? "blue" : "human", 187, 147, 48);
            center(g, tab.empty, 211, 208, DIM);
        }
        for (int i = page * PAGE_SIZE; i < Math.min((page + 1) * PAGE_SIZE, entries.size()); i++)
            playerRow(g, entries.get(i), 89 + i % PAGE_SIZE * 37);
        label(g, "共 " + entries.size() + " 人", 22, 321, DIM);
        if (pageCount() > 1) {
            button(g, "‹", 292, 314, 24, 22, TEXT, page > 0, () -> turn(-1));
            center(g, (page + 1) + " / " + pageCount(), 349, 321, TEXT);
            button(g, "›", 382, 314, 24, 22, TEXT, page + 1 < pageCount(), () -> turn(1));
        }
    }

    private void playerRow(GuiGraphics g, Player p, int y) {
        boolean hover = over(17, y, 389, 34);
        boolean target = p.id.equals(focus);
        g.fill(17, y, 406, y + 34, hover ? 0xff1d415c : target ? 0xff21374b : 0xff102538);
        if (target || hover) g.fill(17, y, 19, y + 34, target ? GOLD : SKY);
        face(g, p, 25, y + 5);
        label(g, fit(p.name, 179), 58, y + 6, target ? GOLD : TEXT);
        String status = !p.online ? "离线" : p.inRoom ? "对战中" : p.inParty ? "组队中" : p.inHub ? "王城大厅" : "在线";
        int expires = p.expires - (int)((System.nanoTime() - snapshotTime) / 1_000_000_000L);
        if (tab == Tab.INVITES) status = expires > 0 ? "邀请剩余 " + expires + " 秒" : "邀请已过期";
        else if (p.friend && tab != Tab.FRIENDS) status += "  ·  好友";
        else if (tab == Tab.SENT) status += "  ·  等待对方确认";
        label(g, fit(status, 179), 58, y + 20, p.online ? MINT : DIM);
        int by = y + 6;
        if (tab == Tab.INVITES) {
            boolean available = !locked && leader.isEmpty() && expires > 0;
            button(g, "加入队伍", 245, by, 76, 22, GOLD, available, () -> send("join", p));
            button(g, "谢绝", 327, by, 72, 22, TEXT, !locked && expires > 0, () -> send("reject", p));
            if (hover && !available)
                hint = expires <= 0 ? "请让对方重新邀请" : locked ? "队伍当前已锁定" : "请先离开当前队伍";
        } else if (tab == Tab.REQUESTS || p.pending.equals("in")) {
            button(g, "同意申请", 245, by, 76, 22, GOLD, true, () -> send("accept", p));
            button(g, "拒绝", 327, by, 72, 22, TEXT, true, () -> send("decline", p));
        } else {
            if (tab == Tab.FRIENDS || p.friend) {
                button(g, "删除好友", 245, by, 76, 22, DIM, true, () ->
                        confirm = new Confirm("删除好友 " + p.name + "？", "social_remove", p.id));
            } else if (tab == Tab.SENT || p.pending.equals("out")) {
                button(g, "撤回申请", 245, by, 76, 22, TEXT, true, () -> send("cancel", p));
            } else {
                button(g, "添加好友", 245, by, 76, 22, GOLD, true, () -> send("add", p));
                actions.add(new Action(17, y, 223, 34, () -> send("add", p)));
                if (over(17, y, 223, 34)) hint = "左键向 " + p.name + " 发送好友申请";
            }
            String blocked = inviteBlock(p);
            button(g, p.invited ? "已邀请" : "邀请组队", 327, by, 72, 22, SKY,
                    blocked.isEmpty(), () -> send("invite", p));
            if (over(327, by, 72, 22) && !blocked.isEmpty()) hint = blocked;
        }
    }

    private static void send(String action, Player player) {
        MatchClient.send("social_" + action, player.id);
    }

    private String inviteBlock(Player player) {
        if (locked) return "队伍当前已锁定";
        if (!leader.isEmpty() && !leader.equals(self)) return "只有队长能邀请新队员";
        if (party.size() >= CAPACITY) return "队伍已满";
        if (!player.online) return "对方已离线";
        if (player.inParty) return "对方已在队伍中";
        if (player.inRoom || !player.inHub) return "对方回到王城大厅后才能组队";
        if (player.invited) return "已发出组队邀请，等待对方确认";
        return "";
    }

    private void team(GuiGraphics g) {
        MatchArt.icon(g, "ready", 432, 56, 21);
        label(g, "我的队伍", 458, 63, GOLD);
        String count = Math.max(1, party.size()) + " / " + CAPACITY;
        label(g, count, 616 - font.width(count), 63, SKY);
        g.fill(431, 80, 621, 81, BRASS);
        for (int i = 0; i < CAPACITY; i++) {
            int y = 89 + i * 39;
            Player member = i < party.size() ? party.get(i) : null;
            if (i == 0 && member == null && minecraft.player != null) {
                member = new Player(self, minecraft.player.getUUID(), minecraft.player.getName().getString(), selfFrame, true, false, "",
                        false, false, true, false, 0);
            }
            if (member != null) memberRow(g, member, y);
            else {
                g.fill(431, y, 621, y + 35, 0x68030e1b);
                g.renderOutline(439, y + 6, 23, 23, LINE);
                center(g, "+", 450, y + 14, DIM);
                label(g, "空位", 471, y + 14, 0xff748ca3);
            }
        }
        if (locked) {
            MatchArt.icon(g, "lock", 473, 299, 18);
            label(g, "队伍已锁定", 498, 304, DIM);
        } else if (leader.isEmpty()) {
            center(g, "邀请在线玩家一起组队", 526, 305, SKY);
        } else {
            button(g, "离开队伍", 474, 295, 104, 26, TEXT, true,
                    () -> confirm = new Confirm("确定离开当前队伍？", "social_leave", ""));
        }
    }

    private void memberRow(GuiGraphics g, Player p, int y) {
        boolean me = p.id.equals(self), captain = p.id.equals(leader);
        g.fillGradient(431, y, 621, y + 35, captain ? 0xff29415a : 0xff16324a, 0xff0c1c30);
        if (captain) g.fill(431, y, 433, y + 35, GOLD);
        face(g, p, 439, y + 6);
        label(g, fit(p.name + (me ? "  ·  我" : ""), 144), 471, y + 6, captain ? GOLD : TEXT);
        if (leader.equals(self) && !me && !locked) {
            button(g, "转让队长", 471, y + 17, 70, 17, SKY, true,
                    () -> confirm = new Confirm("将队长转让给 " + p.name + "？", "social_leader", p.id));
            button(g, "移出", 548, y + 17, 64, 17, ROSE, true,
                    () -> confirm = new Confirm("将 " + p.name + " 移出队伍？", "social_kick", p.id));
        } else {
            label(g, captain ? "队长" : leader.isEmpty() ? "未组队" : "队员", 471, y + 21, captain ? GOLD : DIM);
        }
    }

    private void face(GuiGraphics g, Player p, int x, int y) {
        var connection = minecraft.getConnection();
        var info = p.online && connection != null ? connection.getPlayerInfo(p.profile) : null;
        HubFrames.face(g, info == null ? null : info.getSkin(), p.border.id(), x - 3, y - 3, 30);
        g.fill(x + 17, y + 17, x + 26, y + 26, INK);
        g.fill(x + 19, y + 19, x + 24, y + 24, p.online ? MINT : DIM);
    }

    private String advice() {
        return switch (tab) {
            case ONLINE -> "左键点击玩家头像或名字发送好友申请";
            case FRIENDS -> "好友回到王城大厅后即可邀请组队";
            case REQUESTS -> "同意申请后，双方都会出现在好友列表中";
            case SENT -> "对方确认之前，可以撤回好友申请";
            case INVITES -> "组队邀请有效期为 60 秒";
        };
    }

    private void dialog(GuiGraphics g) {
        actions.clear();
        g.fill(2, 2, WIDTH - 2, HEIGHT - 2, 0xcd020813);
        g.fillGradient(161, 135, 477, 253, 0xff21415f, INK);
        g.renderOutline(161, 135, 316, 118, BRASS);
        diamond(g, 319, 135, 4, GOLD);
        center(g, fit(confirm.prompt, 292), 319, 169, TEXT);
        button(g, "取消", 206, 201, 108, 27, TEXT, true, () -> confirm = null);
        button(g, "确认", 324, 201, 108, 27, GOLD, true, () -> {
            if (confirm != null && stillValid(confirm)) MatchClient.send(confirm.action, confirm.id);
            confirm = null;
        });
    }

    private boolean over(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void button(GuiGraphics g, String text, int x, int y, int w, int h,
                        int color, boolean enabled, Runnable click) {
        boolean hover = enabled && over(x, y, w, h);
        int edge = !enabled ? LINE : hover ? TEXT : color == GOLD ? BRASS : 0xff41617b;
        int fill = !enabled ? 0xff142434 : hover ? 0xff327396 : color == GOLD ? 0xff245474 : 0xff1b354d;
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, fill, 0xff0b1b2e);
        g.renderOutline(x, y, w, h, edge);
        if (enabled) actions.add(new Action(x, y, w, h, click));
        center(g, text, x + w / 2, y + (h - font.lineHeight) / 2, enabled ? color : 0xff73879a);
    }

    private static void diamond(GuiGraphics g, int x, int y, int radius, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().rotate((float)(Math.PI * .25));
        g.fill(-radius, -radius, radius, radius, color);
        g.pose().popMatrix();
    }

    private void center(GuiGraphics g, String text, int x, int y, int color) {
        label(g, text, x - font.width(text) / 2, y, color);
    }

    private void label(GuiGraphics g, String text, int x, int y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    private String fit(String text, int limit) {
        return font.width(text) > limit ? font.plainSubstrByWidth(text, limit - font.width("…")) + "…" : text;
    }
}
