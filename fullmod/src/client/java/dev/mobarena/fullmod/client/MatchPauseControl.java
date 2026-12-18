package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;

import static dev.mobarena.fullmod.client.ClientRoster.*;

/** The room, not the local pause menu, owns the clock and both teams' votes. */
record MatchPauseControl(boolean allowed, boolean paused, int voters, int needed,
                         int yes, int no, int seconds, String mine) {
    static final MatchPauseControl OFF = new MatchPauseControl(false, false, 0, 0, 0, 0, 0, "");

    static MatchPauseControl read(JsonObject state) {
        if (!flag(state, "pauseAllowed")) return OFF;
        var ballot = object(state, "pauseVote");
        return new MatchPauseControl(true, flag(state, "paused"),
                (int) number(ballot, "voters", 0), (int) number(ballot, "needed", 0),
                (int) number(ballot, "yes", 0), (int) number(ballot, "no", 0),
                (int) number(ballot, "seconds", 0), string(ballot, "mine", ""));
    }

    boolean voting() { return seconds > 0; }
    boolean direct() { return allowed && voters == 1 && !voting(); }
    String action() { return paused ? "resume" : "pause"; }
    String verb() { return paused ? "继续" : "暂停"; }
    String menuLabel() {
        return direct() ? verb() + "对局" : (paused ? "恢复" : "暂停") + "表决";
    }

    String banner() {
        if (voting()) {
            String choice = switch (mine) {
                case "yes" -> "已同意";
                case "no" -> "已拒绝";
                case "absent" -> "本轮旁观";
                default -> "请投票";
            };
            return (paused ? "已暂停 · 恢复表决" : "暂停表决") + "  " + yes + "/" + needed
                    + "  ·  " + seconds + " 秒  ·  " + choice;
        }
        if (!paused) return "";
        return direct() ? "对局已暂停   ·   点击继续或打开 Esc 菜单" : "对局已暂停   ·   投票恢复对局";
    }

    String hint() {
        if (direct()) return "点击" + verb() + "本局。单人对战无需投票。";
        String progress = voting() ? "同意 " + yes + " 票，拒绝 " + no + " 票，剩余 " + seconds + " 秒。" : "";
        return menuLabel() + " · 双方 " + voters + " 名真人，至少 " + needed + " 票同意。" + progress;
    }
}
