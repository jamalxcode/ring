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
            // Check that the pinned native engine can unpack on the emulator without
            // contacting YouTube or downloading any external media.
            YouTubeImport.initialize(c);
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

                // Clip suggestions use measured PCM, not a decorative waveform.
                AudioAnalysis.Result analysis=AudioAnalysis.scan(src,tracks.get(0),c.getCacheDir(),new JobControl(30000));
                check(analysis.peaks().length>0&&!analysis.sampled()&&analysis.suggestions().length==1,"Measured waveform and whole short clip suggestion");
                SessionStore sessions=new SessionStore(c);File persisted=sessions.create();
                Files.copy(src.toPath(),persisted.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                sessions.save(new SessionStore.State(persisted,"Test","Test",0,1000,1,0,true,false,true,3),true);
                SessionStore.State recovered=new SessionStore(c).load();
                check(recovered!=null&&recovered.start()==1000&&recovered.file().isFile()&&!recovered.balance()&&recovered.fade()&&recovered.gainDb()==3,"Session and effects survived new store");
                sessions.clear();check(sessions.load()==null&&!persisted.exists(),"Session cleared");

                int type=RingtoneManager.TYPE_RINGTONE;
                check(android.provider.Settings.System.canWrite(c),"Grant WRITE_SETTINGS app-op on emulator before test");
                Uri before=RingtoneManager.getActualDefaultRingtoneUri(c,type);
                Uri first=ToneStore.install(c,out,"Ring instrumentation",type,new JobControl(30000));
                check(ToneStore.same(c,first,RingtoneManager.getActualDefaultRingtoneUri(c,type)),"Ringtone set");
                Uri second=ToneStore.install(c,out,"Ring duplicate",type,new JobControl(30000));
                check(ToneStore.same(c,first,second),"Duplicate reused");
                List<ToneStore.SavedTone> saved=ToneStore.list(c,new JobControl(30000));
                check(saved.size()==1&&saved.get(0).current()&&saved.get(0).protectedSound(),"Installed sound visible and protected");
                String key=saved.get(0).key();
                ToneStore.rename(c,key,"Ring test renamed",new JobControl(30000));
                check(ToneStore.list(c,new JobControl(30000)).get(0).title().equals("Ring test renamed"),"Rename updates library title");
                try{ToneStore.delete(c,key,new JobControl(30000));throw new AssertionError("Current default deleted");}catch(java.io.IOException expected){}
                int notification=RingtoneManager.TYPE_NOTIFICATION;Uri priorNotification=RingtoneManager.getActualDefaultRingtoneUri(c,notification);
                Uri reused=ToneStore.reuse(c,key,notification,new JobControl(30000));
                check(ToneStore.same(c,reused,RingtoneManager.getActualDefaultRingtoneUri(c,notification)),"Saved sound reused for another category");
                ToneStore.restore(c,notification,new JobControl(30000));
                check(ToneStore.same(c,priorNotification,RingtoneManager.getActualDefaultRingtoneUri(c,notification)),"Notification restored");
                ToneStore.restore(c,type,new JobControl(30000));
                check(ToneStore.same(c,before,RingtoneManager.getActualDefaultRingtoneUri(c,type)),"Previous ringtone restored");
                ToneStore.delete(c,key,new JobControl(30000));
                check(ToneStore.list(c,new JobControl(30000)).stream().noneMatch(t->t.key().equals(key)),"Individual deletion");
                check(ToneStore.removeUnused(c,new JobControl(30000))>=1,"Unused managed tone removed");

                // Verify the empty home, link import disclosure and library.
                Intent launch=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Activity a=startActivitySync(launch);waitForIdleSync();
                awaitText(a,"Choose a song or video to get started.");
                // Intercept the internal activity. Do not fetch any external media.
                Uri searchUri=YouTubeSearchActivity.searchUri("a & b");
                check("m.youtube.com".equals(searchUri.getHost())&&"a & b".equals(searchUri.getQueryParameter("search_query")),"Search URL encoding");
                ActivityMonitor searchMonitor=addMonitor(YouTubeSearchActivity.class.getName(),new ActivityResult(Activity.RESULT_CANCELED,null),true);
                try{
                    runOnMainSync(()->{
                        check(visibleText(a,"Search YouTube"),"Search button visible");
                        android.widget.EditText query=findInput(a.getWindow().getDecorView(),"Song or artist");
                        check(query!=null,"Search input");
                        query.setText("Original Piano");
                        findText(a.getWindow().getDecorView(),"Search YouTube").performClick();
                    });
                    waitForIdleSync();
                    check(searchMonitor.getHits()==1,"Search opens Ring search activity");
                    runOnMainSync(()->{
                        android.widget.EditText query=findInput(a.getWindow().getDecorView(),"Song or artist");
                        query.setText("");
                        check(visibleText(a,"Recent searches")&&visibleText(a,"Original Piano"),"Recent query visible");
                        findText(a.getWindow().getDecorView(),"Original Piano").performClick();
                    });
                    waitForIdleSync();
                    check(searchMonitor.getHits()==2,"Recent query opens search");
                    runOnMainSync(()->{
                        android.widget.EditText query=findInput(a.getWindow().getDecorView(),"Song or artist");
                        query.setText("Pia");
                        check(visibleText(a,"Suggestions from your searches")&&visibleText(a,"Original Piano"),"Instant history suggestion");
                        findText(a.getWindow().getDecorView(),"Clear search history").performClick();
                        check(!visibleText(a,"Original Piano"),"History cleared");
                        query.setText("");
                    });
                }finally{removeMonitor(searchMonitor);}
                runOnMainSync(()->{
                    check(visibleText(a,"Choose a song or video"),"Import button visible");
                    check(!visibleText(a,"Choose your favourite part"),"Editor hidden without audio");
                    findText(a.getWindow().getDecorView(),"Paste a link").performClick();
                    check(visibleText(a,"Continue"),"Link controls expand");
                    findText(a.getWindow().getDecorView(),"Hide link").performClick();
                    findText(a.getWindow().getDecorView(),"My Ringtones").performClick();
                });
                awaitText(a,"No saved ringtones yet. Create one to see it here.");
                runOnMainSync(a::finish);waitForIdleSync();

                File restoredSource=sessions.create();Files.copy(src.toPath(),restoredSource.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                sessions.save(new SessionStore.State(restoredSource,"Test.wav","Test",0,1000,1,0,false,false,false,0),true);
                Activity restored=startActivitySync(launch);waitForIdleSync();
                awaitText(restored,"Your last clip is ready.");
                runOnMainSync(()->{
                    check(visibleText(restored,"Choose your favourite part"),"Restored editor visible");
                    check(visibleText(restored,"Preview"),"Preview visible");
                    check(visibleText(restored,"Set ringtone"),"Set action visible");
                    check(!visibleText(restored,"Sound name"),"Advanced controls hidden");
                    findText(restored.getWindow().getDecorView(),"More options").performClick();
                    check(visibleText(restored,"Sound name")&&visibleText(restored,"Gentle fade at the start and end"),"Advanced audio controls");
                    findText(restored.getWindow().getDecorView(),"Hide options").performClick();
                    WaveformView wave=findWave(restored.getWindow().getDecorView());check(wave!=null,"Interactive waveform found");
                    Bundle progress=new Bundle();progress.putFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,2f);
                    check(wave.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),progress),"Accessible waveform adjustment");
                    findText(restored.getWindow().getDecorView(),"Notifications").performClick();check(visibleText(restored,"Set notification"),"Category selection updates primary action");
                    findText(restored.getWindow().getDecorView(),"Calls").performClick();
                    findText(restored.getWindow().getDecorView(),"Set ringtone").performClick();
                });
                awaitText(restored,"Your sound is ready!");
                runOnMainSync(()->{
                    check(visibleText(restored,"Test sound")&&visibleText(restored,"Undo change"),"Success screen has test and undo");
                    findText(restored.getWindow().getDecorView(),"Undo change").performClick();
                });
                awaitText(restored,"Your previous sound has been restored.");
                runOnMainSync(()->findText(restored.getWindow().getDecorView(),"My Ringtones").performClick());
                awaitText(restored,"Saved sounds: 1");
                runOnMainSync(()->{
                    check(visibleText(restored,"Use again")&&visibleText(restored,"Rename")&&visibleText(restored,"Delete"),"Library actions visible");
                    restored.finish();
                });
                waitForIdleSync();sessions.clear();ToneStore.removeUnused(c,new JobControl(30000));
            }finally{src.delete();out.delete();encoded.delete();}
            results.putString("RING_TESTS","PASS");
            finish(Activity.RESULT_OK,results);
        }catch(Throwable failure){
            results.putString("RING_TESTS","FAIL");results.putString("stack",android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED,results);
        }
    }
    private static WaveformView findWave(android.view.View view){
        if(view instanceof WaveformView wave)return wave;
        if(view instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++){WaveformView found=findWave(g.getChildAt(i));if(found!=null)return found;}
        return null;
    }
    private static android.widget.EditText findInput(android.view.View view,String hint){
        if(view instanceof android.widget.EditText t&&hint.contentEquals(t.getHint()))return t;
        if(view instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++){android.widget.EditText found=findInput(g.getChildAt(i),hint);if(found!=null)return found;}
        return null;
    }
    private static android.view.View findText(android.view.View view,String text){
        if(view instanceof android.widget.TextView t&&view.isShown()&&text.contentEquals(t.getText()))return view;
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
