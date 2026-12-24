package in.home.tvlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

import java.util.Arrays;
import java.util.List;

/**
 * Android TV does not let another app become the home screen. So when the normal home screen opens
 * (Home button, or the TV starting up), this opens the launcher on top of it.
 */
public class HomeKeeperService extends AccessibilityService {
    private static final List<String> STOCK_HOMES = Arrays.asList(
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher");
    private static final long BOOT_WINDOW_MS = 3 * 60 * 1000;

    @Override
    protected void onServiceConnected() {
        // At start-up the home screen can appear before this service does.
        if (SystemClock.elapsedRealtime() < BOOT_WINDOW_MS) openLauncher();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence source = event.getPackageName();
        if (source != null && STOCK_HOMES.contains(source.toString())) openLauncher();
    }

    private void openLauncher() {
        long pausedUntil = Settings.of(this).getLong(Settings.KEEPER_PAUSED_UNTIL, 0);
        if (System.currentTimeMillis() < pausedUntil) return;
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override
    public void onInterrupt() {}
}
