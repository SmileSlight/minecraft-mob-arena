package dev.mobarena.fullmod.server;

import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;

/** World scoreboards survive a restart. Match rooms and their fake players do not. */
final class MatchTeams {
    private static final Pattern FALLBACK = Pattern.compile("mba_[0-9a-f]{8}-[0-9a-f]");

    private MatchTeams() {}

    private static String teamKey(int slot, int side) {
        return "mba_" + slot + (side == 0 ? "_blue" : "_red");
    }

    private static ChatFormatting color(int side) {
        return side == 0 ? ChatFormatting.AQUA : ChatFormatting.RED;
    }

    static PlayerTeam create(Scoreboard board, int slot, int side) {
        String key = teamKey(slot, side);
        while (board.getPlayerTeam(key) != null)
            key = "mba_" + UUID.randomUUID().toString().substring(0, 10);
        var team = board.addPlayerTeam(key);
        team.setColor(color(side));
        team.setAllowFriendlyFire(false);
        team.setSeeFriendlyInvisibles(true);
        team.setCollisionRule(Team.CollisionRule.NEVER);
        team.setNameTagVisibility(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
        return team;
    }

    /** Call only after excluding live players and entities in every dimension. Vanilla
     * transfers exactly this name; never reuse, reset or delete the old team. */
    static void enrollBot(PlayerTeam destination, int slot, MatchDraft.Seat seat, Predicate<PlayerTeam> inUse) {
        if (!seat.bot || !seat.name.equals(MatchDraft.botName(slot, seat.side, seat.lane)))
            throw new IllegalArgumentException("Unexpected bot seat: " + seat.name);
        var board = destination.getScoreboard();
        var prior = board.getPlayersTeam(seat.name);
        if (prior == destination) return;
        if (prior != null && (inUse.test(prior) || !previousMatch(prior, slot, seat.side)))
            throw new IllegalStateException("Bot name belongs to a protected scoreboard team: " + seat.name);
        board.addPlayerToTeam(seat.name, destination);
    }

    private static boolean previousMatch(PlayerTeam team, int slot, int side) {
        String name = team.getName();
        return (name.equals(teamKey(slot, side)) || FALLBACK.matcher(name).matches())
                && team.getColor() == color(side)
                && !team.isAllowFriendlyFire() && team.canSeeFriendlyInvisibles()
                && team.getCollisionRule() == Team.CollisionRule.NEVER
                && team.getNameTagVisibility() == Team.Visibility.HIDE_FOR_OTHER_TEAMS
                && team.getDisplayName().getString().equals(name)
                && team.getPlayerPrefix().getString().isEmpty() && team.getPlayerSuffix().getString().isEmpty();
    }
}
