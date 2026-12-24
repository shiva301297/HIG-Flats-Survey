package in.home.tvlauncher;

import android.annotation.TargetApi;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Opens the launcher when the TV turns on.
 *
 * <p>Some Xiaomi TVs force-stop every added app when they go to standby, which also takes away the
 * accessibility service. Only the chosen home app is started again. So there are several ways in
 * here, and whichever comes first wins: the home app role, the accessibility service, the screen
 * turning on, and the end of start-up.
 */
final class Startup {
    static final long BOOT_WINDOW_MS = 3 * 60 * 1000;
    // How long the TV's own home screen may take to show up, unasked, after the TV turns on.
    static final long AFTER_BOOT_MS = 60 * 1000;
    static final long AFTER_WAKE_MS = 20 * 1000;
    private static final long[] RETRY_MS = {3000, 8000, 15000, 25000, 40000, 55000};
    private static final String LOG = "startup_log";
    private static final int LOG_LINES = 14;

    private static int current;
    private static long until;
    private static int shown;
    private static long shownAt;

    private Startup() {}

    static void begin(Context context, String reason, long settleMs) {
        log(context, reason);
        if (isStarting()) return; // Another way in was faster.
        int start = next();
        until = SystemClock.elapsedRealtime() + settleMs;
        HomeKeeperService.endPause(context);
        openLauncher(context);
        // A TV that is still starting may ignore the first attempt, or put its own home screen on top.
        Context app = context.getApplicationContext();
        for (long delay : RETRY_MS) {
            Tv.MAIN.postDelayed(() -> {
                if (start == current && isStarting() && !isInPlace(app)) openLauncher(app);
            }, delay);
        }
    }

    private static boolean isInPlace(Context context) {
        // The start channel covers the launcher, so then it is enough that it was shown.
        return Settings.channelAtStart(context) ? shown == current : MainActivity.isVisible();
    }

    /** Someone used the remote. From now on, nothing may open by itself. */
    static void cancel() {
        until = 0;
    }

    /** For when Android itself opened the launcher as the home app. */
    static int beginAsHomeApp(Context context) {
        if (!isStarting()) {
            next();
            until = SystemClock.elapsedRealtime() + AFTER_WAKE_MS;
        }
        log(context, "Opened as home app");
        return current;
    }

    private static int next() {
        current = Math.max(current + 1, (int) (SystemClock.elapsedRealtime() / 1000) + 1);
        return current;
    }

    private static boolean isStarting() {
        return SystemClock.elapsedRealtime() < until;
    }

    /** Returns whether this is the first time that the launcher shows since the TV turned on. */
    static boolean markShown(Context context, int start) {
        long now = SystemClock.elapsedRealtime();
        boolean again = start == shown || shownAt != 0 && now - shownAt < AFTER_WAKE_MS;
        shown = start;
        shownAt = now;
        if (again) return false;
        log(context, "Easy TV shown");
        return true;
    }

    static void openLauncher(Context context) {
        Intent intent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (isStarting()) intent.putExtra(MainActivity.EXTRA_START, current);
        try {
            context.startActivity(intent);
        } catch (RuntimeException e) {
            log(context, "Opening failed: " + e.getMessage());
        }
    }

    /** Whether the TV just started, or stopped this app when it went to standby. */
    static boolean isFreshStart(Context context) {
        return SystemClock.elapsedRealtime() < BOOT_WINDOW_MS || wasForceStopped(context);
    }

    private static boolean wasForceStopped(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false;
        List<ApplicationExitInfo> exits = exits(context, 1);
        return !exits.isEmpty()
                && exits.get(0).getReason() == ApplicationExitInfo.REASON_USER_REQUESTED;
    }

    @TargetApi(Build.VERSION_CODES.R)
    private static List<ApplicationExitInfo> exits(Context context, int count) {
        return context.getSystemService(ActivityManager.class)
                .getHistoricalProcessExitReasons(context.getPackageName(), 0, count);
    }

    static synchronized void log(Context context, String event) {
        Log.i("EasyTv", event);
        SharedPreferences settings = Settings.of(context);
        String time = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        String[] lines = (time + "  " + event + "\n" + settings.getString(LOG, "")).split("\n");
        StringBuilder kept = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, LOG_LINES); i++) {
            kept.append(lines[i]).append('\n');
        }
        // Written at once, because the TV may stop the app a moment later.
        settings.edit().putString(LOG, kept.toString()).commit();
    }

    /** Everything needed to see why the launcher did or did not open. Newest events first. */
    static String report(Context context) {
        StringBuilder text = new StringBuilder();
        text.append(Build.MODEL).append(", Android ").append(Build.VERSION.RELEASE);
        text.append("\nHome app: ").append(homeApp(context));
        text.append("\nAlways show: ").append(HomeKeeperService.isOn(context) ? "on" : "off")
                .append(HomeKeeperService.isRunning() ? ", running" : ", not running");
        text.append("\nMay open by itself: ")
                .append(android.provider.Settings.canDrawOverlays(context) ? "yes" : "no");
        text.append("\nPower button setting: ").append(powerAction(context));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            text.append("\nLast stopped by:");
            SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss", Locale.ROOT);
            for (ApplicationExitInfo exit : exits(context, 2)) {
                text.append("\n  ").append(time.format(new Date(exit.getTimestamp())))
                        .append("  ").append(exit.getReason()).append(' ')
                        .append(exit.getDescription());
            }
        }
        return text.append("\n\n").append(Settings.of(context).getString(LOG, "")).toString();
    }

    static boolean isHomeApp(Context context) {
        return context.getPackageName().equals(homeApp(context));
    }

    private static String homeApp(Context context) {
        ResolveInfo home = context.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY);
        return home == null ? "none" : home.activityInfo.packageName;
    }

    private static String powerAction(Context context) {
        try {
            return android.provider.Settings.System.getString(
                    context.getContentResolver(), "mitv.short.power.action");
        } catch (RuntimeException e) {
            return "not readable";
        }
    }
}
