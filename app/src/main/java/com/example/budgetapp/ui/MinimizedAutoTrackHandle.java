package com.example.budgetapp.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.budgetapp.R;
import com.example.budgetapp.ui.MinimizedHandleSnapMath.DockEdge;

/**
 * 自动记账缩小后的可拖动悬浮把手：
 * - 支持自由拖动，松手后自动吸附到屏幕顶部、底部、左侧或右侧边缘；
 * - 吸附后自动切换对应形态（横条/竖条与贴边圆角）；
 * - 内置“×”便捷关闭按钮，一键关闭悬浮窗并清理当前记账草稿；
 * - 记忆上次停靠边缘与位置。
 */
public final class MinimizedAutoTrackHandle {

    private static final String TAG = "MinimizedAutoTrack";
    private static final String PREF_NAME = "auto_track_handle_prefs";
    private static final String KEY_DOCK_EDGE = "dock_edge";
    private static final String KEY_DOCK_RATIO = "dock_ratio";

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static WindowManager activeWm;
    private static View activeView;
    private static ValueAnimator activeAnimator;

    private MinimizedAutoTrackHandle() {
    }

    public static void show(Context context, String amountDisplay, Runnable onExpand, Runnable onClose) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        mainHandler.post(() -> {
            try {
                dismissImmediate();
                if (!Settings.canDrawOverlays(appContext)) return;

                WindowManager wm = (WindowManager) appContext.getSystemService(Context.WINDOW_SERVICE);
                if (wm == null) return;

                ContextThemeWrapper themeContext = new ContextThemeWrapper(appContext, R.style.Theme_BudgetApp);
                SharedPreferences prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
                DockEdge initialEdge = parseEdge(prefs.getString(KEY_DOCK_EDGE, DockEdge.BOTTOM.name()));
                float savedRatio = prefs.getFloat(KEY_DOCK_RATIO, 0.5f);

                LinearLayout root = new LinearLayout(themeContext);
                root.setGravity(Gravity.CENTER);
                root.setClickable(true);

                int bgColor = ContextCompat.getColor(themeContext, R.color.app_blue);
                int whiteColor = ContextCompat.getColor(themeContext, R.color.text_white);
                float radiusPx = dp(themeContext, 16);
                int sideMarginPx = dp(themeContext, 12);

                final DockEdge[] currentEdge = {initialEdge};
                final WindowManager.LayoutParams params = new WindowManager.LayoutParams();
                params.type = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE;
                params.format = PixelFormat.TRANSLUCENT;
                params.width = WindowManager.LayoutParams.WRAP_CONTENT;
                params.height = WindowManager.LayoutParams.WRAP_CONTENT;
                params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
                params.gravity = Gravity.TOP | Gravity.START;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    params.setFitInsetsTypes(0);
                }

                ScreenMetrics sm = readScreenMetrics(wm, appContext);
                rebuildHandleContent(themeContext, root, initialEdge, false, bgColor, whiteColor, radiusPx, sm.bottomInset, amountDisplay, onClose);
                int[] size = measureView(root);

                float initCenterX = (initialEdge == DockEdge.TOP || initialEdge == DockEdge.BOTTOM)
                        ? sm.width * savedRatio
                        : (initialEdge == DockEdge.LEFT ? 0f : sm.width);
                float initCenterY = (initialEdge == DockEdge.LEFT || initialEdge == DockEdge.RIGHT)
                        ? sm.topInset + (sm.height - sm.topInset - sm.bottomInset) * savedRatio
                        : (initialEdge == DockEdge.TOP ? sm.topInset : sm.height);

                int[] initPos = MinimizedHandleSnapMath.computeSnappedPosition(
                        initialEdge, initCenterX, initCenterY,
                        size[0], size[1], sm.width, sm.height, sm.topInset, sm.bottomInset, sideMarginPx
                );
                params.x = initPos[0];
                params.y = initPos[1];

                int touchSlop = ViewConfiguration.get(themeContext).getScaledTouchSlop();
                root.setOnTouchListener(new View.OnTouchListener() {
                    private float downRawX;
                    private float downRawY;
                    private int startX;
                    private int startY;
                    private boolean dragging;

                    @Override
                    public boolean onTouch(View v, MotionEvent event) {
                        switch (event.getActionMasked()) {
                            case MotionEvent.ACTION_DOWN:
                                cancelAnimator();
                                downRawX = event.getRawX();
                                downRawY = event.getRawY();
                                startX = params.x;
                                startY = params.y;
                                dragging = false;
                                return true;

                            case MotionEvent.ACTION_MOVE:
                                float dx = event.getRawX() - downRawX;
                                float dy = event.getRawY() - downRawY;
                                if (!dragging && Math.hypot(dx, dy) > touchSlop) {
                                    dragging = true;
                                    applyBackground(root, currentEdge[0], true, bgColor, radiusPx);
                                }
                                if (dragging) {
                                    ScreenMetrics curSm = readScreenMetrics(wm, appContext);
                                    int vw = Math.max(v.getWidth(), 1);
                                    int vh = Math.max(v.getHeight(), 1);
                                    params.x = MinimizedHandleSnapMath.clamp(
                                            Math.round(startX + dx), 0, Math.max(0, curSm.width - vw));
                                    params.y = MinimizedHandleSnapMath.clamp(
                                            Math.round(startY + dy), curSm.topInset, Math.max(curSm.topInset, curSm.height - vh));
                                    safeUpdateLayout(wm, root, params);
                                }
                                return true;

                            case MotionEvent.ACTION_UP:
                            case MotionEvent.ACTION_CANCEL:
                                if (!dragging) {
                                    if (event.getActionMasked() == MotionEvent.ACTION_UP && onExpand != null) {
                                        v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
                                        onExpand.run();
                                    }
                                    return true;
                                }
                                ScreenMetrics endSm = readScreenMetrics(wm, appContext);
                                float centerX = params.x + v.getWidth() / 2f;
                                float centerY = params.y + v.getHeight() / 2f;
                                DockEdge targetEdge = MinimizedHandleSnapMath.resolveNearestEdge(
                                        centerX, centerY, endSm.width, endSm.height, endSm.topInset, endSm.bottomInset);

                                currentEdge[0] = targetEdge;
                                rebuildHandleContent(themeContext, root, targetEdge, false, bgColor, whiteColor, radiusPx, endSm.bottomInset, amountDisplay, onClose);
                                int[] newSize = measureView(root);
                                int[] targetPos = MinimizedHandleSnapMath.computeSnappedPosition(
                                        targetEdge, centerX, centerY,
                                        newSize[0], newSize[1], endSm.width, endSm.height,
                                        endSm.topInset, endSm.bottomInset, sideMarginPx
                                );

                                float newRatio;
                                if (targetEdge == DockEdge.TOP || targetEdge == DockEdge.BOTTOM) {
                                    newRatio = endSm.width > 0 ? (targetPos[0] + newSize[0] / 2f) / endSm.width : 0.5f;
                                } else {
                                    int usableH = Math.max(1, endSm.height - endSm.topInset - endSm.bottomInset);
                                    newRatio = (targetPos[1] + newSize[1] / 2f - endSm.topInset) / usableH;
                                }
                                newRatio = Math.max(0.1f, Math.min(0.9f, newRatio));
                                prefs.edit()
                                        .putString(KEY_DOCK_EDGE, targetEdge.name())
                                        .putFloat(KEY_DOCK_RATIO, newRatio)
                                        .apply();

                                animateToPosition(wm, root, params, params.x, params.y, targetPos[0], targetPos[1]);
                                return true;
                            default:
                                return false;
                        }
                    }
                });

                wm.addView(root, params);
                activeWm = wm;
                activeView = root;
            } catch (Exception e) {
                Log.e(TAG, "Show minimized handle failed", e);
            }
        });
    }

    public static void dismiss() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dismissImmediate();
        } else {
            mainHandler.post(MinimizedAutoTrackHandle::dismissImmediate);
        }
    }

    private static void dismissImmediate() {
        cancelAnimator();
        if (activeWm != null && activeView != null) {
            try {
                activeWm.removeView(activeView);
            } catch (Exception ignored) {
            }
        }
        activeWm = null;
        activeView = null;
    }

    private static void cancelAnimator() {
        if (activeAnimator != null) {
            activeAnimator.cancel();
            activeAnimator = null;
        }
    }

    private static void animateToPosition(WindowManager wm, View view, WindowManager.LayoutParams params,
                                          int fromX, int fromY, int toX, int toY) {
        cancelAnimator();
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(180);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(anim -> {
            if (activeView != view) return;
            float f = (float) anim.getAnimatedValue();
            params.x = Math.round(fromX + (toX - fromX) * f);
            params.y = Math.round(fromY + (toY - fromY) * f);
            safeUpdateLayout(wm, view, params);
        });
        activeAnimator = animator;
        animator.start();
    }

    private static void safeUpdateLayout(WindowManager wm, View view, WindowManager.LayoutParams params) {
        try {
            if (activeView == view && view.isAttachedToWindow()) {
                wm.updateViewLayout(view, params);
            }
        } catch (Exception ignored) {
        }
    }

    private static void rebuildHandleContent(Context context, LinearLayout root, DockEdge edge,
                                             boolean isDragging, int bgColor, int whiteColor,
                                             float radiusPx, int bottomInset, String amountDisplay, Runnable onClose) {
        root.removeAllViews();
        applyBackground(root, edge, isDragging, bgColor, radiusPx);

        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        boolean isHorizontal = (edge == DockEdge.TOP || edge == DockEdge.BOTTOM);
        if (isHorizontal) {
            root.setOrientation(LinearLayout.VERTICAL);
            int bottomPad = (edge == DockEdge.BOTTOM)
                    ? Math.max(dp(context, 12), Math.min(dp(context, 20), bottomInset / 2))
                    : dp(context, 6);
            int topPad = (edge == DockEdge.TOP) ? dp(context, 8) : dp(context, 6);
            root.setPadding(dp(context, 16), topPad, dp(context, 12), bottomPad);

            View dragBar = buildDragBar(context, whiteColor);
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvLabel = new TextView(context);
            String label = TextUtils.isEmpty(amountDisplay)
                    ? "记一笔"
                    : ("记一笔 " + amountDisplay);
            tvLabel.setText(label);
            tvLabel.setTextColor(whiteColor);
            tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvLabel.setTypeface(null, Typeface.BOLD);
            tvLabel.setSingleLine(true);
            row.addView(tvLabel, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View closeBtn = buildCloseButton(context, whiteColor, onClose);
            LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(dp(context, 24), dp(context, 24));
            closeLp.setMarginStart(dp(context, 10));
            row.addView(closeBtn, closeLp);

            if (edge == DockEdge.BOTTOM) {
                LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(context, 32), dp(context, 3));
                barLp.bottomMargin = dp(context, 4);
                root.addView(dragBar, barLp);
                root.addView(row, wrapLp);
            } else {
                root.addView(row, wrapLp);
                LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(context, 32), dp(context, 3));
                barLp.topMargin = dp(context, 4);
                root.addView(dragBar, barLp);
            }
        } else {
            root.setOrientation(LinearLayout.HORIZONTAL);
            if (edge == DockEdge.LEFT) {
                root.setPadding(dp(context, 6), dp(context, 10), dp(context, 5), dp(context, 10));
            } else {
                root.setPadding(dp(context, 5), dp(context, 10), dp(context, 6), dp(context, 10));
            }

            View dragBar = buildDragBar(context, whiteColor);

            LinearLayout col = new LinearLayout(context);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);

            TextView tvTitle = new TextView(context);
            tvTitle.setText("记");
            tvTitle.setGravity(Gravity.CENTER);
            tvTitle.setTextColor(whiteColor);
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvTitle.setTypeface(null, Typeface.BOLD);
            col.addView(tvTitle, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            if (!TextUtils.isEmpty(amountDisplay)) {
                TextView tvAmt = new TextView(context);
                tvAmt.setText(amountDisplay);
                tvAmt.setTextColor(whiteColor);
                tvAmt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
                tvAmt.setSingleLine(true);
                tvAmt.setMaxWidth(dp(context, 54));
                tvAmt.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams amtLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                amtLp.topMargin = dp(context, 2);
                col.addView(tvAmt, amtLp);
            }

            View closeBtn = buildCloseButton(context, whiteColor, onClose);
            LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(dp(context, 24), dp(context, 24));
            closeLp.topMargin = dp(context, 6);
            col.addView(closeBtn, closeLp);

            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(context, 3), dp(context, 28));
            if (edge == DockEdge.LEFT) {
                barLp.setMarginStart(dp(context, 5));
                root.addView(col, wrapLp);
                root.addView(dragBar, barLp);
            } else {
                barLp.setMarginEnd(dp(context, 5));
                root.addView(dragBar, barLp);
                root.addView(col, wrapLp);
            }
        }
    }

    private static View buildDragBar(Context context, int color) {
        View bar = new View(context);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dp(context, 2));
        bar.setBackground(gd);
        bar.setAlpha(0.75f);
        return bar;
    }

    private static View buildCloseButton(Context context, int whiteColor, Runnable onClose) {
        TextView btn = new TextView(context);
        btn.setText("×");
        btn.setTextColor(whiteColor);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setIncludeFontPadding(false);

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.parseColor("#38FFFFFF"));
        btn.setBackground(circle);

        btn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
            if (onClose != null) {
                onClose.run();
            }
        });
        return btn;
    }

    private static void applyBackground(View view, DockEdge edge, boolean isDragging, int bgColor, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadii(MinimizedHandleSnapMath.getCornerRadii(edge, isDragging, radiusPx));
        view.setBackground(gd);
    }

    private static int[] measureView(View view) {
        view.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        );
        return new int[]{view.getMeasuredWidth(), view.getMeasuredHeight()};
    }

    private static DockEdge parseEdge(String name) {
        if (name == null) return DockEdge.BOTTOM;
        try {
            return DockEdge.valueOf(name);
        } catch (Exception e) {
            return DockEdge.BOTTOM;
        }
    }

    private static int dp(Context context, int dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, context.getResources().getDisplayMetrics()));
    }

    private static ScreenMetrics readScreenMetrics(WindowManager wm, Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowMetrics metrics = wm.getCurrentWindowMetrics();
            Rect bounds = metrics.getBounds();
            android.graphics.Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            return new ScreenMetrics(bounds.width(), bounds.height(), insets.top, insets.bottom);
        }
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int topInset = 0;
        int resId = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (resId > 0) {
            topInset = context.getResources().getDimensionPixelSize(resId);
        }
        return new ScreenMetrics(dm.widthPixels, dm.heightPixels, topInset, 0);
    }

    private static class ScreenMetrics {
        final int width;
        final int height;
        final int topInset;
        final int bottomInset;

        ScreenMetrics(int width, int height, int topInset, int bottomInset) {
            this.width = width;
            this.height = height;
            this.topInset = topInset;
            this.bottomInset = bottomInset;
        }
    }
}
