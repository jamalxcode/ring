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

public final class MainActivity extends Activity {
    private static final int PICK=10,WRITE_SETTINGS=11,SEARCH=12,NOTIFY_PERMISSION=13;
    private static final int BG=Color.rgb(16,16,27),CARD=Color.rgb(31,30,48);
    private static final int TEXT=Color.rgb(248,246,255),MUTED=Color.rgb(188,185,207),PURPLE=Color.rgb(175,162,255);
    private static final long TIMEOUT_MS=180_000;
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final ExecutorService ANALYSIS=Executors.newSingleThreadExecutor();
    private enum Page { HOME, EDITOR, SUCCESS, LIBRARY, SETTINGS }
    private enum Playback { NONE, CLIP, ORIGINAL, LIBRARY, TEST }
    private record Share(Uri uri,String link){}
    private record Imported(File file,String title,List<AudioEngine.Track> tracks){}
    private interface ImportJob {String run(File file,JobControl job)throws Exception;}
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ArrayList<View> controls=new ArrayList<>(),libraryControls=new ArrayList<>();
    private final ArrayDeque<Share> shares=new ArrayDeque<>();
    private final int[] categories={RingtoneManager.TYPE_RINGTONE,RingtoneManager.TYPE_NOTIFICATION,RingtoneManager.TYPE_ALARM};
    private Page page=Page.HOME,returnPage=Page.HOME,initialPage=Page.HOME,libraryReturn=Page.HOME;
    private LinearLayout home,editor,success,library,settings,linkPanel,advancedPanel,trackPanel,suggestBox,libraryItems,actions,editorBody,editorLeft,editorRight,editorChoice,homeTools,audioOptions,storageOptions,recoveryActions;
    private ScrollView scroll;
    private EditText link,name;
    private AutoCompleteTextView searchInput;
    private HistoryAdapter historyAdapter;
    private Button homeMore, durationChoice, notifyReady, bannerDismiss;
    private TextView freshnessNote, tipNote;
    private LinearLayout freshnessBanner,homeSources;
    private CheckBox buttonSounds;
    private SkeletonView librarySkeleton;
    private boolean backgroundJob;
    private Runnable offerNotification;
    
