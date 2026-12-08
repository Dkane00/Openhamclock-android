package io.github.dkane00.openhamclock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OpenHamClock for Android TV, phones and tablets.
 *
 * <p>A full-screen WebView showing an OpenHamClock server (your own, or openhamclock.com).
 * Works with a TV remote (D-pad, BACK, MENU) and with touch. BACK steps back through the
 * page; at the start it opens a small menu (Reload / Settings / Exit). MENU opens the same menu.
 *
 * <p>Based on the Android TV wrapper in the OpenHamClock project (MIT licence).
 */
public class MainActivity extends Activity {

    /** OpenHamClock is built for Chrome 87+ (Vite 6 default build target). */
    static final int MIN_WEBVIEW_VERSION = 87;

    private static final int FILE_CHOOSER_REQUEST = 1001;

    private Prefs prefs;
    private FrameLayout webContainer;
    private WebView webView;
    private View errorOverlay;
    private TextView errorTitle;
    private TextView errorBody;
    private Button retryButton;
    private Button errorSettingsButton;

    /** The address currently shown, so a change in Settings reloads the page. */
    private String loadedUrl;
    private float appliedScale = 0f;
    private boolean oldWebViewAccepted = false;
    private ValueCallback<Uri[]> pendingFileCallback;
    /** Set when a server is loaded, so BACK can't return to a previous (or failed) server. */
    private boolean clearHistoryWhenLoaded = false;

    /** True while the dashboard screen exists, so a late "boot completed" doesn't open a second one. */
    private static volatile boolean open = false;

    static boolean isOpen() {
        return open;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        open = true;

        setContentView(R.layout.activity_main);
        webContainer = findViewById(R.id.web_container);
        webView = findViewById(R.id.webview);
        errorOverlay = findViewById(R.id.error_overlay);
        errorTitle = findViewById(R.id.error_title);
        errorBody = findViewById(R.id.error_body);
        retryButton = findViewById(R.id.retry_button);
        errorSettingsButton = findViewById(R.id.error_settings_button);

        retryButton.setOnClickListener(v -> {
            if ("old-webview".equals(errorOverlay.getTag())) {
                oldWebViewAccepted = true;
                hideError();
                loadServer(true);
            } else {
                reloadDashboard();
            }
        });
        errorSettingsButton.setOnClickListener(v -> openSettings());

        setupInsets();
        setupPageScaling();
        configureWebView();

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
            loadedUrl = savedInstanceState.getString("loadedUrl");
            oldWebViewAccepted = savedInstanceState.getBoolean("oldWebViewAccepted");
        }

        if (prefs.isFirstRun()) {
            // First start: show Settings so the server address can be checked.
            openSettings();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyWindowPrefs();
        applyPageScale();
        if (webView != null) {
            webView.onResume();
        }
        if (!prefs.isFirstRun() && !checkWebViewVersion()) {
            loadServer(false);
        }
    }

    @Override
    protected void onPause() {
        if (webView != null) {
            webView.onPause();
        }
        CookieManager.getInstance().flush();
        super.onPause();
    }

    // ---- Server loading -------------------------------------------------------------------

    /** Loads the saved server if it changed (or always, when force is true). */
    private void loadServer(boolean force) {
        if (webView == null) {
            return;
        }
        String url = prefs.url();
        if (force || !url.equals(loadedUrl)) {
            loadedUrl = url;
            hideError();
            clearHistoryWhenLoaded = true;
            webView.loadUrl(url);
        }
    }

    private void reloadDashboard() {
        hideError();
        if (webView == null) {
            return;
        }
        if (webView.getUrl() == null || loadedUrl == null) {
            loadServer(true);
        } else {
            webView.reload();
        }
    }

    // ---- WebView version check ------------------------------------------------------------

    /** Returns the WebView's Chrome major version, or 0 if it can't be read. */
    static int webViewMajorVersion(Context context) {
        try {
            String ua = WebSettings.getDefaultUserAgent(context);
            Matcher m = Pattern.compile("Chrome/(\\d+)").matcher(ua);
            if (m.find()) {
                return Integer.parseInt(m.group(1));
            }
        } catch (RuntimeException ignored) {
            // No WebView, or it failed to load.
        }
        return 0;
    }

