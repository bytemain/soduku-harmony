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
        for (int[] screen : new int[][]{{528, 280}, {664, 320}, {960, 630}, {1280, 720}, {900, 1050}}) {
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
}
