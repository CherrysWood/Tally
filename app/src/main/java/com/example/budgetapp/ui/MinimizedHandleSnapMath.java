package com.example.budgetapp.ui;

/**
 * 自动记账缩小悬浮窗的四边吸附、坐标约束与圆角形态计算工具。
 */
public final class MinimizedHandleSnapMath {

    public enum DockEdge {
        TOP,
        BOTTOM,
        LEFT,
        RIGHT
    }

    private MinimizedHandleSnapMath() {
    }

    /**
     * 根据悬浮窗当前中心点，计算距离最近的屏幕边缘（上/下/左/右）。
     */
    public static DockEdge resolveNearestEdge(float centerX, float centerY,
                                              int screenWidth, int screenHeight,
                                              int topInset, int bottomInset) {
        float distBottom = Math.max(0f, (screenHeight - bottomInset) - centerY);
        float distRight = Math.max(0f, screenWidth - centerX);
        float distLeft = Math.max(0f, centerX);
        float distTop = Math.max(0f, centerY - topInset);

        DockEdge bestEdge = DockEdge.BOTTOM;
        float minDist = distBottom;

        if (distRight < minDist) {
            minDist = distRight;
            bestEdge = DockEdge.RIGHT;
        }
        if (distLeft < minDist) {
            minDist = distLeft;
            bestEdge = DockEdge.LEFT;
        }
        if (distTop < minDist) {
            bestEdge = DockEdge.TOP;
        }
        return bestEdge;
    }

    /**
     * 根据目标贴边方向与视图尺寸，计算贴边后的最终左上角坐标 (x, y)。
     */
    public static int[] computeSnappedPosition(DockEdge edge, float centerX, float centerY,
                                               int viewWidth, int viewHeight,
                                               int screenWidth, int screenHeight,
                                               int topInset, int bottomInset, int sideMargin) {
        int maxX = Math.max(0, screenWidth - viewWidth);
        int maxY = Math.max(topInset, screenHeight - viewHeight);
        int x;
        int y;

        switch (edge) {
            case TOP:
                x = clamp(Math.round(centerX - viewWidth / 2f),
                        Math.min(sideMargin, maxX), Math.max(0, maxX - sideMargin));
                y = Math.max(0, topInset);
                break;
            case LEFT:
                x = 0;
                y = clamp(Math.round(centerY - viewHeight / 2f),
                        Math.min(topInset + sideMargin, maxY),
                        Math.max(topInset, screenHeight - bottomInset - viewHeight - sideMargin));
                break;
            case RIGHT:
                x = maxX;
                y = clamp(Math.round(centerY - viewHeight / 2f),
                        Math.min(topInset + sideMargin, maxY),
                        Math.max(topInset, screenHeight - bottomInset - viewHeight - sideMargin));
                break;
            case BOTTOM:
            default:
                x = clamp(Math.round(centerX - viewWidth / 2f),
                        Math.min(sideMargin, maxX), Math.max(0, maxX - sideMargin));
                y = maxY;
                break;
        }
        return new int[]{x, y};
    }

    /**
     * 返回各贴边形态或拖动中状态对应的 8 个圆角半径（tlX, tlY, trX, trY, brX, brY, blX, blY）。
     */
    public static float[] getCornerRadii(DockEdge edge, boolean isDragging, float r) {
        if (isDragging || edge == null) {
            return new float[]{r, r, r, r, r, r, r, r};
        }
        switch (edge) {
            case TOP:
                return new float[]{0f, 0f, 0f, 0f, r, r, r, r};
            case LEFT:
                return new float[]{0f, 0f, r, r, r, r, 0f, 0f};
            case RIGHT:
                return new float[]{r, r, 0f, 0f, 0f, 0f, r, r};
            case BOTTOM:
            default:
                return new float[]{r, r, r, r, 0f, 0f, 0f, 0f};
        }
    }

    public static int clamp(int value, int min, int max) {
        if (max < min) return min;
        return Math.max(min, Math.min(value, max));
    }
}
