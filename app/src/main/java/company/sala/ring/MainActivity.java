package company.sala.ring;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {
    private static final int PICK = 10, WRITE_SETTINGS = 11;
    private static final int BG = Color.rgb(16,16,27), CARD = Color.rgb(31,30,48);
    private static final int TEXT = Color.rgb(248,246,255), MUTED = Color.rgb(188,185,207);
    private static final int PURPLE = Color.rgb(175,162,255);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayList<View> controls = new ArrayList<>();
    private EditText link, name;
    private TextView sourceLabel, segmentLabel, status;
    private SeekBar start, length;
    private ProgressBar progress;
    private Button preview, install, restore, minus, plus;
    private Spinner type;
    private File source, previewFile;
    private long durationMs;
    private boolean busy, updating, destroyed, foreground;
    private MediaPlayer player;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
        consumeIntent(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        consumeIntent(intent);
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private void add(LinearLayout parent, View view, int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(margin); parent.addView(view, lp);
    }

    private LinearLayout group(LinearLayout parent) {
        LinearLayout box = column();
        box.setBackground(rounded(CARD, 20));
        box.setPadding(dp(18), dp(16), dp(18), dp(18));
        add(parent, box, 16); return box;
    }

    private Button button(String title, boolean primary, Runnable callback) {
        Button b = new Button(this);
        b.setText(title); b.setAllCaps(false); b.setTextSize(15);
        b.setMinHeight(dp(48));
        b.setTextColor(primary ? BG : TEXT);
        b.setBackgroundTintList(new ColorStateList(
                new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}},
                new int[]{Color.rgb(83,81,101), primary ? PURPLE : Color.rgb(63,61,86)}));
        b.setOnClickListener(v -> callback.run()); controls.add(b); return b;
    }

    private EditText field(String hint) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setTextColor(TEXT);
        e.setHintTextColor(MUTED); e.setHint(hint); e.setTextSize(15); controls.add(e); return e;
    }

    private void rowButtons(LinearLayout parent, Button left, Button right) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, -2, 1);
        row.addView(left,a);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0,-2,1);
        b.leftMargin=dp(8); row.addView(right,b);
        add(parent,row,8);
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        scroll.setClipToPadding(false);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        LinearLayout root = column(); root.setPadding(dp(20), dp(20), dp(20), dp(24));
        scroll.addView(root);
        add(root,text("Ring",38,TEXT,true),0);
        add(root,text("Make your own ringtone.",16,MUTED,false),2);

        LinearLayout input = group(root);
        add(input,text("Import audio or video",20,TEXT,true),0);
        link = field("Paste or share a link");
        link.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        add(input,link,8);
        add(input,button("Use link",false,this::useLink),6);
        add(input,button("Choose audio / video file",true,this::chooseFile),6);
        add(input,text("YouTube links open the authorized export guide. Direct media links must be your own or public-domain files.",13,MUTED,false),8);

        LinearLayout editor = group(root);
        sourceLabel = text("No file selected",19,TEXT,true); add(editor,sourceLabel,0);
        name = field("Ringtone name"); name.setText("My ringtone"); add(editor,name,8);
        segmentLabel = text("Select a file to choose a segment.",15,PURPLE,true);
        add(editor,segmentLabel,12);
        add(editor,text("Start position",14,MUTED,false),12);
        start = new SeekBar(this); start.setContentDescription("Start position");
        start.setMax(0); controls.add(start); add(editor,start,4);
        minus = button("− 1 second",false,() -> adjustStart(-1000));
        plus = button("+ 1 second",false,() -> adjustStart(1000));
        rowButtons(editor,minus,plus);
        add(editor,text("Length (up to 60 seconds)",14,MUTED,false),10);
        length = new SeekBar(this); length.setContentDescription("Clip duration");
        length.setMin(1); length.setMax(60); controls.add(length); add(editor,length,4);
        SeekBar.OnSeekBarChangeListener changed = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar,int value,boolean fromUser) {
                if (updating || !fromUser) return;
                stopPreview(); updateRange();
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        };
        start.setOnSeekBarChangeListener(changed); length.setOnSeekBarChangeListener(changed);
        preview = button("Preview clip",false,this::previewClip); add(editor,preview,10);

        LinearLayout output = group(root);
        add(output,text("Set sound",20,TEXT,true),0);
        add(output,text("WAV · 16-bit PCM · processed on this device",13,MUTED,false),4);
        type = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,
                new String[]{"Phone ringtone","Notification sound","Alarm sound"});
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        type.setAdapter(adapter); controls.add(type); add(output,type,10);
        type.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { refreshControls(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        install = button("Set selected sound",true,this::installTone); add(output,install,10);
        restore = button("Restore previous sound",false,this::restoreTone); add(output,restore,6);
        progress = new ProgressBar(this);
        progress.setVisibility(View.GONE); add(root,progress,16);
        status = text("Ready to import.",14,MUTED,false); add(root,status,12);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        setContentView(scroll);
        refreshControls();
    }

    private void refreshControls() {
        if (install == null || restore == null || progress == null) return;
        for (View v : controls) v.setEnabled(!busy);
        boolean loaded = source != null && !busy;
        name.setEnabled(loaded); start.setEnabled(loaded && start.getMax()>0);
        length.setEnabled(loaded && length.getMax()>1); minus.setEnabled(loaded && start.getProgress()>0);
        plus.setEnabled(loaded && start.getProgress()<start.getMax());
        preview.setEnabled(loaded); install.setEnabled(loaded);
        restore.setEnabled(!busy && ToneStore.hasPrevious(this, selectedType()));
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private void setBusy(boolean state,String message) {
        busy=state; status.setText(message); refreshControls();
    }

    private int selectedType() {
        return switch (type.getSelectedItemPosition()) {
            case 1 -> RingtoneManager.TYPE_NOTIFICATION;
            case 2 -> RingtoneManager.TYPE_ALARM;
            default -> RingtoneManager.TYPE_RINGTONE;
        };
    }

    private long clipLength() { return Math.min(durationMs,length.getProgress()*1000L); }
    private long clipStart() { return start.getProgress(); }
    private String clock(long ms) {
        long seconds=ms/1000L;
        return String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60);
    }

    private void updateRange() {
        if (source==null) return;
        updating=true;
        start.setMax((int)Math.max(0,durationMs-clipLength()));
        long end=clipStart()+clipLength();
        segmentLabel.setText(clock(clipStart())+"  to  "+clock(end)+"  •  "+
                String.format(Locale.US,"%.1f s",clipLength()/1000.0));
        updating=false;
        refreshControls();
    }

    private void adjustStart(int delta) {
        stopPreview();
        start.setProgress(Math.max(0,Math.min(start.getMax(),start.getProgress()+delta)));
        updateRange();
    }

    private void chooseFile() {
        stopPreview();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*"); intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"});
        try { startActivityForResult(intent,PICK); }
        catch (Exception e) { status.setText("No file picker is available."); }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==PICK && result==RESULT_OK && data!=null && data.getData()!=null)
            importUri(data.getData());
        if(request==WRITE_SETTINGS)
            status.setText(Settings.System.canWrite(this)
                    ? "Permission granted. Tap Set selected sound again."
                    : "Permission not granted. You can still preview clips.");
    }

    private String extractLink(String value) {
        Matcher match=Pattern.compile("https?://[^\\s<>\\\"]+",Pattern.CASE_INSENSITIVE).matcher(value);
        return match.find()?match.group():"";
    }

    private void consumeIntent(Intent intent) {
        if (!Intent.ACTION_SEND.equals(intent.getAction()) || busy) return;
        Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (stream!=null) {
            importUri(stream);
        } else {
            CharSequence shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (shared!=null) {
                link.setText(extractLink(shared.toString()));
                status.setText("Link received. Tap Use link.");
            }
        }
        intent.setAction(Intent.ACTION_MAIN);
    }

    private void useLink() {
        String value=extractLink(link.getText().toString().trim());
        if (value.isEmpty()) { status.setText("Paste a valid HTTPS link first."); return; }
        if (MediaImport.isYouTube(value)) {
            new AlertDialog.Builder(this).setTitle("Use your own YouTube upload")
                    .setMessage("Ring does not extract audio from YouTube streams. If this is your own upload, save it to your device in YouTube or YouTube Studio, then import the saved MP4 here. For other authorized files, use their original direct media URL or choose the file.")
                    .setPositiveButton("Export instructions",(d,w)->openHelp())
                    .setNegativeButton("Choose file",(d,w)->chooseFile())
                    .setNeutralButton("Cancel",null).show();
            return;
        }
        if (!value.toLowerCase(Locale.ROOT).startsWith("https://")) {
            status.setText("Only direct HTTPS media links are supported."); return;
        }
        new AlertDialog.Builder(this).setTitle("Direct media file")
                .setMessage("Continue only if this URL hosts media you own or public-domain audio/video. Ring will download the file directly to temporary local storage.")
                .setPositiveButton("Import",(d,w)->importDirect(value))
                .setNegativeButton("Cancel",null).show();
    }

    private void openHelp() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://support.google.com/youtube/answer/56100?co=GENIE.Platform%3DAndroid")));
        } catch(Exception e) { status.setText("Open YouTube, then Your Videos > menu > Save to device."); }
    }

    private interface ImportJob { void run(File target) throws Exception; }
    private void importUri(Uri uri) {
        String title=MediaImport.displayName(getContentResolver(),uri);
        importMedia(title, f->MediaImport.fromUri(getContentResolver(),uri,f));
    }

    private void importDirect(String url) {
        importMedia("Imported audio", f->MediaImport.fromDirectUrl(url,f));
    }

    private void importMedia(String title,ImportJob job) {
        if (busy) return;
        stopPreview();
        setBusy(true,"Importing media…");
        worker.execute(()->{
            File temp=null;
            try {
                temp=File.createTempFile("source-", ".media", getCacheDir());
                job.run(temp);
                long duration=AudioEngine.durationMs(temp);
                if(duration<=0 || duration>8*60*60*1000L) throw new Exception("Choose media shorter than 8 hours.");
                File imported=temp; temp=null;
                runOnUiThread(()->{
                    if(destroyed) { imported.delete(); return; }
                    if(source!=null) source.delete();
                    source=imported; durationMs=duration;
                    sourceLabel.setText(title+" · "+clock(duration));
                    name.setText(title.replaceFirst("\\.[^.]+$",""));
                    updating=true;
                    length.setMax((int)Math.min(60,Math.max(1,(duration+999)/1000)));
                    length.setProgress(Math.min(30,length.getMax())); start.setProgress(0);
                    updating=false;
                    updateRange(); setBusy(false,"Ready. Select the part you want.");
                });
            } catch(Exception e) { failure("Import",e); }
            finally { if(temp!=null) temp.delete(); }
        });
    }

    private void stopPreview() {
        if(player!=null) { player.release(); player=null; }
        if(previewFile!=null) { previewFile.delete(); previewFile=null; }
        if(preview!=null) preview.setText("Preview clip");
    }

    private void previewClip() {
        if(player!=null) { stopPreview(); return; }
        makeClip(false);
    }

    private boolean checkPermission() {
        if(Settings.System.canWrite(this)) return true;
        try {
            startActivityForResult(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:"+getPackageName())),WRITE_SETTINGS);
        } catch(Exception e) { status.setText("Enable Ring in Settings > Special app access > Modify system settings."); }
        return false;
    }

    private void installTone() {
        if(checkPermission()) makeClip(true);
    }

    private void makeClip(boolean assign) {
        if(busy||source==null) return;
        stopPreview();
        File input=source;
        long from=clipStart(),to=from+clipLength();
        int selected=selectedType();
        String title=name.getText().toString().trim();
        setBusy(true,assign?"Creating and installing ringtone…":"Preparing preview…");
        worker.execute(()->{
            File temp=null;
            try {
                temp=File.createTempFile("clip-", ".wav",getCacheDir());
                AudioEngine.convert(input,temp,from,to);
                if(assign) {
                    if(Thread.currentThread().isInterrupted()) throw new InterruptedException("Canceled.");
                    ToneStore.install(getApplicationContext(),temp,title,selected);
                    runOnUiThread(()->{if(!destroyed) setBusy(false,"Sound installed. Find it in Android sound settings.");});
                } else {
                    File rendered=temp; temp=null;
                    runOnUiThread(()->{
                        if(destroyed) { rendered.delete(); return; }
                        if(!foreground) {
                            rendered.delete();
                            setBusy(false,"Preview canceled while Ring was in the background.");
                            return;
                        }
                        play(rendered);
                    });
                }
            } catch(Exception e) { failure(assign?"Install":"Preview",e); }
            finally { if(temp!=null) temp.delete(); }
        });
    }

    private void play(File rendered) {
        try {
            previewFile=rendered;
            player=new MediaPlayer();
            player.setDataSource(rendered.getAbsolutePath());
            player.setOnCompletionListener(p->{stopPreview(); status.setText("Preview finished.");});
            player.setOnErrorListener((p,w,x)->{stopPreview(); setBusy(false,"Could not play this clip."); return true;});
            player.prepare();
            player.start();
            setBusy(false,"Playing selected clip.");
            preview.setText("Stop preview");
        } catch(Exception e) { stopPreview(); failure("Playback",e); }
    }

    private void restoreTone() {
        if(!checkPermission()) return;
        int selected=selectedType();
        new AlertDialog.Builder(this).setTitle("Restore sound?")
                .setMessage("Restore the sound that was active before Ring last changed this category.")
                .setPositiveButton("Restore",(d,w)->{
                    try { ToneStore.restore(this,selected); setBusy(false,"Previous sound restored."); }
                    catch(Exception e) { failure("Restore",e); }
                }).setNegativeButton("Cancel",null).show();
    }

    private void failure(String action,Exception e) {
        String message=e.getMessage();
        runOnUiThread(()->{if(!destroyed) setBusy(false,action+" failed: "+
                (message==null?e.getClass().getSimpleName():message));});
    }

    @Override protected void onStart() {
        super.onStart(); foreground=true;
    }

    @Override protected void onStop() {
        foreground=false; stopPreview(); super.onStop();
    }

    @Override protected void onDestroy() {
        destroyed=true;
        stopPreview(); worker.shutdownNow();
        if(source!=null) source.delete();
        super.onDestroy();
    }
}
