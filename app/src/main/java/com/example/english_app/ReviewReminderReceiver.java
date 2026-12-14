package com.example.english_app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

public final class ReviewReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL_ID = "review_due_high";

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                "Lịch ôn tập", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Thông báo nổi nhắc bạn đến lượt ôn tập.");
            channel.enableVibration(true);
            manager.createNotificationChannel(channel);
        }

        boolean demo = intent.getBooleanExtra("demo", false);
        String title = demo ? "Đến giờ ôn tập" : intent.getStringExtra("lesson_title");
        String day = intent.getStringExtra("milestone_day");
        Intent open = new Intent(context, ReviewFlowActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(context, 8127, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String body = demo ? "Đây là thông báo demo nhắc ôn sau 15 giây." :
            "Mốc D+" + (day == null ? "" : day) + " đã đến. Chạm để vào phần ôn tập.";
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(context, CHANNEL_ID) : new Notification.Builder(context);
        Notification notification = builder.setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title == null || title.trim().isEmpty() ? "Đến lịch ôn tập" : title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setContentIntent(content)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setPriority(Notification.PRIORITY_HIGH)
            .setDefaults(Notification.DEFAULT_ALL)
            .build();
        manager.notify(intent.getIntExtra("notification_id", 0), notification);
    }
}
