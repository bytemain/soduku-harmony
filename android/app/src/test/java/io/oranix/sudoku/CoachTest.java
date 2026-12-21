package io.oranix.sudoku;

import org.junit.Test;
import static org.junit.Assert.*;

public class CoachTest {
    @Test public void nakedPairsAndLockedCandidatesExplainOnlyForcedMoves() {
        // Mid-game positions in the local library. No naked or hidden singles exist.
        checkElimination(44, 7, false,
                "...7..8.5..5...9...68.15..25.7..1.9..2.56.1..1.6.7425864.1..5.3..1.5...9.5.6...81"
              + "912736845375248916468915372537821694824569137196374258649187523281453769753692481");
        checkElimination(61, 2, false,
                "...7..8.5..5...9...68.153.25.7..1.9..2.56.1371.6.7425864.1..5.3..1.5...9.5.6...81"
              + "912736845375248916468915372537821694824569137196374258649187523281453769753692481");
        checkElimination(1, 5, true,
                "7....2.9..9..3.4252...5.17..37...28....2...5..128..74..694...12...........8..19.."
              + "756142398891736425243958176537614289984273651612895743369487512175329864428561937");
        checkElimination(79, 5, true,
                ".23.....514...9382.89..3..7.6..4.53..7...582..58.9.47....1.4268..6...7.4....7...3"
              + "723481695145769382689523147261847539974315826358296471597134268836952714412678953");
        checkElimination(34, 9, true,
                "6...35..42..4.7....84.92....1.24.......75.4..4283197..1.9..4.3.832..1.4..4...3.8."
              + "697135824251487963384692571715246398963758412428319756179864235832571649546923187");
    }

    private static void checkElimination(int index, int digit, boolean pair, String puzzle) {
        Game game = Game.imported(2, 9, puzzle);
        String before = game.serialize();
        Coach english = Coach.suggest(game, true);
        Coach chinese = Coach.suggest(game, false);
        assertEquals(before, game.serialize());
        assertTrue(english.message.startsWith(pair ? "Naked pair" : "Locked candidates"));
        assertTrue(chinese.message.startsWith(pair ? "裸对" : "区块排除"));
        assertEquals(index, english.index);
        assertEquals(index, chinese.index);
        assertTrue(Integer.bitCount(game.candidates(index)) > 1);
        assertTrue(chinese.message.endsWith("只剩 " + digit + "。"));
        english.apply(game);
        assertEquals(digit, game.value(index));
        assertEquals(0, game.errors);
    }

    @Test public void previewIsReadOnlyAndApplyingReachesTheSolution() {
        for (int variant = 0; variant <= 3; variant++) {
            Game g = Game.create(0, 9, variant);
            for (int count = 0; count < 81 && !g.complete(); count++) {
                String saved = g.serialize();
                Coach clue = Coach.suggest(g, false);
                assertEquals(saved, g.serialize());
                assertNotNull(clue);
                assertFalse(g.given(clue.index));
                clue.apply(g);
                assertEquals(count + 1, g.hints);
                assertFalse(g.wrong(clue.index));
            }
            assertTrue(g.complete());
            assertNull(Coach.suggest(g, true));
        }
    }

    @Test public void mistakesGetPriorityAndCorrectionCanBeUndone() {
        Game g = Game.create(0, 4, 0);
        int cell = 0;
        while (g.given(cell)) cell++;
        g.selected = cell;
        g.put(g.answer(cell) % g.size + 1);
        Coach fix = Coach.suggest(g, true);
        assertEquals(cell, fix.index);
        fix.apply(g);
        assertFalse(g.wrong(cell));
        g.undo();
        assertTrue(g.wrong(cell));
        assertEquals(1, g.errors);
    }
}
