package io.oranix.sudoku;

/** Geometry in physical pixels, after the activity has removed system bars and the game header. */
final class PlayLayout {
    final boolean split;
    final int height, boardX, boardY, boardSize, gutter, toolsX, toolsY, toolsWidth, toolsHeight;
    final int toolColumns, padX, padY, keySize, keyGap;
    final int gridSize, keyColumns, keyRows;
    private final float density;

    PlayLayout(int width, int viewportHeight, float density, boolean leftHand, boolean coordinates) {
        this(width, viewportHeight, density, leftHand, coordinates, 9);
    }

    PlayLayout(int width, int viewportHeight, float density, boolean leftHand, boolean coordinates, int size) {
        this.density = density;
        gridSize = size;
        keyColumns = size == 4 ? 2 : 3;
        keyRows = size / keyColumns;
        int margin = Math.min(dp(8), width / 8);
        int available = width - 2 * margin;
        int edge = dp(2);
        int gap = dp(8);
        keyGap = dp(4);
        int xGaps = (keyColumns - 1) * keyGap;
        int yGaps = (keyRows - 1) * keyGap;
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
            int byWidth = (toolsWidth - xGaps) / keyColumns;
            int byHeight = (viewportHeight - toolsHeight - gap - 2 * edge - yGaps) / keyRows;
            keySize = Math.max(dp(48), Math.min(dp(keyRows == 3 ? 92 : 108), Math.min(byWidth, byHeight)));
            int controlsHeight = toolsHeight + gap + padHeight();
            height = Math.max(viewportHeight, Math.max(frame, controlsHeight) + 2 * edge);
            boardX = (leftHand ? width - margin - columnWidth : margin) + (columnWidth - frame) / 2 + gutter;
            boardY = (height - frame) / 2 + gutter;
            toolsX = leftHand ? margin : width - margin - toolsWidth;
            toolsY = height - edge - controlsHeight;
            padX = toolsX + (toolsWidth - padSize()) / 2;
            padY = toolsY + toolsHeight + gap;
        } else {
            int rail = Math.max(dp(92), Math.min(dp(112), available * 28 / 100));
            // A two-row pad still needs room for three rows of adjacent tools.
            int minKey = Math.max(dp(48), (dp(132) - yGaps + keyRows - 1) / keyRows);
            boolean stacked = available < rail + gap + keyColumns * minKey + xGaps;
            toolColumns = stacked ? 3 : 2;
            int toolStrip = stacked ? 0 : rail + gap;
            int room = viewportHeight - 2 * edge - gap;
            int maxPad = Math.min(dp(size == 4 ? 244 : 296), available - toolStrip);
            int byWidth = (maxPad - xGaps) / keyColumns;
            int byRoom = (room - (stacked ? dp(96) + gap : toolStrip) - gutter - xGaps - yGaps)
                    / (keyColumns + keyRows);
            keySize = Math.max(1, Math.min(byWidth, Math.max(stacked ? dp(48) : minKey, byRoom)));
            toolsWidth = stacked ? padSize() : rail;
            toolsHeight = stacked ? dp(96) : padHeight();
            int controlsHeight = padHeight() + (stacked ? toolsHeight + gap : 0);
            int frame = Math.min(Math.min(available, dp(560)), Math.max(dp(240), room - controlsHeight));
            boardSize = Math.max(1, frame - gutter);
            height = Math.max(viewportHeight, frame + controlsHeight + gap + 2 * edge);
            boardX = (width - frame) / 2 + gutter;
            toolsY = height - edge - controlsHeight;
            boardY = toolsY - gap - boardSize;
            int start = (width - padSize() - toolStrip) / 2;
            padX = start + (leftHand ? 0 : toolStrip);
            padY = height - edge - padHeight();
            toolsX = start + (leftHand && !stacked ? padSize() + gap : 0);
        }
    }

    private int dp(int value) { return Math.round(value * density); }
    int padSize() { return keyColumns * (keySize + keyGap) - keyGap; }
    int padHeight() { return keyRows * (keySize + keyGap) - keyGap; }
    int cellEdge(int index) { return Math.round((float) boardSize * index / gridSize); }
    int toolEdge(int index) { return toolsWidth * index / toolColumns; }
    int toolRowEdge(int index) { return toolsHeight * index / (6 / toolColumns); }
}
