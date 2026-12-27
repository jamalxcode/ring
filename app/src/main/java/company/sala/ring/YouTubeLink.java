package company.sala.ring;

import java.net.URI;
import java.util.Locale;

/** Restrict imports to one ordinary YouTube video. Reject playlists, channels and other URLs. */
final class YouTubeLink {
    private YouTubeLink() {}

    static String canonical(String input) {
        try {
            URI url = new URI(input.trim());
            if (!"https".equalsIgnoreCase(url.getScheme()) || url.getUserInfo() != null
                    || url.getHost() == null || (url.getPort() != -1 && url.getPort() != 443)) return null;
            String host = url.getHost().toLowerCase(Locale.ROOT);
            String path = url.getPath();
            String id = null;
            if (host.equals("youtu.be")) {
                if (path != null && path.matches("/[A-Za-z0-9_-]{11}/?")) id = path.substring(1, 12);
            } else if (host.equals("youtube.com") || host.equals("www.youtube.com") ||
                    host.equals("m.youtube.com") || host.equals("music.youtube.com")) {
                if ("/watch".equals(path) && url.getRawQuery() != null) {
                    for (String parameter : url.getRawQuery().split("&")) {
                        if (!parameter.startsWith("v=")) continue;
                        if (id != null) return null;
                        id = parameter.substring(2);
                    }
                } else if (path != null && path.matches("/(shorts|live|embed)/[A-Za-z0-9_-]{11}/?")) {
                    id = path.split("/")[2];
                }
            }
            return id != null && id.matches("[A-Za-z0-9_-]{11}")
                    ? "https://www.youtube.com/watch?v=" + id : null;
        } catch (Exception ignored) { return null; }
    }
}
