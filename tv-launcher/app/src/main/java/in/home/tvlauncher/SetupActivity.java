package in.home.tvlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.tv.TvInputInfo;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.net.ConnectException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One-time setup, done by a family member. */
public class SetupActivity extends Activity {
    private static final int[] LOADING = {0, 2, 4, 6, 8, 10};
    private static final int[] FIRST_KEYS = {0, BoxRemote.KEY_TV, BoxRemote.KEY_HOME};
    private static final String[] FIRST_KEY_NAMES = {"Nothing", "Live TV", "Home"};

    // Static because the code is read off the box's picture, which takes this screen away.
    private static BoxRemote.Pairing pairing;
    private static String pairingHost;
    private static String pairingName;

    private LinearLayout list;
    private int selected = 3; // The first row, after the title, divider and a heading.
    private SharedPreferences settings;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Startup.cancel();
        settings = Settings.of(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(this, 120), Ui.dp(this, 28), Ui.dp(this, 120), Ui.dp(this, 28));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private void build() {
        Ui.prepare(this);
        // Rebuilding must not lose the place in the list.
        View focused = list.getFocusedChild();
        if (focused != null) selected = list.indexOfChild(focused);
        list.removeAllViews();
        TextView title = Ui.label(this, "Easy TV settings", 30, true);
        list.addView(title);
        list.addView(new DividerView(this), new LinearLayout.LayoutParams(-1, Ui.dp(this, 26)));

        String input = settings.getString(Settings.HDMI_INPUT, null);
        String box = settings.getString(Settings.BOX_NAME, null);
        heading("Airtel box");
        row("HDMI input", settings.getString(Settings.HDMI_LABEL, "Not chosen"), this::chooseInput);
        if (input != null) row("Test the HDMI input", "", () -> showInput(input));
        row("Pair over Wi-Fi", box == null ? "Not paired" : box, this::findBoxes);
        if (pairing != null) {
            if (input != null) row("See the code on the Airtel picture", "", () -> showInput(input));
            row("Type the code", "", this::askCode);
        }
        row("Pair using an IP address", "", this::askAddress);

        heading("Channels");
        List<Channel> channels = Settings.channels(this);
        for (int i = 0; i < channels.size(); i++) {
            Channel c = channels.get(i);
            int index = i;
            row(c.name, c.number.isEmpty() ? "Hidden" : c.number, () -> editChannel(index));
        }
        row("Add a channel", "", () -> editChannel(channels.size()));
        option("Tirupati Live", Settings.TIRUPATI_TAMIL, false, "Tamil (SVBC2)", "Main (SVBC)");

        heading("Home button and start-up");
        row("Always show Easy TV", HomeKeeperService.switchOn(this) ? "On" : "Off",
                () -> open(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
        option("When the TV turns on", Settings.CHANNEL_AT_START, false, "Last channel", "Easy TV");
        row("Always show does not stay on?", "Fix it", this::explainFix);
        row("Start-up report", "Take a photo of this", () -> message(Startup.report(this)));
        row("Allow restricted settings", "If the TV offers it", this::openAppInfo);

        heading("Appearance");
        String[] looks = new String[Look.values().length];
        for (int i = 0; i < looks.length; i++) looks[i] = Look.values()[i].title;
        int look = Ui.look.ordinal();
        row("Theme", looks[look], () -> Ui.choose(this, "Theme", looks, look, i -> {
            settings.edit().putString(Settings.LOOK, Look.values()[i].name()).apply();
            build();
        }));

        int seconds = settings.getInt(Settings.LOADING_SECONDS, 4);
        String[] waits = new String[LOADING.length];
        int wait = -1;
        for (int i = 0; i < waits.length; i++) {
            waits[i] = LOADING[i] + " seconds";
            if (LOADING[i] == seconds) wait = i;
        }
        int chosen = wait;
        row("Loading screen after the number is typed", seconds + " seconds", () ->
                Ui.choose(this, "Loading screen after the number is typed", waits, chosen, i -> {
                    settings.edit().putInt(Settings.LOADING_SECONDS, LOADING[i]).apply();
                    build();
                }));

        heading("If the wrong channel opens");
        option("Type the number twice", Settings.TYPE_TWICE, true, "On", "Off");
        option("Press OK after the number", Settings.PRESS_OK, false, "On", "Off");
        int key = 0;
        for (int i = 0; i < FIRST_KEYS.length; i++) {
            if (FIRST_KEYS[i] == settings.getInt(Settings.FIRST_KEY, 0)) key = i;
        }
        int current = key;
        row("Press before the number", FIRST_KEY_NAMES[key], () ->
                Ui.choose(this, "Press before the number", FIRST_KEY_NAMES, current, i -> {
                    settings.edit().putInt(Settings.FIRST_KEY, FIRST_KEYS[i]).apply();
                    build();
                }));

        heading("TV");
        row("Open TV settings", "", () -> open(android.provider.Settings.ACTION_SETTINGS));
        row("Close settings", "", this::finish);

        View target = list.getChildAt(Math.min(selected, list.getChildCount() - 1));
        target.post(target::requestFocus);
    }

    private void option(String title, String key, boolean normal, String on, String off) {
        boolean value = settings.getBoolean(key, normal);
        row(title, value ? on : off, () ->
                Ui.choose(this, title, new String[] {on, off}, value ? 0 : 1, i -> {
                    settings.edit().putBoolean(key, i == 0).apply();
                    build();
                }));
    }

    private void explainFix() {
        Ui.show(new AlertDialog.Builder(this).setTitle("Fix Always show")
                .setMessage("Easy TV can fix this itself. Do these once:\n\n"
                        + "1. In TV settings, open System, then About.\n"
                        + "2. Press OK on \"Android TV OS build\" 7 times.\n"
                        + "3. Go back to System, open Developer options and turn on "
                        + "USB debugging.\n"
                        + "4. Come back here and choose Fix now. When the TV asks to allow "
                        + "debugging, choose Always allow, then Allow.")
                .setPositiveButton("Fix now", (d, w) -> fixAlwaysShow())
                .setNegativeButton("Open TV settings",
                        (d, w) -> open(android.provider.Settings.ACTION_SETTINGS)));
    }

    private void fixAlwaysShow() {
        AlertDialog wait = message("Fixing. If the TV asks to allow debugging, choose Allow.");
        new Thread(() -> {
            String result = runFix();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                wait.dismiss();
                build();
                message(result);
            });
        }).start();
    }

