package company.sala.ring;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;

final class ToneStore {
    private static final String PENDING="pending_uri", PENDING_PREV="pending_previous",
            PENDING_TYPE="pending_type", PENDING_HASH="pending_hash", PENDING_CREATED="pending_created",
            PENDING_ATTEMPTED="pending_attempted";
    private static final int[] TYPES={RingtoneManager.TYPE_RINGTONE,RingtoneManager.TYPE_NOTIFICATION,RingtoneManager.TYPE_ALARM};
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("tones",Context.MODE_PRIVATE);}
    private static String encode(Uri uri){return uri==null?"":uri.toString();}
    private static Uri decode(String text){return text==null||text.isEmpty()?null:Uri.parse(text);}
    private static void validateType(int type)throws IOException{
        if(type!=RingtoneManager.TYPE_RINGTONE&&type!=RingtoneManager.TYPE_NOTIFICATION&&type!=RingtoneManager.TYPE_ALARM)
            throw new IOException("Unknown sound category.");
    }
    private static boolean toneKey(String key){return key!=null&&key.matches("tone_(1|2|4)_[0-9a-f]{64}");}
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
                try{if(c.getContentResolver().delete(uri,null,null)==0&&readable(c,uri))
                    e.putString(p.getString(PENDING_HASH,""),uri.toString());
                }catch(RuntimeException ignored){e.putString(p.getString(PENDING_HASH,""),uri.toString());}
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

    record SavedTone(String key,Uri uri,String title,int type,boolean current,boolean protectedSound){}
    private static int typeFromKey(String key)throws IOException {
        if(!toneKey(key))throw new IOException("Sound not found.");
        return Integer.parseInt(key.split("_")[1]);
    }
    private static Uri owned(Context c,String key)throws IOException{
        typeFromKey(key);Uri uri=decode(prefs(c).getString(key,""));
        if(!readable(c,uri))throw new IOException("This saved sound is no longer available.");
        return uri;
    }
    static String title(Context c,Uri uri){
        String alias=prefs(c).getString("label_"+uri,"");
        if(!alias.isBlank())return alias;
        try(Cursor row=c.getContentResolver().query(uri,new String[]{MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.DISPLAY_NAME},null,null,null)){
            if(row!=null&&row.moveToFirst()){
                String name=row.getString(0);if(name==null||name.isBlank())name=row.getString(1);
                if(name!=null&&!name.isBlank())return name;
            }
        }catch(RuntimeException ignored){}
        return "Ring";
    }
    static synchronized List<SavedTone> list(Context c,JobControl job)throws IOException{
        recover(c);SharedPreferences p=prefs(c);Set<Uri> protectedSet=protectedUris(c,p);
        ArrayList<SavedTone> out=new ArrayList<>();
        Uri[] current=new Uri[TYPES.length];for(int i=0;i<TYPES.length;i++)current[i]=RingtoneManager.getActualDefaultRingtoneUri(c,TYPES[i]);
        for(Map.Entry<String,?> entry:p.getAll().entrySet()){
            job.check();String key=entry.getKey();
            if(!toneKey(key)||!(entry.getValue() instanceof String))continue;
            Uri uri=decode((String)entry.getValue());if(!readable(c,uri))continue;
            boolean active=false;for(Uri cur:current)if(same(c,cur,uri)){active=true;break;}
            boolean protectedSound=protectedSet.stream().anyMatch(x->same(c,x,uri));
            out.add(new SavedTone(key,uri,title(c,uri),typeFromKey(key),active,protectedSound));
        }
        out.sort(Comparator.comparing(SavedTone::current).reversed().thenComparing(SavedTone::title,String.CASE_INSENSITIVE_ORDER));
        return out;
    }
    private static String cleanTitle(String title){
        String cleaned=title.replaceAll("[^\\p{L}\\p{N} ._-]","_").trim().replaceFirst("^\\.+","");
        if(cleaned.trim().isEmpty())cleaned="Ring";
        return cleaned.length()>60?cleaned.substring(0,60):cleaned;
    }
    static synchronized void rename(Context c,String key,String name,JobControl job)throws Exception {
        recover(c);Uri uri=owned(c,key);String cleaned=cleanTitle(name);
        // MediaStore title is derived from file metadata on some devices. Keep a reliable
        // library label without renaming the public file or breaking existing assignments.
        job.beginCommit();commit(prefs(c).edit().putString("label_"+uri,cleaned));
    }
    static synchronized void delete(Context c,String key,JobControl job)throws Exception{
        recover(c);Uri uri=owned(c,key);SharedPreferences p=prefs(c);
        if(protectedUris(c,p).stream().anyMatch(x->same(c,x,uri)))throw new IOException("This sound is currently used or saved for undo. Change it in Android sound settings first.");
        job.beginCommit();
        if(c.getContentResolver().delete(uri,null,null)!=1)throw new IOException("Could not delete sound.");
        SharedPreferences.Editor e=p.edit().remove("label_"+uri);for(Map.Entry<String,?> entry:p.getAll().entrySet())
            if(entry.getKey().startsWith("tone_")&&entry.getValue() instanceof String&&same(c,decode((String)entry.getValue()),uri))e.remove(entry.getKey());
        commit(e);
    }
    static synchronized Uri reuse(Context c,String key,int category,JobControl job)throws Exception{
        validateType(category);recover(c);Uri uri=owned(c,key);String name=title(c,uri);
        File tmp=File.createTempFile("clip-",".wav",c.getCacheDir());
        try{
            try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(tmp)){
                if(in==null)throw new IOException("This saved sound is no longer available.");
                byte[] b=new byte[65536];int n;long total=0;
                while((n=in.read(b))!=-1){job.check();total+=n;if(total>50L*1024*1024)throw new IOException("Saved sound is too large.");out.write(b,0,n);}
            }
            WavEffects.inspect(tmp,job);
            return install(c,tmp,name,category,job);
        }finally{tmp.delete();}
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
        validateType(type);
        if(!Settings.System.canWrite(c)) throw new SecurityException("Allow modifying system settings first.");
        recover(c);
        SharedPreferences p=prefs(c);
        WavEffects.Stats stats=WavEffects.inspect(wav,job);
        if(stats.frames()>60L*stats.rate())throw new IOException("Choose a clip up to 60 seconds.");
        String cleaned=cleanTitle(title);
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
        validateType(type);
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
        int removed=0;
        for(Map.Entry<String,?> entry:p.getAll().entrySet()){
            job.check();
            if(!toneKey(entry.getKey())||!(entry.getValue() instanceof String))continue;
            Uri uri=decode((String)entry.getValue());
            if(uri==null||protectedUris(c,p).stream().anyMatch(x->same(c,x,uri)))continue;
            // Do not touch active/default/undo tones. Only URIs recorded by Ring are managed.
            try{
                int count=c.getContentResolver().delete(uri,null,null);
                if(count>0)removed++;
                if(count>0||!readable(c,uri))commit(p.edit().remove(entry.getKey()).remove("label_"+uri));
            }catch(SecurityException ignored){/* leave entry for manual removal */}
        }
        return removed;
    }
}
