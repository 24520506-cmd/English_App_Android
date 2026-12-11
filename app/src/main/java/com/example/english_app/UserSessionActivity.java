package com.example.english_app;

import android.view.View;
import android.view.ViewGroup;

import androidx.activity.ComponentActivity;

import com.example.english_app.api.AuthRepository;

/** Reports deliberate foreground interaction, throttled to one request per minute. */
public abstract class UserSessionActivity extends ComponentActivity {
    @Override public void setContentView(int layoutResID) {
        super.setContentView(layoutResID);
        applySystemBarInsets();
    }

    @Override public void setContentView(View view) {
        super.setContentView(view);
        applySystemBarInsets();
    }

    @Override public void setContentView(View view, ViewGroup.LayoutParams params) {
        super.setContentView(view, params);
        applySystemBarInsets();
    }

    private void applySystemBarInsets() {
        ViewGroup content = findViewById(android.R.id.content);
        if (content != null && content.getChildCount() > 0) {
            SystemBarInsets.apply(content.getChildAt(0));
        }
    }

    @Override public void onUserInteraction() {
        super.onUserInteraction();
        AuthRepository.get(this).reportActivity();
    }
}
