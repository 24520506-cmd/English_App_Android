package com.example.english_app;

import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

public abstract class LearningBaseActivity extends UserSessionActivity {
    protected abstract int layout();

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff151932);
        getWindow().setNavigationBarColor(0xff151932);
        setContentView(layout());

        View back = findViewById(R.id.back);
        if (back != null) back.setOnClickListener(view -> finish());

        View root = findViewById(R.id.contentColumn);
        if (!(root instanceof ViewGroup)) return;
        float scale = Settings.Global.getFloat(
            getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        if (scale == 0f) return;

        ViewGroup content = (ViewGroup) root;
        for (int index = 0; index < content.getChildCount(); index++) {
            View child = content.getChildAt(index);
            child.setAlpha(0f);
            child.setTranslationY(dp(16));
            child.animate().alpha(1f).translationY(0)
                .setStartDelay(index * 130L).setDuration(350L)
                .setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    protected float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
