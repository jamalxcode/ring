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
    /** A local, generated AAC fixture exercises the actual bundled Python download engine.
     * Synthetic metadata labels its single stream HTTPS to exercise the production selector;
     * its only actual destination is the private loopback HTTP test server. No remote media. */
    private static void exerciseEmbeddedImport(Context c,File source,File converted)throws Exception{
        byte[] bytes=Files.readAllBytes(source.toPath());
        File info=File.createTempFile("ring-fixture-",".json",c.getCacheDir());
        File dest=File.createTempFile("ring-fixture-",".audio",c.getCacheDir());
        try(java.net.ServerSocket server=new java.net.ServerSocket(0,8,java.net.InetAddress.getByName("127.0.0.1"))){
            Thread fixture=new Thread(()->{
                while(!server.isClosed()){
                    try(java.net.Socket socket=server.accept()){
                        socket.setSoTimeout(10000);
                        java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream(),java.nio.charset.StandardCharsets.US_ASCII));
                        String request=reader.readLine();if(request==null)continue;
                        for(String h;(h=reader.readLine())!=null&&!h.isEmpty();){}
                        var output=socket.getOutputStream();
                        output.write(("HTTP/1.1 200 OK\r\nContent-Type: audio/mp4\r\nContent-Length: "+bytes.length+"\r\nConnection: close\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                        if(request.startsWith("GET "))output.write(bytes);
                        output.flush();
                    }catch(java.io.IOException e){if(server.isClosed())return;}
                }
            },"ring-fixture-server");
            fixture.setDaemon(true);fixture.start();
            String url="http://127.0.0.1:"+server.getLocalPort()+"/fixture.m4a";
            org.json.JSONObject format=new org.json.JSONObject().put("format_id","fixture")
                    .put("url",url).put("ext","m4a").put("protocol","https").put("vcodec","none")
                    .put("acodec","aac").put("filesize",bytes.length).put("abr",128);
            org.json.JSONObject data=new org.json.JSONObject().put("id","ring-fixture")
                    .put("title","Ring synthetic audio").put("extractor","generic").put("extractor_key","Generic")
                    .put("webpage_url",url).put("duration",3).put("is_live",false)
                    .put("formats",new org.json.JSONArray().put(format));
            Files.write(info.toPath(),data.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var request=new com.yausername.youtubedl_android.YoutubeDLRequest(java.util.Collections.emptyList());
            request.addOption("--load-info-json",info.getAbsolutePath());
            String title=YouTubeImport.executeAudio(c,request,dest,new JobControl(60000),(stage,progress)->{});
            check(title.equals("Ring synthetic audio.m4a"),"Provider title and extension: "+title);
            check(java.util.Arrays.equals(bytes,Files.readAllBytes(dest.toPath())),"Importer delivered exact local AAC bytes");
            List<AudioEngine.Track> tracks=AudioEngine.inspect(dest,new JobControl(30000));
            check(tracks.size()==1,"Imported audio readable by Android");
            AudioEngine.convert(dest,converted,tracks.get(0).index(),1000,2000,false,new JobControl(30000));
            check(converted.length()>44,"Imported audio converted to ringtone");
        }finally{info.delete();dest.delete();}
    }
    private static boolean containsText(android.view.View view,String part){
        if(view instanceof android.widget.TextView text && text.getText()!=null && text.getText().toString().contains(part))return true;
        if(view instanceof android.view.ViewGroup group)for(int i=0;i<group.getChildCount();i++)if(containsText(group.getChildAt(i),part))return true;
        return false;
    }
    private static void check(boolean b,String detail){if(!b)throw new AssertionError(detail);}
    @Override public void onStart(){
        super.onStart();
        Bundle results=new Bundle();
        try{
            Context c=getTargetContext();
            boolean evaluation="company.sala.ring.evaluation".equals(c.getPackageName());
            if(evaluation){
                // Test the actual evaluation build's link recognition without network access.
                var old=android.os.StrictMode.getThreadPolicy();
                try{
                    android.os.StrictMode.setThreadPolicy(new android.os.StrictMode.ThreadPolicy.Builder().detectNetwork().penaltyDeath().build());
                    var method=Class.forName("company.sala.ring.NewPipeLinkCheck").getMethod("matches",String.class);
                    check(Boolean.TRUE.equals(method.invoke(null,"https://www.youtube.com/watch?v=RINGtest001")),"NewPipe local check of supported link");
                    check(Boolean.FALSE.equals(method.invoke(null,"https://example.invalid/watch?v=RINGtest001")),"NewPipe cannot expand Ring allowlist");
                }finally{android.os.StrictMode.setThreadPolicy(old);}
                check(c.getApplicationInfo().loadLabel(c.getPackageManager()).toString().equals(c.getString(R.string.evaluation_app_name)),"Distinct evaluation app label");
                results.putString("NEWPIPE_OFFLINE_PROBE","PASS");
            }
            check((c.getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP)==0,"App backup disabled");
            check(c.getDrawable(R.mipmap.ic_ring)!=null,"Adaptive launcher icon loads on this Android version");
            check(c.getResources().getQuantityString(R.plurals.removed_count,1,1).equals("Removed 1 unused sound."),"Singular sound count");
            check(c.getResources().getQuantityString(R.plurals.removed_count,2,2).equals("Removed 2 unused sounds."),"Plural sound count");
            try(android.content.res.XmlResourceParser parser=c.getResources().getXml(R.xml.ring_data_extraction)){
                boolean cloud=false,transfer=false;int excluded=0;
                for(int event=parser.next();event!=org.xmlpull.v1.XmlPullParser.END_DOCUMENT;event=parser.next()){
                    if(event!=org.xmlpull.v1.XmlPullParser.START_TAG)continue;
                    if("cloud-backup".equals(parser.getName()))cloud=true;
                    if("device-transfer".equals(parser.getName()))transfer=true;
                    if("exclude".equals(parser.getName()))excluded++;
                }
                check(cloud&&transfer&&excluded==18,"Explicit cloud and transfer exclusion rules");
            }
            // Check that the pinned native engine can unpack on the emulator without
            // contacting YouTube or downloading any external media.
            File cachedEngine=new File(c.getNoBackupFilesDir(),"youtubedl-android/yt-dlp/yt-dlp");
            check(cachedEngine.getParentFile().isDirectory()||cachedEngine.getParentFile().mkdirs(),"Engine fixture directory");
            Files.write(cachedEngine.toPath(),new byte[]{1,2,3});
            YouTubeImport.initialize(c);
            check(cachedEngine.length()>1000000,"Stale cached engine replaced");
            var versionRequest=new com.yausername.youtubedl_android.YoutubeDLRequest(java.util.Collections.emptyList());
            versionRequest.addOption("--version");
            var versionResponse=com.yausername.youtubedl_android.YoutubeDL.getInstance().execute(versionRequest,"ring-version-fixture",null);
            check(versionResponse.getOut().trim().equals(EngineBundle.VERSION),"Pinned engine actually runs: "+versionResponse.getOut());
            check(YouTubeImport.classify("HTTP Error 403: Forbidden")==YouTubeImport.Kind.UNAVAILABLE,"Provider denial classification");
            check(YouTubeImport.classify("Requested format is not available")==YouTubeImport.Kind.NO_AUDIO,"Missing format classification");
            check(YouTubeImport.classify("Connection timed out")==YouTubeImport.Kind.NETWORK,"Network failure classification");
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
                exerciseEmbeddedImport(c,encoded,out);
                results.putString("IMPORT_ENGINE","PASS");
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
                try{sessions.save(new SessionStore.State(src,"Wrong file","Wrong",0,0,1,0,false),true);throw new AssertionError("External session path accepted");}
                catch(java.io.IOException expected){}
                File abandoned=new File(c.getCacheDir(),"ring-yt-test-abandoned");
                check(abandoned.mkdir(),"Create abandoned import fixture");
                Files.write(new File(abandoned,"partial").toPath(),new byte[]{1,2,3});
                YouTubeImport.cleanupAbandoned(c);check(!abandoned.exists(),"Abandoned import cache cleaned");

                int type=RingtoneManager.TYPE_RINGTONE;
                check(android.provider.Settings.System.canWrite(c),"Grant WRITE_SETTINGS app-op on emulator before test");
                Uri before=RingtoneManager.getActualDefaultRingtoneUri(c,type);
                try{ToneStore.install(c,out,"Invalid category",99,new JobControl(30000));throw new AssertionError("Invalid category accepted");}
                catch(java.io.IOException expected){}
                File invalid=File.createTempFile("invalid-audio-",".wav",c.getCacheDir());
                try{
                    Files.write(invalid.toPath(),new byte[]{1,2,3,4});
                    try{ToneStore.install(c,invalid,"Invalid data",type,new JobControl(30000));throw new AssertionError("Invalid WAV installed");}
                    catch(java.io.IOException expected){}
                    check(ToneStore.same(c,before,RingtoneManager.getActualDefaultRingtoneUri(c,type)),"Invalid input did not alter default");
                }finally{invalid.delete();}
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
                int alarm=RingtoneManager.TYPE_ALARM;Uri priorAlarm=RingtoneManager.getActualDefaultRingtoneUri(c,alarm);
                Uri alarmUri=ToneStore.reuse(c,key,alarm,new JobControl(30000));
                check(ToneStore.same(c,alarmUri,RingtoneManager.getActualDefaultRingtoneUri(c,alarm)),"Saved sound reused for alarm");
                ToneStore.restore(c,alarm,new JobControl(30000));
                check(ToneStore.same(c,priorAlarm,RingtoneManager.getActualDefaultRingtoneUri(c,alarm)),"Alarm restored");
                ToneStore.restore(c,notification,new JobControl(30000));
                check(ToneStore.same(c,priorNotification,RingtoneManager.getActualDefaultRingtoneUri(c,notification)),"Notification restored");
                ToneStore.restore(c,type,new JobControl(30000));
                check(ToneStore.same(c,before,RingtoneManager.getActualDefaultRingtoneUri(c,type)),"Previous ringtone restored");
                ToneStore.delete(c,key,new JobControl(30000));
                check(ToneStore.list(c,new JobControl(30000)).stream().noneMatch(t->t.key().equals(key)),"Individual deletion");
                List<ToneStore.SavedTone> remaining=ToneStore.list(c,new JobControl(30000));
                check(!remaining.isEmpty(),"Other saved sounds retained after individual deletion");
                for(ToneStore.SavedTone tone:remaining)if(!tone.protectedSound())ToneStore.delete(c,tone.key(),new JobControl(30000));

                // Verify the empty home, link import disclosure and library.
                Intent launch=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Activity a=startActivitySync(launch);waitForIdleSync();
                awaitText(a,"Choose a song or video to get started.");
                runOnMainSync(()->{check(visibleText(a,c.getString(R.string.onboard_steps))||visibleText(a,c.getString(evaluation?R.string.evaluation_update:R.string.whats_new)),"Nonblocking introductory note");check(visibleText(a,"Search YouTube"),"Primary action remains available next to note");findText(a.getWindow().getDecorView(),"Dismiss").performClick();check(!visibleText(a,"Dismiss"),"Dismiss note without blocking");});
                check(UxFeedback.prefs(c).getBoolean("onboardingDone",false),"Dismiss persisted");capture("01-home");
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
                        android.widget.AutoCompleteTextView query=(android.widget.AutoCompleteTextView)findInput(a.getWindow().getDecorView(),"Song or artist");
                        check(query!=null,"Native autocomplete search field");
                        query.setText("Pia");
                        ((android.widget.Filterable)query.getAdapter()).getFilter().filter("Pia");
                    });
                    Thread.sleep(700);waitForIdleSync();
                    runOnMainSync(()->{
                        android.widget.AutoCompleteTextView query=(android.widget.AutoCompleteTextView)findInput(a.getWindow().getDecorView(),"Song or artist");
                        check(query.getAdapter().getCount()==1&&"Original Piano".equals(query.getAdapter().getItem(0)),"Matching history suggestion via native adapter");
                        query.setText("");
                    });
                    openHomeMore(a,1);
                    android.app.AlertDialog history=awaitDialog(a,"historyDialog",c.getString(R.string.search_recent));
                    runOnMainSync(()->{check(history.getListView().getCount()==1,"History accessible via More");history.getListView().performItemClick(history.getListView().getChildAt(0),0,0);});
                    waitForIdleSync();
                    check(searchMonitor.getHits()==2,"Recent query opens search");
                    openHomeMore(a,1);
                    android.app.AlertDialog clear=awaitDialog(a,"historyDialog",c.getString(R.string.search_recent));
                    runOnMainSync(()->clear.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).performClick());waitForIdleSync();
                    check(SearchHistory.decode(c.getSharedPreferences("ring-search",Context.MODE_PRIVATE).getString("recent","")).isEmpty(),"History cleared");
                }finally{removeMonitor(searchMonitor);}
                // A synthetic result exercises the actual result/confirmation path. No network request.
                ActivityMonitor selectedMonitor=addMonitor(YouTubeSearchActivity.class.getName(),
                    new ActivityResult(Activity.RESULT_OK,new Intent().setData(Uri.parse("https://youtu.be/abcdefghijk"))),true);
                try{
                    runOnMainSync(()->{
                        findInput(a.getWindow().getDecorView(),"Song or artist").setText("Test selection");
                        findText(a.getWindow().getDecorView(),"Search YouTube").performClick();
                    });
                    android.app.AlertDialog confirmation=awaitLinkDialog(a,c.getString(R.string.youtube_confirm_title));
                    check(selectedMonitor.getHits()==1,"Selected result delivered");
                    if(evaluation)runOnMainSync(()->check(containsText(confirmation.getWindow().getDecorView(),c.getString(R.string.newpipe_link_verified)),
                        "Evaluation explains local recognition and unchanged importer"));
                    runOnMainSync(()->confirmation.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick());waitForIdleSync();
                    runOnMainSync(()->{
                        check(visibleText(a,"Continue"),"Cancelled confirmation leaves link available");
                        check(SearchHistory.decode(c.getSharedPreferences("ring-search",Context.MODE_PRIVATE).getString("recent","")).contains("Test selection"),"Recent queries saved immediately");
                        findText(a.getWindow().getDecorView(),"Hide link").performClick();
                    });
                }finally{removeMonitor(selectedMonitor);}
                runOnMainSync(()->{
                    check(visibleText(a,"Choose a song or video"),"Import button visible");
                    check(!visibleText(a,"Choose your favourite part"),"Editor hidden without audio");
                    findText(a.getWindow().getDecorView(),"Paste a link").performClick();
                    check(visibleText(a,"Continue"),"Link controls expand");
                    a.onBackPressed();
                    check(visibleText(a,"Search YouTube")&&!visibleText(a,"Hide link"),"Back closes expanded link form without exiting Ring");
                });
                openHomeMore(a,0);
                awaitText(a,"No saved ringtones yet. Create one to see it here.");
                runOnMainSync(a::finish);waitForIdleSync();

                File corrupt=sessions.create();Files.write(corrupt.toPath(),new byte[]{0,1,2,3});
                sessions.save(new SessionStore.State(corrupt,"Broken","Broken",0,0,1,0,false),true);
                Activity repaired=startActivitySync(launch);waitForIdleSync();
                awaitText(repaired,c.getString(R.string.session_invalid));
                check(sessions.load()==null&&!corrupt.exists(),"Corrupt session removed without blocking startup");
                check(SearchHistory.decode(c.getSharedPreferences("ring-search",Context.MODE_PRIVATE).getString("recent","")).contains("Test selection"),"Recent search survived relaunch");
                // Deliver a locally generated audio file through the Android picker result.
                android.content.ContentValues media=new android.content.ContentValues();
                media.put(android.provider.MediaStore.Audio.Media.DISPLAY_NAME,"RingTestFixture.wav");
                media.put(android.provider.MediaStore.Audio.Media.MIME_TYPE,"audio/wav");
                media.put(android.provider.MediaStore.Audio.Media.RELATIVE_PATH,"Music/RingTests");
                media.put(android.provider.MediaStore.Audio.Media.IS_PENDING,1);
                Uri fixture=c.getContentResolver().insert(android.provider.MediaStore.Audio.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY),media);
                check(fixture!=null,"Local picker fixture created");
                try{
                    try(java.io.OutputStream dest=c.getContentResolver().openOutputStream(fixture)){Files.copy(src.toPath(),dest);}
                    android.content.IntentFilter pickerFilter=new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
                    pickerFilter.addCategory(Intent.CATEGORY_OPENABLE);
                    pickerFilter.addDataType("*/*");
                    ActivityMonitor picker=addMonitor(pickerFilter,new ActivityResult(Activity.RESULT_OK,new Intent().setData(fixture)),true);
                    try{
                        runOnMainSync(()->findText(repaired.getWindow().getDecorView(),"Choose a song or video").performClick());
                        awaitText(repaired,"Choose your favourite part");
                        check(picker.getHits()==1,"Picker result returned to editor");
                        check(sessions.load()!=null&&sessions.load().file().length()>44,"Private copy imported");
                    }finally{removeMonitor(picker);}
                }finally{runOnMainSync(repaired::finish);waitForIdleSync();c.getContentResolver().delete(fixture,null,null);sessions.clear();}

                File restoredSource=sessions.create();Files.copy(src.toPath(),restoredSource.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                sessions.save(new SessionStore.State(restoredSource,"Test.wav","Test",0,1000,1,0,false,false,false,0),true);
                Activity restored=startActivitySync(launch);waitForIdleSync();
                awaitText(restored,"Your last clip is ready.");
                runOnMainSync(()->{
                    check(visibleText(restored,"Make a ringtone")&&visibleText(restored,"Continue last clip"),"Cold launch stays on Home with saved clip");
                    check(!visibleText(restored,"Choose your favourite part"),"Editor does not take over Home");
                    findText(restored.getWindow().getDecorView(),"Continue last clip").performClick();
                });waitForIdleSync();capture("02-editor");
                runOnMainSync(()->{
                    check(visibleText(restored,"Choose your favourite part"),"Restored editor visible on demand");
                    check(visibleText(restored,"Preview"),"Preview visible");
                    check(visibleText(restored,"Set ringtone"),"Set action visible");
                    check(((android.widget.Spinner)field(restored,"categoryPicker")).isShown()&&((android.view.View)field(restored,"durationChoice")).isShown(),"Native simple editor selectors");
                    check(!visibleText(restored,"Sound name"),"Advanced controls hidden");
                    findText(restored.getWindow().getDecorView(),"More options").performClick();
                    check(!visibleText(restored,"Sound name"),"Name options collapsed separately");
                    findText(restored.getWindow().getDecorView(),"Name & file options").performClick();
                    check(visibleText(restored,"Sound name"),"Name controls open");
                    findText(restored.getWindow().getDecorView(),"Audio effects").performClick();
                    check(visibleText(restored,"Gentle fade at the start and end"),"Audio effects open");
                    findText(restored.getWindow().getDecorView(),"Hide options").performClick();
                    WaveformView wave=findWave(restored.getWindow().getDecorView());check(wave!=null,"Interactive waveform found");
                    Bundle progress=new Bundle();progress.putFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,2f);
                    check(wave.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),progress),"Accessible waveform adjustment");
                    check(!visibleText(restored,"Listen to original"),"Secondary options hidden in simple editor");
                    clickField(restored,"durationChoice");
                });
                android.app.AlertDialog calls=awaitDialog(restored,"durationDialog",c.getString(R.string.duration));
                runOnMainSync(()->{
                    check("Whole clip".equals(calls.getListView().getAdapter().getItem(0)),"Short calls clip preset");
                    calls.dismiss();chooseCategory(restored,1,"Notifications");
                    check(visibleText(restored,"Set notification"),"Category selection updates primary action");
                    clickField(restored,"durationChoice");
                });
                android.app.AlertDialog durations=awaitDialog(restored,"durationDialog",c.getString(R.string.duration));capture("09-notification-presets");
                runOnMainSync(()->{
                    java.util.ArrayList<String> labels=new java.util.ArrayList<>();
                    for(int i=0;i<durations.getListView().getCount();i++)labels.add(String.valueOf(durations.getListView().getAdapter().getItem(i)));
                    check(labels.contains("1 sec")&&labels.contains("3 sec")&&!labels.contains("15 sec"),"Contextual notification presets");
                    durations.dismiss();chooseCategory(restored,0,"Calls");
                    findText(restored.getWindow().getDecorView(),"Set ringtone").performClick();
                });
                awaitText(restored,"Your sound is ready!");capture("03-success");
                runOnMainSync(()->{
                    check(visibleText(restored,"Test sound")&&visibleText(restored,"Undo change"),"Success screen has test and undo");
                    check(visibleText(restored,"Make another ringtone")&&visibleText(restored,"Edit this clip again"),"Success includes next actions");
                    findText(restored.getWindow().getDecorView(),"Edit this clip again").performClick();
                    check(visibleText(restored,"Choose your favourite part"),"Edit again reopens current clip");
                    findText(restored.getWindow().getDecorView(),"Set ringtone").performClick();
                });
                awaitText(restored,"Your sound is ready!");
                runOnMainSync(()->findText(restored.getWindow().getDecorView(),"Undo change").performClick());
                awaitText(restored,"Your previous sound has been restored.");
                openHomeMore(restored,0);
                awaitText(restored,"Saved sounds: 1");capture("04-library");
                runOnMainSync(()->{
                    check(visibleText(restored,"Use again")&&visibleText(restored,"More")&&!visibleText(restored,"Delete"),"Library secondary actions collapsed");
                    findText(restored.getWindow().getDecorView(),"More").performClick();
                });
                android.app.AlertDialog toneMenu=awaitDialog(restored,"toneMoreDialog",null);
                runOnMainSync(()->{check(toneMenu.getListView().getCount()>=1,"Tone More menu available");toneMenu.dismiss();restored.finish();});
                waitForIdleSync();sessions.clear();
                for(ToneStore.SavedTone tone:ToneStore.list(c,new JobControl(30000)))if(!tone.protectedSound())ToneStore.delete(c,tone.key(),new JobControl(30000));
                // Full history must not displace primary source choices or appear without matching query.
                List<String> seeded=java.util.stream.IntStream.rangeClosed(1,20).mapToObj(i->"Local QA recording "+i).collect(java.util.stream.Collectors.toList());
                c.getSharedPreferences("ring-search",Context.MODE_PRIVATE).edit().putString("recent",String.join("\n",seeded)).commit();
                UxFeedback.prefs(c).edit().putString("seenVersion","2.3.1").putBoolean("onboardingDone",true).commit();
                Activity historyHome=startActivitySync(launch);awaitText(historyHome,"Choose a song or video to get started.");
                runOnMainSync(()->{
                    check(visibleText(historyHome,c.getString(evaluation?R.string.evaluation_update:R.string.whats_new)),"Update note visible on version change");
                    check(visibleText(historyHome,"Search YouTube"),"Update note is nonblocking");
                    findText(historyHome.getWindow().getDecorView(),"Dismiss").performClick();
                    check(!visibleText(historyHome,c.getString(evaluation?R.string.evaluation_update:R.string.whats_new)),"Update note dismisses");
                    check(!visibleText(historyHome,"Local QA recording 1"),"History no longer expands default home");
                    for(String title:new String[]{"Search YouTube","Choose a song or video","Paste a link","More"}){
                        android.view.View v=findText(historyHome.getWindow().getDecorView(),title);android.graphics.Rect rect=new android.graphics.Rect();
                        check(v!=null&&v.getGlobalVisibleRect(rect)&&rect.height()>=v.getHeight()/2,"Primary choice remains on screen: "+title);
                    }
                });capture("05-full-history-home");
                openHomeMore(historyHome,1);
                android.app.AlertDialog full=awaitDialog(historyHome,"historyDialog",c.getString(R.string.search_recent));
                runOnMainSync(()->check(full.getListView().getCount()==20,"All twenty searches in separate dialog"));capture("06-history-dialog");
                runOnMainSync(()->full.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick());waitForIdleSync();
                openHomeMore(historyHome,2);
                runOnMainSync(()->{
                    android.widget.CheckBox sound=(android.widget.CheckBox)findText(historyHome.getWindow().getDecorView(),c.getString(R.string.button_sounds));
                    check(sound!=null&&!sound.isChecked(),"Button sounds off by default");
                    sound.performClick();check(UxFeedback.prefs(c).getBoolean("buttonSounds",false),"Sound option persisted");
                    android.view.View more=findText(historyHome.getWindow().getDecorView(),c.getString(R.string.settings_more));
                    check(more.isSoundEffectsEnabled(),"Enabled button sounds applied to controls");
                    sound.performClick();check(!more.isSoundEffectsEnabled(),"Muted button sounds applied");
                    check(visibleText(historyHome,c.getString(R.string.background_alerts)),"Alert opt-in available");
                });capture("10-settings");
                runOnMainSync(()->findText(historyHome.getWindow().getDecorView(),c.getString(R.string.settings_more)).performClick());
                android.app.AlertDialog help=awaitDialog(historyHome,"settingsMoreDialog",c.getString(R.string.settings_more));
                runOnMainSync(()->help.getListView().performItemClick(help.getListView().getChildAt(0),0,0));
                awaitText(historyHome,c.getString(R.string.library_empty)+"\n\n"+c.getString(R.string.review_warning));capture("07-review-sounds");
                runOnMainSync(historyHome::finish);waitForIdleSync();
                File landscapeSource=sessions.create();Files.copy(src.toPath(),landscapeSource.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                sessions.save(new SessionStore.State(landscapeSource,"Landscape.wav","Landscape",0,0,3,1,false,true,true,0),true);
                Activity landscape=startActivitySync(launch);awaitText(landscape,"Your last clip is ready.");
                runOnMainSync(()->findText(landscape.getWindow().getDecorView(),"Continue last clip").performClick());waitForIdleSync();
                runOnMainSync(()->landscape.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));Thread.sleep(1500);waitForIdleSync();
                runOnMainSync(()->{
                    WaveformView wave=findWave(landscape.getWindow().getDecorView());android.graphics.Rect rect=new android.graphics.Rect();
                    check(wave!=null&&wave.getGlobalVisibleRect(rect)&&rect.height()>=wave.getHeight()/2,"Waveform remains visible in landscape without scrolling");
                    check(visibleText(landscape,"Set notification"),"Landscape keeps the selected sound type");
                });capture("08-landscape-waveform");
                runOnMainSync(()->landscape.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));Thread.sleep(900);runOnMainSync(landscape::finish);waitForIdleSync();sessions.clear();

                // The system notification and service lifetime are tested with a synthetic bounded task:
                // no remote audio, no protected media and no reliance on a network connection.
                Activity background=startActivitySync(launch);awaitText(background,c.getString(R.string.ready_home));
                android.app.NotificationManager nm=c.getSystemService(android.app.NotificationManager.class);
                check(TaskService.canNotify(c),"Notification permission granted by QA workflow");
                JobControl[] job={null};
                runOnMainSync(()->{
                    try{
                        java.lang.reflect.Method begin=MainActivity.class.getDeclaredMethod("begin",int.class);begin.setAccessible(true);
                        job[0]=(JobControl)begin.invoke(background,R.string.importing);
                        java.lang.reflect.Method support=MainActivity.class.getDeclaredMethod("supportBackground",JobControl.class,int.class);support.setAccessible(true);support.invoke(background,job[0],R.string.importing);
                        check(Boolean.TRUE.equals(field(background,"backgroundJob")),"User-started foreground service allowed");
                    }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                });
                awaitNotification(nm,TaskService.WORK_ID,true);
                runOnMainSync(()->background.onBackPressed());
                android.app.AlertDialog working=awaitDialog(background,"workingBackDialog",c.getString(R.string.work_in_progress));
                runOnMainSync(()->{
                    check(working.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).isShown(),"Back offers continued background work");
                    working.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();
                    check(Boolean.TRUE.equals(field(background,"busy")),"Keep waiting does not cancel");
                });waitForIdleSync();
                runOnMainSync(()->background.onBackPressed());
                android.app.AlertDialog leave=awaitDialog(background,"workingBackDialog",c.getString(R.string.work_in_progress));capture("13-background-back");
                runOnMainSync(()->{
                    TaskService.progress(c,job[0],c.getString(R.string.processing_audio),42);
                    leave.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).performClick();
                });
                Thread.sleep(1000);
                runOnMainSync(()->{
                    try{java.lang.reflect.Method finish=MainActivity.class.getDeclaredMethod("finish",JobControl.class,String.class);finish.setAccessible(true);finish.invoke(background,job[0],c.getString(R.string.background_done));}
                    catch(ReflectiveOperationException e){throw new AssertionError(e);}
                });
                awaitNotification(nm,TaskService.WORK_ID,false);awaitNotification(nm,TaskService.RESULT_ID,true);
                nm.cancel(TaskService.RESULT_ID);
                runOnMainSync(background::finish);waitForIdleSync();
                // Search skeleton exists immediately; error state hides it and exposes retry.
                Intent browse=new Intent(c,YouTubeSearchActivity.class).putExtra(YouTubeSearchActivity.QUERY,"local recording test").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Activity search=startActivitySync(browse);
                runOnMainSync(()->{
                    try{
                        java.lang.reflect.Method begin=YouTubeSearchActivity.class.getDeclaredMethod("beginLoad");begin.setAccessible(true);begin.invoke(search);
                        android.view.View skeleton=(android.view.View)field(search,"skeleton");check(skeleton.isShown(),"Search result skeleton shown during wait");
                    }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                });capture("11-search-loading");
                runOnMainSync(()->{
                    try{java.lang.reflect.Method error=YouTubeSearchActivity.class.getDeclaredMethod("showError",int.class);error.setAccessible(true);error.invoke(search,R.string.search_web_error);
                        check(!((android.view.View)field(search,"skeleton")).isShown()&&visibleText(search,c.getString(R.string.search_retry)),"Search error hides skeleton and exposes retry");
                    }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                });capture("12-search-error");
                runOnMainSync(search::finish);waitForIdleSync();
                results.putString("UX_SPECS","PASS");
            }finally{src.delete();out.delete();encoded.delete();}
            results.putString("RING_TESTS","PASS");
            finish(Activity.RESULT_OK,results);
        }catch(Throwable failure){
            results.putString("RING_TESTS","FAIL");results.putString("stack",android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED,results);
        }
    }
    private static Object field(Activity a,String name){
        try{java.lang.reflect.Field f=a.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(a);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void clickField(Activity a,String name){((android.view.View)field(a,name)).performClick();}
    private void openHomeMore(Activity a,int index)throws Exception{
        runOnMainSync(()->clickField(a,"homeMore"));
        android.app.AlertDialog menu=awaitDialog(a,"moreDialog",getTargetContext().getString(R.string.search_other_options));
        runOnMainSync(()->menu.getListView().performItemClick(menu.getListView().getChildAt(index),index,index));waitForIdleSync();
    }
    private void awaitNotification(android.app.NotificationManager manager,int id,boolean expected)throws InterruptedException{
        long deadline=android.os.SystemClock.elapsedRealtime()+8000;
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            boolean present=java.util.Arrays.stream(manager.getActiveNotifications()).anyMatch(n->n.getId()==id);
            if(present==expected)return;Thread.sleep(100);
        }throw new AssertionError("Notification "+id+" expected="+expected);
    }
    private static void chooseCategory(Activity a,int index,String label){
        android.view.View button=findText(a.getWindow().getDecorView(),label);
        if(button instanceof android.widget.Button){button.performClick();return;}
        // Responsive category picker for narrow/large-text screens. Invoke its selection path synchronously.
        try{java.lang.reflect.Field f=MainActivity.class.getDeclaredField("categoryPicker");f.setAccessible(true);android.widget.Spinner spinner=(android.widget.Spinner)f.get(a);check(spinner.isShown(),"Responsive category selector visible");spinner.setSelection(index);spinner.getOnItemSelectedListener().onItemSelected(spinner,null,index,index);}catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private void capture(String label){
        try{waitForIdleSync();Thread.sleep(350);android.graphics.Bitmap screenshot=getUiAutomation().takeScreenshot();if(screenshot==null)return;
            File dir=new File(getTargetContext().getFilesDir(),"ux-audit");dir.mkdirs();
            try(java.io.OutputStream out=new java.io.FileOutputStream(new File(dir,label+".png"))){screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}finally{screenshot.recycle();}
        }catch(Exception ignored){/* screenshot availability must not affect core functional tests */}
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
    /** Inspect the application's actual dialog window, not whichever emulator window has accessibility focus. */
    private android.app.AlertDialog awaitLinkDialog(Activity activity,String title)throws Exception{
        return awaitDialog(activity,"linkDialog",title);
    }
    private android.app.AlertDialog awaitDialog(Activity activity,String fieldName,String title)throws Exception{
        java.lang.reflect.Field field=MainActivity.class.getDeclaredField(fieldName);field.setAccessible(true);
        long deadline=android.os.SystemClock.elapsedRealtime()+12000;
        android.app.AlertDialog[] dialog={null};
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            runOnMainSync(()->{
                try{
                    android.app.AlertDialog d=(android.app.AlertDialog)field.get(activity);
                    if(d!=null&&d.isShowing()&&(title==null||findText(d.getWindow().getDecorView(),title)!=null))dialog[0]=d;
                }catch(IllegalAccessException e){throw new AssertionError(e);}
            });
            if(dialog[0]!=null)return dialog[0];
            Thread.sleep(100);
        }
        StringBuilder state=new StringBuilder("Expected dialog: ").append(title);
        runOnMainSync(()->{
            try{
                for(String name:new String[]{"externalRequest","waitingLink","busy","foreground","confirmLink","linkDialog","shares"}){
                    java.lang.reflect.Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);state.append("; ").append(name).append("=").append(f.get(activity));
                }
            }catch(ReflectiveOperationException e){state.append("; ").append(e);}
        });
        throw new AssertionError(state.toString());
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