    /** Shows a warning and returns true if the WebView is too old to run OpenHamClock. */
    private boolean checkWebViewVersion() {
        if (oldWebViewAccepted) {
            return false;
        }
        int version = webViewMajorVersion(this);
        if (version > 0 && version < MIN_WEBVIEW_VERSION) {
            errorOverlay.setTag("old-webview");
            errorTitle.setText(R.string.old_webview_title);
            errorBody.setText(getString(R.string.old_webview_body, MIN_WEBVIEW_VERSION, version));
            retryButton.setText(R.string.try_anyway);
            errorOverlay.setVisibility(View.VISIBLE);
            errorSettingsButton.requestFocus();
            return true;
        }
        return false;
    }

    // ---- WebView setup --------------------------------------------------------------------

    private void configureWebView() {
        // Debug builds can be inspected from a PC (chrome://inspect) to test page fixes.
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true);
        }
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        // Pinch-zoom on touch screens; no on-screen zoom buttons.
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        settings.setUserAgentString(settings.getUserAgentString()
                + " OpenHamClockAndroid/" + SettingsActivity.versionName(this)
                + (Prefs.isTv(this) ? " (Android TV)" : ""));

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        webView.requestFocus(View.FOCUS_DOWN);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl().toString());
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url);
            }

            /** Keep http(s) inside the app; hand tel:/mailto:/app links to the system. */
            private boolean handleUrl(String url) {
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this, R.string.no_app_for_link, Toast.LENGTH_SHORT).show();
                }
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                hideError();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                injectTvRemoteHelper(view);
                if (clearHistoryWhenLoaded) {
                    clearHistoryWhenLoaded = false;
                    view.clearHistory();
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    showConnectionError();
                }
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                    showConnectionError();
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                showConnectionError();
            }

            @Override
            @android.annotation.TargetApi(26)
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                // The web engine crashed or was killed for memory (common on TV boxes):
                // throw this WebView away and start fresh instead of crashing the app.
                ViewGroup parent = (ViewGroup) view.getParent();
                if (parent != null) {
                    parent.removeView(view);
                }
                view.destroy();
                webView = null;
                recreate();
                return true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                // Lets OpenHamClock's "import settings" pick a file on phones and tablets.
                if (pendingFileCallback != null) {
                    pendingFileCallback.onReceiveValue(null);
                }
                pendingFileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), FILE_CHOOSER_REQUEST);
                } catch (ActivityNotFoundException e) {
                    pendingFileCallback = null;
                    Toast.makeText(MainActivity.this, R.string.no_app_for_link, Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER_REQUEST && pendingFileCallback != null) {
            pendingFileCallback.onReceiveValue(
                    WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            pendingFileCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    // ---- Page size ------------------------------------------------------------------------

    /**
     * "Page size" works by making the WebView bigger (or smaller) than the screen and then
     * scaling it to fit. The page sees a wider screen, so the whole layout shrinks evenly,
     * the way browser zoom does on a PC. Touches are scaled back by Android automatically.
     */
    private void setupPageScaling() {
        webContainer.addOnLayoutChangeListener(
                (v, l, t, r, b, ol, ot, or, ob) -> applyPageScale());
    }

    private void applyPageScale() {
        if (webView == null || webContainer.getWidth() == 0) {
            return;
        }
        float scale = prefs.zoom() / 100f;
        int w = Math.round(webContainer.getWidth() / scale);
        int h = Math.round(webContainer.getHeight() / scale);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) webView.getLayoutParams();
        if (lp.width == w && lp.height == h && appliedScale == scale) {
            return;
        }
        appliedScale = scale;
        lp.width = w;
        lp.height = h;
        webView.setLayoutParams(lp);
        webView.setPivotX(0f);
        webView.setPivotY(0f);
        webView.setScaleX(scale);
        webView.setScaleY(scale);
    }

    // ---- Window: full screen, keep awake, notches -----------------------------------------

    @SuppressWarnings("deprecation")
    private void applyWindowPrefs() {
        if (prefs.keepScreenOn()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        boolean full = prefs.fullscreen();
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                if (full) {
                    c.hide(WindowInsets.Type.systemBars());
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                } else {
                    c.show(WindowInsets.Type.systemBars());
                }
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
            if (full) {
                flags |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            }
            decor.setSystemUiVisibility(flags);
        }
        View root = findViewById(R.id.root);
        root.requestApplyInsets();
    }

    /** Keeps the dashboard clear of camera notches and any visible system bars. */
    @SuppressWarnings("deprecation")
    private void setupInsets() {
        View root = findViewById(R.id.root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            }
            int left = insets.getSystemWindowInsetLeft();
            int top = insets.getSystemWindowInsetTop();
            int right = insets.getSystemWindowInsetRight();
            int bottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && insets.getDisplayCutout() != null) {
                left = Math.max(left, insets.getDisplayCutout().getSafeInsetLeft());
                top = Math.max(top, insets.getDisplayCutout().getSafeInsetTop());
                right = Math.max(right, insets.getDisplayCutout().getSafeInsetRight());
                bottom = Math.max(bottom, insets.getDisplayCutout().getSafeInsetBottom());
            }
            v.setPadding(left, top, right, bottom);
            return insets.consumeSystemWindowInsets();
        });
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyWindowPrefs();
        }
    }

    // ---- Error screen ---------------------------------------------------------------------

    private void showConnectionError() {
        errorOverlay.setTag("connection");
        errorTitle.setText(R.string.error_title);
        errorBody.setText(getString(R.string.error_body, prefs.url()));
        retryButton.setText(R.string.retry);
        errorOverlay.setVisibility(View.VISIBLE);
        retryButton.requestFocus();
    }

    private void hideError() {
        errorOverlay.setVisibility(View.GONE);
        errorOverlay.setTag(null);
    }

    // ---- Menu, keys, settings -------------------------------------------------------------

    private void openSettings() {
        prefs.markFirstRunDone();
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private void showMenu() {
        String[] items = {
                getString(R.string.menu_reload),
                getString(R.string.menu_settings),
                getString(R.string.menu_exit)
        };
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(R.string.menu_title)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        reloadDashboard();
                    } else if (which == 1) {
                        openSettings();
                    } else {
                        finish();
                    }
                })
                .show();
    }

    /**
     * BACK and MENU are caught here, before the WebView: the WebView would otherwise pass
     * them to the page and the app's menu would never open.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        boolean menuKey = keyCode == KeyEvent.KEYCODE_MENU
                || keyCode == KeyEvent.KEYCODE_INFO
                || keyCode == KeyEvent.KEYCODE_GUIDE
                || keyCode == KeyEvent.KEYCODE_SETTINGS;
        if (keyCode != KeyEvent.KEYCODE_BACK && !menuKey) {
            // D-pad arrows, SELECT and media keys go to the page unchanged.
            return super.dispatchKeyEvent(event);
        }
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
            if (keyCode == KeyEvent.KEYCODE_BACK && tvHelperInjected && webView != null
                    && errorOverlay.getVisibility() != View.VISIBLE) {
                // First let the page's TV helper leave the map, if the remote is "in" it.
                webView.evaluateJavascript(
                        "(window.__ohcTv && window.__ohcTv.back()) ? 'yes' : 'no'",
                        result -> {
                            if (!"\"yes\"".equals(result)) {
                                handleBack();
                            }
                        });
            } else if (keyCode == KeyEvent.KEYCODE_BACK) {
                handleBack();
            } else {
                showMenu();
            }
        }
        return true;
    }

    private void handleBack() {
        if (errorOverlay.getVisibility() != View.VISIBLE
                && webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            showMenu();
        }
    }

    // ---- TV remote helper -----------------------------------------------------------------

    private String tvHelperScript;
    private boolean tvHelperInjected = false;

    /**
     * On TVs, adds assets/tv-remote.js to the page: arrows no longer get stuck on the map,
     * OK enters the map to move it, OK/BACK leaves, and the focused item gets a clear outline.
     */
    private void injectTvRemoteHelper(WebView view) {
        if (!Prefs.isTv(this)) {
            return;
        }
        if (tvHelperScript == null) {
            try (java.io.InputStream in = getAssets().open("tv-remote.js")) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                tvHelperScript = out.toString("UTF-8");
            } catch (java.io.IOException e) {
                return;
            }
        }
        view.evaluateJavascript(tvHelperScript, null);
        tvHelperInjected = true;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            webView.saveState(outState);
        }
        outState.putString("loadedUrl", loadedUrl);
        outState.putBoolean("oldWebViewAccepted", oldWebViewAccepted);
    }

    @Override
    protected void onDestroy() {
        open = false;
        if (webView != null) {
            ViewGroup parent = (ViewGroup) webView.getParent();
            if (parent != null) {
                parent.removeView(webView);
            }
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
