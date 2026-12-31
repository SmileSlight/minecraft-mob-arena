package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.BattleKeys;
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

/** Room browser, team lobby, simultaneous bans, ordered picks, runes and scoreboard. */
public final class MatchScreen extends Screen {
    private static final int WIDTH = 768, HEIGHT = 460, CENTER = WIDTH / 2;
    private static final int SIDE_WIDTH = 155, CONTENT_X = 183, CONTENT_WIDTH = 402;
    private static final int IVORY = 0xfff8efde, GOLD = 0xffedcf8d, MUTED = 0xff9badc2;
    private static final int TEAL = 0xff71edcf, BLUE = 0xff7bd7ff, RED = 0xffff958e;
    private static final int BORDER = 0xff314757, BRASS = 0xff8c744c, INK = 0xff08121f;
    private static final int ROWS = 6, COLUMNS = ClientRoster.GRID_COLUMNS, PAGE_SIZE = ClientRoster.GRID_PAGE_SIZE;
    private static final List<String> DIFFICULTIES = List.of("easy", "normal", "hard");
    private static final List<String> ROLE_ICONS = List.of("auto", "fighter", "tank", "assassin", "mage", "marksman", "enchanter");
    private static final List<String> LANES = List.of("top", "jungle", "mid", "bot", "support", "auto");
    private static final List<String> PROFESSIONS = List.of("", "战士", "坦克", "刺客", "法师", "射手", "辅助");
    private static final int[] SLOTS = {6, 2, 3, 4, 5};
    private final List<Region> actions = new ArrayList<>();
    private final RunePanel runes = new RunePanel();
    private final List<Seat> players = new ArrayList<>();
    private final List<Room> rooms = new ArrayList<>();
    private final Set<String> bans = new HashSet<>(), picks = new HashSet<>();
    private final Set<String> unlocked = new HashSet<>();
    private final Map<String, Identifier> portraits = new HashMap<>();
    private final Map<String, Identifier> skills = new HashMap<>();
    private List<Component> tooltip = List.of();
    private float scale;
    private int left, top;
    private double cursorX, cursorY;
    private int room, side, seconds, progress, winner, page, pageCount;
    private int blueKills, redKills, duration;
    private boolean op, confirmingLeave, bots, partyLeader, hasUnlockList, newOnly;
    private int partySize;
    private String difficulty, reward, reason;
    private long noticeUntil;
    private String phase = "", self = "", turn = "", message = "", lastNotice = "", selected = "";
    private String laneFilter = "", profession = "";
    private String mapError = "", startError = "";
    private Seat me;
    private MatchPreview choice = MatchPreview.preferred;
    private MatchPreview map = MatchPreview.RIFT;
    private String mapName = MatchPreview.RIFT.title;

    private record Seat(String id, String name, int side, String lane, String hero, boolean ready,
                        String ban, boolean banned, boolean bot, String frame, int kills, int deaths, int assists) {
        Seat(JsonObject p) {
            this(str(p, "id"), str(p, "name"), integer(p, "side"), str(p, "lane"), str(p, "hero"),
                    flag(p, "ready"), str(p, "ban"), flag(p, "banned") || !str(p, "ban").isEmpty(),
                    flag(p, "bot"), string(p, "frame", "default"), integer(p, "kills"), integer(p, "deaths"), integer(p, "assists"));
        }
    }

    private record Room(int id, String name, MatchPreview map, String phase, int blue, int red, int progress,
                        boolean bots, String difficulty, int botBlue, int botRed) {
        Room(JsonObject r) {
            this(integer(r, "id"), str(r, "name").isBlank()
                    ? MatchPreview.read(r).displayName(r) + " · " + integer(r, "id") : str(r, "name"),
                    MatchPreview.read(r), str(r, "phase"), integer(r, "blue"),
                    integer(r, "red"), integer(r, "progress"), flag(r, "bots"), difficultyKey(r),
                    integer(r, "botBlue"), integer(r, "botRed"));
        }
    }

