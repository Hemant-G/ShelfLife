package com.example.shelflife.worker;

import android.content.Context;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import java.util.concurrent.TimeUnit;

public class NotificationScheduler {
    public static final String WORK_NAME = "ExpiryCheckWork";

    public static void scheduleWorker(Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                ExpiryNotificationWorker.class,
                24, TimeUnit.HOURS)
                .build();

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
        );
    }
}
