package com.example.english_app;

import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Keeps activity content and bottom actions clear of system bars on edge-to-edge devices. */
public final class SystemBarInsets {
    private SystemBarInsets() { }

    public static void apply(View root) {
        if (root == null) return;
        final int left = root.getPaddingLeft();
        final int top = root.getPaddingTop();
        final int right = root.getPaddingRight();
        final int bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets safeArea = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(left + safeArea.left, top + safeArea.top,
                right + safeArea.right, bottom + safeArea.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }
}
