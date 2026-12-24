package in.home.tvlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

import java.util.Arrays;
import java.util.List;

/**
 * Android TV does not let another app become the home screen. So when the normal home screen opens
 * with the Home button, this opens the launcher on top of it. When the TV turns on, it brings back
 * the last channel.
 */
public class HomeKeeperService extends AccessibilityService {
    private static final List<String> STOCK_HOMES = Arrays.asList(
            "com.mitv.tvhome.atv", // Xiaomi PatchWall, where the Home button leads on Xiaomi TVs
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher");
    private static final long BOOT_WINDOW_MS = 3 * 60 * 1000;
    // How long the TV's own home screen may take to show up, unasked, after the TV turns on.
    private static final long AFTER_BOOT_MS = 30 * 1000;
    private static final long AFTER_WAKE_MS = 8 * 1000;

    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Without a start channel, leave the TV on whatever it was showing.
            if (Settings.channelAtStart(context)) tvStarted(AFTER_WAKE_MS);
        }
    };
    private int start;
    private long startingUntil;

    @Override
    public void onCreate() {
        super.onCreate();
        registerReceiver(screenOn, new IntentFilter(Intent.ACTION_SCREEN_ON));
    }

    @Override
    public void onDestroy() {
        unregisterReceiver(screenOn);
        super.onDestroy();
    }

    @Override
    protected void onServiceConnected() {
        // At start-up the home screen can appear before this service does.
        if (SystemClock.elapsedRealtime() < BOOT_WINDOW_MS) tvStarted(AFTER_BOOT_MS);
    }

    private void tvStarted(long settleMs) {
        start = (int) (SystemClock.elapsedRealtime() / 1000) + 1;
        startingUntil = SystemClock.elapsedRealtime() + settleMs;
        openLauncher();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence source = event.getPackageName();
        CharSequence window = event.getClassName();
        if (source == null || !STOCK_HOMES.contains(source.toString())) return;
        // Panels such as quick settings belong to the home app too, but are plain Android views.
        if (window != null && window.toString().startsWith("android.")) return;
        openLauncher();
    }

    private void openLauncher() {
        long pausedUntil = Settings.of(this).getLong(Settings.KEEPER_PAUSED_UNTIL, 0);
        if (System.currentTimeMillis() < pausedUntil) return;
        Intent intent = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (SystemClock.elapsedRealtime() < startingUntil) {
            intent.putExtra(MainActivity.EXTRA_START, start);
        }
        startActivity(intent);
    }

    @Override
    public void onInterrupt() {}
}
