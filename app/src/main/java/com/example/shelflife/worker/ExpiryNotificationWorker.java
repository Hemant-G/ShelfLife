package com.example.shelflife.worker;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.shelflife.data.AppDatabase;
import com.example.shelflife.data.ExpiryItem;

import java.util.List;

public class ExpiryNotificationWorker extends Worker {

    public ExpiryNotificationWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        AppDatabase db = AppDatabase.getDatabase(context);
        List<ExpiryItem> items = db.expiryDao().getAllItemsSync();

        long now = System.currentTimeMillis();
        long twoDaysMillis = 48L * 60 * 60 * 1000;
        
        int expiringCount = 0;
        
        for (ExpiryItem item : items) {
            long remaining = item.getExpiryTimestamp() - now;
            if (remaining > 0 && remaining <= twoDaysMillis) {
                expiringCount++;
            }
        }
        
        if (expiringCount > 0) {
            showNotification(context, expiringCount);
        }

        return Result.success();
    }

    private void showNotification(Context context, int count) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        String channelId = "shelflife_notifications";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(channelId, "Expiry Alerts", NotificationManager.IMPORTANCE_HIGH);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("ShelfLife Alert")
                .setContentText(count + " items are expiring soon!")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);

        if (manager != null) {
            manager.notify(1, builder.build());
        }
    }
}
