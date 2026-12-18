package com.cubilla.pickleballscoreboard;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Pure-Java Doubles Pickleball scoring and serve-rotation state machine.
 * Starts at 0 - 0 - 2 with Team A serving first, enforces win-by-2 at 11+,
 * and keeps full snapshot history for single-tap Undo.
 */
public class PickleballGame {

    public static final int WINNING_SCORE = 11;
    public static final int MIN_LEAD = 2;
    public static final int PIN_LENGTH = 6;
    public static final String REQUIRED_PIN = "120810";

    public static boolean isValidPin(String input) {
        return REQUIRED_PIN.equals(input);
    }

    public enum Team {
        TEAM_A,
        TEAM_B
    }

    public enum RallyEvent {
        NEW_GAME,
        POINT_SCORED,
        SECOND_SERVER,
        SIDE_OUT,
        SCORES_SWAPPED,
        GAME_WON,
        UNDO
    }

    public static final class Snapshot {
        public final int teamAScore;
        public final int teamBScore;
        public final Team servingTeam;
        public final int serverNumber;
        public final Team winner;

        Snapshot(int teamAScore, int teamBScore, Team servingTeam, int serverNumber, Team winner) {
            this.teamAScore = teamAScore;
            this.teamBScore = teamBScore;
            this.servingTeam = servingTeam;
            this.serverNumber = serverNumber;
            this.winner = winner;
        }
    }

    private Team startingServer = Team.TEAM_A;
    private int teamAScore;
    private int teamBScore;
    private Team servingTeam;
    private int serverNumber;
    private Team winner;
    private final Deque<Snapshot> history = new ArrayDeque<>();

    public PickleballGame() {
        reset(Team.TEAM_A);
    }

    public RallyEvent reset() {
        return reset(startingServer);
    }

    public RallyEvent reset(Team firstServer) {
        startingServer = (firstServer != null) ? firstServer : Team.TEAM_A;
        teamAScore = 0;
        teamBScore = 0;
        servingTeam = startingServer;
        serverNumber = 2;
        winner = null;
        history.clear();
        return RallyEvent.NEW_GAME;
    }

    /**
     * Switches which team serves first before the opening rally is played.
     * Returns true if the serving team changed.
     */
    public boolean setFirstServer(Team firstServer) {
        if (firstServer == null || winner != null || hasMatchProgress()) {
            return false;
        }
        startingServer = firstServer;
        if (servingTeam == firstServer) {
            return false;
        }
        servingTeam = firstServer;
        serverNumber = 2;
        return true;
    }

    public Team getStartingServer() {
        return startingServer;
    }

    /**
     * Applies a rally result for the team whose button was tapped.
     * Returns null if the match already has a winner.
     */
    public RallyEvent onRallyWon(Team rallyWinner) {
        if (winner != null || rallyWinner == null) {
            return null;
        }

        history.push(new Snapshot(teamAScore, teamBScore, servingTeam, serverNumber, winner));

        if (rallyWinner == servingTeam) {
            if (servingTeam == Team.TEAM_A) {
                teamAScore++;
            } else {
                teamBScore++;
            }
            if (hasWinningScore()) {
                winner = servingTeam;
                return RallyEvent.GAME_WON;
            }
            return RallyEvent.POINT_SCORED;
        }

        // Receiving team won the rally: no points awarded.
        if (serverNumber == 1) {
            serverNumber = 2;
            return RallyEvent.SECOND_SERVER;
        } else {
            servingTeam = (servingTeam == Team.TEAM_A) ? Team.TEAM_B : Team.TEAM_A;
            serverNumber = 1;
            return RallyEvent.SIDE_OUT;
        }
    }

    public boolean canUndo() {
        return !history.isEmpty();
    }

    /**
     * Swaps only Team A and Team B scores, keeping names, colors, and serving side intact.
     * Equal scores do not push a no-op snapshot so pre-match server selection remains enabled.
     */
    public RallyEvent swapScores() {
        if (winner != null) {
            return null;
        }
        if (teamAScore != teamBScore) {
            history.push(new Snapshot(teamAScore, teamBScore, servingTeam, serverNumber, winner));
            int temp = teamAScore;
            teamAScore = teamBScore;
            teamBScore = temp;
        }
        return RallyEvent.SCORES_SWAPPED;
    }

    public boolean hasMatchProgress() {
        return !history.isEmpty();
    }

    public RallyEvent undo() {
        if (history.isEmpty()) {
            return null;
        }
        Snapshot previous = history.pop();
        teamAScore = previous.teamAScore;
        teamBScore = previous.teamBScore;
        servingTeam = previous.servingTeam;
        serverNumber = previous.serverNumber;
        winner = previous.winner;
        return RallyEvent.UNDO;
    }

    private boolean hasWinningScore() {
        int servingScore = getServingScore();
        int receivingScore = getReceivingScore();
        return servingScore >= WINNING_SCORE && (servingScore - receivingScore) >= MIN_LEAD;
    }

