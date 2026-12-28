package company.sala.ring;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.security.MessageDigest;

/** Installs the reviewed, checksum-pinned engine from the APK, never from a runtime download. */
final class EngineBundle {
    static final String VERSION="2026.12.12";
    static final String SHA256="64dc23fcd1838b1c085d20b4e60c63add7d8847f93348f58f28dc91ddf9a07cf";
    private EngineBundle(){}
    static synchronized void ensure(Context c)throws Exception{
        File dir=new File(c.getNoBackupFilesDir(),"youtubedl-android/yt-dlp");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create the embedded engine directory.");
        File engine=new File(dir,"yt-dlp");
        if(engine.isFile()&&SHA256.equals(digest(engine)))return;
        // The wrapper otherwise keeps its old executable across APK upgrades.
        File temporary=File.createTempFile("ring-engine-",".tmp",dir);
        try{
            try(InputStream input=c.getResources().openRawResource(R.raw.ytdlp)){
                Files.copy(input,temporary.toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
            if(!SHA256.equals(digest(temporary)))throw new IOException("Embedded engine checksum mismatch.");
            try{Files.move(temporary.toPath(),engine.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(temporary.toPath(),engine.toPath(),StandardCopyOption.REPLACE_EXISTING);}
        }finally{temporary.delete();}
    }
    private static String digest(File file)throws Exception{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        try(InputStream input=Files.newInputStream(file.toPath())){
            byte[] b=new byte[32768];for(int n;(n=input.read(b))>=0;)if(n>0)sha.update(b,0,n);
        }
        StringBuilder text=new StringBuilder();for(byte b:sha.digest())text.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return text.toString();
    }
}
