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

/** A self-contained, offline Sudoku session. All cell indices are row-major. */
public final class Game {
    private final int cellCount, digits;
    private final int[] regions, cages, sums, starts;
    private static final int NOTE_SHIFT = 4;
    private static final int CROSS_SHIFT = 14;
    private static final int NOTE_MASK = 0x3fe; // Each packed field reserves bits for 1..9.
    private static final int SAVE_VERSION = 4;
    private boolean practice;
    private static final int MAX_LABEL = 80;

    public final int difficulty, size, variant, libraryIndex;
    public boolean validate = true;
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
        public int notes(int cell) { return (board[cell] >>> NOTE_SHIFT) & NOTE_MASK; }
        public int crossed(int cell) { return (board[cell] >>> CROSS_SHIFT) & NOTE_MASK; }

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
        return create(difficulty, 9, 0);
    }

    public static Game create(int difficulty, int size, int variant) {
        checkRules(difficulty, size, variant);
        String puzzle = size == 9 && variant == 0 ? Puzzles.random(difficulty)
                : VariantPuzzles.random(size, variant, difficulty);
        return new Game(difficulty, size, variant, -1, puzzle);
    }

    public static Game library(int difficulty, int index) {
        checkRules(difficulty, 9, 0);
        check(index >= 0 && index < Puzzles.count(difficulty));
        return new Game(difficulty, 9, 0, index, Puzzles.template(difficulty, index));
    }

    public static Game imported(int difficulty, int size, String pair) {
        return new Game(difficulty, size, 0, -1, pair);
    }

    private static void checkRules(int difficulty, int size, int variant) {
        check(difficulty >= 0 && difficulty < 5);
        check(size == 4 || size == 6 || size == 9);
        check(variant >= 0 && variant <= 3 && (variant == 0 || size == 9));
    }

    Game(int difficulty, int size, int variant, int libraryIndex, String puzzle) {
        checkRules(difficulty, size, variant);
        this.cellCount = size * size;
        this.digits = (2 << size) - 2;
        this.difficulty = difficulty;
        this.size = size;
        this.variant = variant;
        this.libraryIndex = libraryIndex;
        this.puzzle = puzzle;
        check(puzzle != null && puzzle.length() == cellCount * (variant == 3 ? 3 : 2));
        check(libraryIndex == -1 || (size == 9 && variant == 0 && libraryIndex >= 0
                && libraryIndex < Puzzles.count(difficulty)
                && Puzzles.template(difficulty, libraryIndex).equals(puzzle)));
        regions = new int[cellCount];
        cages = new int[cellCount];
        sums = new int[cellCount];
        starts = new int[cellCount];
        Arrays.fill(cages, -1);
        int rows = size == 9 ? 3 : 2, cols = size / rows;
        for (int i = 0; i < cellCount; i++) {
            regions[i] = variant == 2 ? VariantPuzzles.JIGSAW.charAt(i) - '0'
                    : i / size / rows * rows + i % size / cols;
        }
        if (variant == 3) loadCages();
        check(validPuzzle());
        int[] initial = new int[cellCount];
        for (int i = 0; i < cellCount; i++) {
            if (given(i)) initial[i] = answer(i);
        }
        history.add(new Step(0, -1, -1, initial, ""));
    }

    int answer(int i) { return puzzle.charAt(cellCount + i) - '0'; }
    private Step current() { return history.get(cursor); }
    private int[] board() { return current().board; }
    public int currentId() { return cursor; }
    public boolean isPractice() { return practice; }
    public List<Step> steps() { return Collections.unmodifiableList(history); }
    public boolean given(int i) { return puzzle.charAt(i) != '.'; }
    public int value(int i) { return current().value(i); }
    public int notes(int i) { return current().notes(i); }
    public int crossed(int i) { return current().crossed(i); }
    public boolean wrong(int i) { return value(i) != 0 && value(i) != answer(i); }
    public boolean flagged(int cell) { return flagged(cell, board()); }

    private boolean flagged(int cell, int[] board) {
        int digit = board[cell] & 15;
        if (digit == 0) return false;
        if (validate) return digit != answer(cell);
        for (int i = 0; i < cellCount; i++) {
            if (i != cell && peers(i, cell) && (board[i] & 15) == digit) return true;
        }
        if (variant != 3) return false;
        // Existing digits in a cage can make the remaining total unreachable even
        // without any duplicate. Treat the value under review as an empty cell.
        return (candidates(cell, board) & (1 << digit)) == 0;
    }
    public boolean canUndo() { return cursor != 0; }
    public boolean canRedo() { return current().redo >= 0; }

    public boolean complete() {
        for (int i = 0; i < cellCount; i++) if (value(i) != answer(i)) return false;
        return true;
    }

    public int progress() {
        int solved = 0, blanks = 0;
        for (int i = 0; i < cellCount; i++) {
            if (given(i)) continue;
            blanks++;
            if (value(i) == answer(i)) solved++;
        }
        return solved * 100 / blanks;
    }

    public int remaining(int digit) {
        if (digit < 1 || digit > size) return 0;
        int left = size;
        for (int i = 0; i < cellCount; i++) if (value(i) == digit) left--;
        return Math.max(0, left);
    }

    private boolean editable() {
        return selected >= 0 && selected < cellCount && !given(selected) && !complete();
    }

    public int region(int cell) { return regions[cell]; }
    public int cage(int cell) { return cages[cell]; }
    public int cageSum(int cell) { return variant == 3 ? sums[cages[cell]] : 0; }
    public boolean cageStart(int cell) { return variant == 3 && starts[cages[cell]] == cell; }

    // Cage IDs follow reading order even after rotating or reflecting a puzzle.
    private void loadCages() {
        String labels = puzzle.substring(2 * cellCount);
        int[] lengths = new int[cellCount];
        int count = 0;
        for (int i = 0; i < cellCount; i++) {
            char label = labels.charAt(i);
            check((label >= 'a' && label <= 'z') || (label >= 'A' && label <= 'Z'));
            int first = labels.indexOf(label);
            if (first == i) starts[count++] = i;
            int id = cages[i] = first == i ? count - 1 : cages[first];
            lengths[id]++;
            sums[id] += answer(i);
        }
        for (int id = 0; id < count; id++) {
            check(lengths[id] >= 2 && lengths[id] <= 5);
            check(connected(starts[id], new boolean[cellCount]) == lengths[id]);
        }
    }

    private int connected(int cell, boolean[] seen) {
        if (seen[cell]) return 0;
        seen[cell] = true;
        int count = 1;
        for (int step : new int[]{-size, size, -1, 1}) {
            int next = cell + step;
            if (next >= 0 && next < cellCount && cages[next] == cages[cell]
                    && (Math.abs(step) == size || next / size == cell / size)) {
                count += connected(next, seen);
            }
        }
        return count;
    }

    public boolean peers(int a, int b) {
        int ar = a / size, ac = a % size, br = b / size, bc = b % size;
        if (ar == br || ac == bc || regions[a] == regions[b]) return true;
        if (variant == 3 && cages[a] == cages[b]) return true;
        return variant == 1 && ((ar == ac && br == bc)
                || (ar + ac == size - 1 && br + bc == size - 1));
    }

    public int candidates(int index) {
        return candidates(index, board());
    }

    private int candidates(int index, int[] board) {
        int mask = digits, sum = cageSum(index), unused = digits, blanks = 0;
        for (int i = 0; i < cellCount; i++) {
            int digit = i == index ? 0 : board[i] & 15;
            if (peers(i, index)) mask &= ~(1 << digit);
            if (variant == 3 && cages[index] == cages[i]) {
                if (digit == 0) blanks++;
                else {
                    int bit = 1 << digit;
                    if ((unused & bit) == 0) return 0;
                    unused &= ~bit;
                    sum -= digit;
                }
            }
        }
        if (variant != 3) return mask;
        // At most 511 subsets of nine digits. Keep only distinct-digit combinations
        // matching both the remaining sum and number of empty cells.
        int possible = 0;
        for (int set = unused; set != 0; set = (set - 1) & unused) {
            if (Integer.bitCount(set) != blanks) continue;
            int total = 0;
            for (int bits = set; bits != 0; bits &= bits - 1) total += Integer.numberOfTrailingZeros(bits);
            if (total == sum) possible |= set;
        }
        return mask & possible;
    }

    // Charge wrong entries once per new move. Undo, redo and checkpoint navigation
    // change the board, never the elapsed time or the session's error/hint totals.
    public void put(int digit) {
        if (!editable() || digit < 1 || digit > size) return;
        if (value(selected) == digit) {
            erase();
            return;
        }
        int[] next = board().clone();
        next[selected] = digit;
        if (flagged(selected, next)) errors++;
        int bit = 1 << digit;
        int clear = ~((bit << NOTE_SHIFT) | (bit << CROSS_SHIFT));
        for (int i = 0; i < cellCount; i++) {
            if (peers(i, selected)) next[i] &= clear;
            if (variant == 3 && cages[i] == cages[selected] && next[i] > 15) {
                int allowed = candidates(i, next);
                next[i] &= (allowed << NOTE_SHIFT) | (allowed << CROSS_SHIFT);
            }
        }
        record(next);
    }

    public void note(int digit) { mark(digit, NOTE_SHIFT); }
    public void cross(int digit) { mark(digit, CROSS_SHIFT); }
    public void clearNote(int digit) { mark(digit, 0); }

    private void mark(int digit, int shift) {
        if (!editable() || digit < 1 || digit > size) return;
        int[] next = board().clone();
        next[selected] = marked(next[selected], digit, shift);
        record(next);
    }

    private static int marked(int old, int digit, int shift) {
        if ((old & 15) != 0 && shift != NOTE_SHIFT) return old;
        int bit = 1 << digit;
        int next = old & ~(15 | (bit << NOTE_SHIFT) | (bit << CROSS_SHIFT));
        if (shift != 0 && (old & (bit << shift)) == 0) next |= bit << shift;
        return next;
    }

    /** One gesture, one checkpoint. 0 clears a note, 1 pencils it in and 2 strikes it out. */
    void markMany(boolean[] cells, int digit, int action) {
        if (cells.length != cellCount || digit < 1 || digit > size || action < 0 || action > 2 || complete()) return;
        int shift = action == 1 ? NOTE_SHIFT : action == 2 ? CROSS_SHIFT : 0;
        int[] next = board().clone();
        for (int i = 0; i < cellCount; i++) {
            if (cells[i] && !given(i)) next[i] = marked(next[i], digit, shift);
        }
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
        for (int i = 0; i < cellCount; i++) {
            if (value(i) == 0) next[i] = candidates(i) << NOTE_SHIFT;
        }
        record(next);
    }

    public void hint() {
        if (complete()) return;
        int target = -1;
        for (int i = 0; i < cellCount; i++) {
            if (wrong(i)) {
                target = i;
                break;
            }
        }
        if (target == -1 && editable() && value(selected) == 0) target = selected;
        if (target == -1) {
            int fewest = 10;
            for (int i = 0; i < cellCount; i++) {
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
        Game next = new Game(difficulty, size, variant, libraryIndex, puzzle);
        next.practice = practice;
        if (next.startedAt == startedAt) next.startedAt++;
        return next;
    }

    /** Copy just the selected path. Never transfer a later solution through redo. */
    public Game forkPractice(int id) {
        check(id >= 0 && id < history.size());
        Game next = newAttempt();
        next.practice = true;
        next.validate = validate;
        ArrayList<Step> path = new ArrayList<>();
        for (int i = id; i >= 0; i = history.get(i).parent) path.add(history.get(i));
        Collections.reverse(path);
        next.history.clear();
        for (int i = 0; i < path.size(); i++) {
            Step original = path.get(i);
            Step copy = new Step(i, i - 1, original.focus, original.board, original.label);
            if (i + 1 < path.size()) copy.redo = i + 1;
            next.history.add(copy);
        }
        next.restore(path.size() - 1);
        return next;
    }

    // In memory each step owns one immutable board. The save stores only changes
    // against its parent, including peer notes cleared as part of the same move.
    public String serialize() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(SAVE_VERSION);
            out.writeByte(difficulty);
            out.writeByte(size);
            out.writeByte(variant);
            out.writeInt(libraryIndex);
            out.writeBoolean(practice);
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
                for (int i = 0; i < cellCount; i++) if (before[i] != step.board[i]) changes++;
                out.writeByte(changes);
                for (int i = 0; i < cellCount; i++) {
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
            check(version >= 1 && version <= SAVE_VERSION);
            int difficulty = in.readUnsignedByte();
            int side = version >= 3 ? in.readUnsignedByte() : 9;
            int variant = version >= 3 ? in.readUnsignedByte() : 0;
            int library = version >= 3 ? in.readInt() : -1;
            boolean practice = version >= 4 && in.readBoolean();
            Game game = new Game(difficulty, side, variant, library, in.readUTF());
            game.practice = practice;
            int cellCount = game.cellCount;
            game.startedAt = in.readLong();
            game.elapsedMillis = in.readLong();
            if (version == 1) game.elapsedMillis *= 1000;
            game.errors = in.readInt();
            game.hints = in.readInt();
            game.selected = in.readByte();
            game.cursor = in.readInt();
            int size = in.readInt();
            check(game.startedAt >= 0 && game.elapsedMillis >= 0 && game.errors >= 0 && game.hints >= 0);
            check(game.selected >= -1 && game.selected < cellCount && game.cursor >= 0 && game.cursor < size);
            for (int id = 0; id < size; id++) {
                int parent = in.readInt(), redo = in.readInt(), focus = in.readByte();
                String label = in.readUTF();
                check(id == 0 ? parent == -1 : parent >= 0 && parent < id);
                check(redo == -1 || (redo > id && redo < size));
                check(focus >= -1 && focus < cellCount && label.length() <= MAX_LABEL * 2);
                int[] board = game.history.get(id == 0 ? 0 : parent).board.clone();
                int changes = in.readUnsignedByte();
                check(id == 0 ? changes == 0 : changes > 0 && changes <= cellCount);
                int previousIndex = -1;
                for (int j = 0; j < changes; j++) {
                    int index = in.readUnsignedByte();
                    int cell = in.readInt();
                    check(index > previousIndex && index < cellCount && !game.given(index));
                    check(game.validCell(cell));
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

    private boolean validCell(int cell) {
        if (cell >= 0 && cell <= size) return true;
        int notes = (cell >>> NOTE_SHIFT) & digits;
        int crossed = (cell >>> CROSS_SHIFT) & digits;
        return (notes & crossed) == 0 && cell == ((notes << NOTE_SHIFT) | (crossed << CROSS_SHIFT));
    }

    private boolean validPuzzle() {
        boolean blank = false;
        for (int i = 0; i < cellCount; i++) {
            int d = answer(i);
            if (d < 1 || d > size) return false;
            if (!given(i)) blank = true;
            else if (puzzle.charAt(i) != '0' + d) return false;
            for (int j = 0; j < i; j++) {
                if (answer(j) == d && peers(i, j)) return false;
            }
        }
        return blank;
    }

    private static void check(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid Sudoku save");
    }
}
