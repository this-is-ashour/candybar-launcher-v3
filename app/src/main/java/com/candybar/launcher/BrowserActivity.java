package com.candybar.launcher;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Environment;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Keypad web browser on the system WebView. Up/down jump between links and fields (assets/browser/nav.js),
 * left/right scroll a page, centre clicks, right softkey goes back, Options: address, reload, bookmarks,
 * text size, desktop view… The top bar and softkeys are drawn by the current interface (Arayüz).
 */
public final class BrowserActivity extends Activity {
    private static final String HOME = "about:candybar";
    private static final String SEARCH = "https://html.duckduckgo.com/html/?q=";
    private static final String DESKTOP_UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/33.0 Safari/537.36";

    private WebView web;
    private Shell shell;
    private Bar top, bottom;
    private SharedPreferences prefs;
    private String navJs = "";
    private String mobileUa;
    private String title = "", focusInfo = "";
    private int progress = 100;
    private boolean editing;
    private boolean desktop;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        prefs = getSharedPreferences("candybar", Context.MODE_PRIVATE);
        I18n.setLang(prefs.getString("lang", I18n.TR));
        shell = Shells.create(this, prefs.getString("shell", Shells.S60));
        shell.setSkin(prefs.getString("skin_" + shell.id(), shell.skinIds()[0]));
        navJs = asset("browser/nav.js");

