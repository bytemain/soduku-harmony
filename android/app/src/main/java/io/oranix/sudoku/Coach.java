package io.oranix.sudoku;

/** Read-only hint selection. Showing a clue does not commit a move. */
final class Coach {
    final int index;
    final String message;

    private Coach(int index, String message) {
        this.index = index;
        this.message = message;
    }

    static Coach suggest(Game g, boolean english) {
        int n = g.size;
        int[] choices = new int[n * n];
        int best = -1, fewest = n + 1;
        for (int i = 0; i < choices.length; i++) {
            if (g.wrong(i)) return new Coach(i, english
                    ? "Check this entry first. It does not match the solution. You can erase it and try again."
                    : "先检查这一格。这里的数字与答案不符，可以擦掉再试。");
            if (g.value(i) != 0) continue;
            int count = Integer.bitCount(choices[i] = g.candidates(i));
            if (count < fewest || (count == fewest && g.selected == i)) {
                best = i;
                fewest = count;
            }
        }
        if (best == -1) return null;
        if (fewest == 1) return new Coach(best, english
                ? "Only " + g.answer(best) + " fits this cell after checking the row, column, region and any extra rules."
                : "先排除同行、同列、同宫已经出现的数字，再检查本题的附加规则。这一格只剩 " + g.answer(best) + "。");
        for (int i = 0; i < choices.length; i++) {
            if (choices[i] == 0) continue;
            int row = choices[i], column = row, region = row;
            for (int j = 0; j < choices.length; j++) if (i != j) {
                if (i / n == j / n) row &= ~choices[j];
                if (i % n == j % n) column &= ~choices[j];
                if (g.region(i) == g.region(j)) region &= ~choices[j];
            }
            if ((row | column | region) != 0) {
                String unit = row != 0 ? (english ? "row" : "行") : column != 0
                        ? (english ? "column" : "列") : (english ? "region" : "宫");
                return new Coach(i, english ? "In this " + unit + ", only this cell can contain " + g.answer(i) + "."
                        : "观察这一" + unit + "。其他空格都放不下 " + g.answer(i) + "，只有这一格可以。");
            }
        }
        Coach advanced = elimination(g, choices, english);
        if (advanced != null) return advanced;
        StringBuilder possible = new StringBuilder();
        for (int d = 1; d <= n; d++) if ((choices[best] & (1 << d)) != 0) {
            if (possible.length() > 0) possible.append(english ? ", " : "、");
            possible.append(d);
        }
        return new Coach(best, english
                ? "This cell has few candidates (" + possible + "). Try a branch, then use the bookmark to return."
                : "这一格的候选数较少，剩下 " + possible + "。可以先试一种走法，再从书签切回这一步。");
    }

    private static String cell(int i, int n, boolean english) {
        return english ? "R" + (i / n + 1) + "C" + (i % n + 1)
                : "第" + (i / n + 1) + "行第" + (i % n + 1) + "列";
    }

    private static String unit(int group, int n, boolean english) {
        String[] names = english ? new String[]{"row ", "column ", "region "}
                : new String[]{"行", "列", "宫"};
        int number = group % n + 1;
        return english ? names[group / n] + number : "第" + number + names[group / n];
    }

    // Only full units must contain every digit. Variant constraints still restrict
    // each candidate mask, but a Killer cage is never a full unit.
    private static Coach elimination(Game game, int[] masks, boolean english) {
        int n = game.size;
        int[][] groups = new int[3 * n][n];
        int[] filled = new int[n];
        for (int i = 0; i < masks.length; i++) {
            groups[i / n][i % n] = groups[n + i % n][i / n] = i;
            int region = game.region(i);
            groups[2 * n + region][filled[region]++] = i;
        }
        for (int[] group : groups) {
            for (int a : group) {
                int pair = masks[a];
                if (Integer.bitCount(pair) != 2) continue;
                for (int b : group) {
                    if (b <= a || masks[b] != pair) continue;
                    for (int i : group) {
                        int left = masks[i] & ~pair;
                        if (left == masks[i] || Integer.bitCount(left) != 1) continue;
                        int x = Integer.numberOfTrailingZeros(pair);
                        int y = Integer.numberOfTrailingZeros(pair & (pair - 1));
                        int d = Integer.numberOfTrailingZeros(left);
                        String first = cell(a, n, english), second = cell(b, n, english);
                        return new Coach(i, english
                                ? "Naked pair. " + first + " and " + second + " must use " + x + " and " + y
                                    + ". Removing both leaves only " + d + " here."
                                : "裸对。"+ first + "和" + second + "只能填 " + x + " 和 " + y
                                    + "。排除这两个数后，当前格只剩 " + d + "。");
                    }
                }
            }
        }
        for (int from = 0; from < groups.length; from++) {
            for (int d = 1; d <= n; d++) {
                int bit = 1 << d, common = -1, count = 0;
                for (int i : groups[from]) {
                    if ((masks[i] & bit) == 0) continue;
                    int row = i / n, col = n + i % n, region = 2 * n + game.region(i);
                    common &= (1 << row) | (1 << col) | (1 << region);
                    count++;
                }
                if (count < 2) continue;
                for (int to = 0; to < groups.length; to++) {
                    if ((common & (1 << to)) == 0 || (from >= 2 * n) == (to >= 2 * n)) continue;
                    for (int i : groups[to]) {
                        if (from == i / n || from == n + i % n || from == 2 * n + game.region(i)) continue;
                        if ((masks[i] & bit) == 0 || Integer.bitCount(masks[i]) != 2) continue;
                        int left = Integer.numberOfTrailingZeros(masks[i] & ~bit);
                        String source = unit(from, n, english), target = unit(to, n, english);
                        return new Coach(i, english
                                ? "Locked candidates. In " + source + ", " + d + " must be in " + target
                                    + ". Removing " + d + " here leaves " + left + "."
                                : "区块排除。" + source + "的 " + d + " 必须落在" + target
                                    + "。当前格排除 " + d + " 后，只剩 " + left + "。");
                    }
                }
            }
        }
        return null;
    }

    void apply(Game g) {
        g.selected = index;
        g.hints++;
        g.put(g.answer(index));
    }
}
