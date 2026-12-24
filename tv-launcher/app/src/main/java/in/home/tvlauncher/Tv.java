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

    /** Replaced in tests. */
    interface Box {
        void tune(Identity identity, String host, BoxRemote.Entry entry)
                throws IOException, InterruptedException;
    }

    static Box box = BoxRemote::tune;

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

    /** Whether the HDMI input and the box have been set up. Says what to do if not. */
    static boolean isReady(Context context) {
        SharedPreferences settings = Settings.of(context);
        if (settings.contains(Settings.HDMI_INPUT) && settings.contains(Settings.BOX_HOST)) {
            return true;
        }
        toast(context, "Open Settings and finish the Airtel box section first.");
        return false;
    }

    /**
     * Changes the box's channel while the TV still shows something else.
     *
     * @param atStart keeps trying for a while, as the box may still be starting too
     * @param done runs once the channel has had time to load, or cannot be changed
     */
    static void tuneThen(Context context, Channel channel, boolean atStart, Runnable done) {
        Context app = context.getApplicationContext();
        Settings.rememberChannel(app, channel);
        int request = LATEST.incrementAndGet();
        long giveUpAt = SystemClock.elapsedRealtime() + (atStart ? START_PATIENCE_MS : 0);
        BOX.execute(() -> {
            boolean tuned = tune(app, channel, request, giveUpAt);
            long loading = Settings.of(app).getInt(Settings.LOADING_SECONDS, 4) * 1000L;
            MAIN.postDelayed(() -> {
                if (request == LATEST.get()) done.run();
            }, tuned ? loading : 0);
        });
    }

    static boolean showAirtel(Activity activity) {
        String input = Settings.of(activity).getString(Settings.HDMI_INPUT, "");
        if (showInput(activity, input)) return true;
        toast(activity, "This TV did not allow switching to HDMI.");
        return false;
    }

    /** Drops a channel change that is still waiting for the box. */
    static void cancelPending() {
        LATEST.incrementAndGet();
    }

    /** Returns whether the number was typed. */
    private static boolean tune(Context app, Channel channel, int request, long giveUpAt) {
        try {
            while (request == LATEST.get()) {
                try {
                    tuneOnce(app, channel, request);
                    lastTunedAt = SystemClock.elapsedRealtime();
                    return true;
                } catch (IOException | GeneralSecurityException | RuntimeException e) {
                    Log.w(TAG, "Channel change failed", e);
                    if (SystemClock.elapsedRealtime() >= giveUpAt) {
                        toast(app, "Airtel box is not answering. Is it switched on?\n"
                                + "ஏர்டெல் பாக்ஸ் ஆன் செய்யப்பட்டுள்ளதா?");
                        return false;
                    }
                }
                Thread.sleep(3000);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return false;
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
            box.tune(identity, host, entry);
        } catch (IOException first) {
            // The router may have given the box a new address.
            Log.w(TAG, "Box not reached at saved address", first);
            String name = settings.getString(Settings.BOX_NAME, "");
            String moved = BoxFinder.find(app, name).get(name);
            if (moved == null || moved.equals(host)) throw first;
            box.tune(identity, moved, entry);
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
