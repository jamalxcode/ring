package company.sala.ring;

import android.content.Context;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import kotlin.Unit;

/** Imports permitted, single-file audio only. Android's native decoder makes the final WAV. */
final class YouTubeImport {
    private static final long MAX_BYTES = 250L * 1024 * 1024;
    private static final String PREFIX="RING_TITLE:";
    private static final Set<String> EXTENSIONS=new java.util.HashSet<>(java.util.Arrays.asList("m4a","webm","mp3","opus","ogg","aac","wav","flac"));
    enum Kind { ENGINE, NETWORK, UNAVAILABLE, NO_AUDIO, STORAGE, OTHER }
    static final class Failure extends IOException {
        final Kind kind;
        Failure(Kind kind){super(safeDetail(kind)+" (engine "+EngineBundle.VERSION+")");this.kind=kind;}
    }
    private YouTubeImport() {}

    static void initialize(Context context) throws Exception {
        EngineBundle.ensure(context.getApplicationContext());
        YoutubeDL.getInstance().init(context.getApplicationContext());
        // FFmpeg is deliberately not initialized or packaged. The selected direct
        // audio stream is decoded on-device by Android instead.
    }

    static String fromConfirmedLink(Context context,String input,File target,JobControl job,
                                    java.util.function.BiConsumer<Integer,Integer> progressUpdate)throws Exception{
        String url=YouTubeLink.canonical(input);
        if(url==null)throw new IOException("Use a single HTTPS YouTube video link.");
        return executeAudio(context,new YoutubeDLRequest(url),target,job,progressUpdate);
    }

    /** Package-private so instrumentation can exercise the exact pipeline with synthetic local metadata. */
    static String executeAudio(Context context,YoutubeDLRequest request,File target,JobControl job,
                               java.util.function.BiConsumer<Integer,Integer> progressUpdate)throws Exception{
        job.check();
        try{progressUpdate.accept(0,-1);initialize(context);}
        catch(Exception|LinkageError failure){job.check();throw new Failure(Kind.ENGINE);}
        job.check();
        YoutubeDL engine=YoutubeDL.getInstance();
        File work;
        try{work=Files.createTempDirectory(context.getCacheDir().toPath(),"ring-yt-").toFile();}
        catch(IOException e){throw new Failure(Kind.STORAGE);}
        String processId="ring-"+UUID.randomUUID();
        AtomicBoolean running=new AtomicBoolean(true);
        AtomicReference<Failure> exceeded=new AtomicReference<>();
        Runnable stop=()->{try{engine.destroyProcessById(processId);}catch(RuntimeException ignored){}};
        Thread watchdog=new Thread(()->{
            while(running.get()){
                try{
                    job.check();
                    if(totalSize(work)>MAX_BYTES){
                        exceeded.compareAndSet(null,new Failure(Kind.STORAGE));
                        stop.run();
                    }
                }catch(IOException canceled){stop.run();}
                catch(RuntimeException ignored){}
                try{Thread.sleep(250);}catch(InterruptedException done){return;}
            }
        },"ring-media-limit");
        watchdog.setDaemon(true);
        try{
            request.addOption("--ignore-config");
            request.addOption("--no-playlist");
            request.addOption("--no-cache-dir");
            request.addOption("--socket-timeout","15");
            request.addOption("--retries","1");
            request.addOption("--fragment-retries","1");
            request.addOption("--max-filesize","250M");
            request.addOption("--match-filters","!is_live & duration <= 28800");
            // Prefer a complete HTTPS audio-only file. Do not select manifests, segmented
            // streams, encrypted formats, or combined media that require external conversion.
            request.addOption("--format",directAudioFormat());
            request.addOption("--fixup","never");
            request.addOption("--no-simulate");
            request.addOption("--progress");
            request.addOption("--newline");
            request.addOption("--output",new File(work,"audio.%(ext)s").getAbsolutePath());
            request.addOption("--print","after_move:"+PREFIX+"%(title)s");
            job.setAbort(stop);job.check();watchdog.start();
            int[] last={-2};
            var response=engine.execute(request,processId,(progress,eta,line)->{
                if(progress>=0&&progress<=100){int pc=Math.min(99,Math.round(progress));if(pc>=last[0]+2){last[0]=pc;progressUpdate.accept(0,pc);}}
                return Unit.INSTANCE;
            });
            if(exceeded.get()!=null)throw new IOException("Media is too large (250 MiB limit).");
            job.check();
            File audio=completedFile(work);
            if(audio==null)throw new Failure(Kind.NO_AUDIO);
            if(audio.length()>MAX_BYTES)throw new IOException("Media is too large (250 MiB limit).");
            progressUpdate.accept(1,-1);
            try{Files.move(audio.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);}
            catch(IOException e){throw new Failure(Kind.STORAGE);}
            job.check();
            return title(response.getOut())+"."+extension(audio);
        }catch(Exception e){
            if(exceeded.get()!=null)throw new IOException("Media is too large (250 MiB limit).");
            job.check();
            if(e instanceof Failure failure)throw failure;
            if(e.getMessage()!=null&&e.getMessage().contains("250 MiB"))throw new IOException("Media is too large (250 MiB limit).");
            // Never disclose provider URLs, signed query parameters, cookies or raw output.
            throw new Failure(classify(e.getMessage()));
        }finally{
            running.set(false);watchdog.interrupt();job.clearAbort();
            try{watchdog.join(1000);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}
            remove(work);
        }
    }

