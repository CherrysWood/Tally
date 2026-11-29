package com.example.budgetapp.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 悬浮窗根布局：支持在未打开输入法时拦截系统返回键（KEYCODE_BACK）。
 * 输入法弹出时，系统会先在 pre-IME 阶段由输入法消费返回键以收起键盘。
 */
public class OverlayRootLayout extends FrameLayout {

    @Nullable
    private Runnable onBackPressedListener;

    public OverlayRootLayout(@NonNull Context context) {
        super(context);
    }

    public OverlayRootLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public OverlayRootLayout(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setOnBackPressedListener(@Nullable Runnable listener) {
        this.onBackPressedListener = listener;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (onBackPressedListener != null && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                onBackPressedListener.run();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
}
