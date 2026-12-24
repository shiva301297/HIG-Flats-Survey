package in.home.tvlauncher;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

/** Watches for the TV turning on for as long as any part of the app is running. */
public class App extends Application {
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                HomeKeeperService.switchOn(context);
                Startup.begin(context, "TV on", Startup.AFTER_WAKE_MS);
            } else {
                Startup.log(context, "TV off");
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        Startup.log(this, "Easy TV process started");
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen, filter);
    }
}
