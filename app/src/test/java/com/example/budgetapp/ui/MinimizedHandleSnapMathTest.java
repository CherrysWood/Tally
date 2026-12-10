package com.example.budgetapp.ui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import com.example.budgetapp.ui.MinimizedHandleSnapMath.DockEdge;

import org.junit.Test;

public class MinimizedHandleSnapMathTest {

    private static final int SCREEN_W = 1200;
    private static final int SCREEN_H = 2600;
    private static final int TOP_INSET = 120;
    private static final int BOTTOM_INSET = 60;
    private static final int SIDE_MARGIN = 36;

    @Test
    public void resolveNearestEdge_snapsToAllFourEdges() {
        assertEquals(DockEdge.TOP,
                MinimizedHandleSnapMath.resolveNearestEdge(600, 180, SCREEN_W, SCREEN_H, TOP_INSET, BOTTOM_INSET));
        assertEquals(DockEdge.BOTTOM,
                MinimizedHandleSnapMath.resolveNearestEdge(600, 2480, SCREEN_W, SCREEN_H, TOP_INSET, BOTTOM_INSET));
        assertEquals(DockEdge.LEFT,
                MinimizedHandleSnapMath.resolveNearestEdge(90, 1300, SCREEN_W, SCREEN_H, TOP_INSET, BOTTOM_INSET));
        assertEquals(DockEdge.RIGHT,
                MinimizedHandleSnapMath.resolveNearestEdge(1120, 1300, SCREEN_W, SCREEN_H, TOP_INSET, BOTTOM_INSET));
    }

    @Test
    public void computeSnappedPosition_clampsWithinSafeBounds() {
        int[] topPos = MinimizedHandleSnapMath.computeSnappedPosition(
                DockEdge.TOP, 10, 150, 300, 100, SCREEN_W, SCREEN_H, TOP_INSET, BOTTOM_INSET, SIDE_MARGIN);
        assertArrayEquals(new int[]{SIDE_MARGIN, TOP_INSET}, topPos);

        int[] bottomPos = MinimizedHandleSnapMath.computeSnappedPosition(
                DockEdge.BOTTOM, 1190, 2500, 300, 100, SCREEN_W, SCREEN_H, TOP_INSET, BOTTOM_INSET, SIDE_MARGIN);
        assertArrayEquals(new int[]{SCREEN_W - 300 - SIDE_MARGIN, SCREEN_H - 100}, bottomPos);

        int[] leftPos = MinimizedHandleSnapMath.computeSnappedPosition(
                DockEdge.LEFT, 40, 10, 120, 240, SCREEN_W, SCREEN_H, TOP_INSET, BOTTOM_INSET, SIDE_MARGIN);
        assertArrayEquals(new int[]{0, TOP_INSET + SIDE_MARGIN}, leftPos);

        int[] rightPos = MinimizedHandleSnapMath.computeSnappedPosition(
                DockEdge.RIGHT, 1180, 2590, 120, 240, SCREEN_W, SCREEN_H, TOP_INSET, BOTTOM_INSET, SIDE_MARGIN);
        assertArrayEquals(new int[]{SCREEN_W - 120, SCREEN_H - BOTTOM_INSET - 240 - SIDE_MARGIN}, rightPos);
    }

    @Test
    public void getCornerRadii_matchesEachDockShapeAndDragging() {
        float r = 48f;
        assertArrayEquals(new float[]{r, r, r, r, r, r, r, r},
                MinimizedHandleSnapMath.getCornerRadii(DockEdge.BOTTOM, true, r), 0.01f);
        assertArrayEquals(new float[]{r, r, r, r, 0f, 0f, 0f, 0f},
                MinimizedHandleSnapMath.getCornerRadii(DockEdge.BOTTOM, false, r), 0.01f);
        assertArrayEquals(new float[]{0f, 0f, 0f, 0f, r, r, r, r},
                MinimizedHandleSnapMath.getCornerRadii(DockEdge.TOP, false, r), 0.01f);
        assertArrayEquals(new float[]{0f, 0f, r, r, r, r, 0f, 0f},
                MinimizedHandleSnapMath.getCornerRadii(DockEdge.LEFT, false, r), 0.01f);
        assertArrayEquals(new float[]{r, r, 0f, 0f, 0f, 0f, r, r},
                MinimizedHandleSnapMath.getCornerRadii(DockEdge.RIGHT, false, r), 0.01f);
    }
}
