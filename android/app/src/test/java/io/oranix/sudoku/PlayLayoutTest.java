package io.oranix.sudoku;

import static org.junit.Assert.*;

import org.junit.Test;

public class PlayLayoutTest {
    @Test public void portraitKeepsBoardAndKeysTogetherAcrossScreenHeights() {
        for (float density : new float[]{1f, 1.5f, 2.625f, 2.75f, 3.5f}) {
            for (int[] screen : new int[][]{{320, 540}, {360, 720}, {393, 750}, {393, 555}, {664, 836}}) {
                int width = Math.round(screen[0] * density);
                int height = Math.round(screen[1] * density);
                for (boolean coords : new boolean[]{true, false}) {
                    PlayLayout p = new PlayLayout(width, height, density, false, coords);
                    PlayLayout mirror = new PlayLayout(width, height, density, true, coords);
                    assertFalse(p.split);
                    assertEquals(height, p.height);
                    assertEquals(Math.round(8 * density), p.padY - (p.boardY + p.boardSize));
                    assertEquals(Math.round(2 * density), height - p.padY - p.padSize());
                    assertTrue(p.boardSize > p.padSize());
                    assertTrue(p.keySize >= Math.floor(48 * density) - 1);
                    assertTrue(p.boardY >= p.gutter);
                    assertEquals(p.toolsHeight, p.padSize());
                    assertEquals(p.padY, p.toolsY);
                    assertEquals(p.boardX, mirror.boardX);
                    assertEquals(p.toolsX, mirror.padX);
                    assertTrue(p.toolsX + p.toolsWidth < p.padX);
                    assertTrue(mirror.padX + mirror.padSize() < mirror.toolsX);
                    assertTrue(mirror.toolsX + mirror.toolsWidth <= width);
                    assertEquals(p.boardSize, p.cellEdge(9));
                    for (int i = 0; i < 9; i++) assertTrue(p.cellEdge(i + 1) > p.cellEdge(i));
                }
            }
        }
    }

    @Test public void landscapeToolsStayAboveKeysAndMovingHandsDoesNotChangeSize() {
        for (int[] screen : new int[][]{{528, 280}, {664, 320}, {960, 630}, {1280, 720}}) {
            int width = screen[0], height = screen[1];
            PlayLayout a = new PlayLayout(width, height, 1, false, true);
            PlayLayout b = new PlayLayout(width, height, 1, true, true);
            assertTrue(a.split && b.split);
            assertEquals(6, a.toolColumns);
            assertEquals(height, a.height);
            assertTrue(a.boardX + a.boardSize < a.toolsX);
            assertTrue(b.toolsX + b.toolsWidth < b.boardX - b.gutter);
            assertTrue(a.toolsY + a.toolsHeight < a.padY);
            assertTrue(a.padX >= a.toolsX && a.padX + a.padSize() <= a.toolsX + a.toolsWidth);
            assertEquals(a.keySize, b.keySize);
            assertEquals(a.boardSize, b.boardSize);
            assertTrue(a.toolEdge(1) >= 44);
            assertTrue(a.keySize >= 48);
        }
    }

    @Test public void portraitTabletCanSwitchToolsWithoutMovingBoardOrLosingHandedness() {
        for (int side : new int[]{4, 6, 9}) for (boolean left : new boolean[]{false, true}) {
            PlayLayout rail = new PlayLayout(900, 1050, 1, left, true, side, false);
            PlayLayout top = new PlayLayout(900, 1050, 1, left, true, side, true);
            assertTrue(rail.split && top.split);
            assertEquals(rail.boardX, top.boardX);
            assertEquals(rail.boardSize, top.boardSize);
            assertEquals(2, rail.toolColumns);
            assertEquals(6, top.toolColumns);
            assertTrue(top.toolsY + top.toolsHeight < top.padY);
            assertTrue(left ? rail.padX + rail.padSize() < rail.toolsX
                    : rail.toolsX + rail.toolsWidth < rail.padX);
            assertEquals(rail.toolsY + rail.toolsHeight, rail.padY + rail.padHeight());
            assertTrue(rail.toolRowEdge(1) >= 48);
            assertTrue(rail.padX >= 0 && rail.padX + rail.padSize() <= 900);
        }
    }

