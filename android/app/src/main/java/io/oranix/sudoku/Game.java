package io.oranix.sudoku;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

/** A self-contained, offline classic Sudoku session. All cell indices are row-major. */
public final class Game {
    private static final int CELLS = 81;
    private static final int DIGITS = 0x3fe; // Bit 1 through bit 9.
    private static final int NOTE_SHIFT = 4;
    private static final int CROSS_SHIFT = 14;
    private static final int SAVE_VERSION = 2;
    private static final int MAX_LABEL = 80;

    public final int difficulty;
    public int selected = -1;
    public int errors, hints;
    public long elapsedMillis;
    public long startedAt = System.currentTimeMillis();

    /** Branches share a parent. IDs are stable, in creation order, including after reload. */
    public static final class Step {
        public final int id, parent;
        public final String label;
        private final int focus;
        private final int[] board;
        private int redo = -1;

        public int value(int cell) { return board[cell] & 15; }
        public int notes(int cell) { return (board[cell] >>> NOTE_SHIFT) & DIGITS; }
        public int crossed(int cell) { return (board[cell] >>> CROSS_SHIFT) & DIGITS; }

        private Step(int id, int parent, int focus, int[] board, String label) {
            this.id = id;
            this.parent = parent;
            this.focus = focus;
            this.board = board;
            this.label = label;
        }
    }

    private final String puzzle;
    private final ArrayList<Step> history = new ArrayList<>();
    private int cursor;

    public static Game create(int difficulty) {
        if (difficulty < 0 || difficulty >= 4) throw new IllegalArgumentException("Unknown difficulty");
        return new Game(difficulty, Puzzles.random(difficulty));
    }

    private Game(int difficulty, String puzzle) {
        this.difficulty = difficulty;
        this.puzzle = puzzle;
        int[] initial = new int[CELLS];
        for (int i = 0; i < CELLS; i++) {
            if (given(i)) initial[i] = answer(i);
        }
        history.add(new Step(0, -1, -1, initial, ""));
    }

    private int answer(int i) { return puzzle.charAt(CELLS + i) - '0'; }
    private Step current() { return history.get(cursor); }
    private int[] board() { return current().board; }
    public int currentId() { return cursor; }
    public List<Step> steps() { return Collections.unmodifiableList(history); }
    public boolean given(int i) { return puzzle.charAt(i) != '.'; }
    public int value(int i) { return current().value(i); }
    public int notes(int i) { return current().notes(i); }
    public int crossed(int i) { return current().crossed(i); }
    public boolean wrong(int i) { return value(i) != 0 && value(i) != answer(i); }
    public boolean canUndo() { return cursor != 0; }
    public boolean canRedo() { return current().redo >= 0; }

    public boolean complete() {
        for (int i = 0; i < CELLS; i++) if (value(i) != answer(i)) return false;
        return true;
    }

    public int progress() {
        int solved = 0, blanks = 0;
        for (int i = 0; i < CELLS; i++) {
            if (given(i)) continue;
            blanks++;
            if (value(i) == answer(i)) solved++;
        }
        return solved * 100 / blanks;
    }

    public int remaining(int digit) {
        int left = 9;
        for (int i = 0; i < CELLS; i++) if (value(i) == digit) left--;
        return Math.max(0, left);
    }

    private boolean editable() {
        return selected >= 0 && selected < CELLS && !given(selected) && !complete();
    }

    private static boolean peers(int a, int b) {
        return a / 9 == b / 9 || a % 9 == b % 9 || (a / 27 == b / 27 && a % 9 / 3 == b % 9 / 3);
    }

    private int candidates(int index) {
        int mask = DIGITS;
        for (int i = 0; i < CELLS; i++) if (peers(i, index)) mask &= ~(1 << value(i));
        return mask;
    }

