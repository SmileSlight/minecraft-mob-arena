package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.HeroRoles;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static dev.mobarena.fullmod.client.ClientRoster.flag;
import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** Room browser, team lobby, simultaneous bans, ordered picks and scoreboard. */
public final class MatchScreen extends Screen {
    private static final int WIDTH = 686, HEIGHT = 394, CENTER = WIDTH / 2;
    private static final int SIDE_WIDTH = 144, CONTENT_X = 168, CONTENT_WIDTH = 350;
    private static final int IVORY = 0xfff6e9d1, GOLD = 0xffeacd8d, MUTED = 0xffa0b9ba;
    private static final int TEAL = 0xff7cdccd, BLUE = 0xff77ceff, RED = 0xffff9189;
    private static final int BORDER = 0xff365159, PANEL = 0xff10212a;
    private static final int ROWS = 6, COLUMNS = 7, PAGE_SIZE = 5 * COLUMNS;
    private static final List<String> LANES = List.of("top", "jungle", "mid", "bot", "support", "auto");
    private static final List<String> PROFESSIONS = List.of("", "战士", "坦克", "刺客", "法师", "射手", "辅助");
    private static final List<String> SKILL_LABELS = List.of("被动", "Q", "W", "E", "R");
    private static final int[] SLOTS = {6, 2, 3, 4, 5};
    private final List<Region> actions = new ArrayList<>();
    private final List<Seat> players = new ArrayList<>();
    private final List<Room> rooms = new ArrayList<>();
    private final Set<String> bans = new HashSet<>(), picks = new HashSet<>();
    private final Map<String, Identifier> portraits = new HashMap<>();
    private final Map<String, Identifier> skills = new HashMap<>();
    private List<Component> tooltip = List.of();
    private float scale;
    private int left, top;
    private double cursorX, cursorY;
    private int room, side, seconds, progress, winner, page, pageCount;
    private int blueKills, redKills, duration;
    private boolean op, confirmingLeave;
    private long noticeUntil;
    private String phase = "", self = "", turn = "", message = "", lastNotice = "", selected = "";
    private String laneFilter = "", profession = "";
    private String mapError = "";
    private Seat me;

    private record Seat(String id, String name, int side, String lane, String hero, boolean ready,
                        String ban, boolean banned, int kills, int deaths, int assists) {
        Seat(JsonObject p) {
            this(str(p, "id"), str(p, "name"), integer(p, "side"), str(p, "lane"), str(p, "hero"),
                    flag(p, "ready"), str(p, "ban"), flag(p, "banned") || !str(p, "ban").isEmpty(),
                    integer(p, "kills"), integer(p, "deaths"), integer(p, "assists"));
        }
    }

    private record Room(int id, String name, String phase, int blue, int red, int progress) {
        Room(JsonObject r) {
            this(integer(r, "id"), str(r, "name"), str(r, "phase"), integer(r, "blue"),
                    integer(r, "red"), integer(r, "progress"));
        }
    }

