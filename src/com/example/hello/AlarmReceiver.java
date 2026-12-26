package com.example.hello;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        NotificationManager manager =
            (NotificationManager) context.getSystemService(
                Context.NOTIFICATION_SERVICE);

        String channelId = "nadia_shift_alarm";

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel =
                new NotificationChannel(
                    channelId,
                    "هشدار شیفت",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("یادآوری زمان شروع شیفت");
            manager.createNotificationChannel(channel);
        }

        String shift = intent.getStringExtra("shift");
        if (shift == null) shift = "شیفت کاری";

        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(context, channelId);
        } else {
            builder = new Notification.Builder(context);
        }

        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("نادیا شیفت")
            .setContentText("زمان شروع " + shift + " نزدیک است.")
            .setPriority(Notification.PRIORITY_HIGH)
            .setAutoCancel(true);

        manager.notify(1001, builder.build());
        // Schedule the next workday reminder using the user's saved shift pattern.
        BootReceiver.schedule(context);
    }
}
