package io.oranix.sudoku;

import org.junit.Test;
import static org.junit.Assert.*;

public class CoachTest {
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
