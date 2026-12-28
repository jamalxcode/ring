package company.sala.ring;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.StrictMode;
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeStreamLinkHandlerFactory;

/**
 * Developer-only, offline compatibility probe. It invokes no stream acquisition,
 * provider requests, authentication or download APIs. All IDs are synthetic.
 */
public final class NewPipeProbeInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        StrictMode.ThreadPolicy previous = StrictMode.getThreadPolicy();
        try {
            // The only library operations under test are local URL/ID parsing.
            StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder().detectNetwork().penaltyDeath().build());
            String id = "RINGtest001";
            var parser = YoutubeStreamLinkHandlerFactory.getInstance();
            for (String candidate : new String[] {
                    "https://www.youtube.com/watch?v=" + id,
                    "https://youtu.be/" + id,
                    "https://m.youtube.com/shorts/" + id,
                    "https://music.youtube.com/watch?v=" + id
            }) {
                String canonical = YouTubeLink.canonical(candidate);
                check(canonical != null, "Ring rejected a synthetic supported URL");
                check(id.equals(parser.getId(canonical)), "NewPipe parser changed the synthetic ID");
                check(canonical.equals(parser.getUrl(id)), "Canonical output mismatch");
            }
            // Ring's own allowlist remains authoritative; library parsing is not used to
            // expand accepted hosts, schemes, playlists, authentication or access.
            for (String candidate : new String[] {
                    "http://www.youtube.com/watch?v=" + id,
                    "https://example.invalid/watch?v=" + id,
                    "https://www.youtube.com/playlist?list=RINGtest001",
                    "https://www.youtube.com.evil.invalid/watch?v=" + id
            }) {
                check(YouTubeLink.canonical(candidate) == null, "Unsafe URL accepted");
            }
            result.putString("NEWPIPE_OFFLINE_PROBE", "PASS");
            result.putString("ANDROID_API", String.valueOf(android.os.Build.VERSION.SDK_INT));
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("NEWPIPE_OFFLINE_PROBE", "FAIL");
            result.putString("stack", android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        } finally {
            StrictMode.setThreadPolicy(previous);
        }
    }
}
