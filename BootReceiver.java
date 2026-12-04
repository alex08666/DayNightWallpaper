package app.wallpaper.daynight;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) && Wallpapers.prefs(context).getBoolean(Wallpapers.ACTIVE, false)) {
            FollowService.start(context);
        }
    }
}
