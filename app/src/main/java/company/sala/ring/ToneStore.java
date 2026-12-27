package company.sala.ring;

import android.content.ContentValues;
import android.content.Context;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import java.io.*;

final class ToneStore {
    static Uri install(Context context, File wav, String title, int type) throws Exception {
        if (!Settings.System.canWrite(context)) throw new SecurityException("Allow modifying system settings first.");
        String cleaned = title.replaceAll("[^\\p{L}\\p{N} ._-]", "_").trim();
        if (cleaned.isEmpty()) cleaned = "Ring";
        if (cleaned.length() > 60) cleaned = cleaned.substring(0, 60);
        String folder = switch (type) {
            case RingtoneManager.TYPE_NOTIFICATION -> Environment.DIRECTORY_NOTIFICATIONS;
            case RingtoneManager.TYPE_ALARM -> Environment.DIRECTORY_ALARMS;
            default -> Environment.DIRECTORY_RINGTONES;
        };
        ContentValues values = new ContentValues();
        values.put(MediaStore.Audio.Media.DISPLAY_NAME, cleaned + "-" + System.currentTimeMillis() + ".wav");
        values.put(MediaStore.Audio.Media.TITLE, cleaned);
        values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav");
        values.put(MediaStore.Audio.Media.RELATIVE_PATH, folder + "/Ring");
        values.put(MediaStore.Audio.Media.IS_RINGTONE, type == RingtoneManager.TYPE_RINGTONE ? 1 : 0);
        values.put(MediaStore.Audio.Media.IS_ALARM, type == RingtoneManager.TYPE_ALARM ? 1 : 0);
        values.put(MediaStore.Audio.Media.IS_NOTIFICATION, type == RingtoneManager.TYPE_NOTIFICATION ? 1 : 0);
        values.put(MediaStore.Audio.Media.IS_MUSIC, 0);
        values.put(MediaStore.Audio.Media.IS_PENDING, 1);
        var resolver = context.getContentResolver();
        Uri uri = resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
        if (uri == null) throw new IOException("Could not create ringtone.");
        boolean published = false;
        try {
            try (InputStream in = new FileInputStream(wav);
                 OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) throw new IOException("Could not open ringtone destination.");
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            values.clear();
            values.put(MediaStore.Audio.Media.IS_PENDING, 0);
            if (resolver.update(uri, values, null, null) != 1)
                throw new IOException("Could not publish ringtone.");
            published = true;
            Uri previous = RingtoneManager.getActualDefaultRingtoneUri(context, type);
            RingtoneManager.setActualDefaultRingtoneUri(context, type, uri);
            Uri actual = RingtoneManager.getActualDefaultRingtoneUri(context, type);
            if (!uri.equals(actual))
                throw new IOException("Tone saved, but Android did not confirm the default. Select it in system sound settings.");
            context.getSharedPreferences("tones", Context.MODE_PRIVATE).edit()
                    .putString("previous_" + type, previous == null ? "" : previous.toString()).apply();
            return uri;
        } finally {
            if (!published) resolver.delete(uri, null, null);
        }
    }

    static boolean hasPrevious(Context c, int type) {
        return c.getSharedPreferences("tones", Context.MODE_PRIVATE).contains("previous_" + type);
    }

    static void restore(Context c, int type) throws IOException {
        if (!Settings.System.canWrite(c)) throw new SecurityException("Allow modifying system settings first.");
        var prefs = c.getSharedPreferences("tones", Context.MODE_PRIVATE);
        String value = prefs.getString("previous_" + type, null);
        if (value == null) throw new IOException("No previous sound has been saved.");
        Uri previous = value.isEmpty() ? null : Uri.parse(value);
        RingtoneManager.setActualDefaultRingtoneUri(c, type, previous);
        Uri actual = RingtoneManager.getActualDefaultRingtoneUri(c, type);
        if (!java.util.Objects.equals(actual, previous))
            throw new IOException("Android did not confirm the previous sound was restored.");
        prefs.edit().remove("previous_" + type).apply();
    }
}
