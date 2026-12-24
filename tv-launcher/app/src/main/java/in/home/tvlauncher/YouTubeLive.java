package in.home.tvlauncher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the video that a YouTube channel is broadcasting right now. */
final class YouTubeLive {
    // Tirumala Tirupati Devasthanams' own channels.
    private static final String SVBC_MAIN = "UCS2Y83GD-fc7qqgNW5uj41g";
    private static final String SVBC2_TAMIL = "UCTboTRX74UydvU_cBdm_cCQ";

    private static final int MAX_PAGE = 4 << 20;
    // Only present when the page shows a video. A channel that is not live shows its home page.
    private static final Pattern VIDEO = Pattern.compile(
            "\"currentVideoEndpoint\":\\{.{0,600}?\"watchEndpoint\":\\{\"videoId\":\"([\\w-]{11})\"");

    private YouTubeLive() {}

    /** The channels to try, in order. */
    static String[] tirupati(boolean tamilFirst) {
        return tamilFirst
                ? new String[] {SVBC2_TAMIL, SVBC_MAIN}
                : new String[] {SVBC_MAIN, SVBC2_TAMIL};
    }

    /** Returns the live video's id, or null if the channel is not live. */
    static String find(String channelId) throws IOException {
        URL url = new URL("https://www.youtube.com/channel/" + channelId + "/live");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(6000);
            // The desktop page is the one that names the live video.
            connection.setRequestProperty(
                    "User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36");
            connection.setRequestProperty("Accept-Language", "en");
            if (connection.getResponseCode() != 200) {
                throw new IOException("YouTube answered " + connection.getResponseCode());
            }
            ByteArrayOutputStream page = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[16384];
                int n;
                while (page.size() < MAX_PAGE && (n = in.read(buffer)) > 0) {
                    page.write(buffer, 0, n);
                }
            }
            return parse(new String(page.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            connection.disconnect();
        }
    }

    static String parse(String page) {
        Matcher m = VIDEO.matcher(page);
        return m.find() && page.contains("\"isLive\":true") ? m.group(1) : null;
    }
}
