package io.oranix.sudoku;

/** Geometry in physical pixels, after the activity has removed system bars and the game header. */
final class PlayLayout {
    final boolean split;
    final int height, boardX, boardY, boardSize, gutter, toolsX, toolsY, toolsWidth, toolsHeight;
    final int toolColumns, padX, padY, keySize, keyGap;
    private final float density;

    PlayLayout(int width, int viewportHeight, float density, boolean leftHand, boolean coordinates) {
        this.density = density;
        int margin = Math.min(dp(8), width / 8);
        int available = width - 2 * margin;
        int edge = dp(2);
        int gap = dp(8);
        keyGap = dp(4);
        gutter = coordinates ? dp(18) : 0;
        split = (width >= dp(528) && width >= viewportHeight) || width >= dp(856);
        if (split) {
            // On a short display stack the tools above the digits, so a swipe never covers the grid.
            toolColumns = 6;
            toolsWidth = Math.max(dp(264), Math.min(dp(408), Math.round(available * 0.40f)));
            toolsHeight = dp(48);
            int columnWidth = available - toolsWidth - dp(16);
            int frame = Math.min(Math.min(dp(560), columnWidth),
                    Math.max(dp(224), viewportHeight - 2 * edge));
            boardSize = frame - gutter;
            keySize = Math.max(dp(48), Math.min(dp(92),
                    (Math.min(toolsWidth, viewportHeight - toolsHeight - gap - 2 * edge) - 2 * keyGap) / 3));
            int controlsHeight = toolsHeight + gap + padSize();
            height = Math.max(viewportHeight, Math.max(frame, controlsHeight) + 2 * edge);
            boardX = (leftHand ? width - margin - columnWidth : margin) + (columnWidth - frame) / 2 + gutter;
            boardY = (height - frame) / 2 + gutter;
            toolsX = leftHand ? margin : width - margin - toolsWidth;
            toolsY = height - edge - controlsHeight;
            padX = toolsX + (toolsWidth - padSize()) / 2;
            padY = toolsY + toolsHeight + gap;
        } else {
            boolean stacked = available < dp(252);
            toolColumns = stacked ? 3 : 2;
            int rail = Math.max(dp(92), Math.min(dp(112), available * 28 / 100));
            int toolStrip = stacked ? 0 : rail + gap;
            int maxPad = Math.min(dp(296), available - toolStrip);
            int room = viewportHeight - 2 * edge - gap;
            // Keep the board the larger square. The pad can shrink to 48dp keys before scrolling.
            int padLimit = Math.max(dp(152), (room - toolStrip - gutter) / 2);
            keySize = Math.max(1, (Math.min(maxPad, padLimit) - 2 * keyGap) / 3);
            toolsWidth = stacked ? padSize() : rail;
            toolsHeight = stacked ? dp(96) : padSize();
            int controlsHeight = padSize() + (stacked ? toolsHeight + gap : 0);
            int frame = Math.min(Math.min(available, dp(560)), Math.max(dp(240), room - controlsHeight));
            boardSize = Math.max(1, frame - gutter);
            height = Math.max(viewportHeight, frame + controlsHeight + gap + 2 * edge);
            boardX = (width - frame) / 2 + gutter;
            toolsY = height - edge - controlsHeight;
            boardY = toolsY - gap - boardSize;
            int start = (width - padSize() - toolStrip) / 2;
            padX = start + (leftHand ? 0 : toolStrip);
            padY = height - edge - padSize();
            toolsX = start + (leftHand && !stacked ? padSize() + gap : 0);
        }
    }

    private int dp(int value) { return Math.round(value * density); }
    int padSize() { return 3 * keySize + 2 * keyGap; }
    int cellEdge(int index) { return Math.round(boardSize * index / 9f); }
    int toolEdge(int index) { return toolsWidth * index / toolColumns; }
    int toolRowEdge(int index) { return toolsHeight * index / (6 / toolColumns); }
}
