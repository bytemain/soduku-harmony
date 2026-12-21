package io.oranix.sudoku;

/** Geometry in physical pixels, after the activity has removed system bars and the game header. */
final class PlayLayout {
    final boolean split;
    final int height, boardX, boardY, boardSize, gutter, toolsX, toolsY, toolsWidth, toolsHeight;
    final int toolColumns, padX, padY, keySize, keyHeight, keyGap;
    final int gridSize, keyColumns, keyRows;
    private final float density;

    PlayLayout(int width, int viewportHeight, float density, boolean leftHand, boolean coordinates) {
        this(width, viewportHeight, density, leftHand, coordinates, 9);
    }

    PlayLayout(int width, int viewportHeight, float density, boolean leftHand, boolean coordinates, int size) {
        this.density = density;
        gridSize = size;
        int margin = Math.min(dp(8), width / 8);
        int available = width - 2 * margin;
        int edge = dp(2);
        int gap = dp(8);
        split = (width >= dp(528) && width >= viewportHeight) || width >= dp(856);
        boolean smallPortrait = !split && size != 9;
        boolean singleRow = smallPortrait && available >= dp(48 * size);
        keyColumns = singleRow ? size : (size == 4 ? 2 : 3);
        keyRows = size / keyColumns;
        keyGap = smallPortrait ? 0 : dp(4);
        int xGaps = (keyColumns - 1) * keyGap;
        int yGaps = (keyRows - 1) * keyGap;
        gutter = coordinates ? dp(18) : 0;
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
            keyHeight = keySize;
            int controlsHeight = toolsHeight + gap + padHeight();
            height = Math.max(viewportHeight, Math.max(frame, controlsHeight) + 2 * edge);
            boardX = (leftHand ? width - margin - columnWidth : margin) + (columnWidth - frame) / 2 + gutter;
            boardY = (height - frame) / 2 + gutter;
            toolsX = leftHand ? margin : width - margin - toolsWidth;
            toolsY = height - edge - controlsHeight;
            padX = toolsX + (toolsWidth - padSize()) / 2;
            padY = toolsY + toolsHeight + gap;
        } else if (smallPortrait) {
            // A small puzzle uses full touch slots with the visual gap drawn inside each key.
            toolColumns = 6;
            toolsWidth = available;
            toolsHeight = dp(48);
            keyHeight = dp(singleRow ? 64 : 54);
            int controlsHeight = toolsHeight + dp(6) + padHeight();
            int room = viewportHeight - 2 * edge - gap - controlsHeight;
            int frame = Math.min(Math.min(available, dp(560)), Math.max(dp(240), room));
            boardSize = Math.max(1, frame - gutter);
            height = Math.max(viewportHeight, frame + controlsHeight + gap + 2 * edge);
            boardX = (width - frame) / 2 + gutter;
            toolsX = margin;
            toolsY = height - edge - controlsHeight;
            boardY = toolsY - gap - boardSize;
            keySize = (singleRow ? available : Math.min(available, Math.max(frame, dp(48 * keyColumns)))) / keyColumns;
            padX = (width - padSize()) / 2;
            padY = toolsY + toolsHeight + dp(6);
        } else {
            int rail = Math.max(dp(92), Math.min(dp(112), available * 28 / 100));
            int minKey = dp(48);
            boolean stacked = available < rail + gap + keyColumns * minKey + xGaps;
            toolColumns = stacked ? 3 : 2;
            int toolStrip = stacked ? 0 : rail + gap;
            int room = viewportHeight - 2 * edge - gap;
            int maxPad = Math.min(dp(296), available - toolStrip);
            int byWidth = (maxPad - xGaps) / keyColumns;
            int byRoom = (room - (stacked ? dp(96) + gap : toolStrip) - gutter - xGaps - yGaps)
                    / (keyColumns + keyRows);
            keySize = Math.max(1, Math.min(byWidth, Math.max(minKey, byRoom)));
            keyHeight = keySize;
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
    int padHeight() { return keyRows * (keyHeight + keyGap) - keyGap; }
    int cellEdge(int index) { return Math.round((float) boardSize * index / gridSize); }
    int toolEdge(int index) { return toolsWidth * index / toolColumns; }
    int toolRowEdge(int index) { return toolsHeight * index / (6 / toolColumns); }
}
