package com.example.english_app.api;

import android.content.Context;
import android.content.SharedPreferences;

/** Stores non-secret attempt IDs and retry-stable submission keys on device. */
public final class LearningAttemptStore {
    private static final String PREFS = "learning_attempts";
    private final SharedPreferences preferences;

    public LearningAttemptStore(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public void saveAttempt(String contentId, String attemptId) {
        preferences.edit().putString("attempt:" + contentId, attemptId).apply();
    }

    public String attempt(String contentId) { return preferences.getString("attempt:" + contentId, null); }

    public String submissionKey(String attemptId, String kind) {
        return preferences.getString("submission:" + attemptId + ":" + kind, null);
    }

    public String getOrCreateSubmissionKey(String attemptId, String kind) {
        String key = submissionKey(attemptId, kind);
        if (key != null) return key;
        key = java.util.UUID.randomUUID().toString();
        preferences.edit().putString("submission:" + attemptId + ":" + kind, key).apply();
        return key;
    }

    public void clearSubmissionKey(String attemptId, String kind) {
        preferences.edit().remove("submission:" + attemptId + ":" + kind).apply();
    }
}