    static String directAudioFormat(){
        StringBuilder formats=new StringBuilder();
        for(String ext:new String[]{"m4a","webm","mp3","opus","ogg","aac","wav","flac"}){
            if(formats.length()>0)formats.append('/');
            formats.append("bestaudio[protocol=https][ext=").append(ext).append(']');
        }
        return formats.toString();
    }
    static Kind classify(String message){
        String m=message==null?"":message.toLowerCase(Locale.ROOT);
        if(m.contains("requested format")||m.contains("no video formats")||m.contains("no formats")||
                m.contains("no downloadable")||m.contains("unavailable format")||m.contains("does not pass filter"))return Kind.NO_AUDIO;
        if(m.contains("private")||m.contains("not available")||m.contains("unavailable")||m.contains("sign in")||
                m.contains("login")||m.contains("age")&&m.contains("restrict")||m.contains("403")||
                m.contains("401")||m.contains("drm")||m.contains("copyright")||m.contains("members-only")||
                m.contains("not a bot")||m.contains("forbidden"))return Kind.UNAVAILABLE;
        if(m.contains("429")||m.contains("timed out")||m.contains("connection")||m.contains("certificate")||
                m.contains("network")||m.contains("name resolution")||m.contains("temporary failure")||
                m.contains("unable to download webpage"))return Kind.NETWORK;
        if(m.contains("no space")||m.contains("read-only file system")||m.contains("disk full"))return Kind.STORAGE;
        if(m.contains("cannot link executable")||m.contains("failed to initialize")||m.contains("exec format")||
                m.contains("python")&&m.contains("error"))return Kind.ENGINE;
        return Kind.OTHER;
    }
    private static String safeDetail(Kind kind){
        return switch(kind){
            case ENGINE -> "The embedded audio engine could not start.";
            case NETWORK -> "The provider could not be reached or temporarily limited requests.";
            case UNAVAILABLE -> "The provider did not permit access to the selected media.";
            case NO_AUDIO -> "No compatible direct audio-only format was available.";
            case STORAGE -> "The audio could not be saved to private storage.";
            case OTHER -> "The provider audio import did not complete.";
        };
    }
    private static String extension(File f){
        String n=f.getName();int i=n.lastIndexOf('.');return i>=0?n.substring(i+1).toLowerCase(Locale.ROOT):"";
    }
    private static File completedFile(File dir){
        File[] files=dir.listFiles();if(files==null)return null;
        File found=null;
        for(File f:files){
            if(f.isFile()&&!Files.isSymbolicLink(f.toPath())&&f.getName().startsWith("audio.")&&
                    EXTENSIONS.contains(extension(f))&&f.length()>0){
                if(found!=null)return null;found=f;
            }
        }
        return found;
    }
    private static String title(String output){
        String title="YouTube audio";
        if(output!=null)for(String line:output.split("\\R"))if(line.startsWith(PREFIX)){
            String cleaned=line.substring(PREFIX.length()).replaceAll("[\\p{Cntrl}]"," ").trim();
            if(!cleaned.isEmpty())title=cleaned;
        }
        return title.substring(0,Math.min(title.length(),150));
    }
    private static long totalSize(File directory){
        long total=0;File[] contents=directory.listFiles();
        if(contents!=null)for(File item:contents)if(!Files.isSymbolicLink(item.toPath()))total+=item.isDirectory()?totalSize(item):item.length();
        return total;
    }
    static void cleanupAbandoned(Context context){
        File[] entries=context.getCacheDir().listFiles();
        if(entries!=null)for(File entry:entries)if(entry.getName().startsWith("ring-yt-"))remove(entry);
    }
    private static void remove(File file){
        if(file.isDirectory()&&!Files.isSymbolicLink(file.toPath())){
            File[] contents=file.listFiles();if(contents!=null)for(File item:contents)remove(item);
        }
        file.delete();
    }
}
