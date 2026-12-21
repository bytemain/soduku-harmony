package io.oranix.sudoku;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Base64;
import org.junit.Test;

import static org.junit.Assert.*;

public class VariantTest {
    private static final int[][] MODES = {{4, 0}, {6, 0}, {9, 1}, {9, 2}, {9, 3}};

    @Test public void allVariantTemplatesAndTransformsHaveUniqueSolutions() {
        for (int[] mode : MODES) {
            int size = mode[0], variant = mode[1];
            for (int level = 0; level < 5; level++) {
                for (int index = 0; index < 3; index++) {
                    String raw = VariantPuzzles.template(size, variant, level, index);
                    assertUnique(new Game(level, size, variant, -1, raw));
                }
                assertUnique(Game.create(level, size, variant));
            }
        }
    }

    private static void assertUnique(Game game) {
        int[] slots = new int[game.size * game.size];
        for (int i = 0; i < slots.length; i++) slots[i] = game.value(i);
        assertEquals(1, solve(game, slots));
    }

    // Independent search over the displayed clues, regions, diagonals and cage totals.
    // The stored answer is only inspected at a leaf.
    private static int solve(Game game, int[] slots) {
        int min = 10, index = -1, mask = 0;
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != 0) continue;
            int allowed = options(game, slots, i);
            int count = Integer.bitCount(allowed);
            if (count == 0) return 0;
            if (count >= min) continue;
            min = count;
            index = i;
            mask = allowed;
            if (count == 1) break;
        }
        if (index < 0) {
            for (int i = 0; i < slots.length; i++) assertEquals(game.answer(i), slots[i]);
            return 1;
        }
        int solutions = 0;
        while (mask != 0 && solutions < 2) {
            slots[index] = Integer.numberOfTrailingZeros(mask);
            solutions += solve(game, slots);
            slots[index] = 0;
            mask &= mask - 1;
        }
        return solutions;
    }

    private static int options(Game game, int[] slots, int i) {
        int n = game.size;
        int bits = (2 << n) - 2, unused = bits, sum = game.cageSum(i), holes = 0;
        for (int j = 0; j < slots.length; j++) {
            boolean peer = i / n == j / n || i % n == j % n || game.region(i) == game.region(j);
            if (game.variant == 1) {
                peer |= (i % 10 == 0 && j % 10 == 0) || (i / 9 + i % 9 == 8 && j / 9 + j % 9 == 8);
            }
            if (game.variant == 3 && game.cage(i) == game.cage(j)) {
                if (slots[j] == 0) holes++;
                sum -= slots[j];
                unused &= ~(1 << slots[j]);
                peer = true;
            }
            if (peer) bits &= ~(1 << slots[j]);
        }
        if (game.variant != 3) return bits;
        int allowed = 0;
        for (int choices = bits; choices != 0; choices &= choices - 1) {
            int digit = Integer.numberOfTrailingZeros(choices);
            if (possible(unused ^ (1 << digit), sum - digit, holes - 1)) allowed |= 1 << digit;
        }
        return allowed;
    }

    private static boolean possible(int available, int sum, int holes) {
        if (holes == 0) return sum == 0;
        if (sum <= 0 || Integer.bitCount(available) < holes) return false;
        for (int bits = available; bits != 0; bits &= bits - 1) {
            if (possible(bits & (bits - 1), sum - Integer.numberOfTrailingZeros(bits), holes - 1)) return true;
        }
        return false;
    }

    @Test public void variantsRespectDimensionsNotesAndBranchSaves() {
        for (int[] mode : MODES) {
            Game game = Game.create(3, mode[0], mode[1]);
            int[] slots = new int[game.size * game.size];
            for (int i = 0; i < slots.length; i++) slots[i] = game.value(i);
            game.autoNotes();
            int focus = -1;
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] != 0) continue;
                assertEquals(options(game, slots, i), game.notes(i));
                assertNotEquals(0, game.notes(i) & (1 << game.answer(i)));
                focus = i;
            }
            game.selected = focus;
            game.put(game.size + 1);
            game.note(game.size + 1);
            assertEquals(1, game.currentId());
            game.put(game.answer(focus));
            for (int i = 0; i < slots.length; i++) {
                if (game.peers(i, focus)) assertEquals(0, game.notes(i) & (1 << game.answer(focus)));
            }
            game.rename("A");
            game.undo();
            game.erase();
            game.rename("B");
            game = Game.deserialize(game.serialize());
            game.restore(2);
            assertEquals(game.answer(focus), game.value(focus));
            assertEquals("A", game.steps().get(2).label);
            assertEquals("B", game.steps().get(3).label);
            assertEquals(1, game.steps().get(3).parent);
            Game fresh = game.newAttempt();
            assertEquals(mode[0], fresh.size);
            assertEquals(mode[1], fresh.variant);
            for (int i = 0; i < slots.length; i++) {
                assertEquals(slots[i], fresh.value(i));
                assertEquals(game.cage(i), fresh.cage(i));
                assertEquals(game.region(i), fresh.region(i));
            }
            for (int i = 0; i < slots.length && !game.complete(); i++) game.hint();
            assertTrue(game.complete());
            assertEquals(100, game.progress());
            for (int d = 1; d <= game.size; d++) assertEquals(0, game.remaining(d));
        }
    }

    @Test public void conflictOnlyModeDoesNotRevealTheAnswer() {
        for (int[] mode : MODES) {
            Game game = Game.create(4, mode[0], mode[1]);
            game.validate = false;
            for (int i = 0; i < game.size * game.size; i++) {
                if (game.given(i)) continue;
                game.selected = i;
                int allowed = game.candidates(i);
                for (int digit = 1; digit <= game.size; digit++) {
                    int before = game.errors;
                    game.put(digit);
                    boolean conflict = (allowed & (1 << digit)) == 0;
                    assertEquals(conflict, game.flagged(i));
                    assertEquals(before + (conflict ? 1 : 0), game.errors);
                    assertEquals(digit != game.answer(i), game.wrong(i));
                    game.undo();
                }
            }
        }
    }

    @Test public void legacySavesRestoreAsClassicIncludingNotes() throws IOException {
        for (int version : new int[]{1, 2}) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            String pair = Puzzles.template(0, 0);
            int focus = pair.indexOf('.');
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeByte(version);
                out.writeByte(0);
                out.writeUTF(pair);
                out.writeLong(987);
                out.writeLong(123);
                out.writeInt(1);
                out.writeInt(2);
                out.writeByte(focus);
                out.writeInt(1);
                out.writeInt(2);
                out.writeInt(-1);
                out.writeInt(1);
                out.writeByte(-1);
                out.writeUTF("");
                out.writeByte(0);
                out.writeInt(0);
                out.writeInt(-1);
                out.writeByte(focus);
                out.writeUTF("original");
                out.writeByte(1);
                out.writeByte(focus);
                out.writeInt((1 << 3) << 4);
            }
            Game game = Game.deserialize(Base64.getEncoder().encodeToString(bytes.toByteArray()));
            assertEquals(version == 1 ? 123000 : 123, game.elapsedMillis);
            assertEquals(987, game.startedAt);
            assertEquals(9, game.size);
            assertEquals(0, game.variant);
            assertEquals(-1, game.libraryIndex);
            assertEquals("original", game.steps().get(1).label);
            assertEquals(1 << 3, game.notes(focus));
            game.undo();
            assertEquals(0, game.notes(focus));
            assertTrue(Game.deserialize(game.serialize()).canRedo());
        }
    }

    @Test public void libraryAndImportAreStableAndInvalidCombinationsFail() {
        for (int level = 0; level < 5; level++) {
            for (int i = 0; i < Puzzles.count(level); i++) {
                Game g = Game.deserialize(Game.library(level, i).serialize());
                assertEquals(i, g.libraryIndex);
                for (int j = 0; j < 81; j++) {
                    char clue = Puzzles.template(level, i).charAt(j);
                    assertEquals(clue == '.' ? 0 : clue - '0', g.value(j));
                }
            }
        }
        String pair = VariantPuzzles.template(6, 0, 1, 0);
        Game imported = Game.deserialize(Game.imported(1, 6, pair).serialize());
        assertEquals(6, imported.size);
        assertEquals(-1, imported.libraryIndex);
        assertThrows(IllegalArgumentException.class, () -> Game.imported(1, 4, pair));
        assertThrows(IllegalArgumentException.class, () -> Game.create(1, 6, 2));
        assertThrows(IllegalArgumentException.class, () -> Game.create(1, 8, 0));
        assertThrows(IllegalArgumentException.class, () -> Game.create(5, 9, 0));
        assertThrows(IllegalArgumentException.class, () -> Game.library(0, Puzzles.count(0)));
    }
}
