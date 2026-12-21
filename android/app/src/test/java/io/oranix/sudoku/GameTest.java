package io.oranix.sudoku;

import org.junit.Test;

import java.util.Arrays;
import java.util.Base64;

import static org.junit.Assert.*;

public class GameTest {
    @Test public void batchNotesAreOneUndoableActionAndNeverChangeGivens() {
        for (int n : new int[]{4, 6, 9}) {
            Game g = Game.create(0, n, 0);
            boolean[] all = new boolean[n * n];
            Arrays.fill(all, true);
            g.markMany(all, 3, 1);
            assertEquals(2, g.steps().size());
            for (int i = 0; i < all.length; i++) {
                assertEquals(g.given(i) ? g.answer(i) : 0, g.value(i));
                assertEquals(g.given(i) ? 0 : 8, g.notes(i));
            }
            g.markMany(all, 3, 2);
            g.markMany(all, 3, 0);
            g.markMany(all, 3, 0);
            assertEquals(4, g.steps().size());
            g = Game.deserialize(g.serialize());
            g.undo();
            for (int i = 0; i < all.length; i++) {
                assertEquals(g.given(i) ? 0 : 8, g.crossed(i));
                assertEquals(0, g.notes(i));
            }
            g.undo();
            for (int i = 0; i < all.length; i++) assertEquals(g.given(i) ? 0 : 8, g.notes(i));
            g.undo();
            assertEquals(0, g.currentId());
        }
    }

    @Test public void practiceFromSolvedLibraryGamePreservesOnlyItsChosenPath() {
        Game original = Game.library(0, 0);
        int cell = 0;
        while (original.given(cell)) cell++;
        original.selected = cell;
        original.put(original.answer(cell));
        original.undo();
        original.note(3);
        original.rename("test");
        int fork = original.currentId();
        original.elapsedMillis = 12345;
        original.errors = 1;
        original.hints = 2;
        for (int i = 0; i < 81; i++) {
            if (original.given(i)) continue;
            original.selected = i;
            original.put(original.answer(i));
        }
        assertTrue(original.complete());
        String before = original.serialize();
        Game trial = Game.deserialize(original.forkPractice(fork).serialize());
        assertTrue(trial.isPractice());
        assertTrue(trial.newAttempt().isPractice());
        assertFalse(original.isPractice());
        assertNotEquals(original.startedAt, trial.startedAt);
        assertEquals(0, trial.errors + trial.hints + trial.elapsedMillis);
        assertFalse(trial.complete());
        assertFalse(trial.canRedo());
        assertEquals(2, trial.steps().size());
        assertEquals("test", trial.steps().get(1).label);
        assertEquals(1 << 3, trial.notes(cell));
        trial.undo();
        trial.redo();
        trial.rename("test 2");
        trial.put(trial.answer(cell));
        assertEquals(before, original.serialize());
        assertTrue(original.forkPractice(0).isPractice());
        assertEquals(1, original.forkPractice(0).steps().size());
    }

    @Test public void allTemplatesAndTheirTransformsHaveExactlyOneMatchingSolution() {
        for (int difficulty = 0; difficulty < 5; difficulty++) {
            assertTrue(Puzzles.count(difficulty) > 0);
            for (int index = 0; index < Puzzles.count(difficulty); index++) {
                assertUnique(Puzzles.template(difficulty, index));
            }
            assertUnique(Puzzles.random(difficulty));
        }
    }

    private static void assertUnique(String pair) {
        assertEquals(162, pair.length());
        char[] clues = pair.substring(0, 81).toCharArray();
        for (int i = 0; i < 81; i++) {
            if (clues[i] != '.') assertEquals(clues[i], pair.charAt(i + 81));
        }
        assertEquals(1, countSolutions(clues, pair.substring(81)));
    }