    public int getTeamAScore() {
        return teamAScore;
    }

    public int getTeamBScore() {
        return teamBScore;
    }

    public Team getServingTeam() {
        return servingTeam;
    }

    public int getServerNumber() {
        return serverNumber;
    }

    public Team getWinner() {
        return winner;
    }

    public int getServingScore() {
        return (servingTeam == Team.TEAM_A) ? teamAScore : teamBScore;
    }

    public int getReceivingScore() {
        return (servingTeam == Team.TEAM_A) ? teamBScore : teamAScore;
    }

    /**
     * Official 3-number call: Serving Score - Receiving Score - Server Number.
     */
    public String getScoreCallDisplay() {
        return getServingScore() + " - " + getReceivingScore() + " - " + serverNumber;
    }

    /**
     * Comma-separated call so TextToSpeech never reads hyphens as "minus".
     */
    public String getScoreCallSpoken() {
        return getServingScore() + ", " + getReceivingScore() + ", " + serverNumber;
    }

    public boolean isGamePoint() {
        return winner == null
                && getServingScore() >= (WINNING_SCORE - 1)
                && (getServingScore() - getReceivingScore()) >= 1;
    }

    public String buildRefereeSpeech(RallyEvent event, String teamAName, String teamBName) {
        String safeA = (teamAName == null || teamAName.trim().isEmpty()) ? "Team A" : teamAName.trim();
        String safeB = (teamBName == null || teamBName.trim().isEmpty()) ? "Team B" : teamBName.trim();
        String servingName = (servingTeam == Team.TEAM_A) ? safeA : safeB;

        if (event == RallyEvent.GAME_WON && winner != null) {
            String winnerName = (winner == Team.TEAM_A) ? safeA : safeB;
            int winScore = (winner == Team.TEAM_A) ? teamAScore : teamBScore;
            int loseScore = (winner == Team.TEAM_A) ? teamBScore : teamAScore;
            return "Game! " + winnerName + " wins, " + winScore + " to " + loseScore + "!";
        }

        String call = getScoreCallSpoken();
        String base;
        if (event == RallyEvent.NEW_GAME) {
            base = call + ". " + servingName + " serving.";
        } else if (event == RallyEvent.SECOND_SERVER) {
            base = "Second server. " + call;
        } else if (event == RallyEvent.SIDE_OUT) {
            base = "Side out! " + servingName + " serving. " + call;
        } else if (event == RallyEvent.SCORES_SWAPPED) {
            base = "Scores swapped. " + call;
        } else if (event == RallyEvent.UNDO) {
            base = "Score corrected. " + call;
        } else {
            base = call;
        }

        if (isGamePoint()) {
            return base + ". Game point!";
        }
        return base;
    }

    /**
     * Serializes current state plus undo history into a primitive int[] for Bundle persistence.
     * Layout: [teamAScore, teamBScore, servingOrdinal, serverNumber, winnerOrdinalOrMinus1,
     *          historyCount, (5 ints per snapshot oldest-to-newest)...]
     */
    public int[] toSavedStateArray() {
        List<Snapshot> ordered = new ArrayList<>(history);
        int count = ordered.size();
        int[] data = new int[6 + (count * 5)];
        data[0] = teamAScore;
        data[1] = teamBScore;
        data[2] = servingTeam.ordinal();
        data[3] = serverNumber;
        data[4] = (winner == null) ? -1 : winner.ordinal();
        data[5] = count;

        // Deque iterates top-of-stack first; store reversed so restore pushes oldest-to-newest.
        int idx = 6;
        for (int i = count - 1; i >= 0; i--) {
            Snapshot s = ordered.get(i);
            data[idx++] = s.teamAScore;
            data[idx++] = s.teamBScore;
            data[idx++] = s.servingTeam.ordinal();
            data[idx++] = s.serverNumber;
            data[idx++] = (s.winner == null) ? -1 : s.winner.ordinal();
        }
        return data;
    }

    public void restoreFromSavedStateArray(int[] data) {
        if (data == null || data.length < 6) {
            return;
        }
        Team[] teams = Team.values();
        teamAScore = data[0];
        teamBScore = data[1];
        servingTeam = teams[Math.max(0, Math.min(1, data[2]))];
        serverNumber = (data[3] == 1) ? 1 : 2;
        winner = (data[4] >= 0 && data[4] < teams.length) ? teams[data[4]] : null;

        history.clear();
        int count = data[5];
        int idx = 6;
        for (int i = 0; i < count && (idx + 4) < data.length; i++) {
            int a = data[idx++];
            int b = data[idx++];
            Team sTeam = teams[Math.max(0, Math.min(1, data[idx++]))];
            int sNum = (data[idx++] == 1) ? 1 : 2;
            int wOrd = data[idx++];
            Team w = (wOrd >= 0 && wOrd < teams.length) ? teams[wOrd] : null;
            history.push(new Snapshot(a, b, sTeam, sNum, w));
        }
    }
}
