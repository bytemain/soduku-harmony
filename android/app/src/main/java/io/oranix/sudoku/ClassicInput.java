package io.oranix.sudoku;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Classic import and HarmonyOS seed replay. Run on a worker, never in a touch handler. */
final class ClassicInput {
    private static final int[] HOLES = {40, 48, 52, 56, 62};
    private final int n;
    private final int[][] groups;
    private int state, budget = 250000;
    private String solution;

    private ClassicInput(int size) {
        this.n = size;
        groups = new int[3 * n][n];
        int h = n == 9 ? 3 : 2;
        int w = n / h;
        for (int i = 0; i < n * n; i++) {
            int r = i / n, c = i % n;
            groups[r][c] = groups[n + c][r] = groups[2 * n + r / h * h + c / w][r % h * w + c % w] = i;
        }
    }

    static String clues(Game g) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < g.size * g.size; i++) text.append(g.given(i) ? g.value(i) : 0);
        return text.toString();
    }

    static Game parse(String text, int difficulty) {
        if (text.length() > 4096) throw new IllegalArgumentException();
        text = text.trim();
        if (text.matches("[1-5]:(none|rot90|rot180|mirror):-?[0-9]{1,10}")) {
            String[] parts = text.split(":");
            return new ClassicInput(9).generate(parts[0].charAt(0) - '1', parts[1], Integer.parseInt(parts[2]));
        }
        String grid = text.replaceAll("(?m)^\\s*#[^\\r\\n]*", "")
                .replaceAll("[\\s|+\\-]", "").replace('0', '.');
        int count = grid.length();
        int size = count == 16 ? 4 : count == 36 ? 6 : count == 81 ? 9 : 0;
        if (size == 0 || !grid.contains(".") || !grid.matches("[.1-" + size + "]+")) {
            throw new IllegalArgumentException();
        }
        ClassicInput input = new ClassicInput(size);
        if (input.solutions(grid.toCharArray()) != 1) throw new IllegalArgumentException();
        return Game.imported(difficulty, size, grid + input.solution);
    }

    // Propagate singles to a fixed point, then search the smallest domain in reading order.
    private boolean reduce(int[] masks) {
        boolean changed;
        do {
            changed = false;
            for (int[] group : groups) {
                int taken = 0;
                for (int i : group) {
                    int m = masks[i];
                    if (m == 0) return false;
                    if ((m & (m - 1)) == 0) {
                        if ((taken & m) != 0) return false;
                        taken |= m;
                    }
                }
                for (int i : group) {
                    if (Integer.bitCount(masks[i]) > 1 && (masks[i] & taken) != 0) {
                        masks[i] &= ~taken;
                        if (masks[i] == 0) return false;
                        changed = true;
                    }
                }
                for (int bit = 1; bit < 1 << n; bit <<= 1) {
                    int place = -1;
                    for (int i : group) if ((masks[i] & bit) != 0) {
                        if (place != -1) { place = -2; break; }
                        place = i;
                    }
                    if (place == -1) return false;
                    if (place >= 0 && masks[place] != bit) {
                        masks[place] = bit;
                        changed = true;
                    }
                }
            }
        } while (changed);
        return true;
    }

    private int search(int[] masks, boolean random) {
        if (--budget < 0 || Thread.currentThread().isInterrupted()) throw new IllegalArgumentException();
        if (!reduce(masks)) return 0;
        int target = -1, best = n + 1;
        for (int i = 0; i < masks.length; i++) {
            int count = Integer.bitCount(masks[i]);
            if (count > 1 && count < best) {
                target = i;
                best = count;
            }
        }
        if (target < 0) {
            StringBuilder result = new StringBuilder();
            for (int mask : masks) result.append(Integer.numberOfTrailingZeros(mask) + 1);
            solution = result.toString();
            return 1;
        }
        int[] options = new int[best];
        int available = masks[target];
        for (int k = 0; k < best; k++) {
            options[k] = Integer.lowestOneBit(available);
            available ^= options[k];
        }
        if (random) shuffle(options);
        int total = 0;
        for (int choice : options) {
            int[] next = masks.clone();
            next[target] = choice;
            total += search(next, random);
            if (total >= (random ? 1 : 2)) break;
        }
        return total;
    }

    private int solutions(char[] grid) {
        int[] masks = new int[grid.length];
        for (int i = 0; i < grid.length; i++) {
            masks[i] = grid[i] == '.' ? (1 << n) - 1 : 1 << (grid[i] - '1');
        }
        return search(masks, false);
    }

    // Keep the same integer operations and shuffle order as Common.ets.
    private void shuffle(int[] a) {
        for (int i = a.length - 1; i > 0; i--) {
            state += 0x6D2B79F5;
            int t = (state ^ (state >>> 15)) * (1 | state);
            t ^= t + (t ^ (t >>> 7)) * (61 | t);
            long u = Integer.toUnsignedLong(t ^ (t >>> 14));
            int j = (int) ((u * (i + 1)) >>> 32);
            int tmp = a[i];
            a[i] = a[j];
            a[j] = tmp;
        }
    }

    private Game generate(int level, String symmetry, int seed) {
        state = seed;
        int[] masks = new int[81], order = new int[81];
        Arrays.fill(masks, 511);
        if (search(masks, true) != 1) throw new IllegalArgumentException();
        String answer = solution;
        char[] clues = answer.toCharArray();
        for (int i = 0; i < 81; i++) order[i] = i;
        shuffle(order);
        List<int[]> orbits = new ArrayList<>();
        boolean[] seen = new boolean[81];
        for (int i : order) {
            if (seen[i]) continue;
            int r = i / 9, c = i % 9;
            int[] group;
            switch (symmetry) {
                case "rot180": group = new int[]{i, 80 - i}; break;
                case "rot90": group = new int[]{i, 80 - i, c * 9 + 8 - r, (8 - c) * 9 + r}; break;
                case "mirror": group = new int[]{i, 80 - i, r * 9 + 8 - c, (8 - r) * 9 + c}; break;
                default: group = new int[]{i};
            }
            int used = 0;
            for (int cell : group) if (!seen[cell]) {
                seen[cell] = true;
                group[used++] = cell;
            }
            orbits.add(Arrays.copyOf(group, used));
        }
        int[] groupOrder = new int[orbits.size()];
        for (int i = 0; i < groupOrder.length; i++) groupOrder[i] = i;
        if (!symmetry.equals("none")) shuffle(groupOrder);
        int remaining = HOLES[level];
        for (int k : groupOrder) {
            if (remaining <= 0) break;
            int[] cells = orbits.get(k);
            for (int i : cells) clues[i] = '.';
            if (solutions(clues) == 1) remaining -= cells.length;
            else for (int i : cells) clues[i] = answer.charAt(i);
        }
        return Game.imported(level, 9, new String(clues) + answer);
    }
}
