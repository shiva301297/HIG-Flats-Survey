package in.home.tvlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** Colours and controls shared by both screens. Turmeric always and only means "selected". */
final class Ui {
    static final int PEACOCK = 0xFF0B3B3C;
    static final int PEACOCK_LIGHT = 0xFF155354;
    static final int KUMKUM = 0xFFA3262A;
    static final int TURMERIC = 0xFFFFC22E;
    static final int JASMINE = 0xFFFFF6DF;
    static final int INK = 0xFF1E1400;

    private static final int[] FOCUSED = {android.R.attr.state_focused};
    private static final int[] OTHER = {};

    private Ui() {}

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static Drawable surface(Context context, int color, int radius) {
        StateListDrawable states = new StateListDrawable();
        states.addState(FOCUSED, filled(context, TURMERIC, radius));
        states.addState(OTHER, filled(context, color, radius));
        return states;
    }

    private static GradientDrawable filled(Context context, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radius));
        return shape;
    }

    static ColorStateList inkWhenFocused() {
        return new ColorStateList(new int[][] {FOCUSED, OTHER}, new int[] {INK, JASMINE});
    }

    /** Text that changes colour together with the focusable view it sits in. */
    static TextView label(Context context, String text, int size, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(inkWhenFocused());
        view.setDuplicateParentStateEnabled(true);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    static LinearLayout row(Context context, String title, String value, Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 18), dp(context, 11), dp(context, 18), dp(context, 11));
        row.setMinimumHeight(dp(context, 50));
        row.setFocusable(true);
        row.setBackground(surface(context, PEACOCK_LIGHT, 8));
        row.setOnClickListener(v -> action.run());
        row.setContentDescription(value.isEmpty() ? title : title + ", " + value);
        row.addView(label(context, title, 18, false), new LinearLayout.LayoutParams(0, -2, 1));
        if (!value.isEmpty()) {
            TextView end = label(context, value, 18, true);
            end.setPadding(dp(context, 20), 0, 0, 0);
            end.setMaxWidth(dp(context, 360));
            row.addView(end);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(context, 3), 0, dp(context, 3));
        row.setLayoutParams(params);
        return row;
    }

    /** A list to pick from. The current choice is ticked and selected first. */
    static AlertDialog choose(
            Activity activity, String title, String[] names, int current, IntConsumer picked) {
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 20);
        list.setPadding(pad, pad / 2, pad, pad / 2);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(list);
        AlertDialog[] dialog = new AlertDialog[1];
        for (int i = 0; i < names.length; i++) {
            int index = i;
            list.addView(row(activity, names[i], i == current ? "✓" : "", () -> {
                dialog[0].dismiss();
                picked.accept(index);
            }));
        }
        dialog[0] = show(new AlertDialog.Builder(activity).setTitle(title).setView(scroll)
                .setNegativeButton("Cancel", null));
        View first = list.getChildAt(Math.max(current, 0));
        if (first != null) first.post(first::requestFocus);
        return dialog[0];
    }

    static AlertDialog show(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.show();
        Context context = dialog.getContext();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(filled(context, PEACOCK, 12));
        }
        int[] buttons = {DialogInterface.BUTTON_POSITIVE, DialogInterface.BUTTON_NEGATIVE};
        for (int which : buttons) {
            Button button = dialog.getButton(which);
            if (button == null) continue;
            button.setAllCaps(false);
            button.setTextSize(18);
            button.setTextColor(inkWhenFocused());
            button.setBackground(surface(context, PEACOCK_LIGHT, 8));
            button.setPadding(dp(context, 24), 0, dp(context, 24), 0);
            LinearLayout.LayoutParams params =
                    (LinearLayout.LayoutParams) button.getLayoutParams();
            params.setMarginStart(dp(context, 10));
            button.setLayoutParams(params);
        }
        // Start on the main button, unless there is something to fill in or pick from.
        Button main = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        if (main != null && dialog.findViewById(android.R.id.edit) == null) {
            main.post(main::requestFocus);
        }
        return dialog;
    }

    static EditText field(Context context, String value, int type) {
        EditText field = new EditText(context);
        field.setId(android.R.id.edit);
        field.setInputType(type);
        field.setText(value);
        field.setTextSize(20);
        field.setTextColor(inkWhenFocused());
        field.setBackground(surface(context, PEACOCK_LIGHT, 8));
        field.setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10));
        return field;
    }

    /** Puts a visible name above each field, since a hint disappears once something is typed. */
    static LinearLayout form(Context context, Object... namesAndFields) {
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, 24);
        form.setPadding(pad, pad / 3, pad, pad / 3);
        for (int i = 0; i < namesAndFields.length; i += 2) {
            TextView name = label(context, (String) namesAndFields[i], 16, false);
            name.setPadding(0, dp(context, 10), 0, dp(context, 6));
            form.addView(name);
            form.addView((View) namesAndFields[i + 1], new LinearLayout.LayoutParams(-1, -2));
        }
        return form;
    }
}