        Rect content = shell.content(240, 320, false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        top = new Bar(this, true);
        bottom = new Bar(this, false);
        web = new WebView(this);
        root.addView(top, new LinearLayout.LayoutParams(-1, dp(18)));
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(bottom, new LinearLayout.LayoutParams(-1, 320 - content.bottom));
        setContentView(root);
        setup();

        Uri data = getIntent().getData();
        load(data != null ? data.toString() : prefs.getString("browser_last", HOME));
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getData() != null) load(intent.getData().toString());
    }

    /** Pick up an interface/theme change made in the launcher while the browser was in the background. */
    @Override
    protected void onResume() {
        super.onResume();
        String id = prefs.getString("shell", Shells.S60), skin = prefs.getString("skin_" + id, null);
        if (!id.equals(shell.id()) || (skin != null && !skin.equals(shell.skin()))) {
            shell = Shells.create(this, id);
            shell.setSkin(prefs.getString("skin_" + id, shell.skinIds()[0]));
            I18n.setLang(prefs.getString("lang", I18n.TR));
            bars();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        String u = web.getUrl();
        if (u != null && !u.startsWith("data:")) prefs.edit().putString("browser_last", u).apply();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private void setup() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setLayoutAlgorithm(WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING);
        s.setTextZoom(prefs.getInt("browser_zoom", 100));
        s.setBuiltInZoomControls(false);
        s.setSupportMultipleWindows(false);
        mobileUa = s.getUserAgentString();
        desktop = prefs.getBoolean("browser_desktop", false);
        if (desktop) s.setUserAgentString(DESKTOP_UA);
        // Not focusable while browsing: otherwise TT9 attaches to the page and swallows the centre key and
        // digits. Focus is handed to the WebView only while a text field is being edited (startEditing).
        web.setFocusable(false);
        web.setFocusableInTouchMode(false);
        web.addJavascriptInterface(new Js(), "CandybarJS");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (url.startsWith("http:") || url.startsWith("https:") || url.startsWith("data:")) return false;
                try {   // tel:, sms:, mailto:, market: … go to their apps
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) { }
                return true;
            }

            @Override public void onPageStarted(WebView v, String url, Bitmap fav) {
                if (editing) stopEditing();
                focusInfo = "";
                bars();
            }

            @Override public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(navJs, null);
                if (!desktop) v.evaluateJavascript(FIT_JS, null);
                bars();
            }

            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                h.cancel();   // never continue silently on a bad certificate
                toast(I18n.t("web_ssl_error"));
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                if (p >= 60 && !desktop) v.evaluateJavascript(FIT_JS, null);   // fit early; some pages never "finish"
                progress = p;
                top.invalidate();
            }

            @Override public void onReceivedTitle(WebView v, String t) {
                title = t;
                top.invalidate();
            }
        });
        web.setDownloadListener(new DownloadListener() {
            @Override public void onDownloadStart(String url, String ua, String disp, String mime, long len) {
                try {
                    DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
                    String name = URLUtil.guessFileName(url, disp, mime);
                    r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                    r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    r.addRequestHeader("User-Agent", ua);
                    ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
                    toast(I18n.t("web_downloading") + ": " + name);
                } catch (Exception e) {
                    toast(I18n.t("save_failed"));
                }
            }
        });
    }

    private void startEditing() {
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.requestFocus();
        js("if(__candybar.cur)__candybar.cur.focus()");
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(web, 0);
        editing = true;
        bars();
    }

    private void stopEditing() {
        js("__candybar.blur()");
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(web.getWindowToken(), 0);
        web.clearFocus();
        web.setFocusable(false);
        web.setFocusableInTouchMode(false);
        editing = false;
        bars();
    }

    /** Called from nav.js (on a WebView thread). */
    private final class Js {
        @JavascriptInterface public void editing(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (on) {
                        if (!editing) startEditing();
                        return;
                    }
                    // focus briefly leaves the field when the WebView itself takes focus: only stop editing
                    // if, a moment later, no text field is focused any more
                    web.postDelayed(new Runnable() {
                        @Override public void run() {
                            web.evaluateJavascript("(function(){var a=document.activeElement;return a&&(a.tagName=='INPUT'"
                                    + "||a.tagName=='TEXTAREA')?1:0})()", new android.webkit.ValueCallback<String>() {
                                @Override public void onReceiveValue(String v) { if (!"1".equals(v) && editing) stopEditing(); }
                            });
                        }
                    }, 400);
                }
            });
        }

        @JavascriptInterface public void focused(final String info, final String text) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    focusInfo = info;
                    top.invalidate();
                }
            });
        }
    }

    /** Runs a nav command, injecting nav.js first if the page doesn't have it yet (onPageFinished may never come). */
    private void js(String code) { web.evaluateJavascript("if(!window.__candybar){" + navJs + "\n}" + code, null); }

    /**
     * Small-screen fit (mobile view): drop min-widths that assume >= 320px and keep media inside the
     * 240px viewport, so lines wrap instead of running off the right edge.
     */
    private static final String FIT_JS = "(function(){if(document.getElementById('__candybar_fit'))return;"
            + "var s=document.createElement('style');s.id='__candybar_fit';"
            + "s.textContent='html,body{min-width:0!important;max-width:100%!important;overflow-x:hidden!important}"
            + "img,video,iframe,table,pre,svg{max-width:100%!important;height:auto}"
            + "body *{min-width:0!important;word-wrap:break-word}';"
            + "(document.head||document.documentElement).appendChild(s);})()";

    private void bars() {
        top.invalidate();
        bottom.invalidate();
    }

    // ---------------------------------------------------------------- loading

    void load(String input) {
        String u = input.trim();
        if (u.isEmpty() || u.equals(HOME)) {
            web.loadDataWithBaseURL("about:blank", homeHtml(), "text/html", "utf-8", null);
            title = I18n.t("web_home");
            return;
        }
        if (!u.contains("://") && !u.startsWith("about:") && !u.startsWith("data:")) {
            u = u.contains(".") && !u.contains(" ") ? "http://" + u : SEARCH + Uri.encode(u);
        }
        web.loadUrl(u);
    }

    /** Start page: search box and bookmarks, sized for 240px. */
    private String homeHtml() {
        StringBuilder sb = new StringBuilder("<html><head><meta name=viewport content='width=device-width'>"
                + "<style>body{font-family:sans-serif;margin:6px;font-size:14px}a{display:block;padding:7px 4px;"
                + "border-bottom:1px solid #ddd;color:#0b2a66;text-decoration:none}input{width:100%;font-size:15px}"
                + "h3{margin:10px 0 2px;font-size:13px;color:#777}</style></head><body>"
                + "<form action='https://html.duckduckgo.com/html/'><input name=q placeholder='" + TextUtils.htmlEncode(I18n.t("web_search"))
                + "'></form><h3>" + TextUtils.htmlEncode(I18n.t("web_bookmarks")) + "</h3>");
        List<String[]> bm = bookmarks();
        if (bm.isEmpty()) sb.append("<p style='color:#999'>").append(TextUtils.htmlEncode(I18n.t("web_no_bookmarks"))).append("</p>");
        for (String[] x : bm) {
            sb.append("<a href='").append(TextUtils.htmlEncode(x[1])).append("'>").append(TextUtils.htmlEncode(x[0])).append("</a>");
        }
        return sb.append("</body></html>").toString();
    }

    // ---------------------------------------------------------------- keys

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int key = Keys.map(e.getKeyCode());
        if (editing) {
            // typing in a page field: everything goes to the field / TT9 except the softkeys
            if (key == Keys.RSK && e.getAction() == KeyEvent.ACTION_UP) { stopEditing(); return true; }
            if (key == Keys.RSK) return true;
            if (key == Keys.LSK) { if (e.getAction() == KeyEvent.ACTION_UP) options(); return true; }
            return super.dispatchKeyEvent(e);
        }
        if (key == Keys.NONE) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            switch (key) {
                case Keys.UP: js("__candybar.step(-1)"); return true;
                case Keys.DOWN: js("__candybar.step(1)"); return true;
                case Keys.LEFT: js("__candybar.page(-1)"); return true;
                case Keys.RIGHT: js("__candybar.page(1)"); return true;
                default: return true;   // act on key-up (softkeys, centre, digits)
            }
        }
        if (e.getAction() != KeyEvent.ACTION_UP) return true;
        switch (key) {
            case Keys.SELECT:
                web.evaluateJavascript("if(!window.__candybar){" + navJs + "\n}__candybar.activate()", new android.webkit.ValueCallback<String>() {
                    @Override public void onReceiveValue(String v) {
                        if ("2".equals(v)) startEditing();   // a text field: let TT9 type into it
                    }
                });
                return true;
            case Keys.RSK:
                if (web.canGoBack()) web.goBack();
                else finish();
                return true;
            case Keys.LSK: options(); return true;
            case Keys.DIGIT:
                if (e.getKeyCode() == KeyEvent.KEYCODE_1) address();
                else if (e.getKeyCode() == KeyEvent.KEYCODE_3) web.reload();
                else if (e.getKeyCode() == KeyEvent.KEYCODE_2) web.pageUp(true);
                else if (e.getKeyCode() == KeyEvent.KEYCODE_8) web.pageDown(true);
                return true;
            case Keys.END: finish(); return true;
            default: return true;
        }
    }

    // ---------------------------------------------------------------- options

    private void options() {
        final List<String> l = new ArrayList<>();
        l.add(I18n.t("web_address"));
        l.add(I18n.t("web_reload"));
        l.add(I18n.t("web_home"));
        l.add(I18n.t("web_bookmarks"));
        String url = web.getUrl();
        boolean real = url != null && url.startsWith("http");
        if (real) l.add(isBookmarked(url) ? I18n.t("web_bookmark_remove") : I18n.t("web_bookmark_add"));
        if (web.canGoForward()) l.add(I18n.t("web_forward"));
        l.add(I18n.t("web_text_size"));
        l.add(I18n.t(desktop ? "web_mobile_view" : "web_desktop_view"));
        if (real) l.add(I18n.t("web_open_opera"));
        l.add(I18n.t("web_exit"));
        final String[] items = l.toArray(new String[0]);
        PopupDialog.show(this, shell, items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                String it = items[i];
                if (it.equals(I18n.t("web_address"))) address();
                else if (it.equals(I18n.t("web_reload"))) web.reload();
                else if (it.equals(I18n.t("web_home"))) load(HOME);
                else if (it.equals(I18n.t("web_bookmarks"))) showBookmarks();
                else if (it.equals(I18n.t("web_bookmark_add"))) addBookmark();
                else if (it.equals(I18n.t("web_bookmark_remove"))) removeBookmark(web.getUrl());
                else if (it.equals(I18n.t("web_forward"))) web.goForward();
                else if (it.equals(I18n.t("web_text_size"))) textSize();
                else if (it.equals(I18n.t("web_mobile_view")) || it.equals(I18n.t("web_desktop_view"))) toggleDesktop();
                else if (it.equals(I18n.t("web_open_opera"))) openInOpera();
                else finish();
            }
        });
    }

    private void address() {
        String u = web.getUrl();
        TextPrompt.show(this, I18n.t("web_address"), u != null && u.startsWith("http") ? u : "", TextPrompt.TEXT, I18n.t("web_go"),
                new TextPrompt.OnText() {
                    @Override public void onText(String t) { if (!t.trim().isEmpty()) load(t); }
                });
    }

    private void textSize() {
        final int[] z = {75, 90, 100, 115, 130, 150};
        String[] n = new String[z.length];
        int cur = web.getSettings().getTextZoom(), sel = 2;
        for (int i = 0; i < z.length; i++) {
            n[i] = "%" + z[i];
            if (z[i] == cur) sel = i;
        }
        PopupDialog.show(this, shell, n, new Popup.OnPick() {
            @Override public void onPick(int i) {
                web.getSettings().setTextZoom(z[i]);
                prefs.edit().putInt("browser_zoom", z[i]).apply();
            }
        }, sel);
    }

    private void toggleDesktop() {
        desktop = !desktop;
        prefs.edit().putBoolean("browser_desktop", desktop).apply();
        web.getSettings().setUserAgentString(desktop ? DESKTOP_UA : mobileUa);
        web.reload();
    }

    private void openInOpera() {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(web.getUrl())).setPackage("com.opera.mini.native");
        try {
            startActivity(i);
        } catch (Exception e) {
            toast(I18n.t("launch_failed"));
        }
    }

    // ---------------------------------------------------------------- bookmarks (prefs JSON: [{t,u}])

    private List<String[]> bookmarks() {
        List<String[]> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("browser_bookmarks", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(new String[]{a.getJSONObject(i).getString("t"), a.getJSONObject(i).getString("u")});
        } catch (Exception ignored) { }
        return out;
    }

    private void saveBookmarks(List<String[]> l) {
        JSONArray a = new JSONArray();
        try {
            for (String[] x : l) a.put(new JSONObject().put("t", x[0]).put("u", x[1]));
        } catch (Exception ignored) { }
        prefs.edit().putString("browser_bookmarks", a.toString()).apply();
    }

    private boolean isBookmarked(String url) {
        for (String[] x : bookmarks()) if (x[1].equals(url)) return true;
        return false;
    }

    private void addBookmark() {
        List<String[]> l = bookmarks();
        String t = title == null || title.isEmpty() ? web.getUrl() : title;
        l.add(new String[]{t, web.getUrl()});
        saveBookmarks(l);
        toast(I18n.t("saved"));
    }

    private void removeBookmark(String url) {
        List<String[]> l = bookmarks();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i)[1].equals(url)) l.remove(i);
        saveBookmarks(l);
        toast(I18n.t("web_bookmark_removed"));
    }

    private void showBookmarks() {
        final List<String[]> l = bookmarks();
        if (l.isEmpty()) { toast(I18n.t("web_no_bookmarks")); return; }
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = l.get(i)[0];
        PopupDialog.show(this, shell, names, new Popup.OnPick() {
            @Override public void onPick(int i) { load(l.get(i)[1]); }
        });
    }

    // ---------------------------------------------------------------- helpers

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private String asset(String path) {
        try (InputStream in = getAssets().open(path)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    String leftLabel() { return I18n.t("options"); }

    String centerLabel() { return editing ? null : I18n.t("open"); }

    String rightLabel() {
        if (editing) return I18n.t("web_done");
        return web != null && web.canGoBack() ? I18n.t("back") : I18n.t("exit");
    }

    /** Top bar (title, lock, focused link, progress) or bottom softkeys, drawn by the current shell. */
    private final class Bar extends View {
        private final boolean isTop;
        private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p = new Paint();
        private final Rect r = new Rect();

        Bar(Context c, boolean isTop) {
            super(c);
            this.isTop = isTop;
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (!isTop) {
                shell.drawSoftkeys(c, w, h, leftLabel(), centerLabel(), rightLabel());
                return;
            }
            r.set(0, 0, w, h);
            shell.drawListBackground(c, r, r);
            String url = web == null ? null : web.getUrl();
            boolean https = url != null && url.startsWith("https:");
            String t = !focusInfo.isEmpty() && focusInfo.startsWith("http") ? focusInfo : title;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(11);
            tp.setColor(shell.listText(false));
            float x = 4;
            if (https) {   // small padlock
                p.setColor(shell.bubbleStyle().focus);
                c.drawRect(x, h / 2f - 1, x + 7, h / 2f + 5, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.3f);
                c.drawArc(new android.graphics.RectF(x + 1, h / 2f - 6, x + 6, h / 2f + 1), 180, 180, false, p);
                p.setStyle(Paint.Style.FILL);
                x += 10;
            }
            c.drawText(TextUtils.ellipsize(t == null ? "" : t, tp, w - x - 4, TextUtils.TruncateAt.END).toString(), x, h - 5, tp);
            if (progress < 100) {
                p.setColor(shell.bubbleStyle().focus);
                c.drawRect(0, h - 2, w * progress / 100f, h, p);
            }
        }
    }
}
