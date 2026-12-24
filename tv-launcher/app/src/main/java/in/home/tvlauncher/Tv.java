package in.home.tvlauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Switches the TV to the Airtel box and changes the box's channel. */
final class Tv {
    private static final String TAG = "EasyTv";
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    // One at a time, so two quick clicks cannot mix up their digits.
    private static final ExecutorService BOX = Executors.newSingleThreadExecutor();

    // After a power cut, the box and the Wi-Fi need a few minutes to come back.
    private static final long START_PATIENCE_MS = 3 * 60 * 1000;
    private static final long IDLE_SCREEN_MS = 2 * 60 * 1000;
    private static volatile long lastTunedAt;
    private static final AtomicInteger LATEST = new AtomicInteger();

    private Tv() {}

    static List<TvInputInfo> hdmiInputs(Context context) {
        List<TvInputInfo> inputs = new ArrayList<>();
        TvInputManager manager =
                (TvInputManager) context.getSystemService(Context.TV_INPUT_SERVICE);
        if (manager == null) return inputs;
        for (TvInputInfo input : manager.getTvInputList()) {
            if (input.isPassthroughInput()) inputs.add(input);
        }
        return inputs;
    }

    static boolean showInput(Activity activity, String inputId) {
        try {
            // In its own task, so that Home always leads back to the buttons and not to the picture.
            activity.startActivity(new Intent(Intent.ACTION_VIEW,
                    TvContract.buildChannelUriForPassthroughInput(inputId))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "Cannot switch input", e);
            return false;
        }
    }

    static boolean watch(Activity activity, Channel channel) {
        return watch(activity, channel, 0);
    }

    /** Shows a channel when the TV starts, and keeps trying while the box is still starting. */
    static boolean watchAtStart(Activity activity, Channel channel) {
        return watch(activity, channel, START_PATIENCE_MS);
    }

    private static boolean watch(Activity activity, Channel channel, long patienceMs) {
        SharedPreferences settings = Settings.of(activity);
        String input = settings.getString(Settings.HDMI_INPUT, null);
        String host = settings.getString(Settings.BOX_HOST, null);
        if (input == null || host == null) {
            toast(activity, "Open Settings and finish the Airtel box section first.");
            return false;
        }
        if (!showInput(activity, input)) {
            toast(activity, "This TV did not allow switching to HDMI.");
            return false;
        }
        Context app = activity.getApplicationContext();
        Settings.rememberChannel(app, channel);
        int request = LATEST.incrementAndGet();
        long giveUpAt = SystemClock.elapsedRealtime() + patienceMs;
        BOX.execute(() -> tune(app, channel, request, giveUpAt));
        return true;
    }

    /** Drops a channel change that is still waiting for the box. */
    static void cancelPending() {
        LATEST.incrementAndGet();
    }

    private static void tune(Context app, Channel channel, int request, long giveUpAt) {
        try {
            while (request == LATEST.get()) {
                try {
                    tuneOnce(app, channel, request);
                    lastTunedAt = SystemClock.elapsedRealtime();
                    return;
                } catch (IOException | GeneralSecurityException e) {
                    Log.w(TAG, "Channel change failed", e);
                    if (SystemClock.elapsedRealtime() >= giveUpAt) {
                        toast(app, "Airtel box is not answering. Is it switched on?\n"
                                + "ஏர்டெல் பாக்ஸ் ஆன் செய்யப்பட்டுள்ளதா?");
                        return;
                    }
                }
                Thread.sleep(3000);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void tuneOnce(Context app, Channel channel, int request)
            throws IOException, GeneralSecurityException, InterruptedException {
        SharedPreferences settings = Settings.of(app);
        String host = settings.getString(Settings.BOX_HOST, "");
        BoxRemote.Entry entry = new BoxRemote.Entry();
        entry.number = channel.number;
        entry.firstKey = settings.getInt(Settings.FIRST_KEY, 0);
        entry.pressOk = settings.getBoolean(Settings.PRESS_OK, false);
        // Straight after another channel change, the idle screen cannot be showing.
        boolean recent = lastTunedAt != 0
                && SystemClock.elapsedRealtime() - lastTunedAt < IDLE_SCREEN_MS;
        entry.twice = settings.getBoolean(Settings.TYPE_TWICE, true) && !recent;
        entry.stillWanted = () -> request == LATEST.get();
        Identity identity = Identity.load(Settings.identityFile(app));
        try {
            BoxRemote.tune(identity, host, entry);
        } catch (IOException first) {
            // The router may have given the box a new address.
            Log.w(TAG, "Box not reached at saved address", first);
            String name = settings.getString(Settings.BOX_NAME, "");
            String moved = BoxFinder.find(app, name).get(name);
            if (moved == null || moved.equals(host)) throw first;
            BoxRemote.tune(identity, moved, entry);
            settings.edit().putString(Settings.BOX_HOST, moved).apply();
        }
    }

    /** Shows the TV's own home screen. It is named directly, as this app may be the home app. */
    static void showOriginalHome(Activity activity) {
        Startup.cancel();
        HomeKeeperService.pause(activity);
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        for (String app : HomeKeeperService.STOCK_HOMES) {
            try {
                activity.startActivity(new Intent(home).setPackage(app));
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                Log.i(TAG, "No home screen in " + app);
            }
        }
        HomeKeeperService.endPause(activity);
        toast(activity, "The original home screen was not found on this TV.");
    }

    static void toast(Context context, String text) {
        Context app = context.getApplicationContext();
        MAIN.post(() -> Toast.makeText(app, text, Toast.LENGTH_LONG).show());
    }
}
