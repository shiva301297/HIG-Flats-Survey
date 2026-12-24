package in.home.tvlauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restores the home keeper after a restart or an update, and opens the launcher after a restart. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        HomeKeeperService.switchOn(context);
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            Startup.begin(context, "TV finished starting", Startup.AFTER_BOOT_MS);
        }
    }
}
