package com.example.english_app.api;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;

/** Keeps learning answers on-device until they have reached the server. */
public final class LearningDraftStore {
    private static final String PREFS = "learning_drafts";
    private static final String PREFIX = "draft:";
    private final SharedPreferences preferences;

    public LearningDraftStore(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public void save(String attemptId, String kind, String itemId, String value) {
        String key = key(attemptId, kind, itemId);
        if (key != null) preferences.edit().putString(key, value == null ? "" : value).apply();
    }

    /** Returns null when no local draft exists; an empty string is a saved cleared answer. */
    public String read(String attemptId, String kind, String itemId) {
        String key = key(attemptId, kind, itemId);
        return key != null && preferences.contains(key) ? preferences.getString(key, "") : null;
    }

    public void clearIfMatches(String attemptId, String kind, String itemId, String sentValue) {
        String key = key(attemptId, kind, itemId);
        if (key != null && preferences.contains(key)
            && Objects.equals(preferences.getString(key, ""), sentValue == null ? "" : sentValue)) {
            preferences.edit().remove(key).apply();
        }
    }

    public void clearKind(String attemptId, String kind) {
        String prefix = PREFIX + encode(attemptId) + ":" + encode(kind) + ":";
        SharedPreferences.Editor editor = preferences.edit();
        boolean changed = false;
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            if (entry.getKey().startsWith(prefix)) {
                editor.remove(entry.getKey());
                changed = true;
            }
        }
        if (changed) editor.apply();
    }

    private String key(String attemptId, String kind, String itemId) {
        if (attemptId == null || kind == null || itemId == null) return null;
        return PREFIX + encode(attemptId) + ":" + encode(kind) + ":" + encode(itemId);
    }

    private String encode(String value) {
        return Base64.encodeToString(value.getBytes(StandardCharsets.UTF_8), Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }
}
