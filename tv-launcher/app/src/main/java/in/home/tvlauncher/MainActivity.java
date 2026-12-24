package in.home.tvlauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.util.List;

/** The home screen: one big button per channel, and one for Tirupati live. */
public class MainActivity extends Activity {
    private static final int COLUMNS = 3;
    private static final String YOUTUBE_TV = "com.google.android.youtube.tv";

    private LinearLayout page;
    private TextView opening;
    /** Set by the home keeper when the TV has just started; numbers each start. */
    static final String EXTRA_START = "start";
    private static int lastStart;
    private static long lastStartAt;
    private boolean visible;
    /** Changes whenever an opening message starts or ends, so that late results are ignored. */
    private int attempt;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(40), dp(24), dp(40), dp(20));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page);
        root.addView(scroll);
        opening = new TextView(this);
        opening.setBackgroundColor(Color.BLACK);
        opening.setTextColor(Color.WHITE);
        opening.setTextSize(44);
        opening.setGravity(Gravity.CENTER);
        opening.setVisibility(View.GONE);
        root.addView(opening, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        if (state != null) {
            getIntent().removeExtra(EXTRA_START);
        } else if (getIntent().hasCategory(Intent.CATEGORY_HOME) && lastStart == 0
                && SystemClock.elapsedRealtime() < HomeKeeperService.BOOT_WINDOW_MS) {
            // Chosen as the TV's home app, so Android itself opened this at start-up.
            getIntent().putExtra(EXTRA_START, 1);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        HomeKeeperService.switchOn(this);
        int start = getIntent().getIntExtra(EXTRA_START, 0);
        getIntent().removeExtra(EXTRA_START);
        if (start != 0) showStartChannel(start);
    }

    private void showStartChannel(int start) {
        Channel channel = Settings.startChannel(this);
        if (channel == null || !Settings.channelAtStart(this)) return;
        long now = SystemClock.elapsedRealtime();
        if (start == lastStart || lastStartAt != 0 && now - lastStartAt < 20000) {
            // Two parts of the start-up led here, so the channel is already being set.
            Tv.showInput(this, Settings.of(this).getString(Settings.HDMI_INPUT, ""));
            return;
        }
        lastStart = start;
        lastStartAt = now;
        showOpening(channel.localName, channel.name, 5000);
        if (!Tv.watchAtStart(this, channel)) hideOpening();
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
        // This is the home screen, so there is nothing to go back to.
        hideOpening();
    }

    private void build() {
        page.removeAllViews();
        LinearLayout row = null;
        int count = 0;
        View first = null;
        List<Channel> channels = Settings.channels(this);
        for (Channel channel : channels) {
            if (channel.number.isEmpty()) continue;
            if (count % COLUMNS == 0) row = addRow(130);
            View tile = tile(channel.localName, channel.name, 0xFF1D4E89);
            tile.setOnClickListener(v -> {
                if (busy()) return;
                showOpening(channel.localName, channel.name, 5000);
                if (!Tv.watch(this, channel)) hideOpening();
            });
            row.addView(tile, cell(1));
            if (first == null) first = tile;
            count++;
        }
        // Keep the last row's buttons the same size as the others.
        if (count % COLUMNS != 0) row.addView(new View(this), cell(COLUMNS - count % COLUMNS));

        View tirupati = tile("திருப்பதி நேரலை", "Tirupati Live", 0xFF9A3412);
        tirupati.setOnClickListener(v -> openTirupati());
        addRow(130).addView(tirupati, cell(1));

        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.END | Gravity.BOTTOM);
        TextView setup = new TextView(this);
        setup.setText("Setup (hold OK)");
        setup.setTextSize(14);
        setup.setTextColor(0xFFB0B0B0);
        setup.setPadding(dp(14), dp(6), dp(14), dp(6));
        setup.setFocusable(true);
        setup.setBackground(tileBackground(0xFF222222));
        // A long press keeps the settings out of the way of accidental clicks.
        setup.setOnLongClickListener(v -> {
            startActivity(new Intent(this, SetupActivity.class));
            return true;
        });
        footer.addView(setup);
        page.addView(footer, new LinearLayout.LayoutParams(-1, 0, 1));
        // Before the window is attached Android assumes a touch screen and ignores focus requests.
        View start = first != null ? first : tirupati;
        start.post(start::requestFocus);
    }

    private void openTirupati() {
        if (busy()) return;
        Tv.cancelPending();
        int current = showOpening("திருப்பதி நேரலை", "Tirupati Live", 30000);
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
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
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

    private int showOpening(String localName, String name, long timeoutMs) {
        opening.setText(localName + "\n" + name + "\n\nதிறக்கிறது… Opening…");
        opening.setVisibility(View.VISIBLE);
        int current = ++attempt;
        Tv.MAIN.postDelayed(() -> {
            if (current == attempt) hideOpening();
        }, timeoutMs);
        return current;
    }

    private void hideOpening() {
        attempt++;
        opening.setVisibility(View.GONE);
    }

    private LinearLayout addRow(int height) {
        LinearLayout row = new LinearLayout(this);
        page.addView(row, new LinearLayout.LayoutParams(-1, dp(height)));
        return row;
    }

    private LinearLayout.LayoutParams cell(int weight) {
        // Margins count towards a cell's width, so a spanning cell lines up with those above it.
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        params.setMargins(dp(8), dp(8), dp(8), dp(8));
        return params;
    }

    private View tile(String localName, String name, int color) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setFocusable(true);
        tile.setBackground(tileBackground(color));
        tile.setContentDescription(name);
        if (!localName.isEmpty()) tile.addView(label(localName, 32));
        tile.addView(label(name, localName.isEmpty() ? 32 : 22));
        tile.setOnFocusChangeListener((v, focused) ->
                v.animate().scaleX(focused ? 1.05f : 1).scaleY(focused ? 1.05f : 1)
                        .setDuration(120));
        return tile;
    }

    private TextView label(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(Color.WHITE);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine();
        return view;
    }

    private StateListDrawable tileBackground(int color) {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(color);
        focused.setCornerRadius(dp(14));
        focused.setStroke(dp(6), 0xFFFFD54F);
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(color);
        normal.setCornerRadius(dp(14));
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, focused);
        states.addState(new int[0], normal);
        return states;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
