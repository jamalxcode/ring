package company.sala.ring;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {
    private static final int PICK=10,WRITE_SETTINGS=11;
    private static final int BG=Color.rgb(16,16,27),CARD=Color.rgb(31,30,48);
    private static final int TEXT=Color.rgb(248,246,255),MUTED=Color.rgb(188,185,207),PURPLE=Color.rgb(175,162,255);
    private static final long TIMEOUT_MS=180_000;
    // Serializes media and system-sound changes even across activity recreation.
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ArrayList<View> controls=new ArrayList<>();
    private final ArrayDeque<Share> shares=new ArrayDeque<>();
    private record Share(Uri uri,String link){}
    private record Imported(File file,String title,List<AudioEngine.Track> tracks){}
    private interface ImportJob {String run(File file,JobControl job)throws Exception;}
    private enum PermissionAction {INSTALL,RESTORE}
    private PermissionAction pendingPermission=PermissionAction.INSTALL;
    private EditText link,name;
    private TextView sourceLabel,segmentLabel,status,footer;
    private SeekBar start,length;
    private ProgressBar progress;
    private Button preview,install,restore,minus,plus,cancel,cancelFooter,clear,remove;
    private Spinner type,track;
    private CheckBox compact;
    private SessionStore sessions;
    private File source,previewFile;
    private String sourceTitle="";
    private List<AudioEngine.Track> tracks=java.util.Collections.emptyList();
    private long durationMs;
    private boolean busy,updating,destroyed,foreground,waitingLink;
    private JobControl active;
    private Runnable timeout;
    private MediaPlayer player;
    private AudioFocusRequest focus;
    private AudioManager audio;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state); sessions=new SessionStore(this);audio=getSystemService(AudioManager.class);
        if(state!=null) {
            if("RESTORE".equals(state.getString("permission")))pendingPermission=PermissionAction.RESTORE;
        }
        buildUi();
        if(state!=null&&state.getString("link")!=null)link.setText(state.getString("link"));
        startup();
        consumeIntent(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);consumeIntent(intent);}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putString("permission",pendingPermission.name());out.putString("link",link.getText().toString());
        saveSession(false);
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void add(LinearLayout parent,View view,int margin){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(margin);parent.addView(view,lp);}
    private LinearLayout group(LinearLayout parent){
        LinearLayout box=column();box.setBackground(rounded(CARD,20));box.setPadding(dp(18),dp(16),dp(18),dp(18));add(parent,box,16);return box;
    }
    private Button button(String title,boolean primary,Runnable callback){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(15);b.setMinHeight(dp(48));b.setTextColor(primary?BG:TEXT);
        b.setBackgroundTintList(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
                new int[]{Color.rgb(83,81,101),primary?PURPLE:Color.rgb(63,61,86)}));
        b.setOnClickListener(v->callback.run());controls.add(b);return b;
    }
    private EditText field(String hint){
        EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(hint);e.setTextSize(15);controls.add(e);return e;
    }
    private void rowButtons(LinearLayout parent,Button left,Button right){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(8);row.addView(right,p);add(parent,row,8);
    }
    private Spinner spinner(LinearLayout parent,String[] values){
        Spinner s=new Spinner(this);setOptions(s,values);controls.add(s);add(parent,s,8);return s;
    }
    private void setOptions(Spinner s,String[] values){
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);
    }

    private void buildUi(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);scroll.setClipToPadding(false);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            }else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout root=column();root.setPadding(dp(20),dp(20),dp(20),dp(24));scroll.addView(root);
        add(root,text("Ring",38,TEXT,true),0);add(root,text("Make your own ringtone.",16,MUTED,false),2);
        status=text("Opening Ring…",14,PURPLE,true);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(root,status,12);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setVisibility(View.GONE);add(root,progress,4);
        cancel=button("Cancel operation",false,this::cancelOperation);controls.remove(cancel);cancel.setVisibility(View.GONE);add(root,cancel,4);

        LinearLayout input=group(root);add(input,text("Import audio or video",20,TEXT,true),0);
        link=field("Paste or share a link");link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);add(input,link,8);
        add(input,button("Use link",false,this::useLink),6);add(input,button("Choose audio / video file",true,this::chooseFile),6);
        add(input,text("YouTube links open the authorized export guide. Direct media links must be your own or public-domain files.",13,MUTED,false),8);

        LinearLayout editor=group(root);sourceLabel=text("No file selected",19,TEXT,true);add(editor,sourceLabel,0);
        name=field("Ringtone name");name.setText("My ringtone");name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});add(editor,name,8);
        add(editor,text("Audio track",14,MUTED,false),10);track=spinner(editor,new String[]{"No audio track"});
        segmentLabel=text("Select a file to choose a segment.",15,PURPLE,true);add(editor,segmentLabel,12);
        add(editor,text("Start position",14,MUTED,false),12);start=new SeekBar(this);start.setContentDescription("Start position");start.setMax(0);controls.add(start);add(editor,start,4);
        minus=button("− 1 second",false,()->adjustStart(-1000));plus=button("+ 1 second",false,()->adjustStart(1000));rowButtons(editor,minus,plus);
        add(editor,text("Length (up to 60 seconds)",14,MUTED,false),10);length=new SeekBar(this);length.setMin(1);length.setMax(60);length.setContentDescription("Clip duration");controls.add(length);add(editor,length,4);
        SeekBar.OnSeekBarChangeListener changed=new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int value,boolean user){if(!updating&&user){stopPreview("Clip changed.");updateRange();}}
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){saveSession(false);}
        };
        start.setOnSeekBarChangeListener(changed);length.setOnSeekBarChangeListener(changed);
        compact=new CheckBox(this);compact.setText("Compact WAV (up to 24 kHz)");compact.setTextColor(TEXT);controls.add(compact);add(editor,compact,8);
        compact.setOnCheckedChangeListener((b,v)->{if(!updating){stopPreview("Output format changed.");saveSession(false);}});
        preview=button("Preview clip",false,this::previewClip);add(editor,preview,8);
        clear=button("Clear imported file",false,this::clearSession);add(editor,clear,6);

        LinearLayout output=group(root);add(output,text("Set default sound",20,TEXT,true),0);
        add(output,text("16-bit WAV • on-device processing. Individual alarms, app notification channels and some dual-SIM settings may keep their own sound.",13,MUTED,false),4);
        type=spinner(output,new String[]{"Phone ringtone","Default notification","Default alarm"});
        install=button("Set selected sound",true,this::installTone);add(output,install,8);
        restore=button("Restore previous sound",false,this::restoreTone);add(output,restore,6);
        remove=button("Remove unused Ring tones",false,this::removeTones);add(output,remove,6);
        add(output,button("Open Android sound settings",false,()->{
            try{startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS));}catch(Exception e){message("Open Android Settings > Sound.");}
        }),6);
        footer=text("Opening Ring…",14,MUTED,false);add(root,footer,12);
        cancelFooter=button("Cancel operation",false,this::cancelOperation);controls.remove(cancelFooter);cancelFooter.setVisibility(View.GONE);add(root,cancelFooter,4);
        AdapterView.OnItemSelectedListener listener=new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
                if(updating)return;
                if(p==track&&source!=null&&pos>=0&&pos<tracks.size()&&durationMs!=tracks.get(pos).durationMs()){
                    stopPreview("Audio track changed.");setTrackRange(tracks.get(pos).durationMs(),0,30);
                } else if(p==track&&source!=null)stopPreview("Audio track selected.");
                refreshControls();saveSession(false);
            }
            @Override public void onNothingSelected(AdapterView<?> p){}
        };
        track.setOnItemSelectedListener(listener);type.setOnItemSelectedListener(listener);
        setContentView(scroll);refreshControls();
    }

    private void message(String value){if(destroyed)return;status.setText(value);footer.setText(value);}
    private void refreshControls(){
        if(install==null||progress==null||restore==null)return;
        for(View v:controls)v.setEnabled(!busy);
        boolean loaded=source!=null&&!tracks.isEmpty()&&!busy;
        name.setEnabled(loaded);track.setEnabled(loaded&&tracks.size()>1);start.setEnabled(loaded&&start.getMax()>0);
        length.setEnabled(loaded&&length.getMax()>1);minus.setEnabled(loaded&&start.getProgress()>0);plus.setEnabled(loaded&&start.getProgress()<start.getMax());
        compact.setEnabled(loaded);preview.setEnabled(loaded);install.setEnabled(loaded);clear.setEnabled(loaded);
        restore.setEnabled(!busy&&ToneStore.hasPrevious(this,selectedType()));
        progress.setVisibility(busy?View.VISIBLE:View.GONE);cancel.setVisibility(busy?View.VISIBLE:View.GONE);
        cancel.setEnabled(active!=null&&!active.isCommitting());
        if(cancelFooter!=null){cancelFooter.setVisibility(busy?View.VISIBLE:View.GONE);cancelFooter.setEnabled(cancel.isEnabled());}
    }
    private int selectedType(){return switch(type.getSelectedItemPosition()){
        case 1->RingtoneManager.TYPE_NOTIFICATION;case 2->RingtoneManager.TYPE_ALARM;default->RingtoneManager.TYPE_RINGTONE;};}
    private AudioEngine.Track selectedTrack(){int p=track.getSelectedItemPosition();return p>=0&&p<tracks.size()?tracks.get(p):null;}
    private long clipLength(){return Math.min(durationMs,length.getProgress()*1000L);}
    private long clipStart(){return start.getProgress();}
    private String clock(long ms){return String.format(Locale.US,"%02d:%02d.%01d",ms/60000,(ms/1000)%60,(ms%1000)/100);}
    private void setTrackRange(long duration,int position,int seconds){
        updating=true;durationMs=duration;length.setMax((int)Math.min(60,Math.max(1,(duration+999)/1000)));
        length.setProgress(Math.max(1,Math.min(seconds,length.getMax())));
        start.setMax((int)Math.max(0,duration-clipLength()));start.setProgress(Math.max(0,Math.min(position,start.getMax())));updating=false;updateRange();
    }
    private void updateRange(){
        if(source==null)return;updating=true;start.setMax((int)Math.max(0,durationMs-clipLength()));
        segmentLabel.setText(clock(clipStart())+"  to  "+clock(clipStart()+clipLength())+"  •  "+
                String.format(Locale.US,"%.1f s",clipLength()/1000.0));updating=false;refreshControls();
    }
    private void adjustStart(int delta){stopPreview("Clip changed.");start.setProgress(Math.max(0,Math.min(start.getMax(),start.getProgress()+delta)));updateRange();saveSession(false);}

    private JobControl begin(String text){
        if(busy||destroyed)return null;
        busy=true;active=new JobControl(TIMEOUT_MS);JobControl job=active;message(text);refreshControls();
        timeout=()->{if(active==job&&job.cancel("Operation timed out.")){message("Timing out and cleaning up…");cancel.setEnabled(false);if(cancelFooter!=null)cancelFooter.setEnabled(false);}};
        ui.postDelayed(timeout,TIMEOUT_MS);return job;
    }
    private void cancelOperation(){
        if(active!=null&&active.cancel("Canceled by user.")){message("Canceling and cleaning up…");cancel.setEnabled(false);if(cancelFooter!=null)cancelFooter.setEnabled(false);}
        else if(active!=null&&active.isCommitting()){message("Finalizing system sound change…");cancel.setEnabled(false);if(cancelFooter!=null)cancelFooter.setEnabled(false);}
    }
    private void finish(JobControl job,String text){
        if(destroyed||active!=job)return;
        if(timeout!=null)ui.removeCallbacks(timeout);timeout=null;active=null;busy=false;message(text);refreshControls();
        ui.post(this::drainShares);
    }
    private void fail(JobControl job,String action,Exception e){
        String detail=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
        try{job.check();}catch(IOException canceled){detail=canceled.getMessage();}
        String report=action+" failed: "+detail;
        runOnUiThread(()->finish(job,report));
    }

    private void startup(){
        JobControl job=begin("Restoring session…");if(job==null)return;
        WORKER.execute(()->{
            try{
                String recoveryWarning="";
                try{ToneStore.recover(getApplicationContext());}
                catch(Exception e){recoveryWarning=" Sound recovery is pending; check settings before changing sounds.";}
                final String warning=recoveryWarning;
                sessions.cleanup();File[] cache=getCacheDir().listFiles();
                if(cache!=null)for(File f:cache)if(f.isFile()&&(f.getName().startsWith("clip-")||f.getName().startsWith("source-")))f.delete();
                SessionStore.State state=sessions.load();
                List<AudioEngine.Track> restored=state==null?java.util.Collections.emptyList():AudioEngine.inspect(state.file(),job);
                runOnUiThread(()->{
                    if(destroyed||active!=job)return;
                    try{
                        job.check();
                        if(state!=null)adopt(new Imported(state.file(),state.sourceTitle(),restored),state);
                        finish(job,(state==null?"Ready to import.":"Previous editing session restored.")+warning);
                    }catch(Exception e){fail(job,"Session",e);}
                });
            }catch(Exception e){fail(job,"Session recovery",e);}
        });
    }

    private SessionStore.State currentState(){
        AudioEngine.Track t=selectedTrack();if(source==null||t==null)return null;
        return new SessionStore.State(source,sourceTitle,name.getText().toString(),t.index(),start.getProgress(),
                length.getProgress(),type.getSelectedItemPosition(),compact.isChecked());
    }
    private void saveSession(boolean durable){
        try{sessions.save(currentState(),durable);}catch(IOException e){message("Could not save editing session: "+e.getMessage());}
    }
    private void adopt(Imported imported,SessionStore.State state)throws IOException{
        File previous=source;
        int selection=0;
        if(state!=null)for(int i=0;i<imported.tracks().size();i++)if(imported.tracks().get(i).index()==state.track())selection=i;
        AudioEngine.Track t=imported.tracks().get(selection);
        String title=state==null?imported.title().replaceFirst("\\.[^.]+$",""):state.toneTitle();
        int seconds=state==null?30:state.length();int position=state==null?0:state.start();
        int safeSeconds=Math.max(1,Math.min(seconds,(int)Math.min(60,(t.durationMs()+999)/1000)));
        int safeStart=(int)Math.max(0,Math.min(position,t.durationMs()-Math.min(t.durationMs(),safeSeconds*1000L)));
        // Save the replacement before deleting the previous source.
        sessions.save(new SessionStore.State(imported.file(),imported.title(),title,t.index(),safeStart,safeSeconds,
                state==null?type.getSelectedItemPosition():state.type(),state==null?compact.isChecked():state.compact()),true);
        source=imported.file();sourceTitle=imported.title();tracks=imported.tracks();updating=true;
        sourceLabel.setText(sourceTitle);name.setText(title);
        setOptions(track,tracks.stream().map(AudioEngine.Track::label).toArray(String[]::new));track.setSelection(selection);
        if(state!=null){type.setSelection(Math.max(0,Math.min(2,state.type())));compact.setChecked(state.compact());}
        setTrackRange(t.durationMs(),safeStart,safeSeconds);updating=false;
        if(previous!=null&&!previous.equals(source))previous.delete();
    }
    private void clearSession(){
        new AlertDialog.Builder(this).setTitle("Clear imported file?").setMessage("Remove the saved editing session. Installed ringtones are not affected.")
                .setPositiveButton("Clear",(d,w)->{
                    stopPreview(null);try{
                        sessions.clear();source=null;tracks=java.util.Collections.emptyList();durationMs=0;sourceLabel.setText("No file selected");
                        segmentLabel.setText("Select a file to choose a segment.");setOptions(track,new String[]{"No audio track"});name.setText("My ringtone");refreshControls();message("Editing session cleared.");
                    }catch(IOException e){message(e.getMessage());}
                }).setNegativeButton("Cancel",null).show();
    }

    private void chooseFile(){
        waitingLink=false;stopPreview(null);Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"});
        try{startActivityForResult(i,PICK);}catch(Exception e){message("No file picker is available.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK&&result==RESULT_OK&&data!=null&&data.getData()!=null)queueShare(new Share(data.getData(),null));
        if(request==WRITE_SETTINGS)message(Settings.System.canWrite(this)
                ? "Permission granted. Tap "+(pendingPermission==PermissionAction.RESTORE?"Restore previous sound":"Set selected sound")+" again."
                : "Permission not granted. Preview is still available.");
    }
    private String extractLink(String value){
        Matcher m=Pattern.compile("https?://[^\\s<>\\\"]+",Pattern.CASE_INSENSITIVE).matcher(value);
        return m.find()?m.group():"";
    }
    private void consumeIntent(Intent i){
        if(i==null||!Intent.ACTION_SEND.equals(i.getAction()))return;
        try{
            Uri uri;
            if(android.os.Build.VERSION.SDK_INT>=33)uri=i.getParcelableExtra(Intent.EXTRA_STREAM,Uri.class);
            else {android.os.Parcelable p=i.getParcelableExtra(Intent.EXTRA_STREAM);uri=p instanceof Uri?(Uri)p:null;}
            if(uri!=null){
                if(!MediaImport.validContentUri(uri))message("Unsupported shared file URI.");
                else queueShare(new Share(uri,null));
            }else{
                CharSequence shared=i.getCharSequenceExtra(Intent.EXTRA_TEXT);
                String value=shared==null?"":extractLink(shared.toString());
                if(!value.isEmpty())queueShare(new Share(null,value));else message("No supported link or media file in the share.");
            }
        }catch(RuntimeException malformed){message("Invalid shared media or link.");}
        finally{i.setAction(Intent.ACTION_MAIN);}
    }
    private void queueShare(Share share){
        if(shares.size()>=4){Toast.makeText(this,"Import queue full. Share again after the current operation.",Toast.LENGTH_LONG).show();return;}
        shares.addLast(share);
        if(busy||waitingLink){Toast.makeText(this,"Shared item queued.",Toast.LENGTH_SHORT).show();}else drainShares();
    }
    private void drainShares(){
        if(busy||destroyed||!foreground||waitingLink||shares.isEmpty())return;
        Share s=shares.removeFirst();
        if(s.uri()!=null)importUri(s.uri());
        else {waitingLink=true;link.setText(s.link());message("Link received. Tap Use link.");if(!shares.isEmpty())Toast.makeText(this,"More shared items are queued until you use this link.",Toast.LENGTH_LONG).show();}
    }
    private void useLink(){
        String value=extractLink(link.getText().toString().trim());
        waitingLink=false;
        if(value.isEmpty()){message("Paste a valid HTTPS link first.");return;}
        if(MediaImport.isYouTube(value)){
            new AlertDialog.Builder(this).setTitle("Use your own YouTube upload")
                    .setMessage("Ring does not extract audio from YouTube streams. Save your own uploaded video to your device through YouTube or YouTube Studio, then import the saved MP4. Other original or public-domain files can be imported directly.")
                    .setPositiveButton("Export instructions",(d,w)->openHelp()).setNegativeButton("Choose file",(d,w)->chooseFile()).setNeutralButton("Cancel",(d,w)->drainShares()).show();return;
        }
        if(!value.toLowerCase(Locale.ROOT).startsWith("https://")){message("Only direct HTTPS media links are supported.");return;}
        new AlertDialog.Builder(this).setTitle("Direct media file").setMessage("Confirm that this is your own original or public-domain media. Ring stores a local editing copy.")
                .setPositiveButton("Import",(d,w)->importMedia((f,j)->{MediaImport.fromDirectUrl(value,f,j);return "Imported audio";}))
                .setNegativeButton("Cancel",(d,w)->drainShares()).show();
    }
    private void openHelp(){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://support.google.com/youtube/answer/56100?co=GENIE.Platform%3DAndroid")));}
        catch(Exception e){message("Open YouTube, then Your Videos > menu > Save to device.");}
    }
    private void importUri(Uri uri){
        importMedia((f,j)->{String n=MediaImport.displayName(getContentResolver(),uri,j);MediaImport.fromUri(getContentResolver(),uri,f,j);return n;});
    }
    private void importMedia(ImportJob task){
        stopPreview(null);JobControl job=begin("Importing media…");if(job==null)return;
        WORKER.execute(()->{
            File temp=null;
            try{
                temp=sessions.create();String title=task.run(temp,job);
                List<AudioEngine.Track> info=AudioEngine.inspect(temp,job);job.check();
                Imported result=new Imported(temp,title,info);temp=null;
                runOnUiThread(()->{
                    if(destroyed||active!=job){result.file().delete();return;}
                    try{job.check();adopt(result,null);finish(job,"Ready. Select the portion you want.");}
                    catch(Exception e){if(!result.file().equals(source))result.file().delete();fail(job,"Import",e);}
                });
            }catch(Exception e){fail(job,"Import",e);}finally{if(temp!=null)temp.delete();}
        });
    }

    private void stopPreview(String text){
        boolean was=player!=null||previewFile!=null;
        if(player!=null){MediaPlayer p=player;player=null;try{p.release();}catch(RuntimeException ignored){}}
        if(focus!=null){try{audio.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}focus=null;}
        if(previewFile!=null){previewFile.delete();previewFile=null;}
        if(preview!=null)preview.setText("Preview clip");if(was&&text!=null)message(text);
    }
    private void previewClip(){if(player!=null){stopPreview("Preview stopped.");return;}makeClip(false);}
    private boolean checkPermission(PermissionAction action){
        if(Settings.System.canWrite(this))return true;pendingPermission=action;
        try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+getPackageName())),WRITE_SETTINGS);}
        catch(Exception e){message("Enable Ring in Settings > Special app access > Modify system settings.");}return false;
    }
    private void installTone(){if(checkPermission(PermissionAction.INSTALL))makeClip(true);}
    private void makeClip(boolean assign){
        AudioEngine.Track t=selectedTrack();if(busy||source==null||t==null)return;
        stopPreview(null);saveSession(false);
        File input=source;long from=clipStart(),to=from+clipLength();int selected=selectedType();String title=name.getText().toString().trim();boolean smaller=compact.isChecked();
        JobControl job=begin(assign?"Creating and installing sound…":"Preparing preview…");if(job==null)return;
        WORKER.execute(()->{
            File temp=null;
            try{
                temp=File.createTempFile("clip-",".wav",getCacheDir());
                AudioEngine.convert(input,temp,t.index(),from,to,smaller,job);
                if(assign){
                    ToneStore.install(getApplicationContext(),temp,title,selected,job);
                    runOnUiThread(()->finish(job,"Default sound installed. Check Android sound settings."));
                }else{
                    File rendered=temp;temp=null;runOnUiThread(()->{
                        if(destroyed||active!=job){rendered.delete();return;}
                        try{
                            job.check();if(!foreground){rendered.delete();finish(job,"Preview canceled in the background.");return;}
                            finish(job,"Preparing playback…");play(rendered);
                        }catch(Exception e){rendered.delete();fail(job,"Preview",e);}
                    });
                }
            }catch(Exception e){fail(job,assign?"Install":"Preview",e);}finally{if(temp!=null)temp.delete();}
        });
    }
    private void play(File rendered){
        try{
            previewFile=rendered;MediaPlayer p=new MediaPlayer();player=p;
            AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            p.setAudioAttributes(attributes);p.setDataSource(rendered.getAbsolutePath());preview.setText("Cancel preview");
            p.setOnPreparedListener(ready->{
                if(player!=ready||!foreground){if(player==ready)stopPreview("Preview canceled.");return;}
                try{
                    focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes)
                            .setOnAudioFocusChangeListener(change->{if(change<0)runOnUiThread(()->{if(player==ready)stopPreview("Preview stopped by audio focus change.");});}).build();
                    if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){stopPreview("Audio focus unavailable.");return;}
                    ready.start();preview.setText("Stop preview");message("Playing selected clip.");
                }catch(RuntimeException e){stopPreview("Could not play this clip.");}
            });
            p.setOnCompletionListener(ready->{if(player==ready)stopPreview("Preview finished.");});
            p.setOnErrorListener((ready,w,x)->{if(player==ready)stopPreview("Could not play this clip.");return true;});
            p.prepareAsync();
        }catch(Exception e){stopPreview(null);message("Playback failed: "+e.getMessage());}
    }
    private void restoreTone(){
        if(!checkPermission(PermissionAction.RESTORE))return;int selected=selectedType();
        new AlertDialog.Builder(this).setTitle("Restore sound?").setMessage("Restore the sound active before Ring last changed this category.")
                .setPositiveButton("Restore",(d,w)->{
                    stopPreview(null);JobControl job=begin("Restoring sound…");if(job==null)return;
                    WORKER.execute(()->{try{ToneStore.restore(getApplicationContext(),selected,job);runOnUiThread(()->finish(job,"Previous sound restored."));}catch(Exception e){fail(job,"Restore",e);}});
                }).setNegativeButton("Cancel",null).show();
    }
    private void removeTones(){
        new AlertDialog.Builder(this).setTitle("Remove unused Ring tones?")
                .setMessage("This deletes Ring-created tones that are not a system default or saved undo sound. A manually assigned contact, alarm or notification might still use one of these files.")
                .setPositiveButton("Remove",(d,w)->{
                    JobControl job=begin("Removing unused tones…");if(job==null)return;
                    WORKER.execute(()->{try{int count=ToneStore.removeUnused(getApplicationContext(),job);runOnUiThread(()->finish(job,count+" unused tone(s) removed."));}catch(Exception e){fail(job,"Cleanup",e);}});
                }).setNegativeButton("Cancel",null).show();
    }
    @Override protected void onStart(){super.onStart();foreground=true;ui.post(this::drainShares);}
    @Override protected void onStop(){foreground=false;stopPreview("Preview stopped.");saveSession(false);super.onStop();}
    @Override protected void onDestroy(){
        destroyed=true;stopPreview(null);if(active!=null)active.cancel("Activity closed.");
        if(timeout!=null)ui.removeCallbacks(timeout);shares.clear();super.onDestroy();
    }
}