    record Region(int x, int y, int w, int h, Runnable onClick) {
        boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }
    }

    public MatchScreen(JsonObject snapshot) {
        super(Component.literal("对战大厅"));
        update(snapshot);
    }

    public void update(JsonObject snapshot) {
        String next = string(snapshot, "phase", "browser");
        boolean changed = !phase.equals(next) || room != integer(snapshot, "room");
        map = MatchPreview.read(snapshot);
        mapName = map.displayName(snapshot);
        phase = next;
        room = integer(snapshot, "room");
        side = integer(snapshot, "side");
        seconds = integer(snapshot, "seconds");
        progress = Math.clamp(integer(snapshot, "progress"), 0, 100);
        winner = (int)number(snapshot, "winner", -1);
        blueKills = integer(snapshot, "blueKills");
        redKills = integer(snapshot, "redKills");
        duration = integer(snapshot, "time");
        mapError = str(snapshot, "mapError");
        startError = phase.equals("result") ? str(snapshot, "startError").strip() : "";
        op = flag(snapshot, "op");
        bots = flag(snapshot, "bots");
        difficulty = difficultyKey(snapshot);
        self = str(snapshot, "self");
        turn = str(snapshot, "turn");
        reward = str(snapshot, "reward");
        reason = str(snapshot, "reason");
        partySize = Math.max(1, integer(snapshot, "partySize"));
        partyLeader = partySize == 1 || flag(snapshot, "partyLeader") || self.equals(str(snapshot, "partyLeader"));
        unlocked.clear();
        hasUnlockList = snapshot.has("unlocked") && snapshot.get("unlocked").isJsonArray();
        if (hasUnlockList) for (var raw : snapshot.getAsJsonArray("unlocked")) unlocked.add(raw.getAsString());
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
            if (width > 0 && height > 0) layout();
            actions.clear();
            pageCount = 1;
            confirmingLeave = false;
            newOnly = false;
            selected = profession = laneFilter = "";
            if (phase.equals("pick") && me != null) laneFilter = map.defaultLaneFilter(me.lane);
            page = 0;
            message = lastNotice = "";
        }
        if (phase.equals("runes")) runes.update(snapshot, changed);
        String notice = str(snapshot, "message");
        if (!notice.isBlank() && !notice.equals(lastNotice)) {
            message = notice;
            noticeUntil = System.nanoTime() + 3_000_000_000L;
        }
        lastNotice = notice;
    }

    private static String str(JsonObject obj, String key) { return string(obj, key, ""); }
    private static int integer(JsonObject obj, String key) { return (int)number(obj, key, 0); }
    private static String difficultyKey(JsonObject obj) {
        String key = str(obj, "difficulty");
        return DIFFICULTIES.contains(key) ? key : "normal";
    }

    private static String difficultyName(String key) {
        return switch (key) {
            case "easy" -> "简单";
            case "hard" -> "困难";
            default -> "普通";
        };
    }

    private static void send(String action) { MatchClient.send(action, ""); }

    @Override
    protected void init() {
        layout();
        actions.clear();
    }

    private void layout() {
        scale = phase.equals("runes") ? RunePanel.layoutScale(width, height, minecraft.getWindow().getGuiScale())
                : Math.min(1.5f, Math.min((width - 8f) / WIDTH, (height - 8f) / HEIGHT));
        left = Math.round((width - WIDTH * scale) / 2);
        top = Math.round((height - HEIGHT * scale) / 2);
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
        if (phase.equals("runes")) {
            int slot = BattleKeys.summonerSlot(event.key(), CombatPreferences.classic());
            if (slot > 0 && runes.focusSpell(slot - 1)) {
                actions.clear();
                return true;
            }
        }
        if (event.key() == GLFW.GLFW_KEY_PAGE_DOWN || event.key() == GLFW.GLFW_KEY_PAGE_UP) {
            turnPage(event.key() == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1);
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
        turnPage(vertical > 0 ? -1 : 1);
        return true;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        actions.clear();
        tooltip = List.of();
        cursorX = (mouseX - left) / scale;
        cursorY = (mouseY - top) / scale;
        g.fill(0, 0, width, height, 0xb3030811);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        frame(g);
        if (phase.equals("browser")) browser(g);
        else {
            header(g);
            if (mapError.isEmpty() && startError.isEmpty() && !phase.equals("runes")) {
                team(g, 0, 14);
                team(g, 1, WIDTH - 14 - SIDE_WIDTH);
            }
            switch (phase) {
                case "lobby" -> lobby(g);
                case "ban", "pick" -> draft(g);
                case "runes" -> runePage(g);
                case "result" -> result(g);
                default -> centered(g, "正在进入" + mapName, CENTER, 207, GOLD);
            }
            if (!phase.equals("result")) button(g, "离开房间", 24, 416, 113, 27, true, false,
                    () -> confirmingLeave = true);
        }
        if (confirmingLeave) leaveDialog(g);
        else if (mapError.isEmpty() && startError.isEmpty() && !message.isBlank() && System.nanoTime() < noticeUntil) {
            String shown = fit(message, 360);
            int half = captionWidth(g, shown) / 2 + 16;
            plate(g, CENTER - half, 10, half * 2, 34, 0xff493321, 0xff221c1a, GOLD);
            centered(g, shown, CENTER, 23, 0xffffe3a8);
        }
        g.pose().popMatrix();
        if (!tooltip.isEmpty()) g.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
    }

    private void frame(GuiGraphics g) {
        g.fillGradient(0, 0, WIDTH, HEIGHT, 0xff101f33, 0xff050e1c);
        g.fillGradient(4, 4, WIDTH - 4, 54, 0xff152d43, 0xff091421);
        g.fillGradient(4, 404, WIDTH - 4, HEIGHT - 4, 0xff08131f, 0xff0f2032);
        g.renderOutline(1, 1, WIDTH - 2, HEIGHT - 2, BRASS);
        g.renderOutline(4, 4, WIDTH - 8, HEIGHT - 8, 0xff4a4640);
        for (int y : new int[]{54, 404}) {
            g.fill(5, y, WIDTH - 5, y + 1, 0xff485360);
            g.fill(CENTER - 101, y, CENTER + 101, y + 1, BRASS);
            diamond(g, CENTER, y, 4, GOLD);
            diamond(g, CENTER - 104, y, 2, BRASS);
            diamond(g, CENTER + 104, y, 2, BRASS);
        }
        for (int x : new int[]{6, WIDTH - 6}) {
            for (int y : new int[]{6, HEIGHT - 6}) {
                int dx = x < CENTER ? 1 : -1, dy = y < HEIGHT / 2 ? 1 : -1;
                g.fill(Math.min(x, x + dx * 30), y - 1, Math.max(x, x + dx * 30), y + 1, BRASS);
                g.fill(x - 1, Math.min(y, y + dy * 18), x + 1, Math.max(y, y + dy * 18), BRASS);
                diamond(g, x + dx * 4, y + dy * 4, 3, GOLD);
            }
        }
    }

    private void browser(GuiGraphics g) {
        MatchArt.icon(g, "blue", 20, 12, 32);
        heading(g, "对战大厅", 60, 20, IVORY, 1.5f);
        centered(g, "5 对 5    /    选择地图或加入房间", CENTER, 24, GOLD);
        button(g, "刷新", 603, 15, 62, 25, true, false, () -> send("refresh"));
        button(g, "关闭", 676, 15, 66, 25, true, false, this::onClose);
        mapChooser(g);
        g.fill(272, 69, 273, 390, BORDER);
        int x = 289;
        label(g, "地图 / 房间", x + 8, 75, MUTED);
        label(g, "蓝方", x + 150, 75, BLUE);
        label(g, "红方", x + 212, 75, RED);
        label(g, "阶段", x + 288, 75, MUTED);
        paginate(rooms.size(), ROWS);
        if (rooms.isEmpty()) {
            MatchArt.icon(g, "auto", 486, 164, 54);
            g.fill(403, 191, 474, 192, BORDER);
            g.fill(552, 191, 623, 192, BORDER);
            diamond(g, 474, 191, 2, BRASS);
            diamond(g, 552, 191, 2, BRASS);
            centeredTitle(g, "暂无开放的房间", 513, 236, IVORY, 1.28f);
            centered(g, op && partyLeader ? "选好左侧地图后，点击右下方创建房间" : "等待管理员创建房间", 513, 259, MUTED);
            if (op && partyLeader) centered(g, "开启电脑补位即可单人练习", 513, 278, TEAL);
        }
        for (int i = page * ROWS; i < Math.min(rooms.size(), (page + 1) * ROWS); i++) {
            Room entry = rooms.get(i);
            int y = 96 + (i % ROWS) * 49;
            boolean space = Math.max(5 - entry.blue, 5 - entry.red) >= partySize;
            boolean joinable = entry.phase.equals("lobby") && space && partyLeader;
            boolean hover = over(x, y, 454, 46) && joinable;
            g.fillGradient(x, y, x + 454, y + 46, hover ? 0xff21405b : 0xff102237, hover ? 0xff102a41 : 0xff0b1829);
            g.fill(x, y + 45, x + 454, y + 46, hover ? BRASS : BORDER);
            entry.map.thumbnail(g, x + 5, y + 6, 34);
            g.renderOutline(x + 4, y + 5, 36, 36, hover ? GOLD : BORDER);
            label(g, fit(entry.name, 99), x + 46, y + 9, entry.map.accent);
            label(g, entry.bots ? difficultyName(entry.difficulty) + "电脑补位" : "玩家对战", x + 46, y + 27, MUTED);
            count(g, x + 150, y, entry.blue, entry.botBlue, BLUE);
            count(g, x + 212, y, entry.red, entry.botRed, RED);
            String status = switch (entry.phase) {
                case "lobby" -> !space ? partySize > 1 ? "同侧位不足" : "已满员"
                        : entry.progress < 100 ? "布置 " + entry.progress + "%" : "等待准备";
                case "ban", "pick" -> "禁选中";
                case "runes" -> "配置符文与技能";
                case "result" -> "已结束";
                default -> "对战中";
            };
            label(g, status, x + 288, y + 18, joinable ? TEAL : MUTED);
            Runnable join = () -> MatchClient.send("join", Integer.toString(entry.id));
            button(g, partySize > 1 ? partyLeader ? "整队加入" : "等待队长" : "加入",
                    x + 372, y + 10, 73, 26, joinable, joinable, join);
            if (joinable) actions.add(new Region(x, y, 454, 46, join));
            else if (entry.phase.equals("lobby") && partySize > 1 && over(x, y, 454, 46)) {
                tooltip = List.of(SkeletonGuide.text(!space ? "同一阵营的空位不足，无法整队加入" : "由队长带领全队加入房间", GOLD));
            }
        }
        if (pageCount > 1) pager(g, 290, 419);
        button(g, "返回主菜单", op ? 455 : 605, 415, 121, 29, true, false, () -> MatchClient.send("hub", "menu"));
        if (op) button(g, "创建  ·  " + choice.title, 590, 413, 152, 32, partyLeader, true,
                () -> MatchClient.send("create", choice.key));
        if (partySize > 1) {
            label(g, partySize + " 人小队  ·  " + (partyLeader ? "你是队长" : "等待队长选择房间"), 28, 417, GOLD);
            label(g, "整队加入同一阵营，空位不足时不拆队。", 28, 434, MUTED);
        } else label(g, "加入时自动分配阵营", 28, 425, MUTED);
    }

    private void mapChooser(GuiGraphics g) {
        for (int i = 0; i < MatchPreview.OPTIONS.size(); i++) {
            var option = MatchPreview.OPTIONS.get(i);
            int x = 22 + i * 124;
            boolean active = option == choice, hover = over(x, 65, 116, 39);
            plate(g, x, 65, 116, 39, active ? 0xff284558 : hover ? 0xff1c3b51 : 0xff12263a, INK,
                    active ? GOLD : hover ? option.accent : BORDER);
            option.thumbnail(g, x + 5, 70, 29);
            label(g, option.title, x + 41, 72, active ? GOLD : IVORY);
            label(g, option.mode, x + 41, 88, active ? option.accent : MUTED);
            if (active) diamond(g, x + 58, 103, 2, GOLD);
            actions.add(new Region(x, 65, 116, 39, () -> choice = MatchPreview.preferred = option));
        }
        choice.draw(g, 34, 114, 216, "");
        swatch(g, 31, 345, MatchPreview.BLUE, "蓝方基地");
        swatch(g, 157, 345, MatchPreview.RED, "红方基地");
        if (choice.singleLane()) {
            centered(g, "自选英雄，五人沿桥推进。", 142, 369, choice.accent);
            centered(g, "单线交锋，无野区。", 142, 385, MUTED);
        } else {
            swatch(g, 31, 364, MatchPreview.BARON, "大龙");
            swatch(g, 157, 364, MatchPreview.DRAGON, "小龙");
            centered(g, "三路推进，争夺野区资源。", 142, 385, choice.accent);
        }
    }

    private void count(GuiGraphics g, int x, int y, int humans, int computers, int color) {
        label(g, humans + " 人", x, y + (computers > 0 ? 9 : 18), color);
        if (computers > 0) label(g, computers + " 电脑", x, y + 27, MUTED);
    }

    private void header(GuiGraphics g) {
        MatchArt.icon(g, bots ? "bot_ai" : "human", 21, 15, 26);
        label(g, fit(mapName + "  ·  " + room + " 号房", 153), 55, 16, GOLD);
        label(g, bots ? difficultyName(difficulty) + "电脑补位" : "玩家对战", 55, 32, MUTED);
        String stage = switch (phase) {
            case "lobby" -> map.singleLane() ? "单路大乱斗" : "选择分路";
            case "ban" -> me != null && me.banned ? "等待禁用结束" : "禁用一名英雄";
            case "pick" -> self.equals(turn) ? "请锁定你的英雄" : "等待 " + currentName() + " 选择";
            case "runes" -> runes.locked() ? "等待其他玩家" : "符文与召唤师技能";
            case "result" -> mapError.isEmpty() && startError.isEmpty() ? "对局结算" : "房间已关闭";
            default -> "进入对局";
        };
        String cue = switch (phase) {
            case "ban" -> "ban";
            case "pick" -> "pick";
            case "lobby" -> "auto";
            case "result" -> startError.isEmpty() ? "ready" : "ban";
            default -> "ready";
        };
        int tw = Math.round(font.width(stage) * 1.45f);
        MatchArt.icon(g, cue, CENTER - tw / 2 - 31, 15, 25);
        heading(g, stage, CENTER - tw / 2, 21, IVORY, 1.45f);
        int extent = tw / 2 + 42;
        if (extent < 163) {
            g.fill(CENTER - 165, 27, CENTER - extent, 28, BRASS);
            g.fill(CENTER + extent, 27, CENTER + 165, 28, BRASS);
            diamond(g, CENTER - extent, 27, 2, GOLD);
            diamond(g, CENTER + extent, 27, 2, GOLD);
        }
        if (seconds < 0) {
            int timeX = WIDTH - 25 - Math.round(font.width("不限时") * 1.6f);
            label(g, "单人练习", timeX - 10 - captionWidth(g, "单人练习"), 23, MUTED);
            heading(g, "不限时", timeX, 19, TEAL, 1.6f);
        } else if (phase.equals("ban") || phase.equals("pick") || phase.equals("runes") || phase.equals("result")) {
            String timeout = switch (phase) {
                case "ban" -> me != null && !me.banned ? "超时跳过" : "禁用剩余";
                case "pick" -> !self.equals(turn) ? "本轮剩余" : map.singleLane() ? "超时自动选取" : "超时按分路自动选取";
                case "runes" -> runes.locked() ? "开战倒计时" : "超时使用当前配置";
                default -> "自动返回大厅";
            };
            String time = seconds + " 秒";
            int timeX = WIDTH - 25 - Math.round(font.width(time) * 1.6f);
            label(g, timeout, timeX - 10 - captionWidth(g, timeout), 23, MUTED);
            heading(g, time, timeX, 19, seconds <= 5 ? RED : GOLD, 1.6f);
        } else {
            String text = humanCount() + " / 10 位玩家";
            label(g, text, WIDTH - 25 - font.width(text), 23, MUTED);
        }
    }

    private long humanCount() { return players.stream().filter(p -> !p.bot).count(); }

    private String currentName() {
        for (var seat : players) if (seat.id.equals(turn)) return fit(seat.name, 102);
        return "其他玩家";
    }

    private void team(GuiGraphics g, int team, int x) {
        int color = team == 0 ? BLUE : RED;
        var members = players.stream().filter(p -> p.side == team).toList();
        long humans = members.stream().filter(p -> !p.bot).count();
        boolean waiting = phase.equals("lobby");
        g.fillGradient(x, 65, x + SIDE_WIDTH, 395, team == 0 ? 0xff102b44 : 0xff311e30, 0xff08121f);
        g.fill(x + 4, 65, x + SIDE_WIDTH - 4, 66, team == 0 ? 0xff457da6 : 0xff945964);
        MatchArt.icon(g, team == 0 ? "blue" : "red", x + 6, 68, 27);
        String title = (team == 0 ? "蓝方" : "红方") + (team == side ? "  ·  我方" : "");
        label(g, title, x + 38, 77, color);
        String count = waiting && bots ? humans + " 人" : members.size() + " / 5";
        label(g, count, x + SIDE_WIDTH - font.width(count) - 9, 77, MUTED);
        for (int row = 0; row < 5; row++) {
            int y = 100 + row * 50;
            g.fill(x + 7, y + 48, x + SIDE_WIDTH - 7, y + 49, team == 0 ? 0xff203e56 : 0xff442f40);
            if (row >= members.size()) {
                if (waiting && bots) {
                    MatchArt.icon(g, "bot_ai", x + 10, y + 10, 26);
                    label(g, "电脑补位", x + 44, y + 10, MUTED);
                    label(g, "玩家可加入", x + 44, y + 27, 0xff7891a9);
                } else {
                    diamond(g, x + 23, y + 23, 3, 0xff3e556a);
                    label(g, "空位", x + 44, y + 19, 0xff7790a6);
                }
                continue;
            }
            Seat seat = members.get(row);
            boolean current = phase.equals("pick") && turn.equals(seat.id);
            boolean local = seat.id.equals(self);
            if (current || local) {
                g.fillGradient(x + 2, y, x + SIDE_WIDTH - 2, y + 48, current ? 0xff483a27 : 0xff1e3f52, 0xff102133);
                g.fill(x + 2, y + 1, x + 4, y + 47, current ? GOLD : color);
            }
            if (!seat.hero.isEmpty()) {
                portrait(g, seat.hero, x + 5, y + 4, 39, current ? "ring_gold" : team == 0 ? "ring_blue" : "ring_red");
            } else {
                MatchArt.icon(g, map.singleLane() ? "mid" : laneIcon(seat.lane), x + 7, y + 6, 33);
            }
            if (!seat.bot) HubFrames.draw(g, seat.frame, x + 5, y + 4, 39);
            MatchArt.icon(g, seat.bot ? "bot_ai" : "human", x + 31, y + 29, 13);
            label(g, fit(seat.name, 86), x + 49, y + 10, local ? GOLD : IVORY);
            String state = switch (phase) {
                case "lobby" -> seat.bot ? "电脑补位" : seat.ready ? "已准备" : "待准备";
                case "ban" -> seat.banned ? "已确认" : "禁用中";
                case "result" -> seat.kills + " / " + seat.deaths + " / " + seat.assists;
                default -> current ? "选择中" : seat.hero.isEmpty() ? "等待选择" : ClientRoster.name(seat.hero);
            };
            if (!phase.equals("result") && !map.singleLane()) state = HeroRoles.laneName(seat.lane) + "  " + state;
            boolean confirmed = seat.ready && waiting || seat.banned && phase.equals("ban");
            if (confirmed) MatchArt.icon(g, "ready", x + 135, y + 6, 15);
            label(g, fit(state, 99), x + 49, y + 28, current ? GOLD : confirmed ? TEAL : MUTED);
            if (over(x, y, SIDE_WIDTH, 48)) {
                var lines = new ArrayList<Component>();
                lines.add(SkeletonGuide.text(map.singleLane() ? seat.name : seat.name + "  ·  " + HeroRoles.laneName(seat.lane), color));
                if (seat.bot) lines.add(SkeletonGuide.text(difficultyName(difficulty) + "电脑", MUTED));
                if (!seat.hero.isEmpty()) lines.add(SkeletonGuide.text(ClientRoster.name(seat.hero) + "  " + HeroRoles.role(seat.hero), IVORY));
                if (!seat.ban.isEmpty()) lines.add(SkeletonGuide.text("已禁用  " + ClientRoster.name(seat.ban), RED));
                tooltip = lines;
            }
        }
        if (waiting) {
            long ready = members.stream().filter(p -> !p.bot && p.ready).count();
            String balance = "已准备 " + ready + " / " + humans;
            if (bots && humans < 5) balance += "    电脑 " + (5 - humans);
            centered(g, balance, x + SIDE_WIDTH / 2, 369, TEAL);
        } else if (phase.equals("result")) centered(g, "击杀 / 阵亡 / 助攻", x + SIDE_WIDTH / 2, 369, MUTED);
        else banStrip(g, team, x, members);
    }

    private void banStrip(GuiGraphics g, int team, int x, List<Seat> members) {
        MatchArt.icon(g, "ban", x + 6, 362, 20);
        int slot = 0;
        for (var player : members) {
            int px = x + 28 + slot++ * 24;
            if (!player.ban.isBlank()) {
                portrait(g, player.ban, px, 360, 23, "ring_red");
                if (over(px, 360, 23, 23)) tooltip = List.of(SkeletonGuide.text("禁用  " + ClientRoster.name(player.ban), RED));
            } else if (player.banned) {
                boolean concealed = phase.equals("ban") && team != side;
                centered(g, concealed ? "?" : "–", px + 11, 367, MUTED);
                if (over(px, 360, 23, 23)) tooltip = List.of(SkeletonGuide.text(
                        concealed ? "禁用阶段结束后揭晓" : "本轮跳过禁用", MUTED));
            }
        }
    }

    private void lanes(GuiGraphics g) {
        String lane = laneIcon(me == null ? "" : me.lane);
        String preview = lane;
        label(g, "分路预览", 188, 71, GOLD);
        label(g, "选择职责", 335, 71, GOLD);
        String hint = me != null && me.ready ? "已锁定" : "每条分路限一人";
        label(g, hint, 581 - font.width(hint), 71, MUTED);
        for (int i = 0; i < LANES.size(); i++) {
            String candidate = LANES.get(i);
            int x = 335 + (i % 3) * 84, y = 93 + (i / 3) * 67;
            boolean taken = !candidate.equals("auto") && players.stream().anyMatch(p ->
                    !p.bot && p.side == side && !p.id.equals(self) && p.lane.equals(candidate));
            boolean enabled = !taken && me != null && !me.ready;
            boolean active = candidate.equals(lane);
            boolean hover = over(x, y, 78, 61);
            plate(g, x, y, 78, 61, active ? 0xff284b58 : hover && enabled ? 0xff20465c : 0xff142d43,
                    active ? 0xff122739 : 0xff0b1829, active ? GOLD : hover && enabled ? BLUE : BORDER);
            MatchArt.icon(g, candidate, x + 22, y + 4, 34);
            centered(g, HeroRoles.laneName(candidate), x + 39, y + 43, active ? GOLD : IVORY);
            if (taken) {
                g.fill(x + 3, y + 3, x + 75, y + 58, 0xa5040c18);
                MatchArt.icon(g, "lock", x + 54, y + 5, 18);
            }
            if (active) {
                g.fill(x + 17, y + 59, x + 61, y + 60, GOLD);
                diamond(g, x + 39, y + 60, 2, GOLD);
            }
            if (enabled) actions.add(new Region(x, y, 78, 61, () -> MatchClient.send("lane", candidate)));
            if (hover) {
                preview = candidate;
                if (!enabled) tooltip = List.of(SkeletonGuide.text(taken ? "队友已选择这条分路" : "先取消准备，再调整分路", IVORY));
            }
        }
        map.draw(g, 188, 93, 128, preview);
        centered(g, HeroRoles.laneName(preview) + "   ·   " + duty(preview), CENTER, 236, preview.equals(lane) ? IVORY : BLUE);
    }

    private void bridge(GuiGraphics g) {
        map.draw(g, 193, 78, 162, "");
        heading(g, mapName, 375, 87, map.accent, 1.6f);
        label(g, "5 对 5   ·   单路推塔", 375, 115, GOLD);
        g.fill(375, 136, 574, 137, BORDER);
        MatchArt.icon(g, "pick", 373, 147, 26);
        label(g, "禁用与选人", 406, 149, IVORY);
        label(g, "自选英雄，无需选择分路。", 406, 165, MUTED);
        MatchArt.icon(g, "mid", 373, 192, 26);
        label(g, "五人同路", 406, 194, IVORY);
        label(g, "跟随兵线推塔，摧毁敌方核心。", 406, 210, MUTED);
    }

    private void lobby(GuiGraphics g) {
        pageCount = 1;
        if (map.singleLane()) bridge(g);
        else lanes(g);
        g.fill(CONTENT_X, 257, CONTENT_X + CONTENT_WIDTH, 258, BORDER);
        diamond(g, CENTER, 257, 2, BRASS);
        botSettings(g);
        g.fill(CONTENT_X, 342, CONTENT_X + CONTENT_WIDTH, 343, BORDER);
        long readyPlayers = players.stream().filter(p -> !p.bot && p.ready).count();
        String entry = !bots ? "双方各五人准备后，自动进入禁选。"
                : humanCount() == 1 ? "单人练习时，禁用、选人和符文均不限时。"
                : "所有玩家准备后，电脑补齐空位并进入禁选。";
        centered(g, entry, CENTER, 355, IVORY);
        String status = progress < 100 ? "地图布置中  " + progress + "%" : "地图已就绪";
        centered(g, status + "     /     玩家准备  " + readyPlayers + " / " + humanCount(), CENTER, 375, progress < 100 ? GOLD : TEAL);
        g.fill(CONTENT_X + 16, 392, CONTENT_X + CONTENT_WIDTH - 16, 394, BORDER);
        g.fill(CONTENT_X + 16, 392, CONTENT_X + 16 + (CONTENT_WIDTH - 32) * progress / 100, 394, TEAL);
        button(g, "暂离界面", 147, 416, 92, 27, true, false, MatchClient::minimize);
        button(g, "去跑酷", 529, 416, 92, 27, true, false, () -> MatchClient.send("hub", "parkour"));
        if (over(147, 416, 92, 27) || over(529, 416, 92, 27))
            tooltip = List.of(SkeletonGuide.text("保留房间席位，进入禁选时自动返回。", IVORY));
        if (op) {
            boolean full = players.stream().filter(p -> !p.bot && p.side != side).count() >= 5;
            button(g, full ? "交换阵营" : side == 0 ? "转到红方" : "转到蓝方", 631, 416, 113, 27, me != null, false,
                    () -> MatchClient.send("side", Integer.toString(1 - side)));
            if (full && over(631, 416, 113, 27))
                tooltip = List.of(SkeletonGuide.text(map.singleLane() ? "交换阵营后，双方需重新准备。"
                        : "优先与对方同分路玩家交换，双方需重新准备。", GOLD));
            button(g, "开始禁选", CENTER + 6, 414, 126, 31, progress == 100 && me != null, false, () -> send("start"));
            if (over(CENTER + 6, 414, 126, 31)) tooltip = List.of(SkeletonGuide.text(
                    progress < 100 ? "地图布置完成后可开始禁选" : "管理员可提前开始禁选", GOLD));
        }
        boolean ready = me != null && me.ready;
        button(g, ready ? "取消准备" : "准备", op ? CENTER - 132 : CENTER - 76, 414, op ? 126 : 152, 31,
                me != null, !ready, () -> send("ready"));
    }

    private void botSettings(GuiGraphics g) {
        boolean toggle = op && over(187, 269, 133, 41);
        plate(g, 187, 269, 133, 41, bots ? 0xff22495a : 0xff14283b, INK, toggle ? IVORY : bots ? GOLD : BORDER);
        g.fill(197, 282, 211, 296, INK);
        g.renderOutline(197, 282, 14, 14, bots ? GOLD : MUTED);
        if (bots) {
            for (int i = 0; i < 4; i++) g.fill(199 + i, 288 + i, 201 + i, 290 + i, TEAL);
            for (int i = 0; i < 7; i++) g.fill(202 + i, 291 - i, 204 + i, 293 - i, TEAL);
        }
        MatchArt.icon(g, "bot_ai", 218, 276, 27);
        label(g, "电脑补位", 252, 285, bots ? GOLD : IVORY);
        if (op) actions.add(new Region(187, 269, 133, 41, () -> MatchClient.send("bots", bots ? "off" : "on")));
        for (int i = 0; i < DIFFICULTIES.size(); i++) {
            String key = DIFFICULTIES.get(i);
            int x = 335 + i * 84;
            boolean active = bots && key.equals(difficulty);
            boolean hover = op && bots && over(x, 269, 78, 41);
            plate(g, x, 269, 78, 41, active ? 0xff294859 : 0xff12263a, INK,
                    hover ? IVORY : active ? GOLD : BORDER);
            MatchArt.icon(g, key, x + 6, 274, 30);
            label(g, difficultyName(key), x + 41, 285, active ? GOLD : IVORY);
            if (!bots) g.fill(x + 3, 272, x + 75, 307, 0x9407111d);
            if (op && bots) actions.add(new Region(x, 269, 78, 41, () -> MatchClient.send("difficulty", key)));
        }
        String hint = !op ? "房间的电脑设置由管理员调整" : !bots ? "开启电脑补位后可选择难度"
                : map.singleLane() ? "玩家加入时自动替换电脑，双方集中在桥上交战" : "玩家加入时优先替换电脑，分路由玩家先选";
        centered(g, hint, CENTER, 321, MUTED);
    }

    private static String laneIcon(String lane) { return LANES.contains(lane) ? lane : "auto"; }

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
                .filter(id -> ClientRoster.matches(id, laneFilter, profession, newOnly)).toList();
        paginate(visible.size(), PAGE_SIZE);
        String preview = selected;
        for (int i = page * PAGE_SIZE; i < Math.min(visible.size(), (page + 1) * PAGE_SIZE); i++) {
            int slot = i % PAGE_SIZE;
            int x = CONTENT_X + slot % COLUMNS * 67, y = 127 + slot / COLUMNS * 68;
            String hero = visible.get(i);
            boolean active = hero.equals(selected);
            boolean blocked = unavailable(hero);
            boolean hovered = over(x, y, 66, 66);
            if (active || hovered) {
                g.fillGradient(x + 2, y, x + 64, y + 65, 0x002e5867, active ? 0x995e482a : 0x9a22506b);
                g.fill(x + 10, y + 65, x + 56, y + 66, active ? GOLD : BLUE);
            }
            portrait(g, hero, x + 8, y, 50, active ? "ring_gold" : hovered ? "ring_blue" : "ring_idle");
            if (blocked) {
                boolean ban = bans.contains(hero);
                boolean taken = picks.contains(hero);
                g.fill(x + 9, y + 1, x + 57, y + 49, 0xaa07121b);
                MatchArt.icon(g, ban ? "ban" : taken ? "pick" : "lock", x + 21, y + 4, 24);
                centered(g, blockReason(hero), x + 33, y + 33, ban ? RED : taken ? BLUE : GOLD);
            } else if (locked(hero)) {
                MatchArt.icon(g, "lock", x + 43, y + 33, 16);
            }
            centered(g, fit(ClientRoster.name(hero), 64), x + 33, y + 53, blocked ? MUTED : active ? GOLD : IVORY);
            if (hovered) {
                heroTooltip(hero);
                if (selected.isEmpty()) preview = hero;
            }
            actions.add(new Region(x, y, 66, 66, () -> selected = hero));
        }
        if (visible.isEmpty()) {
            centered(g, "没有符合条件的英雄", CENTER, 204, MUTED);
            button(g, "清除筛选", CENTER - 46, 229, 92, 25, true, false, () -> {
                laneFilter = profession = selected = "";
                newOnly = false;
                page = 0;
            });
        }
        g.fillGradient(CONTENT_X, 338, CONTENT_X + CONTENT_WIDTH, 395, 0xff13293e, 0xff081420);
        g.fill(CONTENT_X, 338, CONTENT_X + CONTENT_WIDTH, 339, BORDER);
        if (!preview.isEmpty()) skillStrip(g, preview);
        else {
            MatchArt.icon(g, banning ? "ban" : "pick", CENTER - 117, 353, 28);
            centered(g, "点选英雄后，悬停技能可查看说明", CENTER + 12, 362, MUTED);
        }
        if (pageCount > 1) pager(g, 619, 419);
        button(g, newOnly ? "取消新英雄筛选" : "只看新英雄", 481, 416, 104, 27, true, newOnly, () -> {
            newOnly = !newOnly;
            selected = "";
            page = 0;
        });
        if (banning && eligible) button(g, "跳过禁用", 191, 416, 96, 27, true, false, () -> send("ban"));
        String label = banning ? "确认禁用" : "锁定英雄";
        if (!eligible) label = banning ? "已提交禁用" : me != null && !me.hero.isEmpty() ? "已锁定" : "等待轮次";
        else if (unavailable(selected)) label = blockReason(selected);
        button(g, label, CENTER - 76, 413, 152, 33, eligible && !selected.isEmpty() && !unavailable(selected), true,
                () -> MatchClient.send(banning ? "ban" : "pick", selected));
    }

    private boolean locked(String hero) {
        return hasUnlockList && !hero.isEmpty() && !unlocked.contains(hero);
    }

    private boolean unavailable(String hero) {
        return bans.contains(hero) || picks.contains(hero) || phase.equals("pick") && locked(hero);
    }

    private String blockReason(String hero) {
        return bans.contains(hero) ? "已禁用" : picks.contains(hero) ? "已选取" : "未解锁";
    }

    private void filters(GuiGraphics g) {
        if (map.singleLane()) {
            MatchArt.icon(g, "mid", CONTENT_X + 1, 64, 23);
            label(g, "单路大乱斗", CONTENT_X + 30, 71, map.accent);
            String note = "按职业筛选英雄";
            label(g, note, CONTENT_X + CONTENT_WIDTH - font.width(note) - 4, 71, MUTED);
        } else for (int i = 0; i < LANES.size(); i++) {
            String lane = i == 0 ? "" : LANES.get(i - 1);
            tab(g, laneIcon(lane), lane.isEmpty() ? "全分路" : HeroRoles.laneName(lane), CONTENT_X + 67 * i, 65, 66,
                    laneFilter.equals(lane), () -> {
                        laneFilter = lane;
                        selected = "";
                        page = 0;
                    });
        }
        for (int i = 0; i < PROFESSIONS.size(); i++) {
            String type = PROFESSIONS.get(i);
            tab(g, ROLE_ICONS.get(i), type.isEmpty() ? "全部" : type, CONTENT_X + 57 * i, 94, 56, profession.equals(type), () -> {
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
        if (!map.singleLane() && !preferred.isBlank()) lines.add(SkeletonGuide.text("推荐  " + preferred, TEAL));
        lines.add(SkeletonGuide.text(HeroRoles.specialty(hero), IVORY));
        if (bans.contains(hero)) lines.add(SkeletonGuide.text("本局已禁用", RED));
        else if (picks.contains(hero)) lines.add(SkeletonGuide.text("已有玩家锁定", BLUE));
        else if (locked(hero)) lines.add(SkeletonGuide.text(phase.equals("ban")
                ? "未解锁，仍可禁用这名英雄" : "未解锁且不在本周免费名单中", GOLD));
        tooltip = lines;
    }

    private void skillStrip(GuiGraphics g, String hero) {
        portrait(g, hero, CONTENT_X + 3, 343, 48, "ring_gold");
        label(g, fit(ClientRoster.name(hero) + "  " + HeroRoles.role(hero), 137), CONTENT_X + 57, 350, GOLD);
        label(g, fit(HeroRoles.specialty(hero), 137), CONTENT_X + 57, 370, MUTED);
        for (int i = 0; i < SLOTS.length; i++) {
            int x = 385 + i * 40;
            String id = ClientRoster.skillId(hero, SLOTS[i], false);
            if (id.isBlank()) continue;
            String asset = ClientRoster.assetKey(hero) + "/" + ClientRoster.assetKey(id);
            Identifier icon = skills.computeIfAbsent(asset, key -> Identifier.fromNamespaceAndPath("mobarena", "textures/item/skill/" + key + ".png"));
            boolean hover = over(x, 344, 38, 48);
            g.renderOutline(x + 3, 344, 32, 32, hover ? GOLD : BRASS);
            g.blit(RenderPipelines.GUI_TEXTURED, icon, x + 4, 345, 0, 0, 30, 30, 16, 16, 16, 16);
            centered(g, i == 0 ? "被动" : CombatPreferences.skillLabel(SLOTS[i]), x + 19, 381, hover ? GOLD : MUTED);
            if (hover) {
                var lines = new ArrayList<Component>();
                SkeletonGuide.tooltip("skill_icon/" + asset, lines);
                tooltip = lines;
            }
        }
    }

    private void runePage(GuiGraphics g) {
        if (me == null || me.hero.isBlank()) {
            centered(g, "正在同步阵容", CENTER, 218, GOLD);
            return;
        }
        runes.backdrop(g);
        portrait(g, me.hero, 22, 71, 47, "ring_gold");
        heading(g, fit(ClientRoster.name(me.hero), 93), 77, 79, GOLD, 1.29f);
        String role = (map.singleLane() ? "" : HeroRoles.laneName(me.lane) + "  ·  ") + HeroRoles.role(me.hero);
        label(g, fit(role, (int)(130 / RunePanel.captionScale(g))), 77, 99, MUTED);
        g.fill(24, 123, 203, 124, BORDER);
        for (int row = 0; row < 2; row++) {
            int team = row == 0 ? side : 1 - side, y = 128 + row * 31;
            label(g, row == 0 ? "我方" : "敌方", 26, y + 9, row == 0 ? BLUE : RED);
            int x = 56;
            for (Seat seat : players) {
                if (seat.side != team || seat.hero.isBlank()) continue;
                portrait(g, seat.hero, x, y, 27, seat == me ? "ring_gold" : row == 0 ? "ring_blue" : "ring_red");
                if (over(x, y, 27, 27)) heroTooltipInTeam(seat);
                x += 30;
            }
        }
        runes.render(g, font, cursorX, cursorY, actions);
    }

    private void heroTooltipInTeam(Seat seat) {
        tooltip = List.of(SkeletonGuide.text(ClientRoster.name(seat.hero) + (map.singleLane() ? "" : "  ·  " + HeroRoles.laneName(seat.lane)), GOLD),
                SkeletonGuide.text(HeroRoles.role(seat.hero) + "  " + HeroRoles.specialty(seat.hero), IVORY));
    }

    private void result(GuiGraphics g) {
        button(g, "返回大厅", CENTER - 76, 413, 152, 33, true, true, () -> send("leave"));
        if (!mapError.isEmpty() || !startError.isEmpty()) {
            boolean mapFailed = !mapError.isEmpty();
            MatchArt.icon(g, "ban", CENTER - 24, 100, 48);
            centeredTitle(g, mapFailed ? "地图布置失败" : "开局未成功", CENTER, 166, RED, 2);
            int y = 212;
            for (String line : SkeletonGuide.wrapText(mapFailed ? mapError : startError, WIDTH - 96, font::width)) {
                centered(g, line, CENTER, y, IVORY);
                y += 14;
            }
            return;
        }
        boolean draw = winner < 0;
        String outcome = draw ? "对局结束" : winner == side ? "胜利" : "战败";
        int ink = draw ? IVORY : side == winner ? GOLD : RED;
        MatchArt.icon(g, draw ? "ready" : winner == 0 ? "blue" : "red", CENTER - 28, 70, 56);
        centeredTitle(g, outcome, CENTER, 137, ink, 2.3f);
        if (!draw) centered(g, (winner == 0 ? "蓝方" : "红方") + "获胜", CENTER, reason.isBlank() ? 173 : 166, winner == 0 ? BLUE : RED);
        if (!reason.isBlank()) {
            centered(g, fit(reason, CONTENT_WIDTH - 12), CENTER, draw ? 176 : 182, IVORY);
            if (over(CONTENT_X, 176, CONTENT_WIDTH, 16) && font.width(reason) > CONTENT_WIDTH - 12)
                tooltip = SkeletonGuide.wrapText(reason, 240, font::width).stream().map(line -> SkeletonGuide.text(line, IVORY)).toList();
        }
        String elapsed = duration / 60 + " 分 " + duration % 60 + " 秒";
        centered(g, "团队击杀   ·   " + elapsed, CENTER, 202, MUTED);
        centeredTitle(g, Integer.toString(blueKills), CENTER - 64, 223, BLUE, 2f);
        diamond(g, CENTER, 231, 3, GOLD);
        centeredTitle(g, Integer.toString(redKills), CENTER + 64, 223, RED, 2f);
        if (me != null && !me.hero.isEmpty()) {
            g.fill(CENTER - 140, 253, CENTER + 140, 254, BORDER);
            portrait(g, me.hero, CENTER - 28, 261, 56, "ring_gold");
            HubFrames.draw(g, me.frame, CENTER - 28, 261, 56);
            centered(g, ClientRoster.name(me.hero) + "  ·  " + (map.singleLane() ? HeroRoles.role(me.hero) : HeroRoles.laneName(me.lane)), CENTER, 324, GOLD);
            centered(g, "击杀 " + me.kills + "    阵亡 " + me.deaths + "    助攻 " + me.assists, CENTER, 342, IVORY);
        }
        if (!reward.isBlank()) {
            int y = 361;
            for (String line : SkeletonGuide.wrapText(reward.replace(" · ", "  ·  "), CONTENT_WIDTH - 10, font::width)) {
                centered(g, line, CENTER, y, GOLD);
                y += 13;
            }
        }
    }

    private void leaveDialog(GuiGraphics g) {
        actions.clear();
        tooltip = List.of();
        g.fill(1, 1, WIDTH - 1, HEIGHT - 1, 0xc0040b11);
        plate(g, CENTER - 164, 157, 328, 146, 0xff1b3448, INK, GOLD);
        diamond(g, CENTER, 157, 4, GOLD);
        centeredTitle(g, "确认离开房间？", CENTER, 183, GOLD, 1.45f);
        centered(g, phase.equals("lobby") ? "当前席位将释放给其他玩家。"
                : phase.equals("runes") ? "本轮选择将取消，已保存的符文页会保留。" : "本轮禁选将取消，其他玩家需要重新准备。", CENTER, 218, IVORY);
        button(g, "继续", CENTER - 115, 250, 108, 30, true, true, () -> confirmingLeave = false);
        button(g, "离开", CENTER + 7, 250, 108, 30, true, false, () -> {
            confirmingLeave = false;
            send("leave");
        });
    }

    private void paginate(int count, int size) {
        pageCount = ClientRoster.pageCount(count, size);
        page = Math.clamp(page, 0, pageCount - 1);
    }

    private void turnPage(int delta) {
        int next = Math.clamp(page + delta, 0, Math.max(0, pageCount - 1));
        if (next == page) return;
        page = next;
        // Never confirm a ban or pick from an off-screen card after scrolling.
        selected = "";
        actions.clear();
    }

    private void pager(GuiGraphics g, int x, int y) {
        button(g, "‹", x, y, 27, 22, page > 0, false, () -> turnPage(-1));
        centered(g, (page + 1) + " / " + pageCount, x + 56, y + 7, IVORY);
        button(g, "›", x + 85, y, 27, 22, page < pageCount - 1, false, () -> turnPage(1));
    }

    private void tab(GuiGraphics g, String icon, String text, int x, int y, int w, boolean active, Runnable action) {
        boolean hover = over(x, y, w, 26);
        if (active || hover) g.fillGradient(x, y, x + w, y + 26, 0xff102438, active ? 0xff305066 : 0xff213c50);
        g.fill(x, y + 25, x + w, y + 26, active ? GOLD : hover ? BLUE : BORDER);
        int start = x + (w - font.width(text) - 24) / 2;
        MatchArt.icon(g, icon, start, y + 2, 21);
        label(g, text, start + 24, y + 8, active ? GOLD : hover ? IVORY : MUTED);
        actions.add(new Region(x, y, w, 26, action));
    }

    private void button(GuiGraphics g, String text, int x, int y, int w, int h, boolean enabled, boolean primary, Runnable action) {
        boolean hovered = enabled && over(x, y, w, h);
        int edge = !enabled ? BORDER : hovered ? IVORY : primary ? GOLD : 0xff618395;
        int start = !enabled ? 0xff14232c : primary ? (hovered ? 0xff287494 : 0xff205b75) : (hovered ? 0xff315267 : 0xff193144);
        int end = !enabled ? 0xff101c23 : primary ? 0xff0d3049 : 0xff0e1c2c;
        plate(g, x, y, w, h, start, end, edge);
        if (primary && enabled) {
            g.fill(x + 6, y + 2, x + w - 6, y + 3, 0x588bd9ea);
            if (w > 100) {
                diamond(g, x + 11, y + h / 2, 2, GOLD);
                diamond(g, x + w - 11, y + h / 2, 2, GOLD);
            }
        }
        centered(g, fit(text, w - 8), x + w / 2, y + (h - font.lineHeight) / 2,
                !enabled ? 0xff789099 : primary ? 0xffffe9b8 : IVORY);
        if (enabled) actions.add(new Region(x, y, w, h, action));
    }

    static void plate(GuiGraphics g, int x, int y, int w, int h, int start, int end, int edge) {
        g.fillGradient(x + 1, y + 2, x + w - 1, y + h - 2, start, end);
        g.fill(x + 3, y, x + w - 3, y + 1, edge);
        g.fill(x + 3, y + 1, x + w - 3, y + 2, start);
        g.fill(x + 3, y + h - 2, x + w - 3, y + h - 1, end);
        g.fill(x + 3, y + h - 1, x + w - 3, y + h, edge);
        g.fill(x, y + 3, x + 1, y + h - 3, edge);
        g.fill(x + w - 1, y + 3, x + w, y + h - 3, edge);
        for (int i = 1; i <= 2; i++) {
            g.fill(x + 3 - i, y + i, x + 4 - i, y + i + 1, edge);
            g.fill(x + w - 4 + i, y + i, x + w - 3 + i, y + i + 1, edge);
            g.fill(x + 3 - i, y + h - i - 1, x + 4 - i, y + h - i, edge);
            g.fill(x + w - 4 + i, y + h - i - 1, x + w - 3 + i, y + h - i, edge);
        }
    }

    static void diamond(GuiGraphics g, int x, int y, int r, int ink) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().rotate((float)(Math.PI * .25));
        g.fill(-r, -r, r, r, ink);
        g.pose().popMatrix();
    }

    private void centeredTitle(GuiGraphics g, String value, int x, int y, int color, float factor) {
        heading(g, value, x - Math.round(font.width(value) * factor * .5f), y, color, factor);
    }

    private void portrait(GuiGraphics g, String hero, int x, int y, int size, String rim) {
        var texture = portraits.computeIfAbsent(hero, id -> {
            Identifier path = CostumePortrait.texture(ClientRoster.assetKey(id));
            if (minecraft.getResourceManager().getResource(path).isPresent()) return path;
            return CostumePortrait.texture(ClientRoster.artHero(id));
        });
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, size, size, 192, 192, 192, 192);
        MatchArt.icon(g, rim, x, y, size);
    }

    private boolean over(int x, int y, int w, int h) {
        return cursorX >= x && cursorX < x + w && cursorY >= y && cursorY < y + h;
    }

    private String fit(String value, int width) {
        if (font.width(value) <= width) return value;
        return font.plainSubstrByWidth(value, Math.max(0, width - font.width("…"))) + "…";
    }

    private int captionWidth(GuiGraphics g, String value) {
        return Math.round(font.width(value) * (phase.equals("runes") ? RunePanel.captionScale(g) : 1));
    }

    private void label(GuiGraphics g, String value, int x, int y, int color) {
        float factor = phase.equals("runes") ? RunePanel.captionScale(g) : 1;
        if (factor > 1) heading(g, value, x, y - 1, color, factor);
        else g.drawString(font, value, x, y, color, false);
    }

    private void centered(GuiGraphics g, String value, int x, int y, int color) {
        label(g, value, x - captionWidth(g, value) / 2, y, color);
    }

    private void heading(GuiGraphics g, String value, int x, int y, int color, float factor) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(factor, factor);
        g.drawString(font, value, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private void swatch(GuiGraphics g, int x, int y, int color, String caption) {
        g.fill(x, y + 1, x + 7, y + 8, color);
        label(g, caption, x + 14, y, MUTED);
    }
}
