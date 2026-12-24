package in.home.tvlauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.util.Log;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** The home screen: one big button per channel, and one for Tirupati live. */
public class MainActivity extends Activity {
    private static final int COLUMNS = 2;
    private static final String YOUTUBE_TV = "com.google.android.youtube.tv";

    private LinearLayout page;
    // How long the loading screen waits for a box that does not answer.
    private static final long LOADING_LIMIT_MS = 45 * 1000;
    private LinearLayout opening;
    private TextView openingText;
    /** Set by the home keeper when the TV has just started; numbers each start. */
    static final String EXTRA_START = "start";
    private final Runnable checkKeeper =
            () -> HomeKeeperService.restartIfStuck(getApplicationContext());
    private static boolean visible;

    static boolean isVisible() {
        return visible;
    }

    /** Changes whenever an opening message starts or ends, so that late results are ignored. */
    private int attempt;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(40), dp(18), dp(40), dp(18));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
        opening = new LinearLayout(this);
        opening.setOrientation(LinearLayout.VERTICAL);
        opening.setGravity(Gravity.CENTER);
        openingText = new TextView(this);
        openingText.setTextSize(44);
        openingText.setGravity(Gravity.CENTER);
        opening.addView(openingText);
        LinearLayout.LayoutParams spinner = new LinearLayout.LayoutParams(dp(72), dp(72));
        spinner.topMargin = dp(36);
        opening.addView(new ProgressBar(this), spinner);
        opening.setVisibility(View.GONE);
        root.addView(opening, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        if (state != null) {
            getIntent().removeExtra(EXTRA_START);
        } else if (getIntent().hasCategory(Intent.CATEGORY_HOME) && !getIntent().hasExtra(EXTRA_START)
                && Startup.isFreshStart(this)) {
            getIntent().putExtra(EXTRA_START, Startup.beginAsHomeApp(this));
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (!intent.hasExtra(EXTRA_START) && busy()) {
            // Home was pressed while loading.
            Tv.cancelPending();
            hideOpening();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        HomeKeeperService.switchOn(this);
        HomeKeeperService.endPause(this);
        Tv.MAIN.removeCallbacks(checkKeeper);
        Tv.MAIN.postDelayed(checkKeeper, 4000);
        // The TV may restart its home app while going to standby. Do not wake the Airtel box then.
        if (!getSystemService(PowerManager.class).isInteractive()) return;
        int start = getIntent().getIntExtra(EXTRA_START, 0);
        getIntent().removeExtra(EXTRA_START);
        if (start != 0) showStart(start);
    }

    private void showStart(int start) {
        boolean first = Startup.markShown(this, start);
        Channel channel = Settings.startChannel(this);
        if (channel == null || !Settings.channelAtStart(this)) return;
        if (!first) {
            // The normal home screen came up late and covered the picture. The channel is already set.
            if (!busy()) Tv.showAirtel(this);
            return;
        }
        play(channel, true);
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        hideOpening();
        build();
    }

    @Override
    protected void onStop() {
        visible = false;
        hideOpening();
        super.onStop();
    }

    @Override
    public void onBackPressed() {
        // This is the home screen, so there is nothing to go back to except a loading screen.
        if (busy()) Tv.cancelPending();
        hideOpening();
    }

    private void build() {
        Ui.prepare(this);
        opening.setBackground(Ui.background());
        openingText.setTextColor(Ui.look.text);
        ((ProgressBar) opening.getChildAt(1))
                .setIndeterminateTintList(ColorStateList.valueOf(Ui.look.selected));
        page.removeAllViews();
        page.addView(header());
        page.addView(new DividerView(this), new LinearLayout.LayoutParams(-1, dp(22)));

        LinearLayout columns = new LinearLayout(this);
        page.addView(columns, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(grid);
        columns.addView(scroll, new LinearLayout.LayoutParams(0, -1, 2));

        View start = null;
        LinearLayout row = null;
        int count = 0;
        for (Channel channel : Settings.channels(this)) {
            if (channel.number.isEmpty()) continue;
            if (count % COLUMNS == 0) {
                row = new LinearLayout(this);
                grid.addView(row, new LinearLayout.LayoutParams(-1, dp(174)));
            }
            View tile = tile(channel.localName, channel.name, null);
            tile.setOnClickListener(v -> {
                if (busy()) return;
                Startup.cancel();
                play(channel, false);
            });
            row.addView(tile, cell());
            if (start == null) start = tile;
            count++;
        }
        if (count % COLUMNS != 0) row.addView(new View(this), cell());

        View tirupati = tile("திருப்பதி", "Tirupati Live", new TempleView(this));
        tirupati.setOnClickListener(v -> openTirupati());
        LinearLayout side = new LinearLayout(this);
        side.addView(tirupati, cell());
        LinearLayout.LayoutParams sideSize = new LinearLayout.LayoutParams(0, dp(348), 1);
        columns.addView(side, sideSize);

        LinearLayout footer = new LinearLayout(this);
        TextView original = footerButton("Original home screen");
        original.setOnClickListener(v -> Tv.showOriginalHome(this));
        footer.addView(original);
        TextView setup = footerButton("Settings");
        setup.setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));
        footer.addView(setup);
        LinearLayout.LayoutParams corner = new LinearLayout.LayoutParams(-2, -2);
        corner.gravity = Gravity.END;
        page.addView(footer, corner);

        // Before the window is attached Android assumes a touch screen and ignores focus requests.
        View first = start != null ? start : tirupati;
        first.post(first::requestFocus);
    }

    private TextView footerButton(String text) {
        TextView button = Ui.label(this, text, 17, false);
        button.setDuplicateParentStateEnabled(false);
        button.setPadding(dp(22), dp(10), dp(22), dp(10));
        button.setFocusable(true);
        button.setBackground(Ui.surface(this, Ui.look.panel));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.setMargins(dp(8), 0, dp(8), 0);
        button.setLayoutParams(params);
        return button;
    }

    private View header() {
        Locale tamil = new Locale("ta", "IN");
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), 0, dp(8), 0);
        String date = new SimpleDateFormat("EEEE, d MMMM", tamil).format(new Date());
        TextView dayText = Ui.label(this, date, 26, false);
        header.addView(dayText, new LinearLayout.LayoutParams(0, -2, 1));
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("h:mm");
        time.setTextSize(40);
        time.setTextColor(Ui.look.text);
        time.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(time);
        return header;
    }

    /** Keeps the loading screen up while the box changes channel, then shows the box's picture. */
    private void play(Channel channel, boolean atStart) {
        if (!Tv.isReady(this)) return;
        int current = showOpening(channel.localName, channel.name, LOADING_LIMIT_MS,
                this::showPicture);
        Tv.tuneThen(this, channel, atStart, () -> {
            // At start, the normal home screen may have covered the loading screen.
            boolean covered = atStart && !visible && Startup.isStarting();
            if (covered || visible && current == attempt) showPicture();
        });
    }

    private void showPicture() {
        // The loading screen stays until the picture covers it, so the buttons do not flash up.
        attempt++;
        if (!Tv.showAirtel(this)) {
            hideOpening();
            return;
        }
        int current = attempt;
        Tv.MAIN.postDelayed(() -> {
            if (current == attempt) hideOpening();
        }, 5000);
    }

    /** While loading, only Back works, so that a second click cannot press a hidden button. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (busy() && event.getKeyCode() != KeyEvent.KEYCODE_BACK && !event.isSystem()) return true;
        return super.dispatchKeyEvent(event);
    }

    private void openTirupati() {
        if (busy()) return;
        Startup.cancel();
        Tv.cancelPending();
        int current = showOpening("திருப்பதி நேரலை", "Tirupati Live", 30000,
                this::hideOpening);
        String[] channels = YouTubeLive.tirupati(
                Settings.of(this).getBoolean(Settings.TIRUPATI_TAMIL, false));
        new Thread(() -> {
            // If nothing is live, show the channel's page instead.
            String link = "https://www.youtube.com/channel/" + channels[0];
            for (String channel : channels) {
                try {
                    String video = YouTubeLive.find(channel);
                    if (video != null) {
                        link = "https://www.youtube.com/watch?v=" + video;
                        break;
                    }
                } catch (IOException e) {
                    Log.w("EasyTv", "Live lookup failed", e);
                }
            }
            String target = link;
            runOnUiThread(() -> {
                if (visible && current == attempt) openYouTube(target);
            });
        }).start();
    }

    private void openYouTube(String link) {
        // In its own task, so that Home always leads back to the buttons and not to YouTube.
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(link))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(new Intent(intent).setPackage(YOUTUBE_TV));
        } catch (ActivityNotFoundException noTvApp) {
            try {
                startActivity(intent);
            } catch (ActivityNotFoundException e) {
                hideOpening();
                Tv.toast(this, "YouTube is not installed on this TV.");
            }
        }
    }

    private boolean busy() {
        return opening.getVisibility() == View.VISIBLE;
    }

    private int showOpening(String localName, String name, long timeoutMs,
            Runnable onTimeout) {
        openingText.setText(localName + "\n" + name + "\n\nதிறக்கிறது… Opening…");
        opening.setVisibility(View.VISIBLE);
        int current = ++attempt;
        Tv.MAIN.postDelayed(() -> {
            if (current == attempt) onTimeout.run();
        }, timeoutMs);
        return current;
    }

    private void hideOpening() {
        attempt++;
        opening.setVisibility(View.GONE);
    }

    private LinearLayout.LayoutParams cell() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
        params.setMargins(dp(8), dp(8), dp(8), dp(8));
        return params;
    }

    private View tile(String localName, String name, View picture) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.START | Gravity.BOTTOM);
        tile.setPadding(dp(34), dp(28), dp(26), dp(28));
        tile.setFocusable(true);
        tile.setBackground(new PanelDrawable(this, Ui.look.panel, true, picture == null));
        tile.setContentDescription(name);
        if (picture != null) {
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, 0, 1);
            size.bottomMargin = dp(10);
            tile.addView(picture, size);
        }
        boolean hasLocal = !localName.isEmpty();
        if (hasLocal) tile.addView(tileLabel(localName, 34, true));
        tile.addView(tileLabel(name, hasLocal ? 22 : 34, !hasLocal));
        tile.setOnFocusChangeListener((v, focused) ->
                v.animate().scaleX(focused ? 1.03f : 1).scaleY(focused ? 1.03f : 1)
                        .setDuration(120));
        return tile;
    }

    private TextView tileLabel(String text, int size, boolean bold) {
        TextView label = Ui.label(this, text, size, bold);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        return label;
    }

    private int dp(float value) {
        return Ui.dp(this, value);
    }
}
