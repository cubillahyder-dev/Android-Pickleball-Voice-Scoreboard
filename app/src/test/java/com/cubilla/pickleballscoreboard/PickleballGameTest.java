package com.cubilla.pickleballscoreboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.cubilla.pickleballscoreboard.PickleballGame.RallyEvent;
import com.cubilla.pickleballscoreboard.PickleballGame.Team;

import org.junit.Test;

public class PickleballGameTest {

    @Test
    public void initialState_startsAt002WithTeamAServing() {
        PickleballGame game = new PickleballGame();
        assertEquals(0, game.getTeamAScore());
        assertEquals(0, game.getTeamBScore());
        assertEquals(Team.TEAM_A, game.getServingTeam());
        assertEquals(2, game.getServerNumber());
        assertNull(game.getWinner());
        assertEquals("0 - 0 - 2", game.getScoreCallDisplay());
        assertEquals("0, 0, 2", game.getScoreCallSpoken());
        assertFalse(game.canUndo());
    }

    @Test
    public void openingFault_triggersImmediateSideOutToTeamBServer1() {
        PickleballGame game = new PickleballGame();
        RallyEvent event = game.onRallyWon(Team.TEAM_B);

        assertEquals(RallyEvent.SIDE_OUT, event);
        assertEquals(0, game.getTeamAScore());
        assertEquals(0, game.getTeamBScore());
        assertEquals(Team.TEAM_B, game.getServingTeam());
        assertEquals(1, game.getServerNumber());
        assertEquals("0 - 0 - 1", game.getScoreCallDisplay());
    }

    @Test
    public void servingTeamScores_keepsSameServerNumber() {
        PickleballGame game = new PickleballGame();
        assertEquals(RallyEvent.POINT_SCORED, game.onRallyWon(Team.TEAM_A));
        assertEquals(1, game.getTeamAScore());
        assertEquals(0, game.getTeamBScore());
        assertEquals(2, game.getServerNumber());
        assertEquals("1 - 0 - 2", game.getScoreCallDisplay());

        // Side out to Team B Server 1, then Team B scores twice on Server 1
        assertEquals(RallyEvent.SIDE_OUT, game.onRallyWon(Team.TEAM_B));
        assertEquals(RallyEvent.POINT_SCORED, game.onRallyWon(Team.TEAM_B));
        assertEquals(RallyEvent.POINT_SCORED, game.onRallyWon(Team.TEAM_B));
        assertEquals(1, game.getTeamAScore());
        assertEquals(2, game.getTeamBScore());
        assertEquals(Team.TEAM_B, game.getServingTeam());
        assertEquals(1, game.getServerNumber());
        // Serving team (Team B) score comes first!
        assertEquals("2 - 1 - 1", game.getScoreCallDisplay());
        assertEquals("2, 1, 1", game.getScoreCallSpoken());
    }

    @Test
    public void receivingWinOnServer1_advancesToServer2WithNoPoints() {
        PickleballGame game = new PickleballGame();
        game.onRallyWon(Team.TEAM_B); // Side out to B, Server 1
        RallyEvent event = game.onRallyWon(Team.TEAM_A); // A wins rally while B is Server 1

        assertEquals(RallyEvent.SECOND_SERVER, event);
        assertEquals(Team.TEAM_B, game.getServingTeam());
        assertEquals(2, game.getServerNumber());
        assertEquals(0, game.getTeamAScore());
        assertEquals(0, game.getTeamBScore());
        assertEquals("0 - 0 - 2", game.getScoreCallDisplay());

        // Second fault triggers Side-Out back to A at Server 1
        assertEquals(RallyEvent.SIDE_OUT, game.onRallyWon(Team.TEAM_A));
        assertEquals(Team.TEAM_A, game.getServingTeam());
        assertEquals(1, game.getServerNumber());
    }

    @Test
    public void winByTwoRule_handles11to9AndDeuceOvertime() {
        PickleballGame game = new PickleballGame();
        // Team A scores 10
        for (int i = 0; i < 10; i++) {
            assertEquals(RallyEvent.POINT_SCORED, game.onRallyWon(Team.TEAM_A));
        }
        assertTrue(game.isGamePoint());

        // Side-out to B
        game.onRallyWon(Team.TEAM_B);
        // Team B scores 10 -> 10-10 tie (NOT game point)
        for (int i = 0; i < 10; i++) {
            assertEquals(RallyEvent.POINT_SCORED, game.onRallyWon(Team.TEAM_B));
        }
        assertFalse(game.isGamePoint());
        assertEquals("10 - 10 - 1", game.getScoreCallDisplay());

        // Team B scores 11th point -> 11-10 lead by 1: NOT a win yet, now Game Point!
        assertEquals(RallyEvent.POINT_SCORED, game.onRallyWon(Team.TEAM_B));
        assertNull(game.getWinner());
        assertTrue(game.isGamePoint());

        // Team B scores 12th point -> 12-10 wins!
        RallyEvent winEvent = game.onRallyWon(Team.TEAM_B);
        assertEquals(RallyEvent.GAME_WON, winEvent);
        assertEquals(Team.TEAM_B, game.getWinner());
        assertFalse(game.isGamePoint());
        assertEquals("Game! Rockets wins, 12 to 10!",
                game.buildRefereeSpeech(winEvent, "Aces", "Rockets"));

        // Further taps are locked out until undo or reset
        assertNull(game.onRallyWon(Team.TEAM_A));
        assertNull(game.onRallyWon(Team.TEAM_B));
    }

