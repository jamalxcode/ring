package company.sala.ring;

import android.content.ContentResolver;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.database.Cursor;
import java.io.*;
import java.net.*;
import java.util.Locale;

final class MediaImport {
    private static final long MAX_BYTES = 250L * 1024 * 1024;

    static String displayName(ContentResolver resolver, Uri uri) {
        try (Cursor c = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        } catch (Exception ignored) {}
        return "Imported audio";
    }

    static boolean isYouTube(String text) {
        try {
            String host = new URI(text).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            return host.equals("youtu.be") || host.equals("youtube.com") ||
                    host.endsWith(".youtube.com") || host.equals("youtube-nocookie.com") ||
                    host.endsWith(".youtube-nocookie.com") || host.equals("googlevideo.com") ||
                    host.endsWith(".googlevideo.com");
        } catch (Exception e) { return false; }
    }

    static void fromUri(ContentResolver resolver, Uri uri, File target) throws IOException {
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()))
            throw new IOException("Choose a media file through Android's file picker.");
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open the selected file.");
            copy(in, target);
        }
    }

    /** Only directly hosted, user-owned or public-domain media; never extract streaming pages. */
    static void fromDirectUrl(String text, File target) throws Exception {
        URI uri = new URI(text);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null ||
                uri.getUserInfo() != null || isYouTube(text))
            throw new IOException("Use a direct HTTPS link to your own or public-domain media.");
        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        try {
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "audio/*, video/*, application/octet-stream");
            if (connection.getResponseCode() != 200)
                throw new IOException("The link did not return a direct media file (HTTP " +
                        connection.getResponseCode() + "). Redirects are not followed.");
            String mime = connection.getContentType();
            mime = mime == null ? "" : mime.toLowerCase(Locale.ROOT).split(";")[0].trim();
            if (!mime.startsWith("audio/") && !mime.startsWith("video/") &&
                    !mime.equals("application/octet-stream"))
                throw new IOException("The link points to a webpage or unsupported content, not a media file.");
            if (connection.getContentLengthLong() > MAX_BYTES)
                throw new IOException("File is larger than 250 MB.");
            try (InputStream in = connection.getInputStream()) { copy(in, target); }
        } finally { connection.disconnect(); }
    }

    private static void copy(InputStream in, File target) throws IOException {
        long total = 0;
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(target))) {
            byte[] bytes = new byte[65536];
            int n;
            while ((n = in.read(bytes)) != -1) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("Import canceled.");
                total += n;
                if (total > MAX_BYTES) throw new IOException("File is larger than 250 MB.");
                out.write(bytes, 0, n);
            }
            if (total == 0) throw new IOException("The media file is empty.");
        }
    }
}
