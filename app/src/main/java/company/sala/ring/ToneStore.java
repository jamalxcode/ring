package company.sala.ring;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import java.io.*;
import java.security.MessageDigest;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

final class ToneStore {
    private static final String PENDING="pending_uri", PENDING_PREV="pending_previous",
            PENDING_TYPE="pending_type", PENDING_HASH="pending_hash", PENDING_CREATED="pending_created",
            PENDING_ATTEMPTED="pending_attempted";
    private static final int[] TYPES={RingtoneManager.TYPE_RINGTONE,RingtoneManager.TYPE_NOTIFICATION,RingtoneManager.TYPE_ALARM};
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("tones",Context.MODE_PRIVATE);}
    private static String encode(Uri uri){return uri==null?"":uri.toString();}
    private static Uri decode(String text){return text==null||text.isEmpty()?null:Uri.parse(text);}
    private static String previous(int type){return "previous_"+type;}
    private static String installed(int type){return "installed_"+type;}
    private static void commit(SharedPreferences.Editor editor)throws IOException{
        if(!editor.commit()) throw new IOException("Could not persist ringtone recovery record.");
    }

    static boolean same(Context c,Uri first,Uri second) {
        if(java.util.Objects.equals(first,second)) return true;
        if(first==null||second==null) return false;
        try {
            ContentResolver r=c.getContentResolver();
            Uri a=r.uncanonicalize(first),b=r.uncanonicalize(second);
            if(java.util.Objects.equals(a==null?first:a,b==null?second:b)) return true;
            a=r.canonicalize(first);b=r.canonicalize(second);
            return a!=null&&a.equals(b);
        } catch(RuntimeException e){return false;}
    }
    private static boolean readable(Context c,Uri uri) {
        if(uri==null) return false;
        try(InputStream in=c.getContentResolver().openInputStream(uri)){return in!=null&&in.read()>=0;}
        catch(Exception e){return false;}
    }

    /** Startup recovery records a successful interrupted installation or removes only a known unused row. */
    static synchronized void recover(Context c)throws IOException {
        SharedPreferences p=prefs(c);
        if(!p.contains(PENDING)) return;
        Uri uri=decode(p.getString(PENDING,""));
        int type=p.getInt(PENDING_TYPE,RingtoneManager.TYPE_RINGTONE);
        Uri actual=RingtoneManager.getActualDefaultRingtoneUri(c,type);
        SharedPreferences.Editor e=p.edit();
        if(same(c,actual,uri)&&uri!=null) {
            e.putString(previous(type),p.getString(PENDING_PREV,""))
                    .putString(installed(type),uri.toString())
                    .putString(p.getString(PENDING_HASH,""),uri.toString());
        } else if(uri!=null&&p.getBoolean(PENDING_CREATED,false)) {
            // Do not delete anything that has become a default elsewhere or a saved previous sound.
            boolean attempted=p.getBoolean(PENDING_ATTEMPTED,false);
            Uri previousUri=decode(p.getString(PENDING_PREV,""));
            // If Android changed the setting to a URI we cannot identify, preserve the
            // published file instead of risking deletion of a currently selected sound.
            boolean ambiguous=attempted&&!same(c,actual,previousUri);
            if(!ambiguous&&!protectedUris(c,p).stream().anyMatch(x->same(c,x,uri))) {
                try{c.getContentResolver().delete(uri,null,null);}catch(RuntimeException ignored){
                    e.putString(p.getString(PENDING_HASH,""),uri.toString());
                }
            } else e.putString(p.getString(PENDING_HASH,""),uri.toString());
        }
        commit(e.remove(PENDING).remove(PENDING_PREV).remove(PENDING_TYPE).remove(PENDING_HASH).remove(PENDING_CREATED).remove(PENDING_ATTEMPTED));
    }

    private static Set<Uri> protectedUris(Context c,SharedPreferences p){
        Set<Uri> result=new HashSet<>();
        for(int type:TYPES){
            Uri a=RingtoneManager.getActualDefaultRingtoneUri(c,type);
            Uri b=decode(p.getString(previous(type),""));
            if(a!=null)result.add(a);if(b!=null)result.add(b);
        }
        return result;
    }

    private static String hash(File file,JobControl job)throws Exception {
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)){
            byte[] b=new byte[65536];int n;
            while((n=in.read(b))!=-1){job.check();d.update(b,0,n);}
        }
        StringBuilder text=new StringBuilder();for(byte b:d.digest())text.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return text.toString();
    }

    static synchronized Uri install(Context c,File wav,String title,int type,JobControl job)throws Exception {
        if(!Settings.System.canWrite(c)) throw new SecurityException("Allow modifying system settings first.");
        recover(c);
        SharedPreferences p=prefs(c);
        String cleaned=title.replaceAll("[^\\p{L}\\p{N} ._-]","_").trim().replaceFirst("^\\.+","");
        if(cleaned.trim().isEmpty()) cleaned="Ring";
        if(cleaned.length()>60)cleaned=cleaned.substring(0,60);
        String key="tone_"+type+"_"+hash(wav,job);
        Uri uri=decode(p.getString(key,""));
        boolean created=!readable(c,uri),inserted=false,journal=false,success=false;
        ContentResolver r=c.getContentResolver();
        try {
            job.check();
            Uri before=RingtoneManager.getActualDefaultRingtoneUri(c,type);
            if(!created&&same(c,before,uri))return uri; // preserve the first undo record
            if(created){
                String folder=switch(type){
                    case RingtoneManager.TYPE_NOTIFICATION->Environment.DIRECTORY_NOTIFICATIONS;
                    case RingtoneManager.TYPE_ALARM->Environment.DIRECTORY_ALARMS;
                    default->Environment.DIRECTORY_RINGTONES;
                };
                ContentValues v=new ContentValues();
                v.put(MediaStore.Audio.Media.DISPLAY_NAME,cleaned+"-"+System.currentTimeMillis()+".wav");
                v.put(MediaStore.Audio.Media.TITLE,cleaned);v.put(MediaStore.Audio.Media.MIME_TYPE,"audio/wav");
                v.put(MediaStore.Audio.Media.RELATIVE_PATH,folder+"/Ring");
                v.put(MediaStore.Audio.Media.IS_RINGTONE,type==RingtoneManager.TYPE_RINGTONE?1:0);
                v.put(MediaStore.Audio.Media.IS_ALARM,type==RingtoneManager.TYPE_ALARM?1:0);
                v.put(MediaStore.Audio.Media.IS_NOTIFICATION,type==RingtoneManager.TYPE_NOTIFICATION?1:0);
                v.put(MediaStore.Audio.Media.IS_MUSIC,0);v.put(MediaStore.Audio.Media.IS_PENDING,1);
                uri=r.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),v);
                if(uri==null)throw new IOException("Could not create ringtone.");
                inserted=true;
            }
            // Persist recovery record before any publication or default change.
            commit(p.edit().putString(PENDING,uri.toString()).putString(PENDING_PREV,encode(before))
                    .putInt(PENDING_TYPE,type).putString(PENDING_HASH,key).putBoolean(PENDING_CREATED,created).putBoolean(PENDING_ATTEMPTED,false));
            journal=true;
            if(created){
                try(InputStream in=new FileInputStream(wav);OutputStream out=r.openOutputStream(uri)){
                    if(out==null)throw new IOException("Cannot open destination.");
                    byte[] b=new byte[65536];int n;
                    while((n=in.read(b))!=-1){job.check();out.write(b,0,n);}
                }
                job.check();
                ContentValues v=new ContentValues();v.put(MediaStore.Audio.Media.IS_PENDING,0);
                if(r.update(uri,v,null,null)!=1)throw new IOException("Could not publish ringtone.");
            }
            job.check();
            if(!Settings.System.canWrite(c))throw new SecurityException("Sound permission was revoked.");
            // Refresh previous sound immediately before the atomic, non-cancellable system update.
            before=RingtoneManager.getActualDefaultRingtoneUri(c,type);
            commit(p.edit().putString(PENDING_PREV,encode(before)));
            job.beginCommit();
            commit(p.edit().putBoolean(PENDING_ATTEMPTED,true));
            RingtoneManager.setActualDefaultRingtoneUri(c,type,uri);
            if(!same(c,RingtoneManager.getActualDefaultRingtoneUri(c,type),uri))
                throw new IOException("Android did not confirm the default ringtone. Check system sound settings.");
            recover(c);
            success=true;return uri;
        } finally {
            if(!success&&journal){try{recover(c);}catch(Exception ignored){/* durable record remains for next startup */}}
            else if(!success&&inserted&&uri!=null){try{r.delete(uri,null,null);}catch(RuntimeException ignored){}}
        }
    }

    static boolean hasPrevious(Context c,int type){return prefs(c).contains(previous(type));}

    static synchronized void restore(Context c,int type,JobControl job)throws Exception{
        if(!Settings.System.canWrite(c))throw new SecurityException("Allow modifying system settings first.");
        recover(c);SharedPreferences p=prefs(c);
        String value=p.getString(previous(type),null);
        if(value==null)throw new IOException("No previous sound has been saved.");
        Uri old=decode(value),active=RingtoneManager.getActualDefaultRingtoneUri(c,type);
        Uri ours=decode(p.getString(installed(type),""));
        if(ours!=null&&!same(c,active,ours)&&!same(c,active,old))
            throw new IOException("The default was changed outside Ring. Restore it manually in Android settings.");
        job.beginCommit();
        RingtoneManager.setActualDefaultRingtoneUri(c,type,old);
        if(!same(c,RingtoneManager.getActualDefaultRingtoneUri(c,type),old))
            throw new IOException("Android did not confirm restoration.");
        commit(p.edit().remove(previous(type)).remove(installed(type)));
    }

    static synchronized int removeUnused(Context c,JobControl job)throws Exception{
        recover(c);SharedPreferences p=prefs(c);
        Set<Uri> protectedSet=protectedUris(c,p);
        int removed=0;
        for(Map.Entry<String,?> entry:p.getAll().entrySet()){
            job.check();
            if(!entry.getKey().startsWith("tone_")||!(entry.getValue() instanceof String))continue;
            Uri uri=decode((String)entry.getValue());
            if(uri==null||protectedSet.stream().anyMatch(x->same(c,x,uri)))continue;
            // Do not touch active/default/undo tones. Only URIs recorded by Ring are managed.
            try{
                if(c.getContentResolver().delete(uri,null,null)>0)removed++;
                commit(p.edit().remove(entry.getKey()));
            }catch(SecurityException ignored){/* leave entry for manual removal */}
        }
        return removed;
    }
}