    @Test
    public void undoAndSavedStateRoundTrip_restoreExactMatchAndHistory() {
        PickleballGame game = new PickleballGame();
        for (int i = 0; i < 10; i++) {
            game.onRallyWon(Team.TEAM_A);
        }
        RallyEvent winEvent = game.onRallyWon(Team.TEAM_A);
        assertEquals(RallyEvent.GAME_WON, winEvent);
        assertEquals(Team.TEAM_A, game.getWinner());

        int[] saved = game.toSavedStateArray();
        PickleballGame restored = new PickleballGame();
        restored.restoreFromSavedStateArray(saved);

        assertEquals(11, restored.getTeamAScore());
        assertEquals(Team.TEAM_A, restored.getWinner());
        assertTrue(restored.canUndo());

        // Undo the winning rally
        assertEquals(RallyEvent.UNDO, restored.undo());
        assertNull(restored.getWinner());
        assertEquals(10, restored.getTeamAScore());
        assertTrue(restored.isGamePoint());

        // Reset restores 0 - 0 - 2
        assertEquals(RallyEvent.NEW_GAME, restored.reset());
        assertEquals("0 - 0 - 2", restored.getScoreCallDisplay());
        assertFalse(restored.canUndo());
    }

    @Test
    public void setFirstServer_beforeMatchStarts_switchesToTeamBAt002AndHandlesOpeningSideOut() {
        PickleballGame game = new PickleballGame();
        assertTrue(game.setFirstServer(Team.TEAM_B));
        assertEquals(Team.TEAM_B, game.getServingTeam());
        assertEquals(Team.TEAM_B, game.getStartingServer());
        assertEquals("0 - 0 - 2", game.getScoreCallDisplay());
        assertEquals("0, 0, 2. Team B serving.",
                game.buildRefereeSpeech(RallyEvent.NEW_GAME, "Team A", "Team B"));

        // Opening fault on Team B immediately hands serve to Team A at Server 1
        assertEquals(RallyEvent.SIDE_OUT, game.onRallyWon(Team.TEAM_A));
        assertEquals(Team.TEAM_A, game.getServingTeam());
        assertEquals(1, game.getServerNumber());
    }

    @Test
    public void setFirstServer_afterMatchStarts_isIgnoredWhileResetWithTeamWorks() {
        PickleballGame game = new PickleballGame();
        assertEquals(RallyEvent.POINT_SCORED, game.onRallyWon(Team.TEAM_A));
        assertTrue(game.hasMatchProgress());

        // Mid-game server selection is ignored
        assertFalse(game.setFirstServer(Team.TEAM_B));
        assertEquals(Team.TEAM_A, game.getServingTeam());

        // Reset with Team B starts a fresh 0 - 0 - 2 game with Team B serving first
        assertEquals(RallyEvent.NEW_GAME, game.reset(Team.TEAM_B));
        assertEquals(Team.TEAM_B, game.getServingTeam());
        assertEquals(2, game.getServerNumber());
        assertEquals(0, game.getTeamAScore());
        assertEquals(0, game.getTeamBScore());
    }

    @Test
    public void swapScores_swapsOnlyTeamPointsPreservesServerAndSupportsUndo() {
        PickleballGame game = new PickleballGame();
        game.onRallyWon(Team.TEAM_A); // 1-0-2
        game.onRallyWon(Team.TEAM_A); // 2-0-2
        game.onRallyWon(Team.TEAM_B); // Side out to B, 0-2-1
        for (int i = 0; i < 5; i++) {
            game.onRallyWon(Team.TEAM_B); // Team B scores 5 -> 5-2-1
        }
        assertEquals(2, game.getTeamAScore());
        assertEquals(5, game.getTeamBScore());
        assertEquals(Team.TEAM_B, game.getServingTeam());
        assertEquals(1, game.getServerNumber());

        RallyEvent event = game.swapScores();
        assertEquals(RallyEvent.SCORES_SWAPPED, event);
        assertEquals(5, game.getTeamAScore());
        assertEquals(2, game.getTeamBScore());
        assertEquals(Team.TEAM_B, game.getServingTeam());
        assertEquals(1, game.getServerNumber());
        assertEquals("2 - 5 - 1", game.getScoreCallDisplay());
        assertEquals("Scores swapped. 2, 5, 1",
                game.buildRefereeSpeech(event, "Team A", "Team B"));

        // Undo restores pre-swap scores
        assertEquals(RallyEvent.UNDO, game.undo());
        assertEquals(2, game.getTeamAScore());
        assertEquals(5, game.getTeamBScore());
        assertEquals("5 - 2 - 1", game.getScoreCallDisplay());
    }

    @Test
    public void swapScores_atZeroZero_doesNotPolluteMatchProgressOrAfterWin() {
        PickleballGame game = new PickleballGame();
        assertEquals(RallyEvent.SCORES_SWAPPED, game.swapScores());
        assertFalse(game.hasMatchProgress());
        assertTrue(game.setFirstServer(Team.TEAM_B));

        // Play to win for Team B (11-0)
        for (int i = 0; i < 11; i++) {
            game.onRallyWon(Team.TEAM_B);
        }
        assertEquals(Team.TEAM_B, game.getWinner());
        assertNull(game.swapScores());
    }

    @Test
    public void isValidPin_acceptsOnly120810() {
        assertTrue(PickleballGame.isValidPin("120810"));
        assertFalse(PickleballGame.isValidPin("000000"));
        assertFalse(PickleballGame.isValidPin("12081"));
        assertFalse(PickleballGame.isValidPin("1208100"));
        assertFalse(PickleballGame.isValidPin(""));
        assertFalse(PickleballGame.isValidPin(null));
    }
}