    private record Region(int x, int y, int w, int h, Runnable onClick) {
        boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }
    }

    public MatchScreen(JsonObject snapshot) {
        super(Component.literal("峡谷对战"));
        update(snapshot);
    }

    public void update(JsonObject snapshot) {
        String next = string(snapshot, "phase", "browser");
        boolean changed = !phase.equals(next) || room != integer(snapshot, "room");
        phase = next;
        room = integer(snapshot, "room");
        side = integer(snapshot, "side");
        seconds = Math.max(0, integer(snapshot, "seconds"));
        progress = Math.clamp(integer(snapshot, "progress"), 0, 100);
        winner = (int)number(snapshot, "winner", -1);
        blueKills = integer(snapshot, "blueKills");
        redKills = integer(snapshot, "redKills");
        duration = integer(snapshot, "time");
        mapError = str(snapshot, "mapError");
        op = flag(snapshot, "op");
        self = str(snapshot, "self");
        turn = str(snapshot, "turn");
        players.clear();
        rooms.clear();
        bans.clear();
        picks.clear();
        me = null;
        if (snapshot.has("rooms")) for (var raw : snapshot.getAsJsonArray("rooms")) rooms.add(new Room(raw.getAsJsonObject()));
        if (snapshot.has("bans")) for (var raw : snapshot.getAsJsonArray("bans")) bans.add(raw.getAsString());
        if (snapshot.has("players")) for (var raw : snapshot.getAsJsonArray("players")) {
            Seat seat = new Seat(raw.getAsJsonObject());
            players.add(seat);
            if (seat.id.equals(self)) me = seat;
            if (!seat.hero.isEmpty()) picks.add(seat.hero);
        }
        if (changed) {
            actions.clear();
            confirmingLeave = false;
            selected = profession = laneFilter = "";
            if (phase.equals("pick") && me != null && !me.lane.equals("auto")) laneFilter = me.lane;
            page = 0;
            message = lastNotice = "";
        }
        String notice = str(snapshot, "message");
        if (!notice.isBlank() && !notice.equals(lastNotice)) {
            message = notice;
            noticeUntil = System.nanoTime() + 3_000_000_000L;
        }
        lastNotice = notice;
    }

    private static String str(JsonObject obj, String key) { return string(obj, key, ""); }
    private static int integer(JsonObject obj, String key) { return (int)number(obj, key, 0); }
    private static void send(String action) { MatchClient.send(action, ""); }

    @Override
    protected void init() {
        scale = Math.min(1.35f, Math.min((width - 8f) / WIDTH, (height - 8f) / HEIGHT));
        left = Math.round((width - WIDTH * scale) / 2);
        top = Math.round((height - HEIGHT * scale) / 2);
        actions.clear();
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return phase.equals("browser"); }

    @Override public void onClose() {
        if (phase.equals("browser")) {
            send("close");
            super.onClose();
        }
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE && !phase.equals("browser")) {
            if (phase.equals("result")) send("leave");
            else confirmingLeave = !confirmingLeave;
            actions.clear();
            return true;
        }
        if (confirmingLeave) return true;
        if (event.key() == GLFW.GLFW_KEY_PAGE_DOWN || event.key() == GLFW.GLFW_KEY_PAGE_UP) {
            page = Math.clamp(page + (event.key() == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1), 0, Math.max(0, pageCount - 1));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        double x = (event.x() - left) / scale, y = (event.y() - top) / scale;
        for (var region : actions) {
            if (region.contains(x, y)) {
                region.onClick.run();
                actions.clear();
                return true;
            }
        }
        return false;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (confirmingLeave || pageCount <= 1 || vertical == 0) return false;
        page = Math.clamp(page + (vertical > 0 ? -1 : 1), 0, pageCount - 1);
        return true;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        actions.clear();
        tooltip = List.of();
        cursorX = (mouseX - left) / scale;
        cursorY = (mouseY - top) / scale;
        g.fill(0, 0, width, height, 0x99040a10);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        g.fillGradient(0, 0, WIDTH, HEIGHT, 0xff162e37, 0xff08141e);
        g.renderOutline(0, 0, WIDTH, HEIGHT, 0xff847355);
        g.fill(1, 1, WIDTH - 1, 42, 0xff0c1c25);
        g.fill(1, 41, WIDTH - 1, 42, BORDER);
        if (phase.equals("browser")) browser(g);
        else {
            header(g);
            if (mapError.isEmpty()) {
                team(g, 0, 12);
                team(g, 1, WIDTH - 12 - SIDE_WIDTH);
            }
            switch (phase) {
                case "lobby" -> lobby(g);
                case "ban", "pick" -> draft(g);
                case "result" -> result(g);
                default -> centered(g, "正在进入峡谷", CENTER, 179, GOLD);
            }
            if (!phase.equals("result")) button(g, "离开房间", 12, 356, SIDE_WIDTH, 25, true, false,
                    () -> confirmingLeave = true);
        }
        if (confirmingLeave) leaveDialog(g);
        else if (mapError.isEmpty() && !message.isBlank() && System.nanoTime() < noticeUntil) {
            String shown = fit(message, 390);
            int half = font.width(shown) / 2 + 13;
            g.fill(CENTER - half, 9, CENTER + half, 33, 0xff392d25);
            g.renderOutline(CENTER - half, 9, half * 2, 24, 0xffac885d);
            centered(g, shown, CENTER, 17, 0xffffdda0);
        }
        g.pose().popMatrix();
        if (!tooltip.isEmpty()) g.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
    }

    private void browser(GuiGraphics g) {
        heading(g, "峡谷对战", 18, 14, GOLD, 1.35f);
        label(g, "5 对 5", 97, 18, MUTED);
        button(g, "刷新", 542, 10, 58, 22, true, false, () -> send("refresh"));
        button(g, "关闭", 608, 10, 63, 22, true, false, this::onClose);
        MatchPreview.draw(g, 18, 59, 236, "");
        swatch(g, 18, 312, BLUE, "蓝方基地");
        swatch(g, 113, 312, RED, "红方基地");
        swatch(g, 18, 333, 0xffca96ff, "大龙");
        swatch(g, 113, 333, 0xfff7bc5b, "小龙");
        label(g, "摧毁敌方基地，赢得对局。", 18, 365, IVORY);
        int x = 272;
        label(g, "房间", x + 10, 58, MUTED);
        label(g, "蓝方", x + 142, 58, BLUE);
        label(g, "红方", x + 191, 58, RED);
        label(g, "进度", x + 243, 58, MUTED);
        paginate(rooms.size(), ROWS);
        if (rooms.isEmpty()) {
            centered(g, "暂无开放的房间", 469, 181, IVORY);
            centered(g, op ? "创建房间后可邀请玩家加入" : "等待管理员创建房间", 469, 202, MUTED);
        }
        for (int i = page * ROWS; i < Math.min(rooms.size(), (page + 1) * ROWS); i++) {
            Room entry = rooms.get(i);
            int y = 76 + (i % ROWS) * 43;
            boolean joinable = entry.phase.equals("lobby") && entry.blue + entry.red < 10;
            boolean hover = over(x, y, 397, 39) && joinable;
            g.fill(x, y, x + 397, y + 39, hover ? 0xff203a41 : PANEL);
            g.fill(x, y, x + 2, y + 39, joinable ? TEAL : BORDER);
            label(g, fit(entry.name.isBlank() ? "峡谷 " + entry.id : entry.name, 119), x + 10, y + 8, IVORY);
            label(g, "房间 " + entry.id, x + 10, y + 23, MUTED);
            label(g, entry.blue + " / 5", x + 142, y + 15, BLUE);
            label(g, entry.red + " / 5", x + 191, y + 15, RED);
            String status = switch (entry.phase) {
                case "lobby" -> entry.progress < 100 ? "布置 " + entry.progress + "%" : joinable ? "等待中" : "已满员";
                case "ban", "pick" -> "禁选中";
                case "result" -> "已结束";
                default -> "对战中";
            };
            label(g, status, x + 243, y + 15, joinable ? TEAL : MUTED);
            Runnable join = () -> MatchClient.send("join", Integer.toString(entry.id));
            button(g, "加入", x + 328, y + 8, 61, 23, joinable, joinable, join);
            if (joinable) actions.add(new Region(x, y, 397, 39, join));
        }
        if (pageCount > 1) pager(g, 275, 357);
        if (op) button(g, "创建房间", 555, 353, 114, 28, true, true, () -> send("create"));
    }

    private void header(GuiGraphics g) {
        label(g, "峡谷    /    " + room + " 号房", 17, 17, GOLD);
        String stage = switch (phase) {
            case "lobby" -> "分路准备";
            case "ban" -> me != null && me.banned ? "等待禁用结束" : "禁用一名英雄";
            case "pick" -> self.equals(turn) ? "请锁定你的英雄" : "等待 " + currentName() + " 选择";
            case "result" -> mapError.isEmpty() ? "对局结算" : "房间已关闭";
            default -> "进入对局";
        };
        heading(g, stage, CENTER - Math.round(font.width(stage) * .65f), 14, IVORY, 1.3f);
        if (phase.equals("ban") || phase.equals("pick") || phase.equals("result")) {
            String time = seconds + " 秒";
            String timeout = switch (phase) {
                case "ban" -> me != null && !me.banned ? "超时跳过" : "禁用剩余";
                case "pick" -> self.equals(turn) ? "超时按分路自动选取" : "本轮剩余";
                default -> "自动返回大厅";
            };
            int timeX = WIDTH - 18 - Math.round(font.width(time) * 1.45f);
            label(g, timeout, timeX - 9 - font.width(timeout), 17, MUTED);
            heading(g, time, timeX, 13, seconds <= 5 ? RED : GOLD, 1.45f);
        } else {
            String text = "已加入  " + players.size() + " / 10";
            label(g, text, WIDTH - 17 - font.width(text), 17, MUTED);
        }
    }

    private String currentName() {
        for (var seat : players) if (seat.id.equals(turn)) return seat.name;
        return "其他玩家";
    }

    private void team(GuiGraphics g, int team, int x) {
        int color = team == 0 ? BLUE : RED;
        var members = players.stream().filter(p -> p.side == team).toList();
        g.fillGradient(x, 51, x + SIDE_WIDTH, 345, team == 0 ? 0xff153444 : 0xff38232e, 0xff0e1c24);
        g.fill(x, 51, x + SIDE_WIDTH, 53, color);
        String name = (team == 0 ? "蓝方" : "红方") + (side == team ? "   ·   我方" : "");
        label(g, name, x + 8, 62, color);
        label(g, members.size() + " / 5", x + SIDE_WIDTH - 33, 62, MUTED);
        for (int row = 0; row < 5; row++) {
            int y = 80 + row * 45;
            if (row >= members.size()) {
                g.fill(x + 4, y, x + SIDE_WIDTH - 4, y + 41, 0x4804121b);
                centered(g, "空位", x + SIDE_WIDTH / 2, y + 16, 0xff6c848d);
                continue;
            }
            Seat seat = members.get(row);
            boolean current = phase.equals("pick") && turn.equals(seat.id);
            boolean local = seat.id.equals(self);
            g.fill(x + 4, y, x + SIDE_WIDTH - 4, y + 41, current ? 0xff423923 : local ? 0x88315156 : 0x810b1721);
            if (current || local) g.fill(x + 4, y, x + 6, y + 41, current ? GOLD : color);
            if (!seat.hero.isEmpty()) {
                portrait(g, seat.hero, x + 8, y + 5, 31);
            } else {
                int sideColor = local ? IVORY : color;
                centered(g, HeroRoles.laneName(seat.lane), x + 24, y + 16, sideColor);
            }
            label(g, fit(seat.name, 92), x + 43, y + 7, local ? GOLD : IVORY);
            String state = switch (phase) {
                case "lobby" -> seat.ready ? "已准备" : "准备中";
                case "ban" -> seat.banned ? "已确认" : "禁用中";
                case "result" -> seat.kills + " / " + seat.deaths + " / " + seat.assists;
                default -> current ? "选择中" : seat.hero.isEmpty() ? "等待选择" : ClientRoster.name(seat.hero);
            };
            if (!seat.hero.isEmpty() && !phase.equals("result"))
                state = HeroRoles.laneName(seat.lane) + "  " + state;
            boolean confirmed = seat.ready && phase.equals("lobby") || seat.banned && phase.equals("ban");
            label(g, fit(state, 92), x + 43, y + 24, current ? GOLD : confirmed ? TEAL : MUTED);
            if (over(x + 4, y, SIDE_WIDTH - 8, 41)) {
                var lines = new ArrayList<Component>();
                lines.add(SkeletonGuide.text(seat.name + "  ·  " + HeroRoles.laneName(seat.lane), color));
                if (!seat.hero.isEmpty()) lines.add(SkeletonGuide.text(ClientRoster.name(seat.hero) + "  " + HeroRoles.role(seat.hero), IVORY));
                if (!seat.ban.isEmpty()) lines.add(SkeletonGuide.text("已禁用  " + ClientRoster.name(seat.ban), RED));
                tooltip = lines;
            }
        }
        if (phase.equals("lobby")) {
            long ready = members.stream().filter(Seat::ready).count();
            centered(g, "已准备  " + ready + " / " + members.size(), x + SIDE_WIDTH / 2, 321, TEAL);
        } else if (phase.equals("result")) {
            centered(g, "击杀 / 阵亡 / 助攻", x + SIDE_WIDTH / 2, 321, MUTED);
        } else {
            label(g, "禁用", x + 8, 321, RED);
            int slot = 0;
            for (var player : members) {
                int px = x + 33 + slot++ * 21;
                if (!player.ban.isBlank()) {
                    portrait(g, player.ban, px, 315, 20);
                    if (over(px, 315, 20, 20)) tooltip = List.of(SkeletonGuide.text("禁用  " + ClientRoster.name(player.ban), RED));
                } else if (player.banned) {
                    boolean concealed = phase.equals("ban") && team != side;
                    centered(g, concealed ? "?" : "–", px + 10, 321, MUTED);
                    if (over(px, 315, 20, 20)) tooltip = List.of(SkeletonGuide.text(
                            concealed ? "禁用阶段结束后揭晓" : "本轮跳过禁用", MUTED));
                }
            }
        }
    }

    private void lobby(GuiGraphics g) {
        String lane = me == null || me.lane.isBlank() ? "auto" : me.lane;
        MatchPreview.draw(g, CENTER - 82, 53, 164, lane);
        if (progress < 100) {
            g.fill(CONTENT_X, 225, CONTENT_X + CONTENT_WIDTH, 229, BORDER);
            g.fill(CONTENT_X, 225, CONTENT_X + CONTENT_WIDTH * progress / 100, 229, TEAL);
            centered(g, "地图布置中  " + progress + "%", CENTER, 235, TEAL);
        } else {
            centered(g, "选择分路", CENTER, 233, GOLD);
        }
        for (int i = 0; i < LANES.size(); i++) {
            String candidate = LANES.get(i);
            boolean taken = !candidate.equals("auto") && players.stream().anyMatch(p ->
                    p.side == side && !p.id.equals(self) && p.lane.equals(candidate));
            int x = CONTENT_X + i * 59;
            button(g, HeroRoles.laneName(candidate), x, 253, 55, 24,
                    !taken && me != null && !me.ready, lane.equals(candidate), () -> MatchClient.send("lane", candidate));
            if (over(x, 253, 55, 24)) {
                String hint = taken ? "队友已选择这条分路" : me != null && me.ready ? "先取消准备，再调整分路" : duty(candidate);
                tooltip = List.of(SkeletonGuide.text(hint, IVORY));
            }
        }
        centered(g, duty(lane), CENTER, 288, IVORY);
        centered(g, "双方各五人准备后，自动进入禁选。", CENTER, 309, MUTED);
        if (op) {
            boolean full = players.stream().filter(p -> p.side != side).count() >= 5;
            button(g, full ? "交换阵营" : side == 0 ? "转到红方" : "转到蓝方", WIDTH - 12 - SIDE_WIDTH, 356, SIDE_WIDTH, 25,
                    me != null, false,
                    () -> MatchClient.send("side", Integer.toString(1 - side)));
            if (full && over(WIDTH - 12 - SIDE_WIDTH, 356, SIDE_WIDTH, 25))
                tooltip = List.of(SkeletonGuide.text("优先与对方同分路玩家交换，双方需重新准备。", GOLD));
            button(g, "开始禁选", CENTER + 5, 356, 116, 25, progress == 100 && me != null, false, () -> send("start"));
            if (over(CENTER + 5, 356, 116, 25)) tooltip = List.of(SkeletonGuide.text(
                    progress < 100 ? "地图布置完成后可开始禁选" : "管理员可在人数不足时提前开始", GOLD));
        }
        boolean ready = me != null && me.ready;
        button(g, ready ? "取消准备" : "准备", op ? CENTER - 121 : CENTER - 72, 356, op ? 116 : 144, 25,
                me != null, !ready, () -> send("ready"));
    }

    private static String duty(String lane) {
        return switch (lane) {
            case "top" -> "上路单人对线，守住前排，带线牵制。";
            case "jungle" -> "清理野区，支援队友，争夺大小龙。";
            case "mid" -> "中路单人发育，推线后游走支援。";
            case "bot" -> "与辅助在下路发育，持续输出攻塔。";
            case "support" -> "守护下路队友，布置视野，治疗或开团。";
            default -> "补位将分配本队尚未有人选择的分路。";
        };
    }

    private void draft(GuiGraphics g) {
        boolean banning = phase.equals("ban");
        boolean eligible = me != null && (banning ? !me.banned : !turn.isBlank() && turn.equals(self) && me.hero.isEmpty());
        filters(g);
        List<String> visible = ClientRoster.visibleHeroes().stream()
                .filter(id -> laneFilter.isEmpty() || HeroRoles.lanes(id).contains(laneFilter))
                .filter(id -> profession.isEmpty() || profession.equals(HeroRoles.profession(id))).toList();
        paginate(visible.size(), PAGE_SIZE);
        for (int i = page * PAGE_SIZE; i < Math.min(visible.size(), (page + 1) * PAGE_SIZE); i++) {
            int slot = i % PAGE_SIZE;
            int x = CONTENT_X + slot % COLUMNS * 50, y = 99 + slot / COLUMNS * 41;
            String hero = visible.get(i);
            boolean selectedCard = hero.equals(selected);
            boolean unpickable = bannedOrPicked(hero);
            boolean hovered = over(x, y, 48, 39);
            g.fill(x, y, x + 48, y + 39, selectedCard ? 0xff3b3828 : hovered ? 0xff29454e : 0xff11232c);
            if (selectedCard || hovered) g.renderOutline(x, y, 48, 39, selectedCard ? GOLD : TEAL);
            portrait(g, hero, x + 10, y, 28);
            centered(g, fit(ClientRoster.name(hero), 46), x + 24, y + 28, unpickable ? MUTED : selectedCard ? GOLD : IVORY);
            if (unpickable) {
                g.fill(x + 1, y + 1, x + 47, y + 27, 0xb007121b);
                boolean ban = bans.contains(hero);
                centered(g, ban ? "已禁" : "已选", x + 24, y + 10, ban ? RED : BLUE);
            }
            if (hovered) heroTooltip(hero);
            actions.add(new Region(x, y, 48, 39, () -> selected = hero));
        }
        if (visible.isEmpty()) {
            centered(g, "没有符合条件的英雄", CENTER, 179, MUTED);
            button(g, "清除筛选", CENTER - 46, 199, 92, 22, true, false, () -> laneFilter = profession = "");
        }
        if (!selected.isEmpty()) skillStrip(g);
        else centered(g, "点选英雄可查看技能与定位", CENTER, 323, MUTED);
        if (pageCount > 1) pager(g, WIDTH - 146, 357);
        if (banning && eligible) button(g, "跳过禁用", 212, 356, 89, 25, true, false, () -> send("ban"));
        String label = banning ? "确认禁用" : "锁定英雄";
        if (!eligible) label = banning ? "已提交禁用" : me != null && !me.hero.isEmpty() ? "已锁定" : "等待轮次";
        button(g, label, banning && eligible ? 309 : CENTER - 76, 356, 152, 25,
                eligible && !selected.isEmpty() && !bannedOrPicked(selected), true,
                () -> MatchClient.send(banning ? "ban" : "pick", selected));
    }

    private boolean bannedOrPicked(String hero) {
        return bans.contains(hero) || picks.contains(hero);
    }

    private void filters(GuiGraphics g) {
        for (int i = 0; i < LANES.size(); i++) {
            String lane = i == 0 ? "" : LANES.get(i - 1);
            tab(g, lane.isEmpty() ? "全分路" : HeroRoles.laneName(lane), CONTENT_X + 59 * i, 51, 55,
                    laneFilter.equals(lane), () -> {
                        laneFilter = lane;
                        selected = "";
                        page = 0;
                    });
        }
        for (int i = 0; i < PROFESSIONS.size(); i++) {
            String type = PROFESSIONS.get(i);
            tab(g, type.isEmpty() ? "全定位" : type, CONTENT_X + 50 * i, 74, 48, profession.equals(type), () -> {
                profession = type;
                selected = "";
                page = 0;
            });
        }
    }

    private void heroTooltip(String hero) {
        var lines = new ArrayList<Component>();
        String preferred = HeroRoles.lanes(hero).stream().map(HeroRoles::laneName).collect(Collectors.joining(" / "));
        lines.add(SkeletonGuide.text(ClientRoster.name(hero) + "   " + HeroRoles.role(hero), GOLD));
        if (!preferred.isBlank()) lines.add(SkeletonGuide.text("推荐  " + preferred, TEAL));
        lines.add(SkeletonGuide.text(HeroRoles.specialty(hero), IVORY));
        if (bannedOrPicked(hero)) lines.add(SkeletonGuide.text(bans.contains(hero) ? "本局已禁用" : "已有玩家锁定", RED));
        tooltip = lines;
    }

    private void skillStrip(GuiGraphics g) {
        g.fill(CONTENT_X, 307, CONTENT_X + CONTENT_WIDTH, 346, PANEL);
        label(g, fit(ClientRoster.name(selected) + "   " + HeroRoles.role(selected), 170), CONTENT_X + 7, 314, GOLD);
        label(g, fit(HeroRoles.specialty(selected), 170), CONTENT_X + 7, 330, MUTED);
        for (int i = 0; i < SLOTS.length; i++) {
            int x = 350 + i * 34;
            int slot = SLOTS[i];
            String id = ClientRoster.skillId(selected, slot, false);
            if (id.isBlank()) continue;
            String asset = ClientRoster.assetKey(selected) + "/" + ClientRoster.assetKey(id);
            Identifier icon = skills.computeIfAbsent(asset, key -> Identifier.fromNamespaceAndPath("mobarena", "textures/item/skill/" + key + ".png"));
            boolean hover = over(x, 309, 28, 37);
            g.renderOutline(x + 2, 309, 24, 24, hover ? GOLD : BORDER);
            g.blit(RenderPipelines.GUI_TEXTURED, icon, x + 3, 310, 0, 0, 22, 22, 16, 16, 16, 16);
            centered(g, SKILL_LABELS.get(i), x + 14, 335, hover ? GOLD : MUTED);
            if (hover) {
                var lines = new ArrayList<Component>();
                SkeletonGuide.tooltip("skill_icon/" + asset, lines);
                tooltip = lines;
            }
        }
    }

    private void result(GuiGraphics g) {
        button(g, "返回大厅", CENTER - 76, 356, 152, 25, true, true, () -> send("leave"));
        if (!mapError.isEmpty()) {
            String title = "地图布置失败";
            heading(g, title, CENTER - font.width(title), 138, RED, 2);
            int y = 187;
            for (String line : SkeletonGuide.wrapText(mapError, WIDTH - 96, font::width)) {
                centered(g, line, CENTER, y, IVORY);
                y += 14;
            }
            return;
        }
        boolean draw = winner < 0;
        String outcome = draw ? "对局结束" : winner == side ? "胜利" : "战败";
        int ink = draw ? IVORY : side == winner ? GOLD : RED;
        heading(g, outcome, CENTER - font.width(outcome), 86, ink, 2);
        if (!draw) centered(g, (winner == 0 ? "蓝方" : "红方") + "获胜", CENTER, 120, winner == 0 ? BLUE : RED);
        String elapsed = duration / 60 + " 分 " + duration % 60 + " 秒";
        centered(g, "团队击杀   ·   " + elapsed, CENTER, 155, MUTED);
        centered(g, Integer.toString(blueKills), CENTER - 45, 177, BLUE);
        centered(g, "/", CENTER, 177, MUTED);
        centered(g, Integer.toString(redKills), CENTER + 45, 177, RED);
        if (me != null && !me.hero.isEmpty()) {
            portrait(g, me.hero, CENTER - 31, 207, 62);
            centered(g, ClientRoster.name(me.hero) + "  ·  " + HeroRoles.laneName(me.lane), CENTER, 277, GOLD);
            centered(g, "击杀 " + me.kills + "    阵亡 " + me.deaths + "    助攻 " + me.assists, CENTER, 300, IVORY);
        }
    }

    private void leaveDialog(GuiGraphics g) {
        actions.clear();
        tooltip = List.of();
        g.fill(1, 1, WIDTH - 1, HEIGHT - 1, 0xc0040b11);
        g.fill(CENTER - 127, 137, CENTER + 127, 247, PANEL);
        g.renderOutline(CENTER - 127, 137, 254, 110, 0xff9b865c);
        centered(g, "确认离开房间？", CENTER, 162, GOLD);
        centered(g, phase.equals("lobby") ? "当前分路将释放给其他队友。" : "本轮禁选将取消，其他玩家需要重新准备。", CENTER, 182, IVORY);
        button(g, "继续", CENTER - 105, 206, 100, 24, true, true, () -> confirmingLeave = false);
        button(g, "离开", CENTER + 5, 206, 100, 24, true, false, () -> {
            confirmingLeave = false;
            send("leave");
        });
    }

    private void paginate(int count, int size) {
        pageCount = Math.max(1, (count + size - 1) / size);
        page = Math.clamp(page, 0, pageCount - 1);
    }

    private void pager(GuiGraphics g, int x, int y) {
        button(g, "‹", x, y, 27, 22, page > 0, false, () -> page--);
        centered(g, (page + 1) + " / " + pageCount, x + 56, y + 7, IVORY);
        button(g, "›", x + 85, y, 27, 22, page < pageCount - 1, false, () -> page++);
    }

    private void tab(GuiGraphics g, String text, int x, int y, int w, boolean active, Runnable action) {
        boolean hover = over(x, y, w, 19);
        if (active || hover) g.fill(x, y, x + w, y + 19, active ? 0xff344145 : 0xff20353d);
        if (active) g.fill(x, y + 18, x + w, y + 19, GOLD);
        centered(g, text, x + w / 2, y + 5, active ? GOLD : hover ? IVORY : MUTED);
        actions.add(new Region(x, y, w, 19, action));
    }

    private void button(GuiGraphics g, String text, int x, int y, int w, int h, boolean enabled, boolean primary, Runnable action) {
        boolean hovered = enabled && over(x, y, w, h);
        int edge = !enabled ? BORDER : hovered ? IVORY : primary ? GOLD : 0xff5d8288;
        int start = !enabled ? 0xff14232c : primary ? (hovered ? 0xff3a837d : 0xff256966) : (hovered ? 0xff314a53 : 0xff203840);
        int end = !enabled ? 0xff101c23 : primary ? 0xff12393e : 0xff10222c;
        g.fillGradient(x, y, x + w, y + h, start, end);
        g.renderOutline(x, y, w, h, edge);
        centered(g, fit(text, w - 4), x + w / 2, y + (h - font.lineHeight) / 2, !enabled ? 0xff789099 : primary ? 0xffffe9b8 : IVORY);
        if (enabled) actions.add(new Region(x, y, w, h, action));
    }

    private void portrait(GuiGraphics g, String hero, int x, int y, int size) {
        var texture = portraits.computeIfAbsent(hero, id -> {
            Identifier path = CostumePortrait.texture(ClientRoster.assetKey(id));
            if (minecraft.getResourceManager().getResource(path).isPresent()) return path;
            return CostumePortrait.texture(ClientRoster.artHero(id));
        });
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, size, size, 192, 192, 192, 192);
    }

    private boolean over(int x, int y, int w, int h) {
        return cursorX >= x && cursorX < x + w && cursorY >= y && cursorY < y + h;
    }

    private String fit(String value, int width) {
        if (font.width(value) <= width) return value;
        return font.plainSubstrByWidth(value, Math.max(0, width - font.width("…"))) + "…";
    }

    private void label(GuiGraphics g, String value, int x, int y, int color) {
        g.drawString(font, value, x, y, color, false);
    }

    private void centered(GuiGraphics g, String value, int x, int y, int color) {
        label(g, value, x - font.width(value) / 2, y, color);
    }

    private void heading(GuiGraphics g, String value, int x, int y, int color, float factor) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(factor, factor);
        label(g, value, 0, 0, color);
        g.pose().popMatrix();
    }

    private void swatch(GuiGraphics g, int x, int y, int color, String caption) {
        g.fill(x, y + 1, x + 7, y + 8, color);
        label(g, caption, x + 14, y, MUTED);
    }
}
