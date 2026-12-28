package company.sala.ring;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.PermissionRequest;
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

/** User-operated official YouTube web search, within a dedicated Ring screen.
 * No page scraping, JavaScript bridge, account credentials or hidden endpoints. */
public final class YouTubeSearchActivity extends Activity {
    static final String QUERY = "ring_search_query";
    private WebView web;
    private Button select, goBack;
    private TextView guidance;
    private ProgressBar loading;
    private Uri searchUri;
    private String selected;
    private boolean closing, error;

    static Uri searchUri(String text) {
        return Uri.parse("https://m.youtube.com/results").buildUpon()
                .appendQueryParameter("search_query", SearchHistory.normalize(text)).build();
    }

    private boolean permittedTopLevel(Uri uri) {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null ||
                (uri.getPort() != -1 && uri.getPort() != 443)) return false;
        String host = uri.getHost();
        return "m.youtube.com".equalsIgnoreCase(host) || "www.youtube.com".equalsIgnoreCase(host) ||
                "youtube.com".equalsIgnoreCase(host) || "youtu.be".equalsIgnoreCase(host) ||
                "consent.youtube.com".equalsIgnoreCase(host) || "consent.google.com".equalsIgnoreCase(host);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String query = SearchHistory.normalize(getIntent().getStringExtra(QUERY));
        if (query.isEmpty()) { finish(); return; }
        searchUri = searchUri(query);
        LinearLayout shell = new LinearLayout(this); shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(Color.rgb(16, 16, 27));
        shell.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                v.setPadding(b.left, b.top, b.right, b.bottom);
            } else v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout bar = new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Math.round(8 * getResources().getDisplayMetrics().density);
        bar.setPadding(pad, pad, pad, pad);
        goBack = new Button(this); goBack.setAllCaps(false); goBack.setText(R.string.search_back); goBack.setOnClickListener(v -> back());
        bar.addView(goBack, new LinearLayout.LayoutParams(-2, -2));
        TextView title = new TextView(this); title.setText(R.string.search_results); title.setTextSize(18); title.setTextColor(Color.WHITE);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button external = new Button(this); external.setText(R.string.search_browser); external.setAllCaps(false); external.setOnClickListener(v -> openBrowser());
        bar.addView(external, new LinearLayout.LayoutParams(-2, -2)); shell.addView(bar);
        guidance = new TextView(this); guidance.setTextColor(Color.WHITE); guidance.setTextSize(14); guidance.setPadding(pad, 0, pad, pad);
        guidance.setText(R.string.search_pick_hint); shell.addView(guidance);
        select = new Button(this); select.setText(R.string.search_use_video); select.setAllCaps(false); select.setVisibility(View.GONE);
        select.setOnClickListener(v -> selectVideo(selected)); shell.addView(select, new LinearLayout.LayoutParams(-1, -2));
        loading = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); loading.setMax(100); shell.addView(loading, new LinearLayout.LayoutParams(-1, Math.max(2, pad/2)));
        setContentView(shell);
        try {
            web = new WebView(this); shell.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
            WebSettings settings = web.getSettings();
            settings.setJavaScriptEnabled(true); // Official YouTube pages require JavaScript; no native bridge.
            settings.setDomStorageEnabled(true); settings.setAllowFileAccess(false); settings.setAllowContentAccess(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            settings.setMediaPlaybackRequiresUserGesture(true); settings.setSupportMultipleWindows(false);
            settings.setJavaScriptCanOpenWindowsAutomatically(false);
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
            web.setWebChromeClient(new WebChromeClient() {
                @Override public void onProgressChanged(WebView view, int value) { loading.setProgress(value); loading.setVisibility(value >= 100 ? View.GONE : View.VISIBLE); }
                @Override public void onPermissionRequest(PermissionRequest request) { request.deny(); }
            });
            web.setDownloadListener((url, agent, disposition, mime, length) -> guidance.setText(R.string.search_pick_hint));
            web.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    if (!request.isForMainFrame()) return false;
                    Uri uri = request.getUrl();
                    if (!permittedTopLevel(uri)) { guidance.setText(R.string.search_external_hint); return true; }
                    String video = YouTubeLink.canonical(uri.toString());
                    if (video != null && request.hasGesture()) { selectVideo(video); return true; }
                    return false;
                }
                @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                    if (!permittedTopLevel(Uri.parse(url))) { view.stopLoading(); showError(); return; }
                    error = false; updateSelected(url);
                }
                @Override public void doUpdateVisitedHistory(WebView view, String url, boolean reload) { if (!error) updateSelected(url); }
                @Override public void onPageFinished(WebView view, String url) { if (!error) updateSelected(url); }
                @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError why) { if (request.isForMainFrame()) showError(); }
                @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, android.webkit.WebResourceResponse response) { if (request.isForMainFrame() && response.getStatusCode() >= 400) showError(); }
            });
            // No fake search results and no automatic media retrieval.
            if (state == null || web.restoreState(state) == null) web.loadUrl(searchUri.toString());
            else updateSelected(web.getUrl());
        } catch (RuntimeException e) { showError(); }
    }

    private void updateSelected(String url) {
        selected = url == null ? null : YouTubeLink.canonical(url);
        select.setVisibility(selected == null ? View.GONE : View.VISIBLE);
        guidance.setText(selected == null ? R.string.search_pick_hint : R.string.search_selected_hint);
    }
    private void showError() { error = true; selected = null; select.setVisibility(View.GONE); loading.setVisibility(View.GONE); guidance.setText(R.string.search_web_error); }
    private void selectVideo(String url) {
        String canonical = url == null ? null : YouTubeLink.canonical(url);
        if (canonical == null || closing) return;
        closing = true;
        setResult(RESULT_OK, new Intent().setData(Uri.parse(canonical))); finish();
    }
    private void openBrowser() {
        Uri uri = selected == null ? searchUri : Uri.parse(selected);
        try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (RuntimeException e) { showError(); }
    }
    private void back() { if (web != null && web.canGoBack()) web.goBack(); else finish(); }
    @Override public void onBackPressed() { back(); }
    @Override protected void onSaveInstanceState(Bundle state) { super.onSaveInstanceState(state); if (web != null) web.saveState(state); }
    @Override protected void onPause() { super.onPause(); if (web != null) web.onPause(); }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); }
    @Override protected void onDestroy() {
        closing = true;
        if (web != null) { web.stopLoading(); if (web.getParent() instanceof android.view.ViewGroup g) g.removeView(web); web.destroy(); web = null; }
        super.onDestroy();
    }
}
