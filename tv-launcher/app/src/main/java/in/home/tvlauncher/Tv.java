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
import android.util.Log;
import android.widget.Toast;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Switches the TV to the Airtel box and changes the box's channel. */
final class Tv {
    private static final String TAG = "EasyTv";
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    // One at a time, so two quick clicks cannot mix up their digits.
    private static final ExecutorService BOX = Executors.newSingleThreadExecutor();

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
            activity.startActivity(new Intent(Intent.ACTION_VIEW,
                    TvContract.buildChannelUriForPassthroughInput(inputId)));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "Cannot switch input", e);
            return false;
        }
    }

    static boolean watch(Activity activity, Channel channel) {
        SharedPreferences settings = Settings.of(activity);
        String input = settings.getString(Settings.HDMI_INPUT, null);
        String host = settings.getString(Settings.BOX_HOST, null);
        if (input == null || host == null) {
            toast(activity, "Setup is not finished. Hold OK on the Setup button.");
            return false;
        }
        if (!showInput(activity, input)) {
            toast(activity, "This TV did not allow switching to HDMI.");
            return false;
        }
        Context app = activity.getApplicationContext();
        BOX.execute(() -> tune(app, channel));
        return true;
    }

    private static void tune(Context app, Channel channel) {
        SharedPreferences settings = Settings.of(app);
        String host = settings.getString(Settings.BOX_HOST, "");
        int firstKey = settings.getInt(Settings.FIRST_KEY, 0);
        boolean pressOk = settings.getBoolean(Settings.PRESS_OK, false);
        try {
            Identity identity = Identity.load(Settings.identityFile(app));
            try {
                BoxRemote.tune(identity, host, channel.number, firstKey, pressOk);
            } catch (IOException first) {
                // The router may have given the box a new address.
                Log.w(TAG, "Box not reached at saved address", first);
                String name = settings.getString(Settings.BOX_NAME, "");
                String moved = BoxFinder.find(app, name).get(name);
                if (moved == null) throw first;
                BoxRemote.tune(identity, moved, channel.number, firstKey, pressOk);
                settings.edit().putString(Settings.BOX_HOST, moved).apply();
            }
        } catch (IOException | GeneralSecurityException e) {
            Log.w(TAG, "Channel change failed", e);
            toast(app, "Airtel box is not answering. Is it switched on?\n"
                    + "ஏர்டெல் பாக்ஸ் ஆன் செய்யப்பட்டுள்ளதா?");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void toast(Context context, String text) {
        Context app = context.getApplicationContext();
        MAIN.post(() -> Toast.makeText(app, text, Toast.LENGTH_LONG).show());
    }
}
