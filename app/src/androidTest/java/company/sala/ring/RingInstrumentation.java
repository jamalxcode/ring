package company.sala.ring;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Bundle;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.List;

/** Standalone platform instrumentation test. Run only on a fresh isolated emulator. */
public final class RingInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static void check(boolean b,String detail){if(!b)throw new AssertionError(detail);}
    @Override public void onStart(){
        super.onStart();
        Bundle results=new Bundle();
        try{
            Context c=getTargetContext();
            File src=File.createTempFile("test-audio-",".wav",c.getCacheDir());
            File out=File.createTempFile("test-out-",".wav",c.getCacheDir());
            File encoded=File.createTempFile("test-aac-",".m4a",c.getCacheDir());
            try{
                int rate=48000;
                ByteBuffer input=ByteBuffer.allocate(rate*3*4).order(ByteOrder.LITTLE_ENDIAN);
                for(int i=0;i<rate*3;i++){short value=(short)((i%1000)-500);input.putShort(value);input.putShort(value);}
                input.flip();
                try(WavWriter w=new WavWriter(src,rate,2)){w.write(input,0,input.remaining());}
                JobControl j=new JobControl(60_000);
                List<AudioEngine.Track> tracks=AudioEngine.inspect(src,j);
                check(tracks.size()==1,"Expected one WAV audio track");
                AudioEngine.convert(src,out,tracks.get(0).index(),1000,2000,true,j);
                ByteBuffer wav=ByteBuffer.wrap(Files.readAllBytes(out.toPath())).order(ByteOrder.LITTLE_ENDIAN);
                check(wav.getInt(24)==24000&&wav.getShort(22)==2,"Compact format");
                check(wav.getInt(40)==24000*4,"Clip must contain exactly one second of PCM");
                check(wav.getShort(44)!=0,"Decoded payload not empty");
                encodeFixture(encoded);
                List<AudioEngine.Track> encodedTracks=AudioEngine.inspect(encoded,new JobControl(30000));
                check(encodedTracks.size()==1,"AAC track detected");
                AudioEngine.convert(encoded,out,encodedTracks.get(0).index(),1000,2000,false,new JobControl(30000));
                ByteBuffer decoded=ByteBuffer.wrap(Files.readAllBytes(out.toPath())).order(ByteOrder.LITTLE_ENDIAN);
                check(decoded.getInt(24)==48000&&decoded.getInt(40)==48000*2,"AAC decoded into exact one-second mono clip");

                SessionStore sessions=new SessionStore(c);File persisted=sessions.create();
                Files.copy(src.toPath(),persisted.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                sessions.save(new SessionStore.State(persisted,"Test","Test",0,1000,1,0,true),true);
                SessionStore.State recovered=new SessionStore(c).load();
                check(recovered!=null&&recovered.start()==1000&&recovered.file().isFile(),"Session survived new store");
                sessions.clear();check(sessions.load()==null&&!persisted.exists(),"Session cleared");

                int type=RingtoneManager.TYPE_RINGTONE;
                check(android.provider.Settings.System.canWrite(c),"Grant WRITE_SETTINGS app-op on emulator before test");
                Uri before=RingtoneManager.getActualDefaultRingtoneUri(c,type);
                Uri first=ToneStore.install(c,out,"Ring instrumentation",type,new JobControl(30000));
                check(ToneStore.same(c,first,RingtoneManager.getActualDefaultRingtoneUri(c,type)),"Ringtone set");
                Uri second=ToneStore.install(c,out,"Ring duplicate",type,new JobControl(30000));
                check(ToneStore.same(c,first,second),"Duplicate reused");
                ToneStore.restore(c,type,new JobControl(30000));
                check(ToneStore.same(c,before,RingtoneManager.getActualDefaultRingtoneUri(c,type)),"Previous ringtone restored");
                check(ToneStore.removeUnused(c,new JobControl(30000))>=1,"Unused managed tone removed");

                // Launch the real activity with an empty session, check progressive disclosure,
                // then relaunch with a saved clip and verify the editor is immediately usable.
                Intent launch=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Activity a=startActivitySync(launch);waitForIdleSync();
                awaitText(a,"Choose an audio or video file to get started.");
                runOnMainSync(()->{
                    check(visibleText(a,"Choose audio or video"),"Import button visible");
                    check(!visibleText(a,"2. Choose the clip"),"Editor hidden without audio");
                    check(!visibleText(a,"Open Android sound settings"),"Optional controls hidden");
                    findText(a.getWindow().getDecorView(),"More options & help").performClick();
                    check(visibleText(a,"Open Android sound settings"),"Optional controls expand");
                    findText(a.getWindow().getDecorView(),"Hide options & help").performClick();
                    findText(a.getWindow().getDecorView(),"Import from a link").performClick();
                    check(visibleText(a,"Paste link"),"Link controls expand");
                    a.finish();
                });
                waitForIdleSync();
                File restoredSource=sessions.create();
                Files.copy(src.toPath(),restoredSource.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                sessions.save(new SessionStore.State(restoredSource,"Test.wav","Test",0,1000,1,0,false),true);
                Activity restored=startActivitySync(launch);waitForIdleSync();
                awaitText(restored,"Last clip restored. Preview it or set your sound.");
                runOnMainSync(()->{
                    check(visibleText(restored,"2. Choose the clip"),"Restored editor visible");
                    check(visibleText(restored,"Preview"),"Preview visible");
                    check(visibleText(restored,"Set ringtone"),"Set action visible");
                    check(!visibleText(restored,"Sound name"),"Optional editing controls hidden");
                    restored.finish();
                });
                waitForIdleSync();sessions.clear();
            }finally{src.delete();out.delete();encoded.delete();}
            results.putString("RING_TESTS","PASS");
            finish(Activity.RESULT_OK,results);
        }catch(Throwable failure){
            results.putString("RING_TESTS","FAIL");results.putString("stack",android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED,results);
        }
    }
    private static android.view.View findText(android.view.View view,String text){
        if(view instanceof android.widget.TextView t&&text.contentEquals(t.getText()))return view;
        if(view instanceof android.view.ViewGroup g){
            for(int i=0;i<g.getChildCount();i++){android.view.View result=findText(g.getChildAt(i),text);if(result!=null)return result;}
        }
        return null;
    }
    private static boolean visibleText(Activity activity,String text){
        android.view.View found=findText(activity.getWindow().getDecorView(),text);return found!=null&&found.isShown();
    }
    private void awaitText(Activity activity,String text)throws InterruptedException{
        long deadline=android.os.SystemClock.elapsedRealtime()+15000;
        boolean[] found={false};
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            runOnMainSync(()->found[0]=visibleText(activity,text));
            if(found[0])return;
            Thread.sleep(100);
        }
        throw new AssertionError("Expected UI text: "+text);
    }
    /** Nonmusical deterministic PCM test pattern encoded by the platform AAC codec. */
    private static void encodeFixture(File file)throws Exception{
        MediaCodec codec=MediaCodec.createEncoderByType("audio/mp4a-latm");
        MediaMuxer muxer=null;boolean muxing=false;int track=-1;
        try{
            MediaFormat f=MediaFormat.createAudioFormat("audio/mp4a-latm",48000,1);
            f.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            f.setInteger(MediaFormat.KEY_BIT_RATE,96000);
            codec.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();
            muxer=new MediaMuxer(file.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int sent=0;boolean inputDone=false,outputDone=false;
            long deadline=android.os.SystemClock.elapsedRealtime()+20000;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            while(!outputDone){
                if(android.os.SystemClock.elapsedRealtime()>deadline)throw new java.io.IOException("AAC fixture encoder timed out");
                if(!inputDone){
                    int index=codec.dequeueInputBuffer(10000);
                    if(index>=0){
                        ByteBuffer b=codec.getInputBuffer(index);if(b==null)throw new java.io.IOException("Missing AAC input");
                        b.clear();b.order(ByteOrder.LITTLE_ENDIAN);
                        int frames=Math.min(Math.min(b.remaining()/2,1024),144000-sent);
                        long pts=sent*1000000L/48000;
                        if(frames==0){codec.queueInputBuffer(index,0,0,pts,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true;}
                        else{
                            for(int i=0;i<frames;i++)b.putShort((short)(((sent+i)%1000)-500));
                            codec.queueInputBuffer(index,0,frames*2,pts,0);sent+=frames;
                        }
                    }
                }
                int index=codec.dequeueOutputBuffer(info,10000);
                if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){track=muxer.addTrack(codec.getOutputFormat());muxer.start();muxing=true;}
                else if(index>=0){
                    try{
                        if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                            ByteBuffer b=codec.getOutputBuffer(index);if(b==null||!muxing)throw new java.io.IOException("Missing AAC output");
                            b.position(info.offset).limit(info.offset+info.size);muxer.writeSampleData(track,b,info);
                        }
                        if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)outputDone=true;
                    }finally{codec.releaseOutputBuffer(index,false);}
                }
            }
        }finally{
            try{codec.stop();}catch(Exception ignored){}codec.release();
            if(muxer!=null){if(muxing)muxer.stop();muxer.release();}
        }
    }
}
