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
    private PermissionFlow.Request pendingPermission;
    private boolean permissionReturned,permissionPaused;
    private boolean linksOpen,optionsOpen;
    private LinearLayout editor,linkPanel,optionsPanel,trackPanel,clipOptions;
    private Button linkToggle,optionsToggle,choose,preset15,preset30,preset60;
    private EditText link,name;
    private TextView sourceLabel,segmentLabel,status;
    private SeekBar start,length;
    private ProgressBar progress;
    private Button preview,install,restore,minus,plus,cancel,clear,remove;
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
            Bundle request=state.getBundle("permissionRequest");
            if(request!=null){
                int category=request.getInt("type");
                PermissionFlow.Selection selection=request.getBoolean("restore")?null:new PermissionFlow.Selection(
                        request.getString("sourceId"),request.getInt("track"),request.getLong("start"),
                        request.getLong("end"),category,request.getString("title"),request.getBoolean("compact"));
                pendingPermission=new PermissionFlow.Request(request.getBoolean("restore"),category,selection);permissionPaused=true;
            }
            linksOpen=state.getBoolean("linksOpen");optionsOpen=state.getBoolean("optionsOpen");waitingLink=state.getBoolean("waitingLink");
        }
        buildUi();
        if(state!=null&&state.getString("link")!=null)link.setText(state.getString("link"));
        startup();
        consumeIntent(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);consumeIntent(intent);}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putString("link",link.getText().toString());
        out.putBoolean("linksOpen",linksOpen);out.putBoolean("optionsOpen",optionsOpen);out.putBoolean("waitingLink",waitingLink);
        if(pendingPermission!=null){
            Bundle request=new Bundle();request.putBoolean("restore",pendingPermission.restore());request.putInt("type",pendingPermission.type());
            PermissionFlow.Selection selection=pendingPermission.selection();
            if(selection!=null){
                request.putString("sourceId",selection.sourceId());request.putInt("track",selection.track());
                request.putLong("start",selection.startMs());request.putLong("end",selection.endMs());
                request.putString("title",selection.title());request.putBoolean("compact",selection.compact());
            }
            out.putBundle("permissionRequest",request);
        }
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
        LinearLayout shell=column();shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            }else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout root=column();root.setPadding(dp(20),dp(20),dp(20),dp(16));scroll.addView(root);
        add(root,text("Ring",38,TEXT,true),0);add(root,text("Choose a sound. Make it yours.",16,MUTED,false),2);

        LinearLayout input=group(root);add(input,text("1. Choose your audio",20,TEXT,true),0);
        choose=button("Choose audio or video",true,this::chooseFile);add(input,choose,8);
        add(input,text("Select a file from your device, or share a file to Ring. Your original stays unchanged.",13,MUTED,false),4);
        linkToggle=button("Import from a link",false,()->setLinksOpen(!linksOpen));add(input,linkToggle,8);
        linkPanel=column();add(input,linkPanel,2);
        link=field("Paste a media link");link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);add(linkPanel,link,4);
        rowButtons(linkPanel,button("Paste link",false,this::pasteLink),button("Use link",false,this::useLink));
        add(linkPanel,text("Use a direct HTTPS link to your own or public-domain media. For your YouTube uploads, Ring will show you how to save the video first.",13,MUTED,false),8);
        setLinksOpen(linksOpen);

        editor=group(root);add(editor,text("2. Choose the clip",20,TEXT,true),0);
        sourceLabel=text("No file selected",16,MUTED,true);add(editor,sourceLabel,5);
        trackPanel=column();add(editor,trackPanel,6);add(trackPanel,text("Audio track",14,MUTED,false),0);
        track=spinner(trackPanel,new String[]{"No audio track"});
        segmentLabel=text("Select a file to choose a segment.",16,PURPLE,true);add(editor,segmentLabel,12);
        add(editor,text("Start position",14,MUTED,false),12);start=new SeekBar(this);start.setContentDescription("Start position");start.setMax(0);controls.add(start);add(editor,start,4);
        minus=button("− 1 second",false,()->adjustStart(-1000));plus=button("+ 1 second",false,()->adjustStart(1000));rowButtons(editor,minus,plus);
        add(editor,text("Clip length (up to 60 seconds)",14,MUTED,false),10);length=new SeekBar(this);length.setMin(1);length.setMax(60);length.setContentDescription("Clip duration");controls.add(length);add(editor,length,4);
        LinearLayout presets=new LinearLayout(this);
        preset15=button("15 s",false,()->setLength(15));preset30=button("30 s",false,()->setLength(30));preset60=button("60 s",false,()->setLength(60));
        for(Button b:new Button[]{preset15,preset30,preset60}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(3);presets.addView(b,lp);}
        add(editor,presets,4);
        add(editor,text("Preview before setting your sound. Short files use their available length.",13,MUTED,false),6);
        SeekBar.OnSeekBarChangeListener changed=new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int value,boolean user){if(!updating&&user){stopPreview("Clip changed.");updateRange();}}
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){saveSession(false);}
        };
        start.setOnSeekBarChangeListener(changed);length.setOnSeekBarChangeListener(changed);

        LinearLayout output=group(root);add(output,text("3. Choose where it rings",20,TEXT,true),0);
        type=spinner(output,new String[]{"Phone ringtone","Default notification","Default alarm"});
        type.setSelection(Math.max(0,Math.min(2,getPreferences(MODE_PRIVATE).getInt("soundType",0))));
        add(output,text("Changes the Android default, not individual contacts, apps or alarms with their own sound.",13,MUTED,false),4);
        restore=button("Restore previous ringtone",false,this::restoreTone);add(output,restore,8);
        optionsToggle=button("More options & help",false,()->setOptionsOpen(!optionsOpen));add(output,optionsToggle,8);
        optionsPanel=column();add(output,optionsPanel,4);
        clipOptions=column();add(optionsPanel,clipOptions,0);
        add(clipOptions,text("Sound name",14,MUTED,false),4);
        name=field("Sound name");name.setText("My ringtone");name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});add(clipOptions,name,4);
        add(clipOptions,text("The file name is used automatically. Change it only if you want to.",13,MUTED,false),4);
        compact=new CheckBox(this);compact.setText("Smaller file (compact WAV)");compact.setTextColor(TEXT);controls.add(compact);add(clipOptions,compact,8);
        add(clipOptions,text("Ring uses compatible WAV automatically. Compact mode saves space, with slightly reduced audio quality.",13,MUTED,false),4);
        compact.setChecked(getPreferences(MODE_PRIVATE).getBoolean("compact",false));
        compact.setOnCheckedChangeListener((b,v)->{if(!updating&&!busy){stopPreview("Output format changed.");persistOptions();saveSession(false);}});
        name.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){if(!updating&&!busy)saveSession(false);}
            @Override public void afterTextChanged(android.text.Editable value){}
        });
        clear=button("Clear editing session",false,this::clearSession);add(clipOptions,clear,8);
        add(optionsPanel,text("Preview uses media volume. Your actual ringtone uses Android’s ringtone volume.",13,MUTED,false),8);
        add(optionsPanel,button("Open Android sound settings",false,()->{
            try{startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS));}catch(Exception e){message("Open Android Settings > Sound.");}
        }),6);
        remove=button("Remove unused Ring tones",false,this::removeTones);add(optionsPanel,remove,6);
        add(optionsPanel,text("Remove old Ring-created files only when you no longer need them.",13,MUTED,false),4);
        setOptionsOpen(optionsOpen);

        LinearLayout dock=column();dock.setBackgroundColor(CARD);dock.setPadding(dp(16),dp(10),dp(16),dp(10));shell.addView(dock,new LinearLayout.LayoutParams(-1,-2));
        status=text("Opening Ring…",14,PURPLE,true);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(dock,status,0);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setVisibility(View.GONE);add(dock,progress,4);
        cancel=button("Cancel operation",false,this::cancelOperation);controls.remove(cancel);cancel.setVisibility(View.GONE);add(dock,cancel,4);
        preview=button("Preview",false,this::previewClip);install=button("Set ringtone",true,this::installTone);
        rowButtons(dock,preview,install);

        AdapterView.OnItemSelectedListener listener=new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
                if(updating||busy||pendingPermission!=null)return;
                if(p==track&&source!=null&&pos>=0&&pos<tracks.size()&&durationMs!=tracks.get(pos).durationMs()){
                    stopPreview("Audio track changed.");setTrackRange(tracks.get(pos).durationMs(),0,30);
                } else if(p==track&&source!=null)stopPreview("Audio track selected.");
                if(p==type)persistOptions();
                refreshControls();saveSession(false);
            }
            @Override public void onNothingSelected(AdapterView<?> p){}
        };
        track.setOnItemSelectedListener(listener);type.setOnItemSelectedListener(listener);
        setContentView(shell);refreshControls();
    }

    private void persistOptions(){
        getPreferences(MODE_PRIVATE).edit().putInt("soundType",type.getSelectedItemPosition())
                .putBoolean("compact",compact.isChecked()).apply();
    }
    private void setLinksOpen(boolean value){
        if(!value&&waitingLink){waitingLink=false;message("Link import dismissed.");}
        if(!value)ui.post(this::drainShares);
        linksOpen=value;linkToggle.setText(value?"Hide link import":"Import from a link");linkPanel.setVisibility(value?View.VISIBLE:View.GONE);
    }
    private void setOptionsOpen(boolean value){
        optionsOpen=value;optionsToggle.setText(value?"Hide options & help":"More options & help");optionsPanel.setVisibility(value?View.VISIBLE:View.GONE);
    }
    private void pasteLink(){
        try{
            android.content.ClipboardManager clipboard=getSystemService(android.content.ClipboardManager.class);
            android.content.ClipData data=clipboard.getPrimaryClip();
            CharSequence copied=data==null||data.getItemCount()==0?null:data.getItemAt(0).getText();
            String value=copied==null?"":extractLink(copied.toString());
            if(value.isEmpty()){message("Copy a media link first.");return;}
            link.setText(value);message("Link pasted. Tap Use link.");
        }catch(RuntimeException e){message("Paste the link into the text field.");}
    }
    private String soundName(int value){return switch(value){
        case RingtoneManager.TYPE_NOTIFICATION->"notification sound";case RingtoneManager.TYPE_ALARM->"alarm sound";default->"ringtone";};}
    private void message(String value){if(!destroyed)status.setText(value);}
    private void refreshControls(){
        if(install==null||progress==null||restore==null)return;
        boolean available=!busy&&pendingPermission==null;
        for(View v:controls)v.setEnabled(available);
        boolean hasSource=source!=null&&!tracks.isEmpty(),loaded=hasSource&&available;
        editor.setVisibility(hasSource?View.VISIBLE:View.GONE);clipOptions.setVisibility(hasSource?View.VISIBLE:View.GONE);
        choose.setText(hasSource?"Choose a different file":"Choose audio or video");
        trackPanel.setVisibility(tracks.size()>1?View.VISIBLE:View.GONE);
        name.setEnabled(loaded);track.setEnabled(loaded&&tracks.size()>1);start.setEnabled(loaded&&start.getMax()>0);
        length.setEnabled(loaded&&length.getMax()>1);minus.setEnabled(loaded&&start.getProgress()>0);plus.setEnabled(loaded&&start.getProgress()<start.getMax());
        preset15.setEnabled(loaded&&length.getMax()>=15);preset30.setEnabled(loaded&&length.getMax()>=30);preset60.setEnabled(loaded&&length.getMax()>=60);
        compact.setEnabled(loaded);preview.setEnabled(loaded);install.setEnabled(loaded);clear.setEnabled(loaded);
        String sound=soundName(selectedType());install.setText(selectedType()==RingtoneManager.TYPE_NOTIFICATION?"Set notification":selectedType()==RingtoneManager.TYPE_ALARM?"Set alarm":"Set ringtone");restore.setText("Restore previous "+sound);
        boolean previous=ToneStore.hasPrevious(this,selectedType());restore.setVisibility(previous?View.VISIBLE:View.GONE);restore.setEnabled(available&&previous);
        progress.setVisibility(busy?View.VISIBLE:View.GONE);cancel.setVisibility(busy?View.VISIBLE:View.GONE);
        cancel.setEnabled(active!=null&&!active.isCommitting());
        preview.setVisibility(hasSource?View.VISIBLE:View.GONE);install.setVisibility(hasSource?View.VISIBLE:View.GONE);
    }
    private void setLength(int seconds){
        stopPreview("Clip changed.");length.setProgress(Math.min(seconds,length.getMax()));updateRange();saveSession(false);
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
        timeout=()->{if(active==job&&job.cancel("Operation timed out.")){message("Timing out and cleaning up…");cancel.setEnabled(false);}};
        ui.postDelayed(timeout,TIMEOUT_MS);return job;
    }
    private void cancelOperation(){
        if(active!=null&&active.cancel("Canceled by user.")){message("Canceling and cleaning up…");cancel.setEnabled(false);}
        else if(active!=null&&active.isCommitting()){message("Finalizing system sound change…");cancel.setEnabled(false);}
    }
    private void finish(JobControl job,String text){
        if(destroyed||active!=job)return;
        if(timeout!=null)ui.removeCallbacks(timeout);timeout=null;active=null;busy=false;message(text);refreshControls();
        ui.post(()->{maybeResumePermission();drainShares();});
    }
    private void fail(JobControl job,String action,Exception e){
        String detail=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
        try{job.check();}catch(IOException canceled){detail=canceled.getMessage();}
        String report=detail.equals("Canceled by user.")?"Canceled. Your previous sound is unchanged.":
                detail.equals("Operation timed out.")?"Operation timed out. Try a shorter or smaller file.":action+" failed: "+detail;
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
                        finish(job,(state==null?"Choose an audio or video file to get started.":"Last clip restored. Preview it or set your sound.")+warning);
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
        setTrackRange(t.durationMs(),safeStart,safeSeconds);updating=false;persistOptions();
        if(previous!=null&&!previous.equals(source))previous.delete();
        if(state==null)setLinksOpen(false);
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
        if(request==WRITE_SETTINGS&&pendingPermission!=null){permissionReturned=true;maybeResumePermission();}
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
        if(busy||waitingLink||pendingPermission!=null){Toast.makeText(this,"Shared item queued.",Toast.LENGTH_SHORT).show();}else drainShares();
    }
    private void drainShares(){
        if(busy||destroyed||!foreground||waitingLink||pendingPermission!=null||shares.isEmpty())return;
        Share s=shares.removeFirst();
        if(s.uri()!=null)importUri(s.uri());
        else {waitingLink=true;setLinksOpen(true);link.setText(s.link());message("Link received. Tap Use link.");if(!shares.isEmpty())Toast.makeText(this,"More shared items are queued until you use this link.",Toast.LENGTH_LONG).show();}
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
        if(preview!=null)preview.setText("Preview");if(was&&text!=null)message(text);
    }
    private void previewClip(){if(player!=null){stopPreview("Preview stopped.");return;}makeClip(false);}
    private PermissionFlow.Selection currentSelection(){
        AudioEngine.Track t=selectedTrack();
        if(source==null||t==null)return null;
        return new PermissionFlow.Selection(source.getName(),t.index(),clipStart(),clipStart()+clipLength(),
                selectedType(),name.getText().toString().trim(),compact.isChecked());
    }
    private void requestPermission(PermissionFlow.Request request){
        if(busy||pendingPermission!=null||destroyed)return;
        if(Settings.System.canWrite(this)){completeRequest(request);return;}
        new AlertDialog.Builder(this).setTitle("Allow Ring to change your "+soundName(request.type()))
                .setMessage("Android requires permission to change your default sound. On the next screen, turn on Allow modifying system settings for Ring, then go back. Ring will finish the action automatically. You can still preview clips without this permission.")
                .setPositiveButton("Continue",(d,w)->{
                    if(busy||destroyed||pendingPermission!=null)return;
                    stopPreview(null);
                    if(!request.restore()&&!request.selection().equals(currentSelection())){message("Your clip changed. Tap Set again.");return;}
                    try{sessions.save(currentState(),true);}catch(IOException e){message("Could not save your clip. Try again.");return;}
                    pendingPermission=request;permissionReturned=false;permissionPaused=false;refreshControls();
                    message("Allow system settings access, then return to Ring.");
                    try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+getPackageName())),WRITE_SETTINGS);}
                    catch(Exception e){pendingPermission=null;refreshControls();message("Open Android Settings > Special app access > Modify system settings, allow Ring, then try again.");}
                }).setNegativeButton("Not now",(d,w)->message("No sound changed. You can still preview your clip.")).show();
    }
    private void maybeResumePermission(){
        if(destroyed)return;
        PermissionFlow.Decision decision=PermissionFlow.decide(pendingPermission,permissionReturned,foreground,busy,Settings.System.canWrite(this),currentSelection());
        if(decision==PermissionFlow.Decision.WAIT)return;
        PermissionFlow.Request request=pendingPermission;pendingPermission=null;permissionReturned=false;permissionPaused=false;refreshControls();
        if(decision==PermissionFlow.Decision.DENIED){message("Permission was not granted. No sound changed. Preview is still available.");drainShares();}
        else if(decision==PermissionFlow.Decision.CHANGED){message("Your clip changed while away. Review it and tap Set.");drainShares();}
        else completeRequest(request);
    }
    private void completeRequest(PermissionFlow.Request request){
        if(request.restore())performRestore(request.type());else makeClip(true);
    }
    private void installTone(){
        PermissionFlow.Selection selection=currentSelection();
        if(selection!=null)requestPermission(new PermissionFlow.Request(false,selection.type(),selection));
    }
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
                    runOnUiThread(()->finish(job,"Default "+soundName(selected)+" set. You can restore the previous sound above."));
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
        int selected=selectedType();if(!ToneStore.hasPrevious(this,selected))return;
        requestPermission(new PermissionFlow.Request(true,selected,null));
    }
    private void performRestore(int selected){
        stopPreview(null);JobControl job=begin("Restoring previous "+soundName(selected)+"…");if(job==null)return;
        WORKER.execute(()->{try{ToneStore.restore(getApplicationContext(),selected,job);runOnUiThread(()->finish(job,"Previous "+soundName(selected)+" restored."));}catch(Exception e){fail(job,"Restore",e);}});
    }
    private void removeTones(){
        new AlertDialog.Builder(this).setTitle("Remove unused Ring tones?")
                .setMessage("This deletes Ring-created tones that are not a system default or saved undo sound. A manually assigned contact, alarm or notification might still use one of these files.")
                .setPositiveButton("Remove",(d,w)->{
                    JobControl job=begin("Removing unused tones…");if(job==null)return;
                    WORKER.execute(()->{try{int count=ToneStore.removeUnused(getApplicationContext(),job);runOnUiThread(()->finish(job,count+" unused tone(s) removed."));}catch(Exception e){fail(job,"Cleanup",e);}});
                }).setNegativeButton("Cancel",null).show();
    }
    @Override protected void onStart(){super.onStart();}
    @Override protected void onResume(){
        super.onResume();foreground=true;
        if(pendingPermission!=null&&permissionPaused)permissionReturned=true;
        ui.post(()->{maybeResumePermission();drainShares();});
    }
    @Override protected void onPause(){
        foreground=false;if(pendingPermission!=null)permissionPaused=true;super.onPause();
    }
    @Override protected void onStop(){foreground=false;stopPreview("Preview stopped.");saveSession(false);super.onStop();}
    @Override protected void onDestroy(){
        destroyed=true;stopPreview(null);if(active!=null)active.cancel("Activity closed.");
        if(timeout!=null)ui.removeCallbacks(timeout);shares.clear();super.onDestroy();
    }
}
