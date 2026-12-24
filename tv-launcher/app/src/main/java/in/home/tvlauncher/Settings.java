package in.home.tvlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Everything chosen on the setup screen. */
final class Settings {
    static final String HDMI_INPUT = "hdmi_input";
    static final String HDMI_LABEL = "hdmi_label";
    static final String BOX_HOST = "box_host";
    static final String BOX_NAME = "box_name";
    static final String FIRST_KEY = "first_key";
    static final String PRESS_OK = "press_ok";
    static final String KEEPER_PAUSED_UNTIL = "keeper_paused_until";
    static final String LOOK = "look";
    static final String LOADING_SECONDS = "loading_seconds";
    static final String TYPE_TWICE = "type_twice";
    static final String CHANNEL_AT_START = "channel_at_start";
    private static final String LAST_CHANNEL = "last_channel";
    static final String TIRUPATI_TAMIL = "tirupati_tamil";
    private static final String CHANNELS = "channels_hd";

    private Settings() {}

    static SharedPreferences of(Context context) {
        return context.getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    static File identityFile(Context context) {
        return new File(context.getFilesDir(), "remote.p12");
    }

    static List<Channel> channels(Context context) {
        List<Channel> channels = new ArrayList<>();
        String saved = of(context).getString(CHANNELS, null);
        if (saved != null) {
            try {
                JSONArray array = new JSONArray(saved);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject o = array.getJSONObject(i);
                    channels.add(new Channel(
                            o.getString("name"), o.getString("local"), o.getString("number")));
                }
                return channels;
            } catch (JSONException e) {
                channels.clear();
            }
        }
        // From public Airtel listings, late 2026. HD where there is one; none was found for Vasanth.
        channels.add(new Channel("Sun TV", "சன் டிவி", "755"));
        channels.add(new Channel("Vijay TV", "விஜய் டிவி", "759"));
        channels.add(new Channel("Vasanth TV", "வசந்த் டிவி", "771"));
        channels.add(new Channel("K TV", "கே டிவி", "757"));
        return channels;
    }

    static void rememberChannel(Context context, Channel channel) {
        of(context).edit().putString(LAST_CHANNEL, channel.number).apply();
    }

    /** The channel watched last, else the first one shown, else null. */
    static Channel startChannel(Context context) {
        String last = of(context).getString(LAST_CHANNEL, "");
        Channel first = null;
        for (Channel channel : channels(context)) {
            if (channel.number.isEmpty()) continue;
            if (channel.number.equals(last)) return channel;
            if (first == null) first = channel;
        }
        return first;
    }

    static boolean channelAtStart(Context context) {
        SharedPreferences settings = of(context);
        return settings.getBoolean(CHANNEL_AT_START, false)
                && settings.contains(HDMI_INPUT) && settings.contains(BOX_HOST);
    }

    static void saveChannels(Context context, List<Channel> channels) {
        JSONArray array = new JSONArray();
        try {
            for (Channel c : channels) {
                array.put(new JSONObject()
                        .put("name", c.name).put("local", c.localName).put("number", c.number));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        of(context).edit().putString(CHANNELS, array.toString()).apply();
    }
}
