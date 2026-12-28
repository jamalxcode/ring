package company.sala.ring;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;

/** One app-private editable media session, retained across activity/process recreation. */
final class SessionStore {
    record State(File file,String sourceTitle,String toneTitle,int track,int start,int length,
                 int type,boolean compact,boolean balance,boolean fade,int gainDb) {
        State(File file,String sourceTitle,String toneTitle,int track,int start,int length,int type,boolean compact){
            this(file,sourceTitle,toneTitle,track,start,length,type,compact,true,true,0);
        }
    }
    private final File dir;
    private final SharedPreferences prefs;

    SessionStore(Context context) {
        dir=new File(context.getFilesDir(),"ring-session");
        prefs=context.getSharedPreferences("ring-session",Context.MODE_PRIVATE);
    }

    File create() throws IOException {
        if(!dir.isDirectory()&&!dir.mkdirs()) throw new IOException("Cannot create session directory.");
        return File.createTempFile("source-",".media",dir);
    }

    State load() {
        String name=prefs.getString("file","");
        if(!name.matches("source-[A-Za-z0-9_-]+\\.media")) return null;
        File file=new File(dir,name);
        if(!file.isFile()) return null;
        return new State(file,prefs.getString("sourceTitle","Imported audio"),prefs.getString("toneTitle","My ringtone"),
                prefs.getInt("track",-1),prefs.getInt("start",0),prefs.getInt("length",30),
                prefs.getInt("type",0),prefs.getBoolean("compact",false),prefs.getBoolean("balance",true),prefs.getBoolean("fade",true),Math.max(-12,Math.min(12,prefs.getInt("gainDb",0))));
    }

    synchronized void save(State state,boolean durable) throws IOException {
        if(state==null)return;
        if(!state.file().isFile()||!state.file().getCanonicalFile().getParentFile().equals(dir.getCanonicalFile())||
                !state.file().getName().matches("source-[A-Za-z0-9_-]+\\.media"))
            throw new IOException("Editing copy is missing or invalid.");
        SharedPreferences.Editor e=prefs.edit().putString("file",state.file().getName())
                .putString("sourceTitle",state.sourceTitle()).putString("toneTitle",state.toneTitle())
                .putInt("track",state.track()).putInt("start",state.start()).putInt("length",state.length())
                .putInt("type",state.type()).putBoolean("compact",state.compact()).putBoolean("balance",state.balance()).putBoolean("fade",state.fade()).putInt("gainDb",state.gainDb());
        if(durable) {if(!e.commit()) throw new IOException("Could not save editing session.");} else e.apply();
    }

    void clear() throws IOException {
        if(!prefs.edit().clear().commit()) throw new IOException("Could not clear editing session.");
        cleanup();
    }

    void cleanup() {
        State keep=load();
        File[] files=dir.listFiles();
        if(files==null) return;
        for(File f:files) if(f.isFile()&&f.getName().startsWith("source-")&&
                (keep==null||!f.equals(keep.file()))) f.delete();
    }
}
