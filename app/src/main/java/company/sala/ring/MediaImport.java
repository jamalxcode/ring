package company.sala.ring;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.database.Cursor;
import java.io.*;
import java.net.*;
import java.util.Locale;

final class MediaImport {
    private static final long MAX_BYTES=250L*1024*1024;

    static boolean validContentUri(Uri uri) {
        return uri!=null && ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()) && uri.getAuthority()!=null;
    }

    static String displayName(ContentResolver resolver,Uri uri,JobControl job) throws IOException {
        if(!validContentUri(uri)) throw new IOException("Choose a media file through Android's file picker.");
        CancellationSignal signal=new CancellationSignal();
        job.setAbort(signal::cancel);
        try {
            job.check();
            try(Cursor c=resolver.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null,signal)) {
                if(c!=null&&c.moveToFirst()&&!c.isNull(0)) {
                    String title=c.getString(0);
                    if(title!=null&&!title.trim().isEmpty()) return title.substring(0,Math.min(160,title.length()));
                }
            } catch(RuntimeException ignored) {job.check();}
            return "Imported audio";
        } finally {job.clearAbort();}
    }

    static boolean isYouTube(String text) {
        try {
            String host=new URI(text).getHost();
            if(host==null) return false;
            host=host.toLowerCase(Locale.ROOT);
            while(host.endsWith(".")) host=host.substring(0,host.length()-1);
            return host.equals("youtu.be")||host.equals("youtube.com")||host.endsWith(".youtube.com")||
                    host.equals("youtube-nocookie.com")||host.endsWith(".youtube-nocookie.com")||
                    host.equals("googlevideo.com")||host.endsWith(".googlevideo.com");
        } catch(Exception e){return false;}
    }

    static void fromUri(ContentResolver resolver,Uri uri,File target,JobControl job,java.util.function.IntConsumer progress) throws IOException {
        if(!validContentUri(uri)) throw new IOException("Choose a media file through Android's file picker.");
        CancellationSignal signal=new CancellationSignal();
        job.setAbort(signal::cancel);
        try {
            job.check();
            ParcelFileDescriptor fd=resolver.openFileDescriptor(uri,"r",signal);
            if(fd==null) throw new IOException("Cannot open the selected media file.");
            try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)) {
                job.setAbort(()->{try{in.close();}catch(IOException ignored){}});
                long size=fd.getStatSize();
                if(size>MAX_BYTES) throw new IOException("File is larger than 250 MiB.");
                copy(in,target,job,size,progress);
            }
        } finally {job.clearAbort();}
    }

    /** Direct media from a user-controlled or public-domain source only. No stream extraction. */
    static void fromDirectUrl(String text,File target,JobControl job,java.util.function.IntConsumer progress) throws Exception {
        URI uri=new URI(text);
        if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||
                isYouTube(text)) throw new IOException("Use a direct HTTPS link to your own or public-domain media.");
        HttpURLConnection connection=(HttpURLConnection)uri.toURL().openConnection();
        job.setAbort(connection::disconnect);
        try {
            job.check();
            connection.setConnectTimeout(15000); connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept","audio/*, video/*, application/octet-stream");
            int code=connection.getResponseCode();
            if(code!=200) throw new IOException("Direct media request returned HTTP "+code+". Redirects are not followed.");
            String mime=connection.getContentType();
            mime=mime==null?"":mime.toLowerCase(Locale.ROOT).split(";")[0].trim();
            if(!mime.startsWith("audio/")&&!mime.startsWith("video/")&&!mime.equals("application/octet-stream"))
                throw new IOException("The link points to a webpage or unsupported content.");
            if(connection.getContentLengthLong()>MAX_BYTES) throw new IOException("File is larger than 250 MiB.");
            try(InputStream in=connection.getInputStream()) {
                job.setAbort(()->{connection.disconnect();try{in.close();}catch(IOException ignored){}});
                copy(in,target,job,connection.getContentLengthLong(),progress);
            }
        } finally {job.clearAbort();connection.disconnect();}
    }

    private static void copy(InputStream in,File target,JobControl job,long expected,java.util.function.IntConsumer progress) throws IOException {
        long total=0;int last=-1;progress.accept(expected>0?0:-1);
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(target))) {
            byte[] bytes=new byte[65536];
            while(true) {
                job.check();
                int n=in.read(bytes);
                job.check();
                if(n<0) break;
                if(n==0) continue;
                total+=n;
                if(total>MAX_BYTES) throw new IOException("File is larger than 250 MiB.");
                out.write(bytes,0,n);
                if(expected>0){int pc=(int)Math.min(99,total*100/expected);if(pc>=last+2){last=pc;progress.accept(pc);}}
            }
            if(total==0) throw new IOException("Media file is empty.");
            if(expected>0)progress.accept(100);
        }
    }
}
