package com.duymanh.ramturbo;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AutoCleanService extends Service {

    private static final String CHANNEL_ID = "ram_turbo_auto_clean";
    private static final int NOTIF_ID = 2026;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private boolean running = false;

    private final Runnable checkTask = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            SharedPreferences prefs = getSharedPreferences("ram_turbo_prefs", MODE_PRIVATE);
            int intervalMin = prefs.getInt("auto_interval", 30);
            int threshold = prefs.getInt("auto_threshold", 80);

            executor.execute(() -> {
                try {
                    ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    if (am != null) {
                        am.getMemoryInfo(mi);
                        long totalMb = mi.totalMem / (1024L * 1024L);
                        long availMb = mi.availMem / (1024L * 1024L);
                        int usedPct = totalMb > 0 ? (int) (((totalMb - availMb) * 100L) / totalMb) : 0;

                        if (usedPct >= threshold && ShellManager.isConnected()) {
                            long beforeAvail = availMb;
                            ShellManager.exec("am kill-all");
                            ShellManager.exec("pm trim-caches 128G");
                            Thread.sleep(600);
                            am.getMemoryInfo(mi);
                            long afterAvail = mi.availMem / (1024L * 1024L);
                            long freed = Math.max(0, afterAvail - beforeAvail);

                            int count = prefs.getInt("stat_clean_count", 0) + 1;
                            long totalFreed = prefs.getLong("stat_total_freed", 0) + freed;
                            long maxFreed = Math.max(prefs.getLong("stat_max_freed", 0), freed);
                            prefs.edit()
                                    .putInt("stat_clean_count", count)
                                    .putLong("stat_total_freed", totalFreed)
                                    .putLong("stat_max_freed", maxFreed)
                                    .apply();

                            updateNotification("Đã tự dọn lúc RAM " + usedPct + "% (+" + freed + " MB)");
                        } else {
                            updateNotification("Đang giám sát RAM (" + usedPct + "% / ngưỡng " + threshold + "%)");
                        }
                    }
                } catch (Throwable ignored) {
                }
            });

            handler.postDelayed(this, intervalMin * 60L * 1000L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification notification = buildNotification("Đang giám sát & tự dọn RAM định kỳ");
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, notification);
            }
        } catch (Throwable ignored) {
        }

        if (!running) {
            running = true;
            handler.removeCallbacks(checkTask);
            handler.postDelayed(checkTask, 5000);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(checkTask);
        executor.shutdownNow();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "RAM Turbo Auto-Clean",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("⚡ RAM Turbo PRO")
                .setContentText(text)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String text) {
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.notify(NOTIF_ID, buildNotification(text));
        } catch (Throwable ignored) {
        }
    }
}
