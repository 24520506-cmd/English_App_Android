package com.example.english_app;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Schedules on-device reminders for review milestones on their due date. */
public final class ReviewReminderScheduler {
    static final String PREFS = "review_notifications";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_ITEMS = "scheduled_items";
    private static final String KEY_PERMISSION_REQUESTED = "permission_requested";
    private static final int REQUEST_REMINDER_PERMISSION = 7401;
    private static final int REMINDER_HOUR = 9;

    private ReviewReminderScheduler() { }

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true);
    }

    static void requestPermissionIfNeeded(Activity activity, JsonArray items) {
        if (Build.VERSION.SDK_INT < 33 || activity.isFinishing() || activity.isDestroyed()
                || !isEnabled(activity)
                || activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED) return;
        var preferences = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (preferences.getBoolean(KEY_PERMISSION_REQUESTED, false)) return;
        for (JsonElement value : items) {
            if (!value.isJsonObject()) continue;
            String status = string(value.getAsJsonObject(), "status");
            if (!"upcoming".equals(status) && !"due_today".equals(status)) continue;
            preferences.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply();
            activity.requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS},
                REQUEST_REMINDER_PERMISSION);
            return;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply();
        if (!enabled) cancelAll(context);
    }

    public static void schedule(Context context, JsonArray items) {
        Context app = context.getApplicationContext();
        cancelSaved(app);
        if (!isEnabled(app)) {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ITEMS).apply();
            return;
        }
        JsonArray safeItems = items == null ? new JsonArray() : items;
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ITEMS, safeItems.toString()).apply();
        for (JsonElement value : safeItems) {
            if (value != null && value.isJsonObject()) scheduleOne(app, value.getAsJsonObject());
        }
    }

    public static void cancelAll(Context context) {
        Context app = context.getApplicationContext();
        cancelSaved(app);
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ITEMS).apply();
    }

    public static void scheduleDemo(Context context) {
        Intent intent = new Intent(context, ReviewReminderReceiver.class);
        intent.setAction(context.getPackageName() + ".REVIEW_REMINDER.DEMO");
        intent.putExtra("demo", true);
        PendingIntent pending = PendingIntent.getBroadcast(context, 7499, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + 15_000L, pending);
    }

    static void restoreAfterBoot(Context context) {
        Context app = context.getApplicationContext();
        if (!isEnabled(app)) return;
        String raw = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ITEMS, null);
        if (raw == null) return;
        try {
            JsonElement parsed = JsonParser.parseString(raw);
            if (parsed.isJsonArray()) schedule(app, parsed.getAsJsonArray());
        } catch (Exception ignored) { }
    }

    private static void scheduleOne(Context context, JsonObject item) {
        String id = string(item, "milestone_id");
        String dueDate = string(item, "due_local_date");
        String status = string(item, "status");
        if (id == null || dueDate == null || "completed".equals(status)
                || "expired".equals(status) || "revoked".equals(status)) return;

        TimeZone zone = TimeZone.getTimeZone(value(item, "timezone_snapshot", "UTC"));
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        dateFormat.setLenient(false);
        dateFormat.setTimeZone(zone);
        final Date date;
        try { date = dateFormat.parse(dueDate); }
        catch (ParseException invalid) { return; }
        if (date == null) return;

        Calendar trigger = Calendar.getInstance(zone);
        trigger.setTime(date);
        trigger.set(Calendar.HOUR_OF_DAY, REMINDER_HOUR);
        trigger.set(Calendar.MINUTE, 0);
        trigger.set(Calendar.SECOND, 0);
        trigger.set(Calendar.MILLISECOND, 0);
        long triggerAt = trigger.getTimeInMillis();
        if (triggerAt <= System.currentTimeMillis()) return;

        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pending = alarmIntent(context, id, item);
        if (alarms != null) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
    }

    private static void cancelSaved(Context context) {
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ITEMS, null);
        if (raw == null) return;
        try {
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonArray()) return;
            AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            for (JsonElement value : parsed.getAsJsonArray()) {
                if (value == null || !value.isJsonObject()) continue;
                String id = string(value.getAsJsonObject(), "milestone_id");
                if (id == null) continue;
                PendingIntent pending = alarmIntent(context, id, value.getAsJsonObject());
                if (alarms != null) alarms.cancel(pending);
                pending.cancel();
            }
        } catch (Exception ignored) { }
    }

    private static PendingIntent alarmIntent(Context context, String id, JsonObject item) {
        Intent intent = new Intent(context, ReviewReminderReceiver.class);
        intent.setAction(context.getPackageName() + ".REVIEW_REMINDER." + id);
        intent.setData(Uri.parse("englishapp://review-reminder/" + Uri.encode(id)));
        intent.putExtra("milestone_id", id);
        intent.putExtra("lesson_title", value(item, "lesson_title", "Bài học"));
        intent.putExtra("milestone_day", value(item, "milestone_day", ""));
        intent.putExtra("notification_id", id.hashCode() & 0x7fffffff);
        return PendingIntent.getBroadcast(context, id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private static String value(JsonObject object, String key, String fallback) {
        String value = string(object, key);
        return value == null || value.trim().isEmpty() ? fallback : value;
    }
}