    @Test public void tallPhonesUseExtraRoomForSquareKeys() {
        PlayLayout tall = new PlayLayout(412, 770, 1f, false, false);
        assertTrue(tall.keySize >= 88);
        assertEquals(tall.toolsHeight, tall.padSize());
        assertEquals(8, tall.padY - tall.boardY - tall.boardSize);
        assertEquals(8, tall.toolsX, 1);
    }

    @Test public void shortWindowsScrollInsteadOfTruncatingKeys() {
        for (int width : new int[]{232, 320, 580}) {
            PlayLayout p = new PlayLayout(width, 180, 1, false, false);
            assertTrue(p.height > 180);
            assertTrue(p.padY + p.padSize() <= p.height);
            assertTrue(p.boardY >= 0 && p.toolsY >= 0);
            assertTrue(p.keySize >= 48);
            if (!p.split) assertTrue(p.boardY + p.boardSize < p.toolsY);
        }
    }

    @Test public void smallPortraitKeypadsWrapOnlyBelowFortyEightDpPerDigit() {
        for (int size : new int[]{4, 6}) {
            for (float density : new float[]{1f, 1.5f, 2.625f, 3.5f}) {
                int threshold = Math.round((16 + 48 * size) * density);
                int height = Math.round(540 * density);
                PlayLayout one = new PlayLayout(threshold, height, density, false, false, size);
                PlayLayout two = new PlayLayout(threshold - 1, height, density, false, false, size);
                assertEquals(size, one.keyColumns);
                assertEquals(1, one.keyRows);
                assertEquals(Math.round(48 * density), one.keySize);
                assertEquals(Math.round(64 * density), one.keyHeight);
                assertEquals(size / 2, two.keyColumns);
                assertEquals(2, two.keyRows);
                assertEquals(Math.round(54 * density), two.keyHeight);
            }
        }
    }

    @Test public void keypadMatchesTheNumberOfDigitsAndStaysInsideWindow() {
        for (int size : new int[]{4, 6, 9}) {
            for (int[] dp : new int[][]{{232, 420}, {320, 540}, {393, 750}, {528, 250}, {864, 420}}) {
                for (float density : new float[]{1, 2.625f, 3.5f}) {
                    int width = Math.round(dp[0] * density), height = Math.round(dp[1] * density);
                    for (boolean left : new boolean[]{false, true}) {
                        PlayLayout p = new PlayLayout(width, height, density, left, true, size);
                        assertEquals(size, p.keyColumns * p.keyRows);
                        boolean smallPortrait = size != 9 && !p.split;
                        if (smallPortrait) {
                            assertEquals(dp[0] - 16 >= 48 * size ? 1 : 2, p.keyRows);
                            assertEquals(6, p.toolColumns);
                            assertEquals(Math.round(48 * density), p.toolsHeight);
                            assertEquals(Math.round(8 * density), p.toolsY - p.boardY - p.boardSize);
                            assertEquals((width - p.padSize()) / 2, p.padX);
                        } else {
                            assertEquals(size == 4 ? 2 : 3, p.keyColumns);
                            assertEquals(p.keySize, p.keyHeight);
                        }
                        assertEquals(p.boardSize, p.cellEdge(size));
                        assertEquals(p.keyColumns * p.keySize + (p.keyColumns - 1) * p.keyGap, p.padSize());
                        assertEquals(p.keyRows * p.keyHeight + (p.keyRows - 1) * p.keyGap, p.padHeight());
                        assertEquals(p.height - Math.round(2 * density), p.padY + p.padHeight());
                        assertTrue(p.keySize >= Math.floor(48 * density) - 1);
                        assertTrue(p.padX >= 0 && p.padX + p.padSize() <= width);
                        assertTrue(p.toolsX >= 0 && p.toolsX + p.toolsWidth <= width);
                        assertTrue(p.boardX >= p.gutter && p.boardX + p.boardSize <= width);
                        assertTrue(p.boardY >= p.gutter && p.boardY + p.boardSize <= p.height);
                        if (p.toolColumns == 2) {
                            assertEquals(p.toolsHeight, p.padHeight());
                            assertEquals(p.padY, p.toolsY);
                            assertEquals(Math.round(8 * density), p.padY - p.boardY - p.boardSize);
                            assertTrue(left ? p.padX + p.padSize() < p.toolsX : p.toolsX + p.toolsWidth < p.padX);
                        } else {
                            assertEquals(Math.round((smallPortrait ? 6 : 8) * density), p.padY - p.toolsY - p.toolsHeight);
                        }
                    }
                }
            }
        }
    }
}
