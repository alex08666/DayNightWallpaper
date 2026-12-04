package app.wallpaper.daynight;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.IBinder;

public final class FollowService extends Service {
    static final String RUNNING = "running";
    private static final String CHANNEL = "wallpaper_follow";
    private static final String STOP = "app.wallpaper.daynight.STOP";
    private int lastMode;
    private boolean registered;
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            refresh(Wallpapers.mode(getResources().getConfiguration()),
                Intent.ACTION_USER_PRESENT.equals(intent.getAction()) ? "解锁复查" : "系统变化复查");
        }
    };

    static boolean start(Context c) {
        try {
            c.startForegroundService(new Intent(c, FollowService.class));
            return true;
        } catch (RuntimeException e) {
            Wallpapers.record(c, "无法启动自动跟随 · " + Wallpapers.error(e));
            return false;
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        IntentFilter filter = new IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver, filter);
        registered = true;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            Wallpapers.prefs(this).edit().putBoolean(Wallpapers.ACTIVE, false).apply();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            Notification n = notification();
            if (Build.VERSION.SDK_INT >= 34) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(7, n);
        } catch (RuntimeException e) {
            Wallpapers.record(this, "无法开启后台服务 · " + Wallpapers.error(e));
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!Wallpapers.prefs(this).getBoolean(Wallpapers.ACTIVE, false) || !Wallpapers.ready(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        Wallpapers.prefs(this).edit().putLong(RUNNING, android.os.Process.myPid()).apply();
        refresh(Wallpapers.mode(getResources().getConfiguration()), "启动同步");
        return START_STICKY;
    }

    private Notification notification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "壁纸自动跟随", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, FollowService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_wallpaper)
            .setContentTitle("昼夜壁纸 · 自动跟随中").setContentText("随系统深色模式更换桌面和锁屏壁纸")
            .setOngoing(true).setContentIntent(open)
            .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_wallpaper), "停止", stop).build()).build();
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        refresh(Wallpapers.mode(config), "深色模式变化");
    }

    private void refresh(int mode, String trigger) {
        if (!Wallpapers.known(mode) || mode == lastMode || !Wallpapers.prefs(this).getBoolean(Wallpapers.ACTIVE, false)) return;
        lastMode = mode;
        final Context app = getApplicationContext();
        Wallpapers.prefs(app).edit().putString(Wallpapers.OBSERVED, Wallpapers.time() + " · " + Wallpapers.label(mode) + "（" + trigger + "）").apply();
        Wallpapers.WORK.execute(() -> {
            if (Wallpapers.prefs(app).getBoolean(Wallpapers.ACTIVE, false)) Wallpapers.apply(app, mode, trigger);
        });
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        if (registered) unregisterReceiver(receiver);
        Wallpapers.prefs(this).edit().remove(RUNNING).apply();
        super.onDestroy();
    }
}