    // Independent minimum-remaining-values solver. Stop at the second solution.
    private static int countSolutions(char[] clues, String expected) {
        int best = -1, mask = 0, fewest = 10;
        for (int i = 0; i < 81; i++) {
            if (clues[i] != '.') continue;
            int available = allowed(clues, i);
            int count = Integer.bitCount(available);
            if (count == 0) return 0;
            if (count < fewest) {
                best = i;
                fewest = count;
                mask = available;
                if (fewest == 1) break;
            }
        }
        if (best == -1) {
            assertEquals(expected, new String(clues));
            for (int i = 0; i < 81; i++) {
                char saved = clues[i];
                clues[i] = '.';
                assertEquals(1 << (saved - '0'), allowed(clues, i));
                clues[i] = saved;
            }
            return 1;
        }
        int solutions = 0;
        while (mask != 0 && solutions < 2) {
            clues[best] = (char) ('0' + Integer.numberOfTrailingZeros(mask));
            solutions += countSolutions(clues, expected);
            clues[best] = '.';
            mask &= mask - 1;
        }
        return solutions;
    }

    private static int allowed(char[] clues, int i) {
        int mask = 0x3fe;
        int origin = i / 27 * 27 + i % 9 / 3 * 3;
        for (int k = 0; k < 9; k++) {
            mask &= ~(1 << (clues[i / 9 * 9 + k] - '0'));
            mask &= ~(1 << (clues[i % 9 + k * 9] - '0'));
            mask &= ~(1 << (clues[origin + k / 3 * 9 + k % 3] - '0'));
        }
        return mask;
    }

    private static int find(Game g, boolean given) {
        for (int i = 0; i < 81; i++) if (g.given(i) == given) return i;
        throw new AssertionError("No suitable cell");
    }

    @Test public void cluesAreImmutableAndUnchangedMovesDoNotCreateHistory() {
        Game g = Game.create(0);
        g.put(2);
        g.note(2);
        g.selected = find(g, true);
        int clue = g.value(g.selected);
        g.put(clue);
        g.note(4);
        g.cross(3);
        g.erase();
        assertEquals(clue, g.value(g.selected));
        g.selected = find(g, false);
        g.clearNote(3);
        g.erase();
        assertFalse(g.canUndo());
        assertEquals(1, g.steps().size());
        assertEquals(0, g.progress());
    }

    @Test public void gestureNotesAndCrossedCandidatesAreExclusive() {
        Game g = Game.create(1);
        int i = g.selected = find(g, false);
        g.note(9);
        g.note(1);
        g.cross(9);
        assertEquals(1 << 9, g.crossed(i));
        assertEquals(1 << 1, g.notes(i));
        g = Game.deserialize(g.serialize());
        assertEquals(1 << 9, g.crossed(i));
        g.note(9);
        assertEquals(0, g.crossed(i));
        assertEquals((1 << 9) | (1 << 1), g.notes(i));
        g.clearNote(1);
        g.note(9);
        assertEquals(0, g.notes(i));
        g.cross(4);
        g.clearNote(4);
        assertEquals(0, g.crossed(i));
        g.put(4);
        assertEquals(4, g.value(i));
        g.put(4);
        assertEquals(0, g.value(i));
    }

    @Test public void autoNotesAreLegalAndFillingClearsOnlyPeersInOneUndo() {
        Game g = Game.create(2);
        char[] grid = new char[81];
        for (int i = 0; i < 81; i++) grid[i] = g.given(i) ? (char) ('0' + g.value(i)) : '.';
        g.autoNotes();
        for (int i = 0; i < 81; i++) {
            assertEquals(g.given(i) ? 0 : allowed(grid, i), g.notes(i));
        }
        g.autoNotes();
        assertEquals(2, g.steps().size());
        g.undo();
        for (int i = 0; i < 81; i++) assertEquals(0, g.notes(i));

        int focus = find(g, false);
        int marked = 0;
        for (int i = 0; i < 81; i++) {
            if (g.given(i) || i == focus) continue;
            g.selected = i;
            if ((marked++ & 1) == 0) g.note(9);
            else g.cross(9);
        }
        int previous = g.currentId();
        g.selected = focus;
        g.put(9);
        assertEquals(previous + 1, g.currentId());
        int survivors = 0;
        for (int i = 0; i < 81; i++) {
            if (g.given(i) || i == focus) continue;
            boolean peer = i / 9 == focus / 9 || i % 9 == focus % 9
                    || (i / 27 == focus / 27 && (i % 9) / 3 == (focus % 9) / 3);
            int mask = g.notes(i) | g.crossed(i);
            assertEquals(peer ? 0 : 1 << 9, mask);
            if (mask != 0) survivors++;
        }
        assertTrue(survivors > 0 && survivors < marked);
        g.undo();
        assertEquals(previous, g.currentId());
        assertEquals(focus, g.selected);
        for (int i = 0; i < 81; i++) {
            if (!g.given(i) && i != focus) assertEquals(1 << 9, g.notes(i) | g.crossed(i));
        }
        g.redo();
        assertEquals(9, g.value(focus));
    }