    private List<String> recentSearches=java.util.Collections.emptyList();
    private boolean audioOptionsOpen,storageOptionsOpen,suggestionsOpen,successFromEditor;
    private AlertDialog historyDialog,durationDialog,settingsMoreDialog,toneMoreDialog,workingBackDialog;
    private Runnable activeRetry,failedRetry;
    private boolean activeFileRecovery,failedFileRecovery,reviewingSounds;
    private int externalRequest;
    private AlertDialog linkDialog;
    private String confirmLink,restoredLinkConfirmation;
    private TextView editorTitle,sourceLabel,segmentLabel,status,waveHint,sourceTime,volumeLabel,successBody,libraryHeading;
    private SeekBar start,length,gain;
    private ProgressBar progress;
    private Button back,homeChoose,continueClip,linkToggle,advancedToggle,preview,install,minus,plus,cancel,details,original,startHere,quick,test,undo,editAgain,audioToggle,storageToggle,retryAction,recoveryFile;
    private Button restoreMenu;
    private Spinner track,categoryPicker;
    private CheckBox compact,balance,fade;
    private WaveformView waveform;
    private SessionStore sessions;
    private File source,cachedClip;
    private PermissionFlow.Selection cachedSelection;
    private String sourceTitle="",technicalDetail="",successTitle="";
    private List<AudioEngine.Track> tracks=java.util.Collections.emptyList();
    private int category=0,activeTrack=-1,successType=RingtoneManager.TYPE_RINGTONE;
    private Uri successUri;
    private long durationMs;
    private boolean busy,updating,destroyed,foreground,waitingLink,linksOpen,advancedOpen,permissionReturned,permissionPaused,selectionTouched;
    private PermissionFlow.Request pendingPermission;
    private JobControl active,analysisJob;
    private AudioAnalysis.Result analysisResult;
    private Runnable timeout,playTick,testTimeout;
    private MediaPlayer player;
    private Playback playback=Playback.NONE;
    private String playingKey;
    private boolean prepared;
    private AudioFocusRequest focus;
    private AudioManager audio;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);sessions=new SessionStore(this);audio=getSystemService(AudioManager.class);
        if(state!=null){
            try{initialPage=Page.valueOf(state.getString("page","HOME"));libraryReturn=Page.valueOf(state.getString("libraryReturn","HOME"));}catch(Exception ignored){}
            advancedOpen=state.getBoolean("advancedOpen");linksOpen=state.getBoolean("linksOpen");audioOptionsOpen=state.getBoolean("audioOptionsOpen");storageOptionsOpen=state.getBoolean("storageOptionsOpen");suggestionsOpen=state.getBoolean("suggestionsOpen");reviewingSounds=state.getBoolean("reviewingSounds");
            restoredLinkConfirmation=state.getString("confirmLink");
            waitingLink=restoredLinkConfirmation==null&&linksOpen&&state.getBoolean("waitingLink");
            externalRequest=state.getInt("externalRequest");
            if(externalRequest!=SEARCH&&externalRequest!=PICK)externalRequest=0;
            ArrayList<String> queued=state.getStringArrayList("queuedLinks");
            if(queued!=null)for(String item:queued)if(shares.size()<4&&!item.isEmpty())shares.addLast(new Share(null,item));
            successType=state.getInt("successType",categories[0]);successTitle=state.getString("successTitle","");successFromEditor=state.getBoolean("successFromEditor");
            String uri=state.getString("successUri");successUri=uri==null?null:Uri.parse(uri);
            Bundle r=state.getBundle("permissionRequest");
            if(r!=null){
                int type=r.getInt("type");String key=r.getString("toneKey");boolean restore=r.getBoolean("restore");
                PermissionFlow.Selection selection=restore||key!=null?null:new PermissionFlow.Selection(
                        r.getString("sourceId"),r.getInt("track"),r.getLong("start"),r.getLong("end"),type,
                        r.getString("title"),r.getBoolean("compact"),r.getBoolean("balance",true),r.getBoolean("fade",true),r.getInt("gainDb"));
                pendingPermission=new PermissionFlow.Request(restore,type,selection,key);permissionPaused=true;
            }
        }
        recentSearches=SearchHistory.decode(getSharedPreferences("ring-search",MODE_PRIVATE).getString("recent",""));
        buildUi();
        if(state!=null){link.setText(state.getString("link",""));searchInput.setText(state.getString("searchQuery",""));}
        renderSearchSuggestions();refreshFreshness();
        startup();if(state==null)consumeIntent(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if(Intent.ACTION_SEND.equals(intent.getAction())&&externalRequest!=0){externalRequest=0;refreshControls();}
        consumeIntent(intent);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putString("page",page.name());out.putString("libraryReturn",libraryReturn.name());out.putString("link",link.getText().toString());out.putString("searchQuery",searchInput.getText().toString());
        out.putBoolean("audioOptionsOpen",audioOptionsOpen);out.putBoolean("storageOptionsOpen",storageOptionsOpen);out.putBoolean("suggestionsOpen",suggestionsOpen);out.putBoolean("reviewingSounds",reviewingSounds);
        out.putBoolean("advancedOpen",advancedOpen);out.putBoolean("linksOpen",linksOpen);out.putBoolean("waitingLink",waitingLink);
        out.putInt("externalRequest",externalRequest);
        out.putString("confirmLink",confirmLink==null?restoredLinkConfirmation:confirmLink);
        ArrayList<String> queued=new ArrayList<>();for(Share item:shares)if(item.link()!=null)queued.add(item.link());
        out.putStringArrayList("queuedLinks",queued);
        out.putBoolean("successFromEditor",successFromEditor);out.putInt("successType",successType);out.putString("successTitle",successTitle);
        if(successUri!=null)out.putString("successUri",successUri.toString());
        if(pendingPermission!=null){
            Bundle r=new Bundle();r.putBoolean("restore",pendingPermission.restore());r.putInt("type",pendingPermission.type());r.putString("toneKey",pendingPermission.toneKey());
            PermissionFlow.Selection s=pendingPermission.selection();
            if(s!=null){r.putString("sourceId",s.sourceId());r.putInt("track",s.track());r.putLong("start",s.startMs());r.putLong("end",s.endMs());r.putString("title",s.title());
                r.putBoolean("compact",s.compact());r.putBoolean("balance",s.balance());r.putBoolean("fade",s.fade());r.putInt("gainDb",s.gainDb());}
            out.putBundle("permissionRequest",r);
        }
        saveSession(false);
    }
    private String t(int id,Object... args){return args.length==0?getString(id):getString(id,args);}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String value,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void add(LinearLayout parent,View view,int margin){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(margin);parent.addView(view,lp);}
    private void heading(LinearLayout parent,int id){add(parent,text(t(id),26,TEXT,true),2);}
    private void help(LinearLayout parent,int id){add(parent,text(t(id),14,MUTED,false),5);}
    private LinearLayout group(LinearLayout parent){LinearLayout box=column();box.setBackground(rounded(CARD,20));box.setPadding(dp(16),dp(15),dp(16),dp(16));add(parent,box,13);return box;}
    private LinearLayout compactGroup(LinearLayout parent){LinearLayout box=column();box.setBackground(rounded(CARD,16));box.setPadding(dp(12),dp(10),dp(12),dp(10));add(parent,box,7);return box;}
    private Button button(int title,boolean primary,Runnable action){return buttonText(t(title),primary,action);}
    private Button buttonText(String title,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(15);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setPadding(dp(8),dp(4),dp(8),dp(4));b.setTextColor(primary?BG:TEXT);
        b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),rounded(primary?PURPLE:Color.rgb(63,61,86),12),null));
        b.setBackgroundTintList(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
                new int[]{Color.rgb(83,81,101),primary?PURPLE:Color.rgb(63,61,86)}));
        UxFeedback.configure(b);b.setOnClickListener(v->{UxFeedback.tap(v);action.run();});controls.add(b);return b;
    }
    private EditText field(int hint){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(t(hint));e.setTextSize(16);controls.add(e);return e;}
    /** Measures real text and available width, including split-screen/foldable changes. */
    private final class ResponsiveRow extends LinearLayout {
        ResponsiveRow(){super(MainActivity.this);setGravity(Gravity.CENTER_VERTICAL);setOrientation(HORIZONTAL);}
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int count=0;float widest=0;
            for(int i=0;i<getChildCount();i++){View v=getChildAt(i);if(v.getVisibility()==GONE)continue;count++;
                if(v instanceof Button b)widest=Math.max(widest,b.getPaint().measureText(b.getText().toString())+b.getPaddingLeft()+b.getPaddingRight()+dp(4));}
            int width=View.MeasureSpec.getSize(widthSpec);
            boolean stack=count>1 && (width-dp(6)*(count-1))/count < Math.max(dp(48),widest);
            int mode=stack?VERTICAL:HORIZONTAL;
            if(getOrientation()!=mode)setOrientation(mode);
            int visible=0;
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)v.getLayoutParams();
                int w=stack?-1:0;float weight=stack?0:1;int margin=visible>0?dp(6):0;
                lp.width=w;lp.weight=weight;lp.height=-2;lp.topMargin=stack?margin:0;lp.setMarginStart(stack?0:margin);lp.setMarginEnd(0);lp.resolveLayoutDirection(getLayoutDirection());
                if(v.getVisibility()!=GONE)visible++;
            }
            super.onMeasure(widthSpec,heightSpec);
        }
    }
    private ResponsiveRow rowButtons(LinearLayout parent,Button... buttons){
        ResponsiveRow row=new ResponsiveRow();for(Button b:buttons)row.addView(b,new LinearLayout.LayoutParams(0,-2,1));add(parent,row,6);return row;
    }
    private void adaptEditor(int width){
        if(editorBody==null||width<=0)return;
        boolean wide=width>=dp(520)&&getResources().getConfiguration().fontScale<=1.3f;
        int orientation=wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL;
        if(editorBody.getOrientation()!=orientation||editorLeft.getLayoutParams()==null){
            editorBody.setOrientation(orientation);
            // In landscape the destination belongs above the right-hand controls, not above both columns.
            if(wide&&editorChoice.getParent()==editor){editor.removeView(editorChoice);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);editorRight.addView(editorChoice,0,lp);}
            else if(!wide&&editorChoice.getParent()==editorRight){editorRight.removeView(editorChoice);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);editor.addView(editorChoice,2,lp);}
            editorTitle.setTextSize(wide?19:22);android.view.ViewGroup.LayoutParams wave=waveform.getLayoutParams();wave.height=dp(wide?90:108);waveform.setLayoutParams(wave);
            for(LinearLayout panel:new LinearLayout[]{editorLeft,editorRight}){
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(wide?0:-1,-2,wide?1:0);
                if(panel==editorRight&&wide)lp.setMarginStart(dp(12));panel.setLayoutParams(lp);
            }
        }
    }
    private Spinner spinner(LinearLayout parent){Spinner s=new Spinner(this);s.setMinimumHeight(dp(48));controls.add(s);add(parent,s,5);return s;}
    private void setOptions(Spinner s,String[] values){
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);
    }
    private CheckBox check(LinearLayout parent,int label,boolean initial){
        CheckBox b=new CheckBox(this);b.setText(t(label));b.setTextColor(TEXT);b.setTextSize(16);b.setMinHeight(dp(48));b.setChecked(initial);UxFeedback.configure(b);b.setOnClickListener(v->UxFeedback.tap(v));controls.add(b);add(parent,b,4);return b;
    }
    private SeekBar seek(LinearLayout parent,int label,int max){SeekBar bar=new SeekBar(this);bar.setContentDescription(t(label));bar.setMax(max);bar.setMinimumHeight(dp(48));controls.add(bar);add(parent,bar,3);return bar;}

    private void buildUi(){
        LinearLayout shell=column();shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            }else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(14),dp(7),dp(14),dp(3));
        back=button(R.string.back,false,this::navigateBack);header.addView(back,new LinearLayout.LayoutParams(-2,-2));
        TextView brand=text(t(isEvaluationBuild()?R.string.evaluation_app_name:R.string.app_name),31,TEXT,true);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);bp.setMarginStart(dp(10));header.addView(brand,bp);shell.addView(header);
        scroll=new ScrollView(this);scroll.setFillViewport(true);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout root=column();root.setPadding(dp(16),dp(7),dp(16),dp(16));scroll.addView(root);
        home=column();editor=column();success=column();library=column();settings=column();
        for(LinearLayout panel:new LinearLayout[]{home,editor,success,library,settings})add(root,panel,0);

        heading(home,R.string.home_title);
        LinearLayout importCard=group(home);homeSources=column();add(importCard,homeSources,0);
        searchInput=new AutoCompleteTextView(this);searchInput.setSingleLine(true);searchInput.setTextColor(TEXT);searchInput.setHintTextColor(MUTED);searchInput.setHint(R.string.search_hint);searchInput.setTextSize(16);controls.add(searchInput);
        searchInput.setThreshold(1);historyAdapter=new HistoryAdapter();searchInput.setAdapter(historyAdapter);
        searchInput.setOnItemClickListener((parent,view,position,id)->{String value=historyAdapter.getItem(position);if(value!=null)searchYouTube(value);});
        searchInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        searchInput.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(SearchHistory.MAX_QUERY*2)});
        searchInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchInput.setOnEditorActionListener((v,action,event)->{
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){UxFeedback.tap(searchInput);searchYouTube(searchInput.getText().toString());return true;}return false;
        });
        add(homeSources,searchInput,0);
        add(homeSources,button(R.string.search_action,true,()->searchYouTube(searchInput.getText().toString())),4);
        searchInput.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){searchInput.setError(null);}
        });
        help(homeSources,R.string.search_hint_detail);
        homeChoose=button(R.string.choose_file,false,this::chooseFile);add(homeSources,homeChoose,6);
        linkToggle=button(R.string.paste_link,false,()->{
            setLinksOpen(!linksOpen);if(linksOpen&&link.getText().length()==0)pasteLink(false);
        });add(importCard,linkToggle,4);
        linkPanel=column();add(importCard,linkPanel,0);
        link=field(R.string.link_hint);link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);add(linkPanel,link,4);
        rowButtons(linkPanel,button(R.string.paste_link,false,()->pasteLink(true)),button(R.string.use_link,true,this::useLink));
        help(linkPanel,R.string.link_help);
        continueClip=button(R.string.continue_clip,false,()->{showPage(Page.EDITOR);message(t(R.string.restored_session));});add(home,continueClip,8);
        freshnessBanner=compactGroup(home);freshnessNote=text("",14,TEXT,false);add(freshnessBanner,freshnessNote,0);
        bannerDismiss=button(R.string.dismiss_note,false,this::dismissFreshness);add(freshnessBanner,bannerDismiss,4);
        tipNote=text("",13,MUTED,false);add(home,tipNote,8);
        setLinksOpen(linksOpen);

        editorTitle=text(t(R.string.editor_title),22,TEXT,true);add(editor,editorTitle,0);
        sourceLabel=text("",13,MUTED,true);sourceLabel.setMaxLines(2);sourceLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);add(editor,sourceLabel,2);
        LinearLayout choice=compactGroup(editor);editorChoice=choice;add(choice,text(t(R.string.where),16,TEXT,true),0);
        categoryPicker=spinner(choice);categoryPicker.setContentDescription(t(R.string.where));setOptions(categoryPicker,new String[]{t(R.string.calls),t(R.string.notifications),t(R.string.alarms)});
        categoryPicker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> p,View v,int pos,long id){if(categoryPicker.isShown()&&!updating&&!busy&&source!=null&&pos!=category){UxFeedback.tap(categoryPicker);selectCategory(pos,true);}}
            @Override public void onNothingSelected(AdapterView<?> p){}
        });
        editorBody=new LinearLayout(this);editorBody.setOrientation(LinearLayout.VERTICAL);add(editor,editorBody,0);
        editorLeft=column();editorRight=column();editorBody.addView(editorLeft,new LinearLayout.LayoutParams(-1,-2));editorBody.addView(editorRight,new LinearLayout.LayoutParams(-1,-2));
        editorBody.addOnLayoutChangeListener((v,l,top,right,bottom,ol,ot,orr,ob)->{if(right-l!=orr-ol)adaptEditor(right-l);});
        LinearLayout waveCard=compactGroup(editorLeft);
        waveform=new WaveformView(this);controls.add(waveform);waveCard.addView(waveform,new LinearLayout.LayoutParams(-1,dp(108)));
        waveform.setListener((from,len,finished)->{
            if(!isEditing())return;selectionTouched=true;applyRange(from,len,true);if(finished){UxFeedback.tap(waveform);saveSession(false);}
        });
        segmentLabel=text("",16,PURPLE,true);add(waveCard,segmentLabel,4);waveHint=text(t(R.string.analyse),13,MUTED,false);add(waveCard,waveHint,4);
        sourceTime=text("",14,MUTED,false);add(waveCard,sourceTime,4);
        original=button(R.string.listen_original,false,this::toggleOriginal);
        startHere=button(R.string.start_here,false,this::usePlaybackPosition);
        LinearLayout clipControls=compactGroup(editorRight);
        add(clipControls,text(t(R.string.duration),15,MUTED,true),0);
        durationChoice=buttonText("",false,this::showDurationChoices);add(clipControls,durationChoice,3);
        help(clipControls,R.string.category_help);

        advancedToggle=button(R.string.advanced,false,()->setAdvancedOpen(!advancedOpen));add(editorRight,advancedToggle,8);
        advancedPanel=group(editorRight);
        add(advancedPanel,text(t(R.string.precision),19,TEXT,true),0);
        rowButtons(advancedPanel,original,startHere);
        quick=button(R.string.quick_first,false,this::quickClip);add(advancedPanel,quick,4);
        suggestBox=column();add(advancedPanel,suggestBox,2);
        trackPanel=column();add(advancedPanel,trackPanel,6);add(trackPanel,text(t(R.string.audio_track),14,MUTED,false),0);
        track=spinner(trackPanel);setOptions(track,new String[]{t(R.string.no_audio)});
        add(advancedPanel,text(t(R.string.start_position),14,MUTED,false),8);start=seek(advancedPanel,R.string.start_position,0);
        minus=button(R.string.minus_second,false,()->adjustStart(-1000));plus=button(R.string.plus_second,false,()->adjustStart(1000));rowButtons(advancedPanel,minus,plus);
        rowButtons(advancedPanel,button(R.string.zoom_in,false,()->waveform.zoom(true)),button(R.string.zoom_out,false,()->waveform.zoom(false)));
        add(advancedPanel,text(t(R.string.duration),14,MUTED,false),9);length=seek(advancedPanel,R.string.duration,60);length.setMin(1);
        SeekBar.OnSeekBarChangeListener changed=new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int value,boolean user){
                if(!updating&&user&&source!=null){selectionTouched=true;applyRange(start.getProgress(),length.getProgress()*1000L,true);}
            }
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){UxFeedback.tap(b);saveSession(false);}
        };start.setOnSeekBarChangeListener(changed);length.setOnSeekBarChangeListener(changed);
        storageToggle=button(R.string.storage_options,false,()->{storageOptionsOpen=!storageOptionsOpen;updateAdvancedSections();});add(advancedPanel,storageToggle,6);
        storageOptions=column();add(advancedPanel,storageOptions,0);
        add(storageOptions,text(t(R.string.sound_name),14,MUTED,false),9);name=field(R.string.sound_name);name.setText(t(R.string.default_name));
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});add(storageOptions,name,3);help(storageOptions,R.string.name_help);
        audioToggle=button(R.string.audio_options,false,()->{audioOptionsOpen=!audioOptionsOpen;updateAdvancedSections();});add(advancedPanel,audioToggle,6);
        audioOptions=column();add(advancedPanel,audioOptions,0);
        balance=check(audioOptions,R.string.balance,getPreferences(MODE_PRIVATE).getBoolean("balance",true));help(audioOptions,R.string.balance_help);
        fade=check(audioOptions,R.string.fade,getPreferences(MODE_PRIVATE).getBoolean("fade",true));
        volumeLabel=text(t(R.string.volume_adjust,0),14,MUTED,false);add(audioOptions,volumeLabel,7);gain=seek(audioOptions,R.string.extra_volume,24);gain.setProgress(12);
        gain.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int v,boolean user){volumeLabel.setText(t(R.string.volume_adjust,v-12));if(user&&!updating)effectsChanged();}
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){UxFeedback.tap(b);saveSession(false);}
        });
        compact=check(storageOptions,R.string.compact,getPreferences(MODE_PRIVATE).getBoolean("compact",false));help(storageOptions,R.string.compact_help);
        for(CheckBox b:new CheckBox[]{balance,fade,compact})b.setOnCheckedChangeListener((v,checked)->{if(!updating&&!busy)effectsChanged();});
        name.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){if(!updating&&!busy){selectionTouched=true;invalidateCache();saveSession(false);}}
            @Override public void afterTextChanged(android.text.Editable value){}
        });
        add(storageOptions,button(R.string.clear_clip,false,this::clearSession),9);
        updateAdvancedSections();
        setAdvancedOpen(advancedOpen);

        LinearLayout successCard=group(success);TextView mark=text("✓",48,PURPLE,true);mark.setGravity(Gravity.CENTER);mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);add(successCard,mark,0);
        TextView successHeader=text(t(R.string.success_title),27,TEXT,true);successHeader.setGravity(Gravity.CENTER);add(successCard,successHeader,4);
        successBody=text("",16,MUTED,false);successBody.setGravity(Gravity.CENTER);add(successCard,successBody,8);
        test=button(R.string.test_sound,false,this::toggleTest);add(successCard,test,15);
        add(successCard,button(R.string.make_another,true,()->{showPage(Page.HOME);message("");searchInput.requestFocus();}),5);
        editAgain=button(R.string.edit_again,false,()->{showPage(Page.EDITOR);message(t(R.string.restored_session));});add(successCard,editAgain,4);
        undo=button(R.string.undo,false,()->requestPermission(new PermissionFlow.Request(true,successType,null)));add(successCard,undo,4);
        add(success,button(R.string.library,false,this::openLibrary),10);

        heading(library,R.string.library);libraryHeading=text(t(R.string.library_loading),15,MUTED,false);add(library,libraryHeading,4);
        add(library,button(R.string.refresh,false,this::loadLibrary),5);librarySkeleton=new SkeletonView(this,false);library.addView(librarySkeleton,new LinearLayout.LayoutParams(-1,dp(210)));librarySkeleton.setVisibility(View.GONE);libraryItems=column();add(library,libraryItems,0);
        add(library,button(R.string.choose_file,true,this::chooseFile),10);

        heading(settings,R.string.settings_title);
        LinearLayout settingsCard=group(settings);
        buttonSounds=check(settingsCard,R.string.button_sounds,UxFeedback.prefs(this).getBoolean("buttonSounds",false));
        buttonSounds.setOnCheckedChangeListener((v,checked)->{UxFeedback.prefs(this).edit().putBoolean("buttonSounds",checked).apply();for(View view:controls)UxFeedback.configure(view);});
        help(settingsCard,R.string.feedback_help);
        add(settingsCard,button(R.string.background_alerts,false,this::requestNotificationAccess),6);
        help(settingsCard,R.string.background_help);
        add(settingsCard,button(R.string.android_settings,false,this::openSoundSettings),8);
        restoreMenu=button(R.string.restore_menu,false,this::showRestoreMenu);add(settingsCard,restoreMenu,5);
        add(settingsCard,button(R.string.settings_more,false,this::showSettingsMore),6);

        LinearLayout dock=column();dock.setBackgroundColor(CARD);dock.setPadding(dp(15),dp(8),dp(15),dp(8));shell.addView(dock,new LinearLayout.LayoutParams(-1,-2));
        status=text(t(R.string.loading),14,PURPLE,true);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(dock,status,0);
        details=button(R.string.details,false,()->new AlertDialog.Builder(this).setTitle(R.string.details).setMessage(technicalDetail).setPositiveButton(R.string.ok,null).show());add(dock,details,3);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);add(dock,progress,3);
        cancel=button(R.string.cancel_operation,false,this::cancelOperation);controls.remove(cancel);add(dock,cancel,3);
        notifyReady=button(R.string.notify_ready,false,this::requestNotificationAccess);controls.remove(notifyReady);notifyReady.setVisibility(View.GONE);add(dock,notifyReady,3);
        recoveryActions=column();add(dock,recoveryActions,0);
        retryAction=button(R.string.retry_action,true,()->{Runnable action=failedRetry;if(action!=null)action.run();});
        recoveryFile=button(R.string.choose_saved,false,this::chooseFile);rowButtons(recoveryActions,retryAction,recoveryFile);
        actions=column();add(dock,actions,0);preview=button(R.string.preview,false,this::previewClip);install=button(R.string.set_ringtone,true,this::installTone);rowButtons(actions,preview,install);
        homeTools=column();add(dock,homeTools,0);homeMore=button(R.string.search_other_options,false,this::showHomeMore);add(homeTools,homeMore,0);

        track.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
                if(updating||busy||pendingPermission!=null||source==null||pos<0||pos>=tracks.size())return;
                AudioEngine.Track selected=tracks.get(pos);
                if(selected.index()!=activeTrack){stopPlayback(null);invalidateCache();activeTrack=selected.index();durationMs=selected.durationMs();selectionTouched=false;applyRange(0,ClipPresets.defaultSeconds(category)*1000L,false);startAnalysis();saveSession(false);message(t(R.string.track_changed));}
            }
            @Override public void onNothingSelected(AdapterView<?> p){}
        });
        setContentView(shell);showPage(Page.HOME);refreshControls();
    }

    private void showPage(Page next){
        if(page!=next)stopPlayback(null);page=next;
        home.setVisibility(next==Page.HOME?View.VISIBLE:View.GONE);editor.setVisibility(next==Page.EDITOR?View.VISIBLE:View.GONE);
        success.setVisibility(next==Page.SUCCESS?View.VISIBLE:View.GONE);library.setVisibility(next==Page.LIBRARY?View.VISIBLE:View.GONE);settings.setVisibility(next==Page.SETTINGS?View.VISIBLE:View.GONE);
        back.setVisibility(next==Page.HOME?View.GONE:View.VISIBLE);
        scroll.post(()->scroll.scrollTo(0,0));refreshControls();
    }
    private void navigateBack(){
        if(busy){showWorkingBack();return;}
        if(pendingPermission!=null||externalRequest!=0)return;
        if(page==Page.HOME){if(linksOpen){setLinksOpen(false);message("");}else super.onBackPressed();return;}
        if(page==Page.SETTINGS){showPage(returnPage);message("");return;}
        if(page==Page.LIBRARY){if(reviewingSounds){reviewingSounds=false;showPage(Page.SETTINGS);}else showPage(libraryReturn==Page.SUCCESS&&successUri!=null?Page.SUCCESS:Page.HOME);message("");return;}
        if(page==Page.SUCCESS&&successFromEditor&&source!=null){showPage(Page.EDITOR);message("");return;}
        if(page==Page.SUCCESS&&!successFromEditor){libraryReturn=Page.HOME;reviewingSounds=false;showPage(Page.LIBRARY);loadLibrary();return;}
        showPage(Page.HOME);message("");
    }
    @Override public void onBackPressed(){navigateBack();}
    private void showWorkingBack(){
        if(workingBackDialog!=null&&workingBackDialog.isShowing())return;
        JobControl job=active;AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(R.string.work_in_progress).setMessage(R.string.work_back_help)
                .setNegativeButton(R.string.keep_waiting,null).setPositiveButton(R.string.cancel_operation,(d,w)->{if(active==job)cancelOperation();});
        if(backgroundJob)builder.setNeutralButton(R.string.keep_background,(d,w)->{if(active==job)moveTaskToBack(true);});
        workingBackDialog=builder.create();workingBackDialog.setOnDismissListener(d->workingBackDialog=null);workingBackDialog.show();
    }
    private void setLinksOpen(boolean open){
        linksOpen=open;homeSources.setVisibility(open?View.GONE:View.VISIBLE);linkPanel.setVisibility(open?View.VISIBLE:View.GONE);linkToggle.setText(open?R.string.hide_link:R.string.paste_link);
        if(homeTools!=null){refreshControls();refreshFreshness();}
        if(!open&&waitingLink){waitingLink=false;ui.post(this::drainShares);}
    }
    private void updateAdvancedSections(){
        audioOptions.setVisibility(audioOptionsOpen?View.VISIBLE:View.GONE);storageOptions.setVisibility(storageOptionsOpen?View.VISIBLE:View.GONE);
        audioToggle.setText(audioOptionsOpen?R.string.hide_audio_options:R.string.audio_options);storageToggle.setText(storageOptionsOpen?R.string.hide_storage_options:R.string.storage_options);
    }
    private void setAdvancedOpen(boolean open){
        advancedOpen=open;advancedPanel.setVisibility(open?View.VISIBLE:View.GONE);advancedToggle.setText(open?R.string.hide_advanced:R.string.advanced);
    }
    private void pasteLink(boolean announce){
        try{
            android.content.ClipboardManager clipboard=getSystemService(android.content.ClipboardManager.class);
            android.content.ClipData data=clipboard.getPrimaryClip();CharSequence copied=data==null||data.getItemCount()==0?null:data.getItemAt(0).getText();
            String value=copied==null?"":extractLink(copied.toString());
            if(value.isEmpty()){if(announce)message(t(R.string.copy_first));return;}link.setText(value);message(t(R.string.link_copied));
        }catch(RuntimeException e){if(announce)message(t(R.string.copy_first));}
    }
    private String soundName(int value){return t(value==RingtoneManager.TYPE_NOTIFICATION?R.string.notification_sound:value==RingtoneManager.TYPE_ALARM?R.string.alarm_sound:R.string.phone_ringtone);}
    private int categoryFor(int value){return value==categories[1]?1:value==categories[2]?2:0;}
    private int selectedType(){return categories[category];}
    private void selectCategory(int index,boolean save){
        int previous=category;category=Math.max(0,Math.min(2,index));
        if(save&&previous!=category){if(!selectionTouched)applyRange(clipStart(),ClipPresets.defaultSeconds(category)*1000L,true);selectionTouched=true;saveSession(false);}
        refreshQuick();refreshControls();
    }
    private void message(String value){if(destroyed||status==null)return;technicalDetail="";failedRetry=null;failedFileRecovery=false;status.setText(value);status.setVisibility(value.isEmpty()?View.GONE:View.VISIBLE);details.setVisibility(View.GONE);if(recoveryActions!=null)recoveryActions.setVisibility(View.GONE);}
    private boolean isEditing(){return source!=null&&!tracks.isEmpty()&&!busy&&pendingPermission==null;}
    private void refreshControls(){
        if(install==null||progress==null||restoreMenu==null)return;
        boolean available=!busy&&pendingPermission==null&&externalRequest==0,loaded=source!=null&&!tracks.isEmpty()&&available;
        for(View v:controls)v.setEnabled(available);
        if(back!=null)back.setEnabled(available||busy);
        continueClip.setVisibility(source==null||linksOpen?View.GONE:View.VISIBLE);
        trackPanel.setVisibility(tracks.size()>1?View.VISIBLE:View.GONE);track.setEnabled(loaded&&tracks.size()>1);
        waveform.setEnabled(loaded);start.setEnabled(loaded&&start.getMax()>0);length.setEnabled(loaded&&length.getMax()>1);
        minus.setEnabled(loaded&&clipStart()>0);plus.setEnabled(loaded&&clipStart()<start.getMax());name.setEnabled(loaded);
        for(CheckBox b:new CheckBox[]{compact,balance,fade})b.setEnabled(loaded);gain.setEnabled(loaded);
        durationChoice.setText(t(R.string.duration_value,String.format(Locale.getDefault(),"%.1f",clipLength()/1000.0)));
        durationChoice.setEnabled(loaded);
        categoryPicker.setEnabled(loaded);if(categoryPicker.getSelectedItemPosition()!=category)categoryPicker.setSelection(category);
        preview.setEnabled(loaded);install.setEnabled(loaded);quick.setEnabled(loaded);original.setEnabled(loaded);
        install.setText(category==1?R.string.set_notification:category==2?R.string.set_alarm:R.string.set_ringtone);
        original.setText(playback==Playback.ORIGINAL?R.string.stop_original:R.string.listen_original);
        startHere.setVisibility(playback==Playback.ORIGINAL&&prepared?View.VISIBLE:View.GONE);startHere.setEnabled(loaded&&prepared);
        test.setText(playback==Playback.TEST?R.string.stop_test:R.string.test_sound);test.setEnabled(available&&successUri!=null);
        undo.setVisibility(ToneStore.hasPrevious(this,successType)?View.VISIBLE:View.GONE);undo.setEnabled(available);
        restoreMenu.setEnabled(available&&(ToneStore.hasPrevious(this,categories[0])||ToneStore.hasPrevious(this,categories[1])||ToneStore.hasPrevious(this,categories[2])));
        actions.setVisibility(page==Page.EDITOR&&source!=null?View.VISIBLE:View.GONE);
        homeTools.setVisibility(page==Page.HOME&&!busy&&!linksOpen?View.VISIBLE:View.GONE);editAgain.setVisibility(source==null||!successFromEditor?View.GONE:View.VISIBLE);
        recoveryActions.setVisibility(!busy&&(failedRetry!=null||failedFileRecovery)?View.VISIBLE:View.GONE);
        retryAction.setVisibility(failedRetry==null?View.GONE:View.VISIBLE);recoveryFile.setVisibility(failedFileRecovery?View.VISIBLE:View.GONE);
        progress.setVisibility(busy||player!=null&&!prepared?View.VISIBLE:View.GONE);cancel.setVisibility(busy?View.VISIBLE:View.GONE);cancel.setEnabled(active!=null&&!active.isCommitting());
        details.setVisibility(!technicalDetail.isEmpty()&&!busy?View.VISIBLE:View.GONE);
        if(page==Page.LIBRARY)updateLibraryPlayback();
    }
    private AudioEngine.Track selectedTrack(){int p=track.getSelectedItemPosition();return p>=0&&p<tracks.size()?tracks.get(p):null;}
    private long clipLength(){return Math.min(durationMs,length.getProgress()*1000L);}
    private long clipStart(){return start.getProgress();}
    private String clock(long ms){return String.format(Locale.getDefault(),"%02d:%02d",ms/60000,(ms/1000)%60);}
    private void applyRange(long position,long duration,boolean changed){
        if(source==null||durationMs<=0)return;
        if(changed){if(playback==Playback.CLIP)stopPlayback(null);invalidateCache();}
        updating=true;length.setMax((int)Math.min(60,Math.max(1,(durationMs+999)/1000)));
        length.setProgress(Math.max(1,Math.min(length.getMax(),(int)Math.round(duration/1000.0))));
        start.setMax((int)Math.max(0,durationMs-clipLength()));start.setProgress((int)Math.max(0,Math.min(position,start.getMax())));
        updating=false;updateRange();if(changed)saveSession(false);
    }
    private void updateRange(){
        if(source==null)return;
        String range=t(R.string.range,clock(clipStart()),clock(clipStart()+clipLength()),String.format(Locale.getDefault(),"%.1f",clipLength()/1000.0));
        segmentLabel.setText(range);waveform.setContentDescription(range);waveform.setSelection(clipStart(),clipLength());refreshControls();
    }
    private void setLength(int seconds){selectionTouched=true;applyRange(clipStart(),seconds*1000L,true);}
    private void adjustStart(int delta){selectionTouched=true;applyRange(clipStart()+delta,clipLength(),true);}
    private void effectsChanged(){
        if(playback==Playback.CLIP)stopPlayback(null);selectionTouched=true;invalidateCache();
        getPreferences(MODE_PRIVATE).edit().putBoolean("balance",balance.isChecked()).putBoolean("fade",fade.isChecked()).putBoolean("compact",compact.isChecked()).apply();saveSession(false);
    }
    private void invalidateCache(){
        cachedSelection=null;if(cachedClip!=null){if(playback==Playback.CLIP)stopPlayback(null);cachedClip.delete();cachedClip=null;}
    }
    private void cancelAnalysis(){if(analysisJob!=null){analysisJob.cancel("Analysis stopped.");analysisJob=null;}analysisResult=null;}
    private final ArrayList<View> suggestionControls=new ArrayList<>();
    private void clearSuggestions(){for(View v:suggestionControls)controls.remove(v);suggestionControls.clear();suggestBox.removeAllViews();}
    private void startAnalysis(){
        cancelAnalysis();clearSuggestions();AudioEngine.Track selected=selectedTrack();File input=source;if(selected==null||input==null)return;
        waveform.setData(durationMs,null);waveform.setSelection(clipStart(),clipLength());waveform.setLoading(true);waveHint.setText(R.string.analyse);sourceTime.setText(t(R.string.source_time,clock(0),clock(durationMs)));
        refreshQuick();JobControl job=new JobControl(120_000);analysisJob=job;
        ANALYSIS.execute(()->{
            try{
                AudioAnalysis.Result result=AudioAnalysis.scan(input,selected,getCacheDir(),job);job.check();
                ui.post(()->{
                    if(destroyed||analysisJob!=job||source==null||!input.equals(source)||activeTrack!=selected.index())return;
                    analysisJob=null;analysisResult=result;waveform.setLoading(false);waveform.setData(durationMs,result.peaks());waveform.setSelection(clipStart(),clipLength());
                    waveHint.setText(result.sampled()?R.string.sampled:R.string.analysed);renderSuggestions();refreshQuick();
                    if(!selectionTouched&&!busy&&pendingPermission==null&&playback==Playback.NONE&&result.suggestions().length>0){
                        applyRange(result.suggestions()[0],clipLength(),false);saveSession(false);
                    }
                });
            }catch(Exception e){ui.post(()->{if(!destroyed&&analysisJob==job){analysisJob=null;waveform.setLoading(false);waveHint.setText(R.string.analysis_unavailable);refreshQuick();}});}
        });
    }
    private void refreshQuick(){
        if(quick==null)return;
        quick.setText(analysisResult!=null&&analysisResult.suggestions().length>0?t(R.string.quick):durationMs<=ClipPresets.defaultSeconds(category)*1000L?t(R.string.quick_short):t(category==1?R.string.quick_first_short:R.string.quick_first));
    }
    private void renderSuggestions(){
        clearSuggestions();if(analysisResult==null||analysisResult.suggestions().length<2)return;
        Button toggle=button(suggestionsOpen?R.string.hide_suggestions:R.string.more_suggestions,false,()->{suggestionsOpen=!suggestionsOpen;renderSuggestions();});
        suggestionControls.add(toggle);add(suggestBox,toggle,2);
        if(suggestionsOpen){long[] suggestions=analysisResult.suggestions();for(int i=0;i<suggestions.length;i++){
            final long from=suggestions[i];String label=t(R.string.suggestion,i==0?t(R.string.recommended):t(R.string.alternative,i+1),clock(from));
            Button b=buttonText(label,false,()->{selectionTouched=true;applyRange(from,clipLength(),true);message(t(R.string.quick_ready));});suggestionControls.add(b);add(suggestBox,b,2);
        }}refreshControls();
    }
    private void quickClip(){selectionTouched=true;long from=analysisResult!=null&&analysisResult.suggestions().length>0?analysisResult.suggestions()[0]:0;applyRange(from,analysisResult!=null&&analysisResult.suggestions().length>0?clipLength():ClipPresets.defaultSeconds(category)*1000L,true);message(t(R.string.quick_ready));}

    private JobControl begin(int label){
        if(busy||destroyed||pendingPermission!=null)return null;
        busy=true;backgroundJob=false;active=new JobControl(TIMEOUT_MS);JobControl job=active;activeRetry=null;activeFileRecovery=false;progress.setIndeterminate(true);message(t(label));refreshControls();
        timeout=()->{if(active==job&&job.cancel("Operation timed out.")){message(t(R.string.timeout_clean));cancel.setEnabled(false);}};
        ui.postDelayed(timeout,TIMEOUT_MS);return job;
    }
    private void reportProgress(JobControl job,int label,int percent){
        ui.post(()->{if(destroyed||active!=job)return;try{job.check();}catch(IOException canceled){return;}
            status.setVisibility(View.VISIBLE);status.setText(percent>=0?t(R.string.with_percent,t(label),Math.min(100,percent)):t(label));
            progress.setIndeterminate(percent<0);if(percent>=0)progress.setProgress(Math.min(100,percent));
            if(backgroundJob)TaskService.progress(this,job,t(label),percent);
        });
    }
    private void cancelOperation(){
        if(active!=null&&active.cancel("Canceled by user.")){message(t(R.string.canceling));cancel.setEnabled(false);}
        else if(active!=null&&active.isCommitting()){message(t(R.string.finalizing));cancel.setEnabled(false);}
    }
    private void finish(JobControl job,String text){
        if(destroyed||active!=job)return;
        if(timeout!=null)ui.removeCallbacks(timeout);timeout=null;
        if(workingBackDialog!=null)workingBackDialog.dismiss();
        if(offerNotification!=null)ui.removeCallbacks(offerNotification);offerNotification=null;notifyReady.setVisibility(View.GONE);
        if(backgroundJob)TaskService.finish(this,job,text.isEmpty()?t(R.string.background_done):text,!foreground);backgroundJob=false;
        active=null;busy=false;if(librarySkeleton.isShown()&&!text.isEmpty())libraryHeading.setText(t(R.string.library_unavailable));librarySkeleton.setVisibility(View.GONE);libraryItems.setVisibility(View.VISIBLE);message(text);refreshControls();ui.post(()->{maybeResumePermission();resumeLinkAndDrain();});
    }
    private void problem(String detail,int label){
        message(t(label));technicalDetail=detail==null?"":detail;refreshControls();
    }
    private void fail(JobControl job,Exception e,int fallback){
        String detail=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
        try{job.check();}catch(IOException canceled){detail=canceled.getMessage();}
        String low=detail.toLowerCase(Locale.ROOT);
        int error=detail.equals("Canceled by user.")?R.string.canceled:detail.equals("Operation timed out.")?R.string.timed_out:
                e instanceof YouTubeImport.Failure yt?switch(yt.kind){
                    case ENGINE -> R.string.youtube_engine_error;
                    case NETWORK -> R.string.youtube_network_error;
                    case UNAVAILABLE -> R.string.youtube_unavailable_error;
                    case NO_AUDIO -> R.string.youtube_no_audio_error;
                    case STORAGE -> R.string.error_storage;
                    case OTHER -> R.string.youtube_error;
                }:
                low.contains("250 mi")||low.contains("too large")?R.string.error_size:
                low.contains("permission")||e instanceof SecurityException?R.string.error_permission:
                low.contains("default was changed")?R.string.error_restore:
                low.contains("currently used")?R.string.error_delete:
                low.contains("no longer available")?R.string.error_saved:
                low.contains("unsupported")||low.contains("encrypted")||low.contains("decoder")||low.contains("no supported audio")?R.string.error_format:fallback;
        String report=detail;runOnUiThread(()->{if(destroyed||active!=job)return;if(foreground&&error!=R.string.canceled)UxFeedback.error(status);Runnable retry=activeRetry;boolean file=activeFileRecovery;finish(job,t(error));if(error!=R.string.canceled){failedRetry=retry;failedFileRecovery=file;if(error!=R.string.timed_out)technicalDetail=report;refreshControls();}});
    }

    private void startup(){
        // Startup must restore the exact clip before a pending permission request can resume.
        PermissionFlow.Request pending=pendingPermission;pendingPermission=null;JobControl job=begin(R.string.restoring_session);pendingPermission=pending;refreshControls();if(job==null)return;
        WORKER.execute(()->{
            try{
                boolean warning=false;try{ToneStore.recover(getApplicationContext());}catch(Exception e){warning=true;}
                final boolean recoveryWarning=warning;
                sessions.cleanup();YouTubeImport.cleanupAbandoned(getApplicationContext());File[] cache=getCacheDir().listFiles();if(cache!=null)for(File f:cache)if(f.isFile()&&(f.getName().startsWith("clip-")||f.getName().startsWith("source-")))f.delete();
                SessionStore.State saved=sessions.load();List<AudioEngine.Track> inspected=java.util.Collections.emptyList();boolean damaged=false;
                if(saved!=null)try{inspected=AudioEngine.inspect(saved.file(),job);}
                catch(Exception invalid){job.check();sessions.clear();saved=null;damaged=true;}
                final SessionStore.State state=saved;final List<AudioEngine.Track> restored=inspected;final boolean badSession=damaged;
                runOnUiThread(()->{
                    if(destroyed||active!=job)return;
                    try{
                        job.check();if(state!=null)adopt(new Imported(state.file(),state.sourceTitle(),restored),state);
                        if(initialPage==Page.SUCCESS&&successUri!=null){successBody.setText(t(R.string.success_body,successTitle,soundName(successType)));showPage(Page.SUCCESS);}
                        else if(state!=null&&(initialPage==Page.EDITOR||pendingPermission!=null))showPage(Page.EDITOR);
                        else showPage(Page.HOME);
                        finish(job,t(badSession?R.string.session_invalid:state==null?R.string.ready_home:R.string.restored_session)+(recoveryWarning?" "+t(R.string.recovery_warning):""));
                        refreshFreshness();if(state!=null)startAnalysis();
                        if(initialPage==Page.LIBRARY&&pendingPermission==null&&!waitingLink&&restoredLinkConfirmation==null&&externalRequest==0){showPage(Page.LIBRARY);loadLibrary();}
                        else if(initialPage==Page.SETTINGS&&pendingPermission==null&&restoredLinkConfirmation==null&&externalRequest==0)showPage(Page.SETTINGS);
                    }catch(Exception e){fail(job,e,R.string.error_general);}
                });
            }catch(Exception e){fail(job,e,R.string.error_general);}
        });
    }
    private SessionStore.State currentState(){
        AudioEngine.Track track=selectedTrack();if(source==null||track==null)return null;
        return new SessionStore.State(source,sourceTitle,name.getText().toString(),track.index(),start.getProgress(),length.getProgress(),category,compact.isChecked(),balance.isChecked(),fade.isChecked(),gain.getProgress()-12);
    }
    private void saveSession(boolean durable){
        try{sessions.save(currentState(),durable);}catch(IOException e){problem(e.getMessage(),R.string.error_storage);}
    }
    private void adopt(Imported imported,SessionStore.State state)throws IOException{
        File previous=source;int selection=0;
        if(state!=null)for(int i=0;i<imported.tracks().size();i++)if(imported.tracks().get(i).index()==state.track())selection=i;
        AudioEngine.Track trackInfo=imported.tracks().get(selection);
        String title=state==null?imported.title().replaceFirst("\\.[^.]+$",""):state.toneTitle();
        int seconds=state==null?ClipPresets.defaultSeconds(0):state.length();int position=state==null?0:state.start();
        int safeSeconds=Math.max(1,Math.min(seconds,(int)Math.min(60,(trackInfo.durationMs()+999)/1000)));
        int safeStart=(int)Math.max(0,Math.min(position,trackInfo.durationMs()-Math.min(trackInfo.durationMs(),safeSeconds*1000L)));
        // Save the new editing copy before replacing the old one.
        int nextCategory=state==null?0:Math.max(0,Math.min(2,state.type()));boolean nextCompact=state==null?compact.isChecked():state.compact();
        boolean nextBalance=state==null?balance.isChecked():state.balance(),nextFade=state==null?fade.isChecked():state.fade();int nextGain=state==null?0:state.gainDb();
        sessions.save(new SessionStore.State(imported.file(),imported.title(),title,trackInfo.index(),safeStart,safeSeconds,nextCategory,nextCompact,nextBalance,nextFade,nextGain),true);
        cancelAnalysis();stopPlayback(null);invalidateCache();source=imported.file();sourceTitle=imported.title();tracks=imported.tracks();activeTrack=trackInfo.index();durationMs=trackInfo.durationMs();category=nextCategory;
        updating=true;sourceLabel.setText(t(R.string.source,sourceTitle));name.setText(title);
        String[] labels=new String[tracks.size()];for(int i=0;i<labels.length;i++)labels[i]=t(R.string.audio_track_label,i+1,clock(tracks.get(i).durationMs())+(tracks.get(i).language().isBlank()||tracks.get(i).language().equals("und")?"":" · "+tracks.get(i).language()));
        setOptions(track,labels);track.setSelection(selection);compact.setChecked(nextCompact);balance.setChecked(nextBalance);fade.setChecked(nextFade);gain.setProgress(nextGain+12);
        selectionTouched=state!=null;applyRange(safeStart,safeSeconds*1000L,false);updating=false;
        if(previous!=null&&!previous.equals(source))previous.delete();if(state==null){setLinksOpen(false);suggestionsOpen=false;setAdvancedOpen(false);audioOptionsOpen=false;storageOptionsOpen=false;updateAdvancedSections();}
    }
    private void clearSession(){
        new AlertDialog.Builder(this).setTitle(R.string.clear_title).setMessage(R.string.clear_body)
                .setPositiveButton(R.string.discard,(d,w)->{
                    stopPlayback(null);cancelAnalysis();invalidateCache();
                    try{sessions.clear();source=null;tracks=java.util.Collections.emptyList();durationMs=0;showPage(Page.HOME);message(t(R.string.clear_success));}
                    catch(IOException e){problem(e.getMessage(),R.string.error_storage);}
                }).setNegativeButton(R.string.cancel,null).show();
    }
    private void clearHistory(){
        recentSearches=java.util.Collections.emptyList();getSharedPreferences("ring-search",MODE_PRIVATE).edit().remove("recent").apply();renderSearchSuggestions();
    }
    private void showHistory(){
        if(recentSearches.isEmpty())return;
        String[] list=recentSearches.toArray(new String[0]);
        historyDialog=new AlertDialog.Builder(this).setTitle(R.string.search_recent).setItems(list,(d,i)->{searchInput.setText(list[i]);searchYouTube(list[i]);})
                .setNeutralButton(R.string.search_clear,(d,w)->clearHistory()).setNegativeButton(R.string.cancel,null).create();
        historyDialog.setOnDismissListener(d->{historyDialog=null;ui.post(this::resumeLinkAndDrain);});historyDialog.show();
    }
    private final class HistoryAdapter extends ArrayAdapter<String> {
        private volatile List<String> snapshot=java.util.Collections.emptyList();
        HistoryAdapter(){super(MainActivity.this,android.R.layout.simple_dropdown_item_1line,new ArrayList<>());}
        void update(List<String> value){snapshot=new ArrayList<>(value);getFilter().filter(searchInput.getText());}
        private final Filter filter=new Filter(){
            @Override protected FilterResults performFiltering(CharSequence query){
                FilterResults r=new FilterResults();String value=SearchHistory.normalize(query==null?"":query.toString());
                List<String> found=value.isEmpty()?java.util.Collections.emptyList():SearchHistory.suggest(snapshot,value,3);
                r.values=found;r.count=found.size();return r;
            }
            @Override protected void publishResults(CharSequence query,FilterResults results){
                setNotifyOnChange(false);clear();
                if(results.values instanceof List<?> list)for(Object item:list)if(item instanceof String value)add(value);
                notifyDataSetChanged();
            }
            @Override public CharSequence convertResultToString(Object item){return String.valueOf(item);}
        };
        @Override public Filter getFilter(){return filter;}
    }
    private void renderSearchSuggestions(){if(historyAdapter!=null)historyAdapter.update(recentSearches);}
    private void showDurationChoices(){
        if(!isEditing())return;
        int[] values=ClipPresets.choices(category,durationMs);
        String[] labels=new String[values.length+1];
        for(int i=0;i<values.length;i++)labels[i]=values[i]==0?t(R.string.whole_clip):getResources().getQuantityString(R.plurals.seconds,values[i],values[i]);
        labels[values.length]=t(R.string.custom_duration);
        durationDialog=new AlertDialog.Builder(this).setTitle(R.string.duration).setItems(labels,(d,which)->{
            if(which==values.length){setAdvancedOpen(true);length.requestFocus();length.post(()->{android.graphics.Rect r=new android.graphics.Rect();length.getDrawingRect(r);length.requestRectangleOnScreen(r);});}
            else if(values[which]==0){selectionTouched=true;applyRange(0,durationMs,true);}
            else setLength(values[which]);
        }).setNegativeButton(R.string.cancel,null).create();durationDialog.show();
    }
    private AlertDialog moreDialog;
    private void showHomeMore(){
        String[] options={t(R.string.library),t(R.string.history_action),t(R.string.settings_help)};
        moreDialog=new AlertDialog.Builder(this).setTitle(R.string.search_other_options).setItems(options,(dialog,i)->{
            if(i==0)openLibrary();else if(i==1){if(recentSearches.isEmpty())message(t(R.string.history_empty));else showHistory();}
            else{ returnPage=Page.HOME;showPage(Page.SETTINGS);message("");}
        }).setNegativeButton(R.string.cancel,null).create();moreDialog.setOnDismissListener(d->{moreDialog=null;ui.post(this::resumeLinkAndDrain);});moreDialog.show();
    }
    private void showRestoreMenu(){
        List<String> labels=new ArrayList<>();List<Integer> types=new ArrayList<>();
        for(int type:categories)if(ToneStore.hasPrevious(this,type)){labels.add(t(R.string.restore,soundName(type)));types.add(type);}
        if(labels.isEmpty())return;
        new AlertDialog.Builder(this).setTitle(R.string.restore_menu).setItems(labels.toArray(new String[0]),(d,i)->requestPermission(new PermissionFlow.Request(true,types.get(i),null))).setNegativeButton(R.string.cancel,null).show();
    }
    private void showSettingsMore(){
        settingsMoreDialog=new AlertDialog.Builder(this).setTitle(R.string.settings_more).setItems(new String[]{t(R.string.review_sounds),t(R.string.export_help),t(R.string.about_privacy),t(R.string.show_guide)},(d,i)->{
            if(i==0){reviewingSounds=true;showPage(Page.LIBRARY);loadLibrary();}
            else if(i==1)showYouTubeHelp();
            else if(i==2)new AlertDialog.Builder(this).setTitle(R.string.about_privacy).setMessage(t(R.string.privacy)+"\n\n"+t(R.string.limits)+"\n\n"+t(R.string.sound_settings_help)).setPositiveButton(R.string.ok,null).show();
            else new AlertDialog.Builder(this).setTitle(R.string.show_guide).setMessage(t(R.string.onboard_steps)).setPositiveButton(R.string.ok,null).show();
        }).setNegativeButton(R.string.cancel,null).create();settingsMoreDialog.show();
    }
    private static final String UX_VERSION="2.4.2";
    private boolean existingInstall(){
        try{android.content.pm.PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);return info.lastUpdateTime>info.firstInstallTime||!recentSearches.isEmpty()||source!=null;}
        catch(Exception ignored){return !recentSearches.isEmpty();}
    }
    private void refreshFreshness(){
        if(freshnessBanner==null)return;
        android.content.SharedPreferences prefs=UxFeedback.prefs(this);
        boolean onboarding=prefs.getBoolean("onboardingDone",false), updated=existingInstall();
        boolean showGuide=!onboarding&&!updated;
        boolean showNew=!showGuide&&!UX_VERSION.equals(prefs.getString("seenVersion",""))&&(updated||onboarding);
        // A fresh user who dismisses the guide has already seen the current version.
        freshnessBanner.setVisibility(!linksOpen&&(showGuide||showNew)?View.VISIBLE:View.GONE);
        tipNote.setVisibility(linksOpen?View.GONE:View.VISIBLE);
        freshnessNote.setText(showGuide?t(R.string.onboard_steps):t(isEvaluationBuild()?R.string.evaluation_update:R.string.whats_new));
        freshnessBanner.setTag(showGuide?"guide":"update");
        int[] tips={R.string.tip_preview,R.string.tip_notifications,R.string.tip_original,R.string.tip_edit};
        int index=Math.floorMod(java.time.LocalDate.now().toEpochDay(),tips.length);
        tipNote.setText(t(tips[index]));
    }
    private void dismissFreshness(){
        UxFeedback.prefs(this).edit().putBoolean("onboardingDone",true).putString("seenVersion",UX_VERSION).apply();refreshFreshness();
    }
    private void requestNotificationAccess(){
        if(TaskService.canNotify(this)){message(t(R.string.alerts_enabled));notifyReady.setVisibility(View.GONE);return;}
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!UxFeedback.prefs(this).getBoolean("notificationAsked",false)){
            UxFeedback.prefs(this).edit().putBoolean("notificationAsked",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},NOTIFY_PERMISSION);
        }else try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
        catch(RuntimeException e){message(t(R.string.alerts_settings));}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==NOTIFY_PERMISSION){notifyReady.setVisibility(View.GONE);if(!busy)message(t(TaskService.canNotify(this)?R.string.alerts_enabled:R.string.alerts_optional));}
    }
    private void supportBackground(JobControl job,int label){
        if(job==null||!foreground)return;
        backgroundJob=TaskService.begin(this,job,t(label));
        offerNotification=()->{if(active==job&&backgroundJob&&!TaskService.canNotify(this))notifyReady.setVisibility(View.VISIBLE);};
        ui.postDelayed(offerNotification,2000);
    }

    private void searchYouTube(String text){
        if(busy||pendingPermission!=null||externalRequest!=0||linkDialog!=null)return;
        String query=SearchHistory.normalize(text);
        if(query.isEmpty()){searchInput.requestFocus();searchInput.setError(t(R.string.search_empty));return;}
        searchInput.setError(null);
        waitingLink=false;stopPlayback(null);
        android.view.inputmethod.InputMethodManager keyboard=getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(searchInput.getWindowToken(),0);
        searchInput.dismissDropDown();searchInput.clearFocus();
        try{
            externalRequest=SEARCH;refreshControls();
            startActivityForResult(new Intent(this,YouTubeSearchActivity.class).putExtra(YouTubeSearchActivity.QUERY,query),SEARCH);
            recentSearches=SearchHistory.record(recentSearches,query);
            getSharedPreferences("ring-search",MODE_PRIVATE).edit().putString("recent",String.join("\n",recentSearches)).apply();
            // Return to a clean search field with recent queries immediately accessible.
            searchInput.setText("");renderSearchSuggestions();
        }catch(RuntimeException e){externalRequest=0;problem(e.getMessage(),R.string.search_start_error);failedRetry=()->searchYouTube(query);failedFileRecovery=true;refreshControls();ui.post(this::resumeLinkAndDrain);}
    }
    private void chooseFile(){
        if(busy||pendingPermission!=null||externalRequest!=0)return;
        waitingLink=false;stopPlayback(null);Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"});
        try{externalRequest=PICK;refreshControls();startActivityForResult(i,PICK);}
        catch(Exception e){externalRequest=0;problem(e.getMessage(),R.string.error_picker);failedRetry=this::chooseFile;refreshControls();ui.post(this::resumeLinkAndDrain);}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK||request==SEARCH){
            if(externalRequest==request)externalRequest=0;
            refreshControls();
            if(result==RESULT_OK&&data!=null&&data.getData()!=null){
                if(request==PICK&&MediaImport.validContentUri(data.getData()))queueShare(new Share(data.getData(),null),true);
                else if(request==SEARCH){
                    String selected=YouTubeLink.canonical(data.getData().toString());
                    if(selected!=null){waitingLink=false;queueShare(new Share(null,selected),true);}
                    else message(t(R.string.shared_invalid));
                }else message(t(R.string.shared_invalid));
            }
            ui.post(this::resumeLinkAndDrain);
        }
        if(request==WRITE_SETTINGS&&pendingPermission!=null){permissionReturned=true;maybeResumePermission();}
    }
    private String extractLink(String value){return LinkText.extract(value);}
    private void consumeIntent(Intent i){
        if(i==null||!Intent.ACTION_SEND.equals(i.getAction()))return;
        try{
            Uri uri;if(android.os.Build.VERSION.SDK_INT>=33)uri=i.getParcelableExtra(Intent.EXTRA_STREAM,Uri.class);
            else {android.os.Parcelable p=i.getParcelableExtra(Intent.EXTRA_STREAM);uri=p instanceof Uri?(Uri)p:null;}
            if(uri!=null){if(!MediaImport.validContentUri(uri))message(t(R.string.shared_invalid));else queueShare(new Share(uri,null));}
            else {CharSequence shared=i.getCharSequenceExtra(Intent.EXTRA_TEXT);String value=shared==null?"":extractLink(shared.toString());if(!value.isEmpty())queueShare(new Share(null,value));else message(t(R.string.shared_invalid));}
        }catch(RuntimeException e){problem(e.getMessage(),R.string.shared_invalid);}finally{i.setAction(Intent.ACTION_MAIN);}
    }
    private void queueShare(Share share){queueShare(share,false);}
    private void queueShare(Share share,boolean priority){
        if(!priority&&shares.size()>=4){Toast.makeText(this,t(R.string.shared_full),Toast.LENGTH_LONG).show();return;}
        if(priority)shares.addFirst(share);else shares.addLast(share);
        if(busy||waitingLink||linkDialog!=null||externalRequest!=0||pendingPermission!=null)
            Toast.makeText(this,t(R.string.shared_queue),Toast.LENGTH_SHORT).show();
        else resumeLinkAndDrain();
    }
    private void resumeLinkAndDrain(){
        if(busy||destroyed||!foreground||externalRequest!=0||pendingPermission!=null||linkDialog!=null||historyDialog!=null||moreDialog!=null&&moreDialog.isShowing())return;
        if(restoredLinkConfirmation!=null){
            String restored=restoredLinkConfirmation;restoredLinkConfirmation=null;
            showPage(Page.HOME);setLinksOpen(true);link.setText(restored);useLink();return;
        }
        if(waitingLink&&YouTubeLink.canonical(link.getText().toString())!=null){useLink();return;}
        drainShares();
    }
    private void drainShares(){
        if(busy||destroyed||!foreground||waitingLink||externalRequest!=0||linkDialog!=null||pendingPermission!=null||shares.isEmpty())return;
        Share s=shares.removeFirst();if(s.uri()!=null)importUri(s.uri());
        else{
            waitingLink=true;showPage(Page.HOME);setLinksOpen(true);link.setText(s.link());message(t(R.string.shared_link));
            if(YouTubeLink.canonical(s.link())!=null)ui.post(()->{
                if(!destroyed&&foreground&&!busy&&waitingLink&&s.link().equals(link.getText().toString()))useLink();
            });
        }
    }
    private void rejectLink(int text){waitingLink=false;message(t(text));ui.post(this::resumeLinkAndDrain);}
    private boolean isEvaluationBuild(){return "company.sala.ring.evaluation".equals(getPackageName());}
    private String youtubeConfirmationText(String canonical){
        String body=t(R.string.youtube_confirm_body);
        if(!isEvaluationBuild())return body;
        // Optional build-time class; local parsing only. A failure doesn't relax
        // Ring's validation or trigger any secondary download attempt.
        boolean recognized=false;
        try{
            Class<?> checker=Class.forName("company.sala.ring.NewPipeLinkCheck");
            recognized=Boolean.TRUE.equals(checker.getMethod("matches",String.class).invoke(null,canonical));
        }catch(ReflectiveOperationException|LinkageError ignored){}
        return body+"\n\n"+t(recognized?R.string.newpipe_link_verified:R.string.newpipe_link_unverified);
    }
    private void useLink(){
        if(busy||destroyed||externalRequest!=0||pendingPermission!=null||linkDialog!=null)return;
        String value=extractLink(link.getText().toString().trim());
        if(value.isEmpty()){rejectLink(R.string.valid_link);return;}
        AlertDialog confirm;
        if(MediaImport.isYouTube(value)){
            String canonical=YouTubeLink.canonical(value);
            if(canonical==null){rejectLink(R.string.youtube_single);return;}
            confirm=new AlertDialog.Builder(this).setTitle(R.string.youtube_confirm_title).setMessage(youtubeConfirmationText(canonical))
                    .setPositiveButton(R.string.youtube_confirm,(d,w)->importMedia((f,j)->YouTubeImport.fromConfirmedLink(getApplicationContext(),canonical,f,j,(stage,pc)->reportProgress(j,stage==1?R.string.processing_audio:R.string.downloading_audio,pc)),R.string.youtube_error,R.string.youtube_importing,()->retryLink(canonical)))
                    .setNeutralButton(R.string.choose_saved,(d,w)->chooseFile()).setNegativeButton(R.string.cancel,null).create();
        }else{
            if(!value.toLowerCase(Locale.ROOT).startsWith("https://")){rejectLink(R.string.valid_link);return;}
            confirm=new AlertDialog.Builder(this).setTitle(R.string.direct_title).setMessage(R.string.direct_body)
                    .setPositiveButton(R.string.import_action,(d,w)->importMedia((f,j)->{MediaImport.fromDirectUrl(value,f,j,pc->reportProgress(j,R.string.downloading_audio,pc));return t(R.string.unknown_title);},R.string.error_link,R.string.importing,()->retryLink(value)))
                    .setNegativeButton(R.string.cancel,null).create();
        }
        waitingLink=true;confirmLink=value;linkDialog=confirm;
        confirm.setOnDismissListener(d->{
            if(linkDialog!=confirm)return;
            linkDialog=null;confirmLink=null;waitingLink=false;if(!destroyed)ui.post(this::resumeLinkAndDrain);
        });
        confirm.show();
    }
    private void retryLink(String value){showPage(Page.HOME);setLinksOpen(true);link.setText(value);useLink();}
    private void showYouTubeHelp(){
        new AlertDialog.Builder(this).setTitle(R.string.youtube_title).setMessage(t(R.string.youtube_body)+"\n\n"+t(R.string.youtube_steps))
                .setPositiveButton(R.string.choose_saved,(d,w)->chooseFile()).setNeutralButton(R.string.official_help,(d,w)->{
                    try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://support.google.com/youtube/answer/56100?co=GENIE.Platform%3DAndroid")));}
                    catch(Exception e){message(t(R.string.youtube_steps));}
                }).setNegativeButton(R.string.cancel,(d,w)->drainShares()).show();
    }
    private void importUri(Uri uri){importMedia((f,j)->{String n=MediaImport.displayName(getContentResolver(),uri,j);MediaImport.fromUri(getContentResolver(),uri,f,j,pc->reportProgress(j,R.string.copying_audio,pc));return n;},R.string.error_format,R.string.importing,()->importUri(uri));}
    private void importMedia(ImportJob task,int failure,int label,Runnable retry){
        stopPlayback(null);JobControl job=begin(label);if(job==null)return;supportBackground(job,label);activeRetry=retry;activeFileRecovery=true;
        WORKER.execute(()->{
            File temp=null;
            try{
                temp=sessions.create();String title=task.run(temp,job);reportProgress(job,R.string.inspecting_audio,-1);List<AudioEngine.Track> info=AudioEngine.inspect(temp,job);job.check();
                Imported result=new Imported(temp,title,info);temp=null;
                runOnUiThread(()->{
                    if(destroyed||active!=job){result.file().delete();return;}
                    try{job.check();adopt(result,null);showPage(Page.EDITOR);finish(job,t(R.string.ready_clip));startAnalysis();}
                    catch(Exception e){if(!result.file().equals(source))result.file().delete();fail(job,e,failure);}
                });
            }catch(Exception e){fail(job,e,failure);}catch(LinkageError e){fail(job,new IOException("Embedded media engine is unavailable on this device.",e),failure);}finally{if(temp!=null)temp.delete();}
        });
    }

    private PermissionFlow.Selection currentSelection(){
        AudioEngine.Track selected=selectedTrack();if(source==null||selected==null)return null;
        return new PermissionFlow.Selection(source.getName(),selected.index(),clipStart(),clipStart()+clipLength(),selectedType(),name.getText().toString().trim(),compact.isChecked(),balance.isChecked(),fade.isChecked(),gain.getProgress()-12);
    }
    private void requestPermission(PermissionFlow.Request request){
        if(busy||pendingPermission!=null||destroyed)return;
        if(Settings.System.canWrite(this)){completeRequest(request);return;}
        LinearLayout guide=column();guide.setPadding(dp(22),dp(10),dp(22),dp(8));
        add(guide,text(t(R.string.permission_body),16,TEXT,false),0);
        LinearLayout example=group(guide);add(example,text(t(R.string.permission_example),14,MUTED,true),0);
        TextView exampleToggle=text(t(R.string.permission_switch),18,PURPLE,true);exampleToggle.setBackground(rounded(BG,10));exampleToggle.setPadding(dp(12),dp(12),dp(12),dp(12));add(example,exampleToggle,7);
        ScrollView permissionScroll=new ScrollView(this);permissionScroll.addView(guide);
        new AlertDialog.Builder(this).setTitle(R.string.permission_title).setView(permissionScroll)
                .setPositiveButton(R.string.open_settings,(d,w)->{
                    if(busy||destroyed||pendingPermission!=null)return;stopPlayback(null);
                    if(request.selection()!=null&&!request.selection().equals(currentSelection())){message(t(R.string.permission_changed));return;}
                    try{sessions.save(currentState(),true);}catch(IOException e){problem(e.getMessage(),R.string.error_storage);return;}
                    pendingPermission=request;permissionReturned=false;permissionPaused=false;refreshControls();message(t(R.string.permission_wait));
                    try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+getPackageName())),WRITE_SETTINGS);}
                    catch(Exception e){pendingPermission=null;refreshControls();message(t(R.string.permission_fallback));}
                }).setNegativeButton(R.string.not_now,(d,w)->message(t(R.string.permission_denied))).show();
    }
    private void maybeResumePermission(){
        if(destroyed)return;PermissionFlow.Decision decision=PermissionFlow.decide(pendingPermission,permissionReturned,foreground,busy,Settings.System.canWrite(this),currentSelection());
        if(decision==PermissionFlow.Decision.WAIT)return;
        PermissionFlow.Request request=pendingPermission;pendingPermission=null;permissionReturned=false;permissionPaused=false;refreshControls();
        if(decision==PermissionFlow.Decision.DENIED){message(t(R.string.permission_denied));drainShares();}
        else if(decision==PermissionFlow.Decision.CHANGED){message(t(R.string.permission_changed));drainShares();}
        else completeRequest(request);
    }
    private void completeRequest(PermissionFlow.Request request){
        if(request.restore())performRestore(request.type());else if(request.toneKey()!=null)reuseTone(request.toneKey(),request.type());else makeClip(true);
    }
    private void installTone(){selectionTouched=true;PermissionFlow.Selection s=currentSelection();if(s!=null)requestPermission(new PermissionFlow.Request(false,s.type(),s));}
    private void previewClip(){
        selectionTouched=true;if(playback==Playback.CLIP){stopPlayback(t(R.string.preview_stopped));return;}makeClip(false);
    }
    private void makeClip(boolean assign){
        PermissionFlow.Selection s=currentSelection();if(busy||source==null||s==null)return;
        stopPlayback(null);saveSession(false);
        File input=source;File reuse=s.equals(cachedSelection)&&cachedClip!=null&&cachedClip.isFile()?cachedClip:null;
        JobControl job=begin(assign?R.string.creating_sound:R.string.preparing_preview);if(job==null)return;if(assign)supportBackground(job,R.string.creating_sound);activeRetry=assign?this::installTone:this::previewClip;activeFileRecovery=true;
        WORKER.execute(()->{
            File temp=null;
            try{
                File rendered=reuse;
                if(rendered==null){temp=File.createTempFile("clip-",".wav",getCacheDir());rendered=temp;AudioEngine.convert(input,rendered,s.track(),s.startMs(),s.endMs(),s.compact(),job);
                    reportProgress(job,R.string.processing_audio,-1);WavEffects.apply(rendered,new WavEffects.Settings(s.balance(),s.fade(),s.gainDb()),job);}
                job.check();
                if(assign){
                    reportProgress(job,R.string.saving_sound,-1);Uri uri=ToneStore.install(getApplicationContext(),rendered,s.title(),s.type(),job);String savedTitle=ToneStore.title(getApplicationContext(),uri);
                    runOnUiThread(()->{if(destroyed||active!=job)return;successFromEditor=true;showSuccess(uri,s.type(),savedTitle);finish(job,"");});
                }else{
                    File f=rendered;temp=null;runOnUiThread(()->{
                        if(destroyed||active!=job){if(!f.equals(reuse))f.delete();return;}
                        try{
                            job.check();if(!foreground){if(!f.equals(reuse))f.delete();finish(job,t(R.string.preview_background));return;}
                            if(!f.equals(reuse)){invalidateCache();cachedClip=f;cachedSelection=s;}
                            finish(job,t(R.string.prepare_playback));startPlayback(Playback.CLIP,f,null,null,s.type());
                        }catch(Exception e){if(!f.equals(reuse))f.delete();fail(job,e,R.string.error_play);}
                    });
                }
            }catch(Exception e){fail(job,e,assign?R.string.error_general:R.string.error_play);}
            finally{if(temp!=null)temp.delete();}
        });
    }
    private void showSuccess(Uri uri,int type,String title){
        if(foreground)UxFeedback.confirmed(getWindow().getDecorView());successUri=uri;successType=type;successTitle=title;successBody.setText(t(R.string.success_body,title,soundName(type)));showPage(Page.SUCCESS);
    }
    private void performRestore(int selected){
        stopPlayback(null);JobControl job=begin(R.string.undoing);if(job==null)return;
        WORKER.execute(()->{try{
            ToneStore.restore(getApplicationContext(),selected,job);runOnUiThread(()->{if(destroyed||active!=job)return;if(foreground)UxFeedback.confirmed(getWindow().getDecorView());if(page==Page.SUCCESS)showPage(Page.HOME);finish(job,t(R.string.undo_done));});
        }catch(Exception e){fail(job,e,R.string.error_restore);}});
    }

    private void toggleOriginal(){
        selectionTouched=true;if(playback==Playback.ORIGINAL){stopPlayback(t(R.string.preview_stopped));return;}
        if(source!=null)startPlayback(Playback.ORIGINAL,source,null,null,selectedType());
    }
    private void usePlaybackPosition(){
        if(playback!=Playback.ORIGINAL||!prepared||player==null)return;
        try{int pos=player.getCurrentPosition();selectionTouched=true;applyRange(pos,clipLength(),true);stopPlayback(t(R.string.quick_ready));}catch(RuntimeException e){problem(e.getMessage(),R.string.error_play);}
    }
    private void toggleTest(){
        if(playback==Playback.TEST){stopPlayback(t(R.string.preview_stopped));return;}
        if(successUri==null)return;
        // Test the confirmed installed sound through its actual audio category, without changing volume.
        Uri actual=RingtoneManager.getActualDefaultRingtoneUri(this,successType);
        if(!ToneStore.same(this,actual,successUri)){message(t(R.string.error_restore));return;}
        startPlayback(Playback.TEST,null,successUri,null,successType);
    }
    private void startPlayback(Playback mode,File file,Uri uri,String key,int category){
        stopPlayback(null);playback=mode;playingKey=key;prepared=false;
        try{
            MediaPlayer p=new MediaPlayer();player=p;
            int usage=mode!=Playback.TEST?AudioAttributes.USAGE_MEDIA:category==RingtoneManager.TYPE_NOTIFICATION?AudioAttributes.USAGE_NOTIFICATION:category==RingtoneManager.TYPE_ALARM?AudioAttributes.USAGE_ALARM:AudioAttributes.USAGE_NOTIFICATION_RINGTONE;
            AudioAttributes attrs=new AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            p.setAudioAttributes(attrs);if(file!=null)p.setDataSource(file.getAbsolutePath());else p.setDataSource(this,uri);
            if(mode==Playback.CLIP)preview.setText(R.string.cancel_preview);
            p.setOnPreparedListener(ready->{
                if(player!=ready||!foreground){if(player==ready)stopPlayback(t(R.string.preview_background));return;}
                try{
                    focus=new AudioFocusRequest.Builder(mode==Playback.TEST?AudioManager.AUDIOFOCUS_GAIN_TRANSIENT:AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attrs)
                            .setOnAudioFocusChangeListener(change->{if(change<0)ui.post(()->{if(player==ready)stopPlayback(t(R.string.preview_stopped));});}).build();
                    if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){stopPlayback(t(R.string.error_audio_focus));return;}
                    if(mode==Playback.ORIGINAL){
                        int wanted=track.getSelectedItemPosition(),seen=0;MediaPlayer.TrackInfo[] info=ready.getTrackInfo();
                        for(int i=0;i<info.length;i++)if(info[i].getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO){if(seen++==wanted){ready.selectTrack(i);break;}}
                        ready.seekTo((int)Math.min(clipStart(),ready.getDuration()));
                    }
                    prepared=true;ready.start();
                    if(mode==Playback.CLIP)preview.setText(R.string.stop_preview);
                    message(t(mode==Playback.ORIGINAL?R.string.playing_original:mode==Playback.TEST?R.string.test_playing:R.string.playing));refreshControls();
                    if(mode==Playback.ORIGINAL||mode==Playback.CLIP)tickPlayback(ready,mode);
                    if(mode==Playback.TEST){testTimeout=()->{if(player==ready)stopPlayback(t(R.string.preview_finished));};ui.postDelayed(testTimeout,10_000);}
                }catch(RuntimeException e){stopPlayback(null);problem(e.getMessage(),R.string.error_play);}
            });
            p.setOnCompletionListener(ready->{if(player==ready)stopPlayback(t(R.string.preview_finished));});
            p.setOnErrorListener((ready,w,x)->{if(player==ready){stopPlayback(null);problem(t(R.string.playback_error_details),R.string.error_play);}return true;});
            progress.setIndeterminate(true);p.prepareAsync();message(t(R.string.prepare_playback));refreshControls();
        }catch(Exception e){stopPlayback(null);problem(e.getMessage(),R.string.error_play);}
    }
    private void tickPlayback(MediaPlayer p,Playback mode){
        playTick=()->{
            if(player!=p||destroyed||!prepared)return;
            try{long pos=p.getCurrentPosition();long absolute=mode==Playback.CLIP?clipStart()+pos:pos;waveform.setPlayhead(absolute);sourceTime.setText(t(R.string.source_time,clock(absolute),clock(durationMs)));ui.postDelayed(playTick,250);}
            catch(RuntimeException ignored){}
        };ui.post(playTick);
    }
    private void stopPlayback(String info){
        boolean was=player!=null;MediaPlayer p=player;player=null;prepared=false;playback=Playback.NONE;playingKey=null;
        if(playTick!=null)ui.removeCallbacks(playTick);playTick=null;if(testTimeout!=null)ui.removeCallbacks(testTimeout);testTimeout=null;
        if(p!=null)try{p.release();}catch(RuntimeException ignored){}
        if(focus!=null){try{audio.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}focus=null;}
        if(preview!=null)preview.setText(R.string.preview);if(waveform!=null)waveform.setPlayhead(-1);if(sourceTime!=null&&durationMs>0)sourceTime.setText(t(R.string.source_time,clock(clipStart()),clock(durationMs)));
        if(was&&info!=null)message(info);if(!destroyed)refreshControls();
    }

    private record LibraryRow(Button play,String key){}
    private final ArrayList<LibraryRow> libraryRows=new ArrayList<>();
    private void openLibrary(){if(page!=Page.LIBRARY)libraryReturn=page;reviewingSounds=false;showPage(Page.LIBRARY);loadLibrary();}
    private void loadLibrary(){
        stopPlayback(null);JobControl job=begin(R.string.library_loading);if(job==null)return;activeRetry=this::loadLibrary;libraryHeading.setText(R.string.library_loading);libraryItems.setVisibility(View.GONE);librarySkeleton.setVisibility(View.VISIBLE);
        WORKER.execute(()->{try{
            List<ToneStore.SavedTone> tones=ToneStore.list(getApplicationContext(),job);job.check();
            runOnUiThread(()->{if(destroyed||active!=job)return;renderLibrary(tones);finish(job,"");});
        }catch(Exception e){fail(job,e,R.string.error_general);}});
    }
    private Button libraryButton(int label,Runnable action){Button b=button(label,false,action);libraryControls.add(b);return b;}
    private void renderLibrary(List<ToneStore.SavedTone> tones){
        controls.removeAll(libraryControls);libraryControls.clear();libraryRows.clear();libraryItems.removeAllViews();
        String heading=tones.isEmpty()?t(R.string.library_empty):t(R.string.library_count,tones.size());
        libraryHeading.setText(reviewingSounds?t(R.string.review_summary,heading,t(R.string.review_warning)):heading);
        for(ToneStore.SavedTone tone:tones){
            LinearLayout row=group(libraryItems);add(row,text(tone.title(),19,TEXT,true),0);add(row,text(soundName(tone.type())+(tone.current()?" · "+t(R.string.current_default):""),14,MUTED,false),3);
            Button play=libraryButton(R.string.preview,()->{
                if(playback==Playback.LIBRARY&&tone.key().equals(playingKey))stopPlayback(t(R.string.preview_stopped));
                else startPlayback(Playback.LIBRARY,null,tone.uri(),tone.key(),tone.type());
            });
            Button use=libraryButton(R.string.reuse,()->chooseReuse(tone));rowButtons(row,play,use);
            Button more=libraryButton(R.string.search_other_options,()->showToneMore(tone));add(row,more,4);
            if(tone.protectedSound())help(row,R.string.protected_sound);libraryRows.add(new LibraryRow(play,tone.key()));
        }
        refreshControls();
    }
    private void updateLibraryPlayback(){
        for(LibraryRow row:libraryRows){row.play.setText(playback==Playback.LIBRARY&&row.key.equals(playingKey)?R.string.stop_preview:R.string.preview);}
    }
    private void showToneMore(ToneStore.SavedTone tone){
        String[] options=tone.protectedSound()?new String[]{t(R.string.rename)}:new String[]{t(R.string.rename),t(R.string.delete)};
        toneMoreDialog=new AlertDialog.Builder(this).setTitle(tone.title()).setItems(options,(d,i)->{if(i==0)renameTone(tone);else deleteTone(tone);}).setNegativeButton(R.string.cancel,null).create();toneMoreDialog.show();
    }
    private void chooseReuse(ToneStore.SavedTone tone){
        String[] options={t(R.string.calls),t(R.string.notifications),t(R.string.alarms)};
        new AlertDialog.Builder(this).setTitle(R.string.reuse_title).setItems(options,(d,which)->requestPermission(new PermissionFlow.Request(false,categories[which],null,tone.key()))).setNegativeButton(R.string.cancel,null).show();
    }
    private void reuseTone(String key,int category){
        stopPlayback(null);JobControl job=begin(R.string.reuse_loading);if(job==null)return;supportBackground(job,R.string.reuse_loading);
        WORKER.execute(()->{try{Uri uri=ToneStore.reuse(getApplicationContext(),key,category,job);String title=ToneStore.title(getApplicationContext(),uri);
            runOnUiThread(()->{if(destroyed||active!=job)return;successFromEditor=false;showSuccess(uri,category,title);finish(job,"");});
        }catch(Exception e){fail(job,e,R.string.error_saved);}});
    }
    private void renameTone(ToneStore.SavedTone tone){
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(tone.title());input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60)});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.rename_title).setMessage(R.string.rename_help).setView(input).setPositiveButton(R.string.rename,null).setNegativeButton(R.string.cancel,null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String name=input.getText().toString().trim();if(name.isEmpty()){input.setError(t(R.string.rename_empty));return;}dialog.dismiss();stopPlayback(null);
            JobControl job=begin(R.string.working);if(job==null)return;
            WORKER.execute(()->{try{ToneStore.rename(getApplicationContext(),tone.key(),name,job);List<ToneStore.SavedTone> tones=ToneStore.list(getApplicationContext(),job);
                runOnUiThread(()->{if(destroyed||active!=job)return;renderLibrary(tones);finish(job,t(R.string.rename_done));});
            }catch(Exception e){fail(job,e,R.string.error_general);}});
        }));dialog.show();
    }
    private void deleteTone(ToneStore.SavedTone tone){
        new AlertDialog.Builder(this).setTitle(R.string.delete_title).setMessage(tone.title()+"\n\n"+t(R.string.delete_body)).setNegativeButton(R.string.cancel,null)
                .setPositiveButton(R.string.delete,(d,w)->{
                    stopPlayback(null);JobControl job=begin(R.string.working);if(job==null)return;
                    WORKER.execute(()->{try{ToneStore.delete(getApplicationContext(),tone.key(),job);List<ToneStore.SavedTone> tones=ToneStore.list(getApplicationContext(),job);
                        runOnUiThread(()->{if(destroyed||active!=job)return;renderLibrary(tones);finish(job,t(R.string.delete_done));});
                    }catch(Exception e){fail(job,e,R.string.error_delete);}});
                }).show();
    }
    private void openSoundSettings(){try{startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS));}catch(Exception e){problem(e.getMessage(),R.string.error_permission);}}
    @Override protected void onResume(){
        super.onResume();foreground=true;refreshFreshness();if(TaskService.canNotify(this)&&notifyReady!=null)notifyReady.setVisibility(View.GONE);if(pendingPermission!=null&&permissionPaused)permissionReturned=true;
        ui.post(()->{maybeResumePermission();resumeLinkAndDrain();});
    }
    @Override protected void onPause(){foreground=false;if(pendingPermission!=null)permissionPaused=true;super.onPause();}
    @Override protected void onStop(){stopPlayback(null);saveSession(false);super.onStop();}
    @Override protected void onDestroy(){
        destroyed=true;if(offerNotification!=null)ui.removeCallbacks(offerNotification);if(backgroundJob&&active!=null)TaskService.finish(this,active,"",false);if(workingBackDialog!=null)workingBackDialog.dismiss();if(moreDialog!=null)moreDialog.dismiss();if(historyDialog!=null)historyDialog.dismiss();if(durationDialog!=null)durationDialog.dismiss();if(settingsMoreDialog!=null)settingsMoreDialog.dismiss();if(toneMoreDialog!=null)toneMoreDialog.dismiss();if(linkDialog!=null)linkDialog.dismiss();cancelAnalysis();stopPlayback(null);if(active!=null)active.cancel("Activity closed.");
        if(!busy)invalidateCache();if(timeout!=null)ui.removeCallbacks(timeout);shares.clear();super.onDestroy();
    }
}
