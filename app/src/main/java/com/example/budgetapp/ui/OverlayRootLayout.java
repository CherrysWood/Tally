package com.example.budgetapp.ui;

import android.content.Context;
import android.os.Build;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 悬浮窗根布局：支持拦截系统返回键与 Android 13+ 返回手势（OnBackInvokedDispatcher）。
 * 输入法弹出时，系统会先由输入法消费返回手势/返回键以收起键盘。
 */
public class OverlayRootLayout extends FrameLayout {

    @Nullable
    private Runnable onBackPressedListener;
    private boolean backInterceptEnabled = true;

    @Nullable
    private OnBackInvokedCallback backInvokedCallback;
    private boolean isBackCallbackRegistered = false;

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
        syncBackInvokedCallback();
    }

    public void setBackInterceptEnabled(boolean enabled) {
        if (this.backInterceptEnabled != enabled) {
            this.backInterceptEnabled = enabled;
            syncBackInvokedCallback();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        syncBackInvokedCallback();
    }

    @Override
    protected void onDetachedFromWindow() {
        unregisterBackInvokedCallback();
        super.onDetachedFromWindow();
    }

    private void syncBackInvokedCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (!isAttachedToWindow()) return;

        if (backInterceptEnabled && onBackPressedListener != null) {
            registerBackInvokedCallback();
        } else {
            unregisterBackInvokedCallback();
        }
    }

    private void registerBackInvokedCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isBackCallbackRegistered) return;
        OnBackInvokedDispatcher dispatcher = findOnBackInvokedDispatcher();
        if (dispatcher == null) return;

        if (backInvokedCallback == null) {
            backInvokedCallback = () -> {
                if (backInterceptEnabled && onBackPressedListener != null) {
                    onBackPressedListener.run();
                }
            };
        }
        dispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                backInvokedCallback
        );
        isBackCallbackRegistered = true;
    }

    private void unregisterBackInvokedCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !isBackCallbackRegistered) return;
        OnBackInvokedDispatcher dispatcher = findOnBackInvokedDispatcher();
        if (dispatcher != null && backInvokedCallback != null) {
            dispatcher.unregisterOnBackInvokedCallback(backInvokedCallback);
        }
        isBackCallbackRegistered = false;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (backInterceptEnabled && onBackPressedListener != null && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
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