    private String runFix() {
        String app = getPackageName();
        LocalAdb adb;
        try {
            adb = new LocalAdb(
                    Identity.load(Settings.identityFile(this)), LocalAdb.PORT, 90 * 1000);
        } catch (LocalAdb.NotAllowed e) {
            return "The TV was not given permission. Choose Fix now again, then Allow.";
        } catch (ConnectException e) {
            return "USB debugging is not on, or this TV does not offer it to apps. Turn on USB "
                    + "debugging in Developer options, restart the TV and try again.";
        } catch (IOException | GeneralSecurityException e) {
            return "Could not connect to the TV's debugging service: " + e.getMessage();
        }
        try (LocalAdb open = adb) {
            open.run("pm grant " + app + " android.permission.WRITE_SECURE_SETTINGS");
            // These help on some TVs and do not exist on others, so failing is fine.
            for (String extra : new String[] {
                    "appops set " + app + " ACCESS_RESTRICTED_SETTINGS allow",
                    "cmd deviceidle whitelist +" + app,
                    "appops set " + app + " SYSTEM_ALERT_WINDOW allow",
                    "appops set " + app + " AUTO_START allow",
                    "cmd package set-home-activity " + app + "/.MainActivity"}) {
                try {
                    open.run(extra);
                } catch (IOException e) {
                    Log.w("EasyTv", "Skipped: " + extra, e);
                }
            }
            HomeKeeperService.switchOn(this);
            Thread.sleep(3000); // Some TVs switch it off again at once.
        } catch (IOException e) {
            return "The TV refused the fix: " + e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return HomeKeeperService.isOn(this)
                ? "Fixed. Always show is on. Now turn the TV off and on to try it.\n\n"
                        + (Startup.isHomeApp(this)
                                ? "Easy TV is now this TV's home app."
                                : "This TV did not accept Easy TV as its home app, so it may not "
                                        + "open when the TV turns on.")
                : "Permission was given, but this TV switched Always show off again.";
    }

    private void openAppInfo() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)));
        } catch (ActivityNotFoundException e) {
            message("This TV does not have that settings page.");
        }
    }

    private void heading(String text) {
        TextView view = Ui.label(this, text, 20, true);
        view.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 6));
        list.addView(view);
    }

    private void row(String title, String value, Runnable action) {
        list.addView(Ui.row(this, title, value, action));
    }

    private void open(String action) {
        try {
            startActivity(new Intent(action));
        } catch (ActivityNotFoundException e) {
            message("This TV does not have that settings page.");
        }
    }

    private void showInput(String input) {
        if (!Tv.showInput(this, input)) message("This TV did not allow switching to that input.");
    }

    private void chooseInput() {
        List<TvInputInfo> inputs = Tv.hdmiInputs(this);
        if (inputs.isEmpty()) {
            message("This TV does not list its HDMI inputs to apps.");
            return;
        }
        String[] names = new String[inputs.size()];
        String saved = settings.getString(Settings.HDMI_INPUT, null);
        int current = -1;
        for (int i = 0; i < names.length; i++) {
            if (inputs.get(i).getId().equals(saved)) current = i;
            names[i] = String.valueOf(inputs.get(i).loadLabel(this));
        }
        Ui.choose(this, "Which input is the Airtel box?", names, current, i -> {
            settings.edit().putString(Settings.HDMI_INPUT, inputs.get(i).getId())
                    .putString(Settings.HDMI_LABEL, names[i]).apply();
            build();
        });
    }

    private void findBoxes() {
        AlertDialog wait = message("Looking for the box…");
        new Thread(() -> {
            try {
                Map<String, String> boxes = BoxFinder.find(this, null);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    wait.dismiss();
                    chooseBox(boxes);
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();
    }

    private void chooseBox(Map<String, String> boxes) {
        if (boxes.isEmpty()) {
            message("No box found. Check that the Airtel box is on and uses the same Wi-Fi as "
                    + "this TV.");
            return;
        }
        List<String> names = new ArrayList<>(boxes.keySet());
        Ui.choose(this, "Which one is the Airtel box?", names.toArray(new String[0]), -1,
                i -> startPairing(names.get(i), boxes.get(names.get(i))));
    }

    private void askAddress() {
        EditText address = Ui.field(this, "", InputType.TYPE_CLASS_PHONE);
        Ui.show(new AlertDialog.Builder(this).setTitle("Airtel box address")
                .setView(Ui.form(this, "IP address, for example 192.168.1.20", address))
                .setPositiveButton("Pair", (d, w) -> {
                    String host = address.getText().toString().trim();
                    if (!host.isEmpty()) startPairing(host, host);
                }));
    }

    private void startPairing(String name, String host) {
        AlertDialog wait = message("Connecting to " + name + "…");
        BoxRemote.Pairing old = pairing;
        pairing = null;
        new Thread(() -> {
            BoxRemote.Pairing started = null;
            String error = null;
            try {
                if (old != null) old.close();
                started = new BoxRemote.Pairing(
                        Identity.load(Settings.identityFile(this)), host);
            } catch (IOException | GeneralSecurityException e) {
                error = "Could not start pairing: " + e.getMessage();
            }
            BoxRemote.Pairing result = started;
            String problem = error;
            runOnUiThread(() -> {
                pairing = result;
                pairingHost = host;
                pairingName = name;
                if (isDestroyed()) return;
                wait.dismiss();
                build();
                message(problem != null ? problem
                        : "The Airtel box now shows a 6-character code. Look at it, come back "
                                + "here, then choose \"Type the code\".");
            });
        }).start();
    }

    private void askCode() {
        EditText code = Ui.field(this, "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                        | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        Ui.show(new AlertDialog.Builder(this).setTitle("Pairing code")
                .setView(Ui.form(this, "6-character code on the Airtel picture", code))
                .setPositiveButton("Pair", (d, w) -> finishPairing(code.getText().toString())));
    }

    private void finishPairing(String code) {
        BoxRemote.Pairing current = pairing;
        if (current == null) return;
        new Thread(() -> {
            String result;
            boolean over = true;
            try {
                if (current.finish(code)) {
                    settings.edit().putString(Settings.BOX_HOST, pairingHost)
                            .putString(Settings.BOX_NAME, pairingName).apply();
                    result = "Paired. Go back and try Sun TV.";
                } else {
                    result = "That code does not match. Check it and type it again.";
                    over = false;
                }
            } catch (IOException | GeneralSecurityException e) {
                result = "Pairing failed, please start it again: " + e.getMessage();
            }
            if (over) {
                try {
                    current.close();
                } catch (IOException ignored) {
                    // Already finished with it.
                }
            }
            String text = result;
            boolean finished = over;
            runOnUiThread(() -> {
                if (finished && pairing == current) pairing = null;
                if (isDestroyed()) return;
                build();
                message(text);
            });
        }).start();
    }

    private void editChannel(int index) {
        List<Channel> channels = Settings.channels(this);
        boolean isNew = index >= channels.size();
        Channel channel = isNew ? new Channel("", "", "") : channels.get(index);
        EditText name = Ui.field(this, channel.name, InputType.TYPE_CLASS_TEXT);
        EditText number = Ui.field(this, channel.number, InputType.TYPE_CLASS_NUMBER);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(isNew ? "Add a channel" : channel.name)
                .setView(Ui.form(this, "Name", name,
                        "Channel number on the Airtel box (leave empty to hide)", number))
                .setPositiveButton("Save", (d, w) -> {
                    String newName = name.getText().toString().trim();
                    if (newName.isEmpty()) return;
                    if (!newName.equals(channel.name)) channel.localName = "";
                    channel.name = newName;
                    channel.number = number.getText().toString().replaceAll("[^0-9]", "");
                    if (isNew) channels.add(channel);
                    Settings.saveChannels(this, channels);
                    build();
                });
        if (!isNew) {
            dialog.setNegativeButton("Remove", (d, w) -> {
                channels.remove(index);
                Settings.saveChannels(this, channels);
                build();
            });
        }
        Ui.show(dialog);
    }

    private AlertDialog message(String text) {
        return Ui.show(new AlertDialog.Builder(this).setMessage(text).setPositiveButton("OK", null));
    }
}
