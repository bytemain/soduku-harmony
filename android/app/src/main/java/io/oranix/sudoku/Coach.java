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
        StringBuilder possible = new StringBuilder();
        for (int d = 1; d <= n; d++) if ((choices[best] & (1 << d)) != 0) {
            if (possible.length() > 0) possible.append(english ? ", " : "、");
            possible.append(d);
        }
        return new Coach(best, english
                ? "This cell has few candidates (" + possible + "). Try a branch, then use the bookmark to return."
                : "这一格的候选数较少，剩下 " + possible + "。可以先试一种走法，再从书签切回这一步。");
    }

    void apply(Game g) {
        g.selected = index;
        g.hints++;
        g.put(g.answer(index));
    }
}