    // Charge wrong entries once per new move. Undo, redo and checkpoint navigation
    // change the board, never the elapsed time or the session's error/hint totals.
    public void put(int digit) {
        if (!editable() || digit < 1 || digit > 9) return;
        if (value(selected) == digit) {
            erase();
            return;
        }
        int[] next = board().clone();
        next[selected] = digit;
        if (digit != answer(selected)) errors++;
        int bit = 1 << digit;
        int clear = ~((bit << NOTE_SHIFT) | (bit << CROSS_SHIFT));
        for (int i = 0; i < CELLS; i++) if (peers(i, selected)) next[i] &= clear;
        record(next);
    }

    public void note(int digit) { mark(digit, NOTE_SHIFT); }
    public void cross(int digit) { mark(digit, CROSS_SHIFT); }
    public void clearNote(int digit) { mark(digit, 0); }

    private void mark(int digit, int shift) {
        if (!editable() || digit < 1 || digit > 9) return;
        if (value(selected) != 0 && shift != NOTE_SHIFT) return;
        int[] next = board().clone();
        int bit = 1 << digit;
        int old = next[selected];
        next[selected] = old & ~(15 | (bit << NOTE_SHIFT) | (bit << CROSS_SHIFT));
        if (shift != 0 && (old & (bit << shift)) == 0) next[selected] |= bit << shift;
        record(next);
    }

    public void erase() {
        if (!editable() || board()[selected] == 0) return;
        int[] next = board().clone();
        next[selected] = 0;
        record(next);
    }

    public void autoNotes() {
        if (complete()) return;
        int[] next = board().clone();
        for (int i = 0; i < CELLS; i++) {
            if (value(i) == 0) next[i] = candidates(i) << NOTE_SHIFT;
        }
        record(next);
    }

    public void hint() {
        if (complete()) return;
        int target = -1;
        for (int i = 0; i < CELLS; i++) {
            if (wrong(i)) {
                target = i;
                break;
            }
        }
        if (target == -1 && editable() && value(selected) == 0) target = selected;
        if (target == -1) {
            int fewest = 10;
            for (int i = 0; i < CELLS; i++) {
                if (value(i) != 0) continue;
                int count = Integer.bitCount(candidates(i));
                if (count < fewest) {
                    target = i;
                    fewest = count;
                }
            }
        }
        selected = target;
        hints++;
        put(answer(target));
    }

    private void record(int[] next) {
        if (Arrays.equals(next, board())) return;
        int id = history.size();
        current().redo = id;
        history.add(new Step(id, cursor, selected, next, ""));
        cursor = id;
    }

    public void undo() {
        if (!canUndo()) return;
        Step old = current();
        cursor = old.parent;
        current().redo = old.id;
        selected = old.focus;
    }

    public void redo() {
        if (canRedo()) {
            cursor = current().redo;
            selected = current().focus;
        }
    }

    public void restore(int id) {
        if (id < 0 || id >= history.size()) return;
        cursor = id;
        selected = current().focus;
        for (Step step = current(); step.parent >= 0; step = history.get(step.parent)) {
            history.get(step.parent).redo = step.id;
        }
    }

    public void rename(String name) {
        String title = name == null ? "" : name.trim();
        if (title.codePointCount(0, title.length()) > MAX_LABEL) {
            title = title.substring(0, title.offsetByCodePoints(0, MAX_LABEL));
        }
        Step old = current();
        Step renamed = new Step(cursor, old.parent, old.focus, old.board, title);
        renamed.redo = old.redo;
        history.set(cursor, renamed);
    }

    /** A fresh attempt cannot reuse moves from the previous attempt with a reset clock. */
    public Game newAttempt() {
        Game next = new Game(difficulty, puzzle);
        if (next.startedAt == startedAt) next.startedAt++;
        return next;
    }

