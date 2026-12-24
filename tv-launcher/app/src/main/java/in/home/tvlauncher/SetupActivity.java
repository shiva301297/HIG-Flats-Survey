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
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One-time setup, done by a family member. */
public class SetupActivity extends Activity {
    private static final int[] FIRST_KEYS = {0, BoxRemote.KEY_TV, BoxRemote.KEY_HOME};
    private static final String[] FIRST_KEY_NAMES = {"nothing", "the Live TV key", "the Home key"};

    // Static because the code is read off the box's picture, which takes this screen away.
    private static BoxRemote.Pairing pairing;
    private static String pairingHost;
    private static String pairingName;

    private LinearLayout list;
    private SharedPreferences settings;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = Settings.of(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(32 * getResources().getDisplayMetrics().density);
        list.setPadding(pad, pad, pad, pad);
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
        list.removeAllViews();
        heading("1. Airtel HDMI input");
        String input = settings.getString(Settings.HDMI_INPUT, null);
        row("Choose input: " + settings.getString(Settings.HDMI_LABEL, "not chosen"),
                this::chooseInput);
        if (input != null) row("Test: show this input", () -> showInput(input));

        heading("2. Airtel box on Wi-Fi");
        row("Find and pair box: " + settings.getString(Settings.BOX_NAME, "not paired"),
                this::findBoxes);
        row("Enter the box's IP address instead", this::askAddress);
        if (pairing != null) {
            if (input != null) row("Look at the code on the Airtel picture", () -> showInput(input));
            row("Type the code", this::askCode);
        }

        heading("3. Channels (OK to change, no number = hidden)");
        List<Channel> channels = Settings.channels(this);
        for (int i = 0; i < channels.size(); i++) {
            Channel c = channels.get(i);
            int index = i;
            row(c.name + "  " + (c.number.isEmpty() ? "(hidden)" : c.number),
                    () -> editChannel(index));
        }
        row("Add a channel", () -> editChannel(channels.size()));
        boolean tamil = settings.getBoolean(Settings.TIRUPATI_TAMIL, false);
        row("Tirupati Live: " + (tamil ? "Tamil (SVBC2)" : "main channel (SVBC)"), () -> {
            settings.edit().putBoolean(Settings.TIRUPATI_TAMIL, !tamil).apply();
            build();
        });

        heading("4. If channels do not change");
        int key = 0;
        for (int i = 0; i < FIRST_KEYS.length; i++) {
            if (FIRST_KEYS[i] == settings.getInt(Settings.FIRST_KEY, 0)) key = i;
        }
        int nextKey = FIRST_KEYS[(key + 1) % FIRST_KEYS.length];
        row("Before the number, press " + FIRST_KEY_NAMES[key], () -> {
            settings.edit().putInt(Settings.FIRST_KEY, nextKey).apply();
            build();
        });
        boolean ok = settings.getBoolean(Settings.PRESS_OK, false);
        row("After the number, press " + (ok ? "OK" : "nothing"), () -> {
            settings.edit().putBoolean(Settings.PRESS_OK, !ok).apply();
            build();
        });

        heading("5. Always show Easy TV");
        boolean atStart = settings.getBoolean(Settings.CHANNEL_AT_START, true);
        row("When the TV turns on, show " + (atStart ? "the last channel" : "Easy TV"), () -> {
            settings.edit().putBoolean(Settings.CHANNEL_AT_START, !atStart).apply();
            build();
        });
        row("Always show: " + (HomeKeeperService.switchOn(this)
                        ? "ON" : "OFF. Open Accessibility settings to switch on Easy TV"),
                () -> open(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
        row("If the switch turns itself off: open app info, allow restricted settings", () -> {
            try {
                startActivity(new Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
            } catch (ActivityNotFoundException e) {
                message("This TV does not have that settings page.");
            }
        });
        row("Use the normal home screen for 10 minutes", () -> {
            settings.edit().putLong(Settings.KEEPER_PAUSED_UNTIL,
                    System.currentTimeMillis() + 10 * 60 * 1000).apply();
            openNormalHome();
        });
        row("Open TV settings", () -> open(android.provider.Settings.ACTION_SETTINGS));
        row("Done", this::finish);
    }

    private void openNormalHome() {
        // Named directly, because this app may itself be the home app.
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (String app : HomeKeeperService.STOCK_HOMES) {
            try {
                startActivity(new Intent(home).setPackage(app));
                return;
            } catch (ActivityNotFoundException e) {
                // Try the next one.
            }
        }
        message("The normal home screen was not found. Use \"Open TV settings\" instead.");
    }

    private void heading(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(20);
        view.setTextColor(0xFFFFD54F);
        view.setPadding(0, 24, 0, 8);
        list.addView(view);
    }

    private void row(String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(18);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setOnClickListener(v -> action.run());
        list.addView(button);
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
        for (int i = 0; i < names.length; i++) {
            names[i] = String.valueOf(inputs.get(i).loadLabel(this));
        }
        new AlertDialog.Builder(this).setTitle("Which input is the Airtel box?")
                .setItems(names, (d, i) -> {
                    settings.edit().putString(Settings.HDMI_INPUT, inputs.get(i).getId())
                            .putString(Settings.HDMI_LABEL, names[i]).apply();
                    build();
                }).show();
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
        new AlertDialog.Builder(this).setTitle("Which one is the Airtel box?")
                .setItems(names.toArray(new String[0]),
                        (d, i) -> startPairing(names.get(i), boxes.get(names.get(i))))
                .show();
    }

    private void askAddress() {
        EditText address = field("IP address, for example 192.168.1.20", "",
                InputType.TYPE_CLASS_PHONE);
        new AlertDialog.Builder(this).setTitle("Airtel box address").setView(address)
                .setPositiveButton("Pair", (d, w) -> {
                    String host = address.getText().toString().trim();
                    if (!host.isEmpty()) startPairing(host, host);
                }).show();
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
        EditText code = field("Code on the Airtel picture", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                        | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        new AlertDialog.Builder(this).setTitle("Pairing code").setView(code)
                .setPositiveButton("Pair", (d, w) -> finishPairing(code.getText().toString()))
                .show();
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
        EditText name = field("Name", channel.name, InputType.TYPE_CLASS_TEXT);
        EditText number = field("Channel number on the Airtel box", channel.number,
                InputType.TYPE_CLASS_NUMBER);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.addView(name);
        form.addView(number);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(isNew ? "Add a channel" : channel.name).setView(form)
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
        dialog.show();
    }

    private EditText field(String hint, String value, int type) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setInputType(type);
        field.setText(value);
        return field;
    }

    private AlertDialog message(String text) {
        return new AlertDialog.Builder(this).setMessage(text).setPositiveButton("OK", null).show();
    }
}
