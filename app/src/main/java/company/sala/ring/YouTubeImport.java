package company.sala.ring;

import android.content.Context;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.ffmpeg.FFmpeg;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import kotlin.Unit;

/** Embedded importer. Only invoked following an explicit permitted-download confirmation. */
final class YouTubeImport {
    private static final long MAX_BYTES = 250L * 1024 * 1024;
    private YouTubeImport() {}

    static void initialize(Context context) throws Exception {
        YoutubeDL.getInstance().init(context.getApplicationContext());
        FFmpeg.getInstance().init(context.getApplicationContext());
    }

    static String fromConfirmedLink(Context context, String input, File target, JobControl job, java.util.function.BiConsumer<Integer,Integer> progressUpdate) throws Exception {
        String url = YouTubeLink.canonical(input);
        if (url == null) throw new IOException("Use a single HTTPS YouTube video link.");
        job.check();
        YoutubeDL engine = YoutubeDL.getInstance();
        initialize(context);
        job.check();

        // Each import uses a private, unpredictable directory. No shared storage permissions.
        File work = Files.createTempDirectory(context.getCacheDir().toPath(), "ring-yt-").toFile();
        String processId = "ring-" + UUID.randomUUID();
        AtomicBoolean running = new AtomicBoolean(true);
        AtomicReference<String> exceeded = new AtomicReference<>();
        Runnable stop = () -> {try{engine.destroyProcessById(processId);}catch(RuntimeException ignored){}};
        Thread watchdog = new Thread(() -> {
            while (running.get()) {
                try {
                    job.check();
                    // Cap partial files too, even when the source did not advertise its size.
                    if (totalSize(work) > MAX_BYTES * 2) {
                        exceeded.compareAndSet(null, "Media is too large (250 MiB limit).");
                        stop.run();
                    }
                } catch (IOException canceled) { stop.run(); }
                catch (RuntimeException ignored) { /* try again on the next poll */ }
                try { Thread.sleep(250); } catch (InterruptedException done) { return; }
            }
        }, "ring-media-limit");
        watchdog.setDaemon(true);
        try {
            YoutubeDLRequest request = new YoutubeDLRequest(url);
            request.addOption("--ignore-config");
            request.addOption("--no-playlist");
            request.addOption("--no-cache-dir");
            request.addOption("--socket-timeout", "15");
            request.addOption("--retries", "1");
            request.addOption("--fragment-retries", "1");
            request.addOption("--max-filesize", "250M");
            request.addOption("--match-filters", "!is_live & duration <= 28800");
            request.addOption("--extract-audio");
            request.addOption("--audio-format", "mp3");
            request.addOption("--audio-quality", "192K");
            request.addOption("--output", new File(work, "audio.%(ext)s").getAbsolutePath());
            request.addOption("--no-simulate");
            request.addOption("--print", "after_move:%(title)s");
            job.setAbort(stop);
            job.check();
            watchdog.start();
            // Do not display raw downloader output (it may contain private URLs). Report measured download progress only.
            int[] last={-2};boolean[] processing={false};progressUpdate.accept(0,-1);
            var response = engine.execute(request, processId, (progress, eta, line) -> {
                if(!processing[0]&&line!=null&&(line.startsWith("[ExtractAudio]")||line.startsWith("[Merger]"))){processing[0]=true;progressUpdate.accept(1,-1);}
                if(!processing[0]&&progress>=0&&progress<=100){int pc=(int)Math.round(progress);if(pc>=last[0]+2||pc==100&&last[0]!=100){last[0]=pc;progressUpdate.accept(0,pc);}}
                return Unit.INSTANCE;
            });
            if (exceeded.get() != null) throw new IOException(exceeded.get());
            job.check();
            File audio = new File(work, "audio.mp3");
            if (!audio.isFile() || audio.length() == 0) throw new IOException("No downloadable audio was returned.");
            if (audio.length() > MAX_BYTES) throw new IOException("Media is too large (250 MiB limit).");
            Files.move(audio.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            job.check();
            String[] titles = response.getOut().trim().split("\\R");
            String title = titles[titles.length - 1].replaceAll("[\\p{Cntrl}]", " ").trim();
            if (title.isEmpty()) title = "YouTube audio";
            return title.substring(0, Math.min(title.length(), 150)) + ".mp3";
        } catch (Exception failure) {
            if (exceeded.get() != null) throw new IOException(exceeded.get());
            job.check();
            // Do not expose download URLs, tokens or raw extraction errors in the UI.
            throw new IOException("The permitted YouTube download could not complete. Try a saved file.", failure);
        } finally {
            running.set(false);
            watchdog.interrupt();
            job.clearAbort();
            try { watchdog.join(1000); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            remove(work);
        }
    }

    private static long totalSize(File directory) {
        long total = 0;
        File[] contents = directory.listFiles();
        if (contents != null) for (File item : contents) total += item.isDirectory() ? totalSize(item) : item.length();
        return total;
    }
    /** Called only by the serial import worker at startup, before a new import. */
    static void cleanupAbandoned(Context context){
        File[] entries=context.getCacheDir().listFiles();
        if(entries!=null)for(File entry:entries)
            if(entry.getName().startsWith("ring-yt-"))remove(entry);
    }
    private static void remove(File file) {
        if (file.isDirectory()&&!Files.isSymbolicLink(file.toPath())) {
            File[] contents = file.listFiles();
            if (contents != null) for (File item : contents) remove(item);
        }
        file.delete();
    }
}