    @Test public void checkpointsKeepSiblingsAndTheLastVisitedRedoPathAcrossReload() {
        Game g = Game.create(3);
        int cell = g.selected = find(g, false);
        g.note(3);
        int fork = g.currentId();
        g.rename("  备用思路  ");
        g.put(7);
        int left = g.currentId();
        g.undo();
        g.put(2);
        int right = g.currentId();
        g.restore(left);
        g.undo();
        g.elapsedMillis = 177853;
        long startedAt = g.startedAt;
        g = Game.deserialize(g.serialize());
        assertEquals(fork, g.currentId());
        assertEquals("备用思路", g.steps().get(fork).label);
        assertEquals(fork, g.steps().get(left).parent);
        assertEquals(fork, g.steps().get(right).parent);
        assertEquals(startedAt, g.startedAt);
        assertEquals(177853, g.elapsedMillis);
        assertTrue(g.canRedo());
        g.redo();
        assertEquals(7, g.value(cell));
        g.restore(right);
        assertEquals(2, g.value(cell));
        g.restore(left);
        assertEquals(7, g.value(cell));
    }

    @Test public void restartingIsAnIndependentAttemptAtTheSamePuzzle() {
        Game g = Game.create(2);
        g.elapsedMillis = 172000;
        g.hint();
        g.rename("First find");
        String stored = g.serialize();
        Game fresh = Game.deserialize(g.newAttempt().serialize());
        assertNotEquals(g.startedAt, fresh.startedAt);
        assertEquals(g.difficulty, fresh.difficulty);
        assertEquals(0, fresh.elapsedMillis);
        assertEquals(0, fresh.errors);
        assertEquals(0, fresh.hints);
        assertEquals(1, fresh.steps().size());
        assertFalse(fresh.canRedo());
        fresh.restore(g.currentId());
        assertEquals(0, fresh.currentId());
        for (int i = 0; i < 81; i++) assertEquals(g.steps().get(0).value(i), fresh.value(i));
        fresh.hint();
        assertEquals(stored, g.serialize());
    }

    @Test public void repeatedMistakesNeverEndPlayAndHintsCanFinishThePuzzle() {
        Game g = Game.create(0);
        int focus = g.selected = find(g, false);
        g.hint();
        int solution = g.value(focus);
        g.undo();
        for (int attempt = 1; attempt <= 4; attempt++) {
            g.put((solution - 1 + attempt) % 9 + 1);
            assertTrue(g.wrong(focus));
            assertFalse(g.complete());
            assertEquals(attempt, g.errors);
        }
        g.hint();
        assertFalse(g.wrong(focus));
        assertEquals(solution, g.value(focus));
        assertEquals(2, g.hints);
        assertEquals(4, g.errors);
        for (int i = 0; i < 81 && !g.complete(); i++) g.hint();
        assertTrue(g.complete());
        assertEquals(100, g.progress());
        for (int digit = 1; digit <= 9; digit++) assertEquals(0, g.remaining(digit));
        int last = g.currentId();
        g.put(1);
        assertEquals(last, g.currentId());
        assertTrue(Game.deserialize(g.serialize()).complete());
    }

    @Test public void malformedOrTruncatedSavesAreRejected() {
        Game g = Game.create(0);
        g.autoNotes();
        byte[] data = Base64.getDecoder().decode(g.serialize());
        String cut = Base64.getEncoder().encodeToString(Arrays.copyOf(data, data.length - 3));
        assertThrows(IllegalArgumentException.class, () -> Game.deserialize(cut));
        assertThrows(IllegalArgumentException.class, () -> Game.deserialize("not a save"));
        assertThrows(IllegalArgumentException.class, () -> Game.create(-1));
    }
}