    // In memory each step owns one immutable board. The save stores only changes
    // against its parent, including peer notes cleared as part of the same move.
    public String serialize() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(SAVE_VERSION);
            out.writeByte(difficulty);
            out.writeUTF(puzzle);
            out.writeLong(startedAt);
            out.writeLong(elapsedMillis);
            out.writeInt(errors);
            out.writeInt(hints);
            out.writeByte(selected);
            out.writeInt(cursor);
            out.writeInt(history.size());
            for (Step step : history) {
                out.writeInt(step.parent);
                out.writeInt(step.redo);
                out.writeByte(step.focus);
                out.writeUTF(step.label);
                int[] before = step.id == 0 ? step.board : history.get(step.parent).board;
                int changes = 0;
                for (int i = 0; i < CELLS; i++) if (before[i] != step.board[i]) changes++;
                out.writeByte(changes);
                for (int i = 0; i < CELLS; i++) {
                    if (before[i] == step.board[i]) continue;
                    out.writeByte(i);
                    out.writeInt(step.board[i]);
                }
            }
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    public static Game deserialize(String saved) {
        check(saved != null);
        byte[] bytes = Base64.getDecoder().decode(saved);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            int version = in.readUnsignedByte();
            check(version == 1 || version == SAVE_VERSION);
            int difficulty = in.readUnsignedByte();
            String puzzle = in.readUTF();
            check(difficulty < 4 && validPuzzle(puzzle));
            Game game = new Game(difficulty, puzzle);
            game.startedAt = in.readLong();
            game.elapsedMillis = in.readLong();
            if (version == 1) game.elapsedMillis *= 1000;
            game.errors = in.readInt();
            game.hints = in.readInt();
            game.selected = in.readByte();
            game.cursor = in.readInt();
            int size = in.readInt();
            check(game.startedAt >= 0 && game.elapsedMillis >= 0 && game.errors >= 0 && game.hints >= 0);
            check(game.selected >= -1 && game.selected < CELLS && game.cursor >= 0 && game.cursor < size);
            for (int id = 0; id < size; id++) {
                int parent = in.readInt(), redo = in.readInt(), focus = in.readByte();
                String label = in.readUTF();
                check(id == 0 ? parent == -1 : parent >= 0 && parent < id);
                check(redo == -1 || (redo > id && redo < size));
                check(focus >= -1 && focus < CELLS && label.length() <= MAX_LABEL * 2);
                int[] board = game.history.get(id == 0 ? 0 : parent).board.clone();
                int changes = in.readUnsignedByte();
                check(id == 0 ? changes == 0 : changes > 0 && changes <= CELLS);
                int previousIndex = -1;
                for (int j = 0; j < changes; j++) {
                    int index = in.readUnsignedByte();
                    int cell = in.readInt();
                    check(index > previousIndex && index < CELLS && !game.given(index));
                    check(validCell(cell));
                    board[index] = cell;
                    previousIndex = index;
                }
                Step step = new Step(id, parent, focus, board, label);
                step.redo = redo;
                if (id == 0) game.history.set(0, step);
                else game.history.add(step);
            }
            check(in.available() == 0);
            for (Step step : game.history) {
                check(step.redo == -1 || game.history.get(step.redo).parent == step.id);
            }
            return game;
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid Sudoku save", e);
        }
    }

    private static boolean validCell(int cell) {
        if (cell >= 0 && cell <= 9) return true;
        int notes = (cell >>> NOTE_SHIFT) & DIGITS;
        int crossed = (cell >>> CROSS_SHIFT) & DIGITS;
        return (notes & crossed) == 0 && cell == ((notes << NOTE_SHIFT) | (crossed << CROSS_SHIFT));
    }

    private static boolean validPuzzle(String pair) {
        if (pair.length() != 2 * CELLS || pair.indexOf('.') < 0) return false;
        int[] rows = new int[9], cols = new int[9], boxes = new int[9];
        for (int i = 0; i < CELLS; i++) {
            int row = i / 9, col = i % 9, box = row / 3 * 3 + col / 3;
            char d = pair.charAt(CELLS + i);
            if (d < '1' || d > '9' || (pair.charAt(i) != '.' && pair.charAt(i) != d)) return false;
            int mask = 1 << (d - '0');
            if (((rows[row] | cols[col] | boxes[box]) & mask) != 0) return false;
            rows[row] |= mask;
            cols[col] |= mask;
            boxes[box] |= mask;
        }
        return true;
    }

    private static void check(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid Sudoku save");
    }
}
