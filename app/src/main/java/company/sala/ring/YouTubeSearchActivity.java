package company.sala.ring;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SafeBrowsingResponse;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** User-operated official YouTube web search. No scraping, hidden endpoints or native JS bridge. */
public final class YouTubeSearchActivity extends Activity {
    static final String QUERY="ring_search_query";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private static final long LOAD_TIMEOUT=30_000;
    private LinearLayout shell;
    private WebView web;
    private Button select,retry,fallback;
    private TextView guidance;
    private ProgressBar loading;
    private SkeletonView skeleton;
    private android.widget.FrameLayout resultsFrame;
    private Runnable loadingDescription;
    private Uri searchUri;
    private String selected;
    private boolean closing,error;
    private Runnable loadTimeout;

    static Uri searchUri(String text){
        return Uri.parse("https://m.youtube.com/results").buildUpon()
                .appendQueryParameter("search_query",SearchHistory.normalize(text)).build();
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        String query=SearchHistory.normalize(getIntent().getStringExtra(QUERY));
        if(query.isEmpty()){finish();return;}
        searchUri=searchUri(query);
        shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(Color.rgb(16,16,27));
        shell.setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets b=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());
                v.setPadding(b.left,b.top,b.right,b.bottom);
            }else v.setPadding(insets.getStableInsetLeft(),insets.getStableInsetTop(),insets.getStableInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        int pad=Math.round(8*getResources().getDisplayMetrics().density);bar.setPadding(pad,pad,pad,pad);
        if(getResources().getConfiguration().fontScale>1.3f)bar.setOrientation(LinearLayout.VERTICAL);
        Button back=button(R.string.search_back,this::back);bar.addView(back,new LinearLayout.LayoutParams(-2,-2));
        TextView title=new TextView(this);title.setText(R.string.search_results);title.setTextSize(18);title.setTextColor(Color.WHITE);
        bar.addView(title,bar.getOrientation()==LinearLayout.VERTICAL?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
        Button browser=button(R.string.search_browser,this::openBrowser);
        bar.addView(button(R.string.search_other_options,()->new android.app.AlertDialog.Builder(this).setTitle(R.string.search_other_options).setItems(new String[]{getString(R.string.search_browser),getString(R.string.search_back_to_ring)},(dialog,i)->{if(i==0)openBrowser();else finish();}).setNegativeButton(R.string.cancel,null).show()),new LinearLayout.LayoutParams(-2,-2));shell.addView(bar);
        // Keep Ring navigation distinct from the embedded site's own controls. Browser is a fallback, not the primary flow.
        fallback=browser;fallback.setVisibility(View.GONE);
        guidance=new TextView(this);guidance.setTextColor(Color.WHITE);guidance.setTextSize(14);guidance.setPadding(pad,0,pad,pad);
        guidance.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);guidance.setText(R.string.search_pick_hint);shell.addView(guidance);
        select=button(R.string.search_use_video,()->selectVideo(selected));select.setVisibility(View.GONE);shell.addView(select,new LinearLayout.LayoutParams(-1,-2));
        retry=button(R.string.search_retry,()->loadSearch(null));retry.setVisibility(View.GONE);shell.addView(retry,new LinearLayout.LayoutParams(-1,-2));
        shell.addView(fallback,new LinearLayout.LayoutParams(-1,-2));
        loading=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);loading.setMax(100);shell.addView(loading,new LinearLayout.LayoutParams(-1,Math.max(2,pad/2)));
        resultsFrame=new android.widget.FrameLayout(this);shell.addView(resultsFrame,new LinearLayout.LayoutParams(-1,0,1));
        skeleton=new SkeletonView(this,true);resultsFrame.addView(skeleton,new android.widget.FrameLayout.LayoutParams(-1,-1));
        setContentView(shell);loadSearch(state==null?null:state.getBundle("ring-web-state"));
    }
    private Button button(int label,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setMinHeight(Math.round(48*getResources().getDisplayMetrics().density));b.setText(label);UxFeedback.configure(b);b.setOnClickListener(v->{UxFeedback.tap(v);action.run();});return b;
    }
    private boolean current(WebView view){return !closing&&web==view;}
    private void stopTimeout(){if(loadTimeout!=null)ui.removeCallbacks(loadTimeout);loadTimeout=null;if(loadingDescription!=null)ui.removeCallbacks(loadingDescription);loadingDescription=null;}
    private void beginLoad(){
        stopTimeout();error=false;selected=null;select.setVisibility(View.GONE);retry.setVisibility(View.GONE);fallback.setVisibility(View.GONE);
        guidance.setText(R.string.search_loading);loading.setProgress(0);loading.setVisibility(View.VISIBLE);skeleton.setVisibility(View.VISIBLE);skeleton.bringToFront();
        if(web!=null)web.setVisibility(View.INVISIBLE);
        loadingDescription=()->{if(!closing&&!error&&skeleton.isShown())guidance.setText(R.string.search_loading_long);};ui.postDelayed(loadingDescription,2000);
        loadTimeout=()->{if(!closing&&web!=null&&!error){web.stopLoading();showError(R.string.search_web_timeout);}};
        ui.postDelayed(loadTimeout,LOAD_TIMEOUT);
    }
    private void loadSearch(Bundle state){
        if(closing)return;
        disposeWeb();beginLoad();
        try{
            web=new WebView(this);resultsFrame.addView(web,0,new android.widget.FrameLayout.LayoutParams(-1,-1));web.setVisibility(View.INVISIBLE);skeleton.bringToFront();
            WebSettings settings=web.getSettings();
            settings.setJavaScriptEnabled(true); // official website requires JS, without any native bridge
            settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setSafeBrowsingEnabled(true);
            settings.setMediaPlaybackRequiresUserGesture(true);settings.setSupportMultipleWindows(false);settings.setJavaScriptCanOpenWindowsAutomatically(false);
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
            web.setWebChromeClient(new WebChromeClient(){
                @Override public void onProgressChanged(WebView view,int value){
                    if(!current(view)||error)return;
                    loading.setProgress(value);
                }
                @Override public void onPermissionRequest(PermissionRequest request){request.deny();}
                @Override public void onGeolocationPermissionsShowPrompt(String origin,android.webkit.GeolocationPermissions.Callback callback){callback.invoke(origin,false,false);}
            });
            web.setDownloadListener((url,agent,disposition,mime,length)->{if(!closing&&!error)guidance.setText(R.string.search_pick_hint);});
            web.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                    if(!current(view))return true;
                    if(!request.isForMainFrame())return false;
                    String url=request.getUrl().toString();
                    switch(SearchNavigation.decide(url,request.hasGesture())){
                        case BLOCK -> {guidance.setText(R.string.search_external_hint);fallback.setVisibility(View.VISIBLE);return true;}
                        case SELECT -> {selectVideo(SearchNavigation.selected(url));return true;}
                        default -> {return false;}
                    }
                }
                @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap favicon){
                    if(!current(view)||error)return;
                    if(!SearchNavigation.allowed(url)){view.stopLoading();showError(R.string.search_web_error);return;}
                    beginLoad();
                }
                @Override public void doUpdateVisitedHistory(WebView view,String url,boolean reload){
                    if(current(view)&&!error&&java.util.Objects.equals(url,view.getUrl()))updateSelected(url);
                }
                @Override public void onPageCommitVisible(WebView view,String url){
                    if(current(view)&&!error&&java.util.Objects.equals(url,view.getUrl())){
                        revealResults();updateSelected(url);
                    }
                }
                @Override public void onPageFinished(WebView view,String url){
                    if(current(view)&&!error&&java.util.Objects.equals(url,view.getUrl())){
                        revealResults();updateSelected(url);
                    }
                }
                @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError why){
                    if(current(view)&&request.isForMainFrame())showError(R.string.search_web_error);
                }
                @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,android.webkit.WebResourceResponse response){
                    if(current(view)&&request.isForMainFrame()&&response.getStatusCode()>=400)showError(R.string.search_web_error);
                }
                @Override public void onReceivedSslError(WebView view,SslErrorHandler handler,SslError why){
                    handler.cancel();if(current(view))showError(R.string.search_web_error);
                }
                @Override public void onSafeBrowsingHit(WebView view,WebResourceRequest request,int threatType,SafeBrowsingResponse callback){
                    callback.backToSafety(false);if(current(view)&&request.isForMainFrame())showError(R.string.search_web_error);
                }
                @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail){
                    if(web==view){disposeWeb();showError(R.string.search_web_error);}return true;
                }
            });
            if(state==null||web.restoreState(state)==null||!SearchNavigation.allowed(web.getUrl()))web.loadUrl(searchUri.toString());
            else{revealResults();updateSelected(web.getUrl());}
        }catch(RuntimeException e){disposeWeb();showError(R.string.search_web_error);}
    }
    private void revealResults(){stopTimeout();loading.setVisibility(View.GONE);skeleton.setVisibility(View.GONE);if(web!=null)web.setVisibility(View.VISIBLE);}
    private void updateSelected(String url){
        selected=SearchNavigation.selected(url);
        select.setVisibility(selected==null||skeleton.isShown()?View.GONE:View.VISIBLE);
        if(!skeleton.isShown())guidance.setText(selected==null?R.string.search_pick_hint:R.string.search_selected_hint);
    }
    private void showError(int message){
        if(closing)return;error=true;stopTimeout();selected=null;
        if(web!=null){web.stopLoading();web.setVisibility(View.GONE);}
        select.setVisibility(View.GONE);retry.setVisibility(View.VISIBLE);fallback.setVisibility(View.VISIBLE);loading.setVisibility(View.GONE);skeleton.setVisibility(View.GONE);guidance.setText(message);
    }
    private void selectVideo(String url){
        String canonical=SearchNavigation.selected(url);
        if(canonical==null||closing||error)return;
        closing=true;stopTimeout();setResult(RESULT_OK,new Intent().setData(Uri.parse(canonical)));finish();
    }
    private void openBrowser(){
        Uri uri=selected==null?searchUri:Uri.parse(selected);
        try{startActivity(new Intent(Intent.ACTION_VIEW,uri));guidance.setText(R.string.search_browser_help);}
        catch(RuntimeException e){guidance.setText(R.string.search_browser_error);}
    }
    private void back(){if(!error&&web!=null&&web.canGoBack())web.goBack();else finish();}
    @Override public void onBackPressed(){back();}
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(web!=null&&!error){Bundle saved=new Bundle();web.saveState(saved);state.putBundle("ring-web-state",saved);}
    }
    @Override protected void onPause(){super.onPause();if(web!=null)web.onPause();}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    private void disposeWeb(){
        WebView old=web;web=null;stopTimeout();
        if(old!=null){try{old.stopLoading();}catch(RuntimeException ignored){}
            if(old.getParent() instanceof android.view.ViewGroup g)g.removeView(old);old.destroy();}
    }
    @Override protected void onDestroy(){closing=true;disposeWeb();super.onDestroy();}
}
