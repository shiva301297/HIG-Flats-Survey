package in.home.tvlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.SystemClock;
import android.provider.Settings.Secure;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Android TV does not let another app become the home screen. So when the normal home screen opens
 * with the Home button, this opens the launcher on top of it. When the TV turns on, it brings back
 * the last channel.
 */
public class HomeKeeperService extends AccessibilityService {
    static final List<String> STOCK_HOMES = Arrays.asList(
            "com.google.android.apps.tv.launcherx",
            "com.mitv.tvhome.atv", // Xiaomi PatchWall, where the Home button leads on some models
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher");
    static final long BOOT_WINDOW_MS = 3 * 60 * 1000;
    // How long the TV's own home screen may take to show up, unasked, after the TV turns on.
    private static final long AFTER_BOOT_MS = 30 * 1000;
    private static final long PAUSE_MS = 10 * 60 * 1000;
    private static final long AFTER_WAKE_MS = 8 * 1000;

    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Without a start channel, leave the TV on whatever it was showing.
            if (Settings.channelAtStart(context)) tvStarted(AFTER_WAKE_MS);
        }
    };

    static boolean isOn(Context context) {
        return enabledServices(context).contains(new ComponentName(context, HomeKeeperService.class));
    }

    /**
     * Some TVs switch accessibility services off by themselves. This switches ours back on, which
     * needs a permission that is granted once over ADB (see README). Returns whether it is on.
     */
    static boolean switchOn(Context context) {
        if (isOn(context)) return true;
        List<ComponentName> services = enabledServices(context);
        services.add(new ComponentName(context, HomeKeeperService.class));
        StringBuilder list = new StringBuilder();
        for (ComponentName service : services) {
            if (list.length() > 0) list.append(':');
            list.append(service.flattenToString());
        }
        ContentResolver resolver = context.getContentResolver();
        try {
            Secure.putString(resolver, Secure.ENABLED_ACCESSIBILITY_SERVICES, list.toString());
            Secure.putInt(resolver, Secure.ACCESSIBILITY_ENABLED, 1);
            return true;
        } catch (SecurityException notGranted) {
            return false;
        }
    }

    private static List<ComponentName> enabledServices(Context context) {
        List<ComponentName> services = new ArrayList<>();
        String list = Secure.getString(
                context.getContentResolver(), Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (list == null) return services;
        for (String name : list.split(":")) {
            ComponentName service = ComponentName.unflattenFromString(name);
            if (service != null) services.add(service);
        }
        return services;
    }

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
        endPause(this);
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

    /** Catches Home itself, so that no other home screen flashes up or stays in front. */
    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        // Xiaomi remotes may send ALL_APPS for their Home button.
        if (key != KeyEvent.KEYCODE_HOME && key != KeyEvent.KEYCODE_ALL_APPS) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            startingUntil = 0; // Someone asked for the buttons, so do not go back to the channel.
            endPause(this); // Home is also the way back from the original home screen.
            openLauncher();
        }
        return true;
    }

    /** Leaves the original home screen alone until Home is pressed, or for ten minutes. */
    static void pause(Context context) {
        Settings.of(context).edit().putLong(Settings.KEEPER_PAUSED_UNTIL,
                System.currentTimeMillis() + PAUSE_MS).apply();
    }

    static void endPause(Context context) {
        Settings.of(context).edit().remove(Settings.KEEPER_PAUSED_UNTIL).apply();
    }

    private boolean isPaused() {
        return System.currentTimeMillis()
                < Settings.of(this).getLong(Settings.KEEPER_PAUSED_UNTIL, 0);
    }

    private void openLauncher() {
        if (isPaused()) return;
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
