package com.accmgr.phone;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.widget.Switch;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Process;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class BrowserActivity extends Activity {
    private static final int MAX_TABS = 8;
    private static final int REQ_FILE = 61;

    private static class Tab {
        WebView web;
        String title = "New tab";
        String pinUrl;      // set when this tab belongs to a pinned site
        Bitmap icon;
        boolean desktop;
        String mobileUa;
    }

    private final List<Tab> tabs = new ArrayList<>();
    private Tab cur;
    private FrameLayout content;
    private LinearLayout tabRow, pinRow;
    private HorizontalScrollView pinScroll;
    private ImageView pinBtn;
    private List<JSONObject> pins = new ArrayList<>();
    private EditText url;
    private ProgressBar progress;
    private boolean closing = false;
    private ValueCallback<Uri[]> fileCb;
    private boolean saveHistory = true;
    private String accId, accName;
    private ImageView backBtn, fwdBtn;
    private LinearLayout findBar;
    private EditText findText;
    private TextView findCount;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullCb;

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        accId = getIntent().getStringExtra("id");
        accName = getIntent().getStringExtra("name");
        String email = getIntent().getStringExtra("email");
        saveHistory = getIntent().getBooleanExtra("history", true) && Store.validId(accId);
        if (Store.validId(accId)) pins = Store.pins(this, accId);

        getWindow().setStatusBarColor(Ui.PANEL);
        getWindow().setNavigationBarColor(Ui.BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setBackgroundColor(Ui.PANEL);
        top.setPadding(dp(14), dp(8), dp(14), dp(10));

        // ----- account row -----
        LinearLayout acc = new LinearLayout(this);
        acc.setGravity(Gravity.CENTER_VERTICAL);
        acc.addView(Ui.avatar(this, accName, accId, 34));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView nm = Ui.tv(this, accName == null ? "" : accName, 16, Ui.FG, true);
        nm.setSingleLine(true);
        nm.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(nm);
        if (email != null && !email.isEmpty()) {
            TextView em = Ui.tv(this, email, 11, Ui.MUTED, false);
            em.setSingleLine(true);
            em.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(em);
        }
        acc.addView(col, Ui.lp(this, 0, -2, 1f, 10, 0, 8, 0));
        ImageView hist = Ui.iconButton(this, R.drawable.ic_history, 40);
        acc.addView(hist, Ui.lp(this, dp(40) , dp(40), 0f, 0, 0, 8, 0));
        Button close = Ui.button(this, "Save & close", true, false);
        close.setTextSize(13);
        close.setPadding(dp(14), dp(9), dp(14), dp(9));
        acc.addView(close);
        top.addView(acc, Ui.lp(this, -1, -2, 0f, 0, 0, 0, 10));

        // ----- pinned sites -----
        pinScroll = new HorizontalScrollView(this);
        pinScroll.setHorizontalScrollBarEnabled(false);
        pinRow = new LinearLayout(this);
        pinScroll.addView(pinRow);
        pinScroll.setVisibility(View.GONE);
        top.addView(pinScroll, Ui.lp(this, -1, -2, 0f, 0, 0, 0, 10));

        // ----- tabs -----
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        tabRow = new LinearLayout(this);
        hs.addView(tabRow);
        tabBar.addView(hs, Ui.lp(this, 0, -2, 1f, 0, 0, 8, 0));
        ImageView plus = Ui.iconButton(this, R.drawable.ic_add, 36);
        tabBar.addView(plus);
        top.addView(tabBar, Ui.lp(this, -1, -2, 0f, 0, 0, 0, 10));

        // ----- address bar -----
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        url = Ui.field(this, "Search or type a URL");
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setImeOptions(EditorInfo.IME_ACTION_GO);
        url.setSelectAllOnFocus(true);
        url.setTextSize(14);
        bar.addView(url, Ui.lp(this, 0, -2, 1f, 0, 0, 8, 0));
        pinBtn = Ui.iconButton(this, R.drawable.ic_pin, 42);
        bar.addView(pinBtn, Ui.lp(this, dp(42), dp(42), 0f, 0, 0, 8, 0));
        ImageView go = Ui.iconButton(this, R.drawable.ic_forward, 42);
        bar.addView(go);
        top.addView(bar);
        root.addView(top);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.PANEL));
        progress.setVisibility(View.INVISIBLE);
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));

        // ----- find in page -----
        findBar = new LinearLayout(this);
        findBar.setGravity(Gravity.CENTER_VERTICAL);
        findBar.setBackgroundColor(Ui.PANEL);
        findBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        findText = Ui.field(this, "Find in page");
        findBar.addView(findText, Ui.lp(this, 0, -2, 1f, 0, 0, 8, 0));
        findCount = Ui.tv(this, "", 12, Ui.MUTED, false);
        findBar.addView(findCount, Ui.lp(this, -2, -2, 0f, 0, 0, 4, 0));
        findBar.addView(textKey("\u2191", v -> { if (cur != null) cur.web.findNext(false); }));
        findBar.addView(textKey("\u2193", v -> { if (cur != null) cur.web.findNext(true); }));
        findBar.addView(textKey("\u00D7", v -> closeFind()));
        findBar.setVisibility(View.GONE);
        root.addView(findBar);
        findText.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b2, int d) {}
            public void onTextChanged(CharSequence c, int a, int b2, int d) {}
            public void afterTextChanged(android.text.Editable e) {
                if (cur != null) cur.web.findAllAsync(e.toString());
            }
        });

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        // ----- bottom navigation -----
        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(Ui.PANEL);
        nav.setPadding(dp(8), dp(4), dp(8), dp(4));
        backBtn = navKey(nav, R.drawable.ic_back, "Back", v -> {
            if (cur != null && cur.web.canGoBack()) cur.web.goBack();
        });
        fwdBtn = navKey(nav, R.drawable.ic_forward, "Forward", v -> {
            if (cur != null && cur.web.canGoForward()) cur.web.goForward();
        });
        navKey(nav, R.drawable.ic_home, "Home", v -> {
            if (cur != null) cur.web.loadUrl("https://www.google.com");
        });
        navKey(nav, R.drawable.ic_reload, "Reload", v -> {
            if (cur != null) cur.web.reload();
        });
        navKey(nav, R.drawable.ic_more, "More", v -> moreMenu());
        root.addView(nav);
        setContentView(root);

        CookieManager.getInstance().setAcceptCookie(true);

        go.setOnClickListener(v -> goUrl());
        pinBtn.setOnClickListener(v -> togglePin());
        close.setOnClickListener(v -> closeAndSave());
        hist.setOnClickListener(v -> {
            if (!saveHistory) {
                Ui.message(this, "History is off", "Turn on \"Save browsing history\" in Settings to keep a log.");
                return;
            }
            Ui.history(this, accId, accName, u -> {
                if (cur != null) cur.web.loadUrl(u);
            });
        });
        plus.setOnClickListener(v -> {
            if (tabs.size() >= MAX_TABS) {
                Toast.makeText(this, "Up to " + MAX_TABS + " tabs", Toast.LENGTH_SHORT).show();
                return;
            }
            newTab("https://www.google.com", true);
        });
        url.setOnEditorActionListener((v, id, ev) -> {
            goUrl();
            return true;
        });

        String start = getIntent().getStringExtra("url");
        if (start == null || !(start.startsWith("http://") || start.startsWith("https://"))) {
            start = "https://mail.google.com";
        }
        newTab(start, true);
    }

    // ---------- tabs ----------
    private Tab newTab(String firstUrl, boolean select) { return newTab(firstUrl, select, null); }

    private Tab newTab(String firstUrl, boolean select, String pinUrl) {
        final Tab t = new Tab();
        t.pinUrl = pinUrl;
        final WebView w = new WebView(this);
        t.web = w;

        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportMultipleWindows(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        // Remove the WebView marker so sign-in pages (e.g. Google) behave like normal Chrome
        s.setUserAgentString(s.getUserAgentString().replace("; wv", "").replace("Version/4.0 ", ""));
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        t.mobileUa = s.getUserAgentString();
        w.setDownloadListener((du, ua, cd, mime, len) -> askDownload(du, ua, cd, mime, len));
        w.setFindListener((active, count, done) -> {
            if (t == cur) findCount.setText(count == 0 ? "0" : (active + 1) + "/" + count);
        });

        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("http://") || u.startsWith("https://")) return false;
                String sc = r.getUrl().getScheme();
                if (r.hasGesture() && sc != null
                        && (sc.equals("tel") || sc.equals("mailto") || sc.equals("sms") || sc.equals("geo"))) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                    } catch (Exception e) {
                        Toast.makeText(BrowserActivity.this, "No app can open this link", Toast.LENGTH_SHORT).show();
                    }
                }
                return true;
            }

            @Override
            public void doUpdateVisitedHistory(WebView v, String u, boolean reload) {
                updateNav();
            }

            @Override
            public void onPageStarted(WebView v, String u, Bitmap f) {
                if (t == cur && !u.equals("about:blank")) url.setText(u);
            }

            @Override
            public void onPageFinished(WebView v, String u) {
                updateNav();
                if (saveHistory && !closing && u != null
                        && (u.startsWith("http://") || u.startsWith("https://"))) {
                    Store.addHistory(BrowserActivity.this, accId, v.getTitle(), u);
                }
            }
        });

        w.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView v, String ttl) {
                if (ttl != null && !ttl.isEmpty() && !ttl.equals("about:blank")) {
                    t.title = ttl;
                    rebuildTabs();
                }
            }

            // Upload buttons on websites: opens the phone's gallery / file picker
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try {
                    Intent pick = params.createIntent();
                    if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }
                    startActivityForResult(Intent.createChooser(pick, "Choose file"), REQ_FILE);
                } catch (Exception e) {
                    fileCb = null;
                    cb.onReceiveValue(null);
                    Toast.makeText(BrowserActivity.this, "No file picker found", Toast.LENGTH_SHORT).show();
                }
                return true;
            }

            // Full screen video
            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                if (fullView != null) {
                    cb.onCustomViewHidden();
                    return;
                }
                fullView = view;
                fullCb = cb;
                view.setBackgroundColor(0xFF000000);
                ((ViewGroup) getWindow().getDecorView()).addView(view, new FrameLayout.LayoutParams(-1, -1));
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }

            @Override
            public void onHideCustomView() {
                exitFullScreen();
            }

            @Override
            public void onReceivedIcon(WebView v, Bitmap icon) {
                t.icon = icon;
                if (t.pinUrl != null) rebuildTabs();
            }

            @Override
            public void onProgressChanged(WebView v, int p) {
                if (t != cur) return;
                progress.setProgress(p);
                progress.setVisibility(p >= 100 ? View.INVISIBLE : View.VISIBLE);
            }

            @Override
            public boolean onCreateWindow(WebView v, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                if (tabs.size() >= MAX_TABS) {
                    Toast.makeText(BrowserActivity.this, "Up to " + MAX_TABS + " tabs", Toast.LENGTH_SHORT).show();
                    return false;
                }
                Tab nt = newTab(null, true);
                WebView.WebViewTransport tr = (WebView.WebViewTransport) resultMsg.obj;
                tr.setWebView(nt.web);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public void onCloseWindow(WebView v) {
                for (final Tab x : tabs) {
                    if (x.web == v) {
                        new Handler(Looper.getMainLooper()).post(() -> closeTab(x));
                        break;
                    }
                }
            }
        });

        // press and hold on a link or image for options
        w.setOnLongClickListener(v -> {
            WebView.HitTestResult r = w.getHitTestResult();
            int type = r.getType();
            final String extra = r.getExtra();
            if (type == WebView.HitTestResult.SRC_ANCHOR_TYPE
                    || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
                Message msg = new Handler(Looper.getMainLooper()) {
                    @Override
                    public void handleMessage(Message m) {
                        String u = m.getData().getString("url");
                        if (u == null || u.isEmpty()) u = extra;
                        if (u != null) linkMenu(w, u, false);
                    }
                }.obtainMessage();
                w.requestFocusNodeHref(msg);
                return true;
            }
            if (type == WebView.HitTestResult.IMAGE_TYPE && extra != null) {
                linkMenu(w, extra, true);
                return true;
            }
            return false;
        });

        tabs.add(t);
        if (select) selectTab(t);
        else rebuildTabs();
        if (firstUrl != null) w.loadUrl(firstUrl);
        return t;
    }

    private void selectTab(Tab t) {
        cur = t;
        content.removeAllViews();
        if (t.web.getParent() != null) ((ViewGroup) t.web.getParent()).removeView(t.web);
        content.addView(t.web, new FrameLayout.LayoutParams(-1, -1));
        String u = t.web.getUrl();
        url.setText(u == null || u.equals("about:blank") ? "" : u);
        progress.setVisibility(View.INVISIBLE);
        if (findBar.getVisibility() == View.VISIBLE) closeFind();
        rebuildTabs();
        updateNav();
    }

    private void closeTab(Tab t) {
        int i = tabs.indexOf(t);
        if (i < 0) return;
        tabs.remove(t);
        if (t.web.getParent() != null) ((ViewGroup) t.web.getParent()).removeView(t.web);
        t.web.destroy();
        if (tabs.isEmpty()) {
            newTab("https://www.google.com", true);
            return;
        }
        if (t == cur) selectTab(tabs.get(Math.min(i, tabs.size() - 1)));
        else rebuildTabs();
    }

    private void rebuildTabs() {
        tabRow.removeAllViews();
        for (final Tab t : tabs) {
            if (t.pinUrl != null) continue;
            boolean sel = t == cur;
            LinearLayout chip = new LinearLayout(this);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackground(sel
                    ? Ui.gradient(this, Ui.ACCENT, Ui.ACCENT_B, 18)
                    : Ui.card(this, Ui.PANEL2, 18));
            chip.setPadding(dp(14), dp(7), dp(4), dp(7));
            TextView lbl = Ui.tv(this, shorten(t.title, 14), 13, sel ? Ui.ON_ACCENT : Ui.FG, false);
            lbl.setSingleLine(true);
            TextView x = Ui.tv(this, "\u00D7", 18, sel ? Ui.ON_ACCENT : Ui.MUTED, false);
            x.setPadding(dp(10), 0, dp(10), 0);
            chip.addView(lbl);
            chip.addView(x);
            chip.setOnClickListener(v -> selectTab(t));
            x.setOnClickListener(v -> closeTab(t));
            tabRow.addView(chip, Ui.lp(this, -2, -2, 0f, 0, 0, 6, 0));
        }
        pinRow.removeAllViews();
        for (final JSONObject pin : pins) pinRow.addView(pinChip(pin), Ui.lp(this, -2, -2, 0f, 0, 0, 6, 0));
        pinScroll.setVisibility(pins.isEmpty() ? View.GONE : View.VISIBLE);
        pinBtn.setColorFilter(cur != null && cur.pinUrl != null ? Ui.ACCENT : Ui.FG);
    }

    // ---------- pinned sites ----------
    private String pinLabel(JSONObject pin) {
        String t = pin.optString("title");
        if (!t.isEmpty()) return t;
        String h = Uri.parse(pin.optString("url")).getHost();
        return h == null ? pin.optString("url") : h.replaceFirst("^www\\.", "");
    }

    private Tab findPinTab(String u) {
        for (Tab t : tabs) if (u.equals(t.pinUrl)) return t;
        return null;
    }

    private View pinChip(final JSONObject pin) {
        final String u = pin.optString("url");
        final Tab t = findPinTab(u);
        boolean sel = t != null && t == cur;
        LinearLayout chip = new LinearLayout(this);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(sel ? Ui.gradient(this, Ui.ACCENT, Ui.ACCENT_B, 16) : Ui.card(this, Ui.PANEL2, 16));
        chip.setPadding(dp(8), dp(6), dp(13), dp(6));
        if (t != null && t.icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(t.icon);
            chip.addView(iv, new LinearLayout.LayoutParams(dp(22), dp(22)));
        } else {
            chip.addView(Ui.avatar(this, pinLabel(pin), u, 22));
        }
        TextView lbl = Ui.tv(this, shorten(pinLabel(pin), 12), 12, sel ? Ui.ON_ACCENT : (t != null ? Ui.FG : Ui.MUTED), true);
        lbl.setSingleLine(true);
        lbl.setPadding(dp(7), 0, 0, 0);
        chip.addView(lbl);
        chip.setOnClickListener(v -> openPin(pin));
        chip.setOnLongClickListener(v -> {
            pinMenu(pin);
            return true;
        });
        return chip;
    }

    private void openPin(JSONObject pin) {
        String u = pin.optString("url");
        Tab t = findPinTab(u);
        if (t != null) {
            selectTab(t);
            return;
        }
        if (tabs.size() >= MAX_TABS) {
            Toast.makeText(this, "Up to " + MAX_TABS + " tabs. Close one first.", Toast.LENGTH_SHORT).show();
            return;
        }
        newTab(u, true, u);
    }

    private void pinMenu(final JSONObject pin) {
        final String u = pin.optString("url");
        final Tab t = findPinTab(u);
        final List<String> items = new ArrayList<>();
        items.add("Open");
        if (t != null) items.add("Close tab (stays pinned)");
        items.add("Unpin");
        final int last = items.size() - 1;
        Ui.menu(this, shorten(pinLabel(pin), 40), items.toArray(new String[0]), last, i -> {
            if (i == 0) openPin(pin);
            else if (i == last) unpin(u);
            else if (t != null) closeTab(t);
        });
    }

    private void togglePin() {
        if (cur == null || !Store.validId(accId)) return;
        if (cur.pinUrl != null) {
            unpin(cur.pinUrl);
            return;
        }
        String u = cur.web.getUrl();
        if (u == null || !(u.startsWith("http://") || u.startsWith("https://"))) {
            Toast.makeText(this, "Open a page first", Toast.LENGTH_SHORT).show();
            return;
        }
        for (JSONObject p : pins) {
            if (u.equals(p.optString("url"))) {
                Toast.makeText(this, "Already pinned", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        try {
            JSONObject o = new JSONObject();
            o.put("url", u);
            o.put("title", "New tab".equals(cur.title) ? "" : cur.title);
            pins.add(o);
            Store.savePins(this, accId, pins);
            cur.pinUrl = u;
            rebuildTabs();
            Toast.makeText(this, "Pinned", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't pin: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void unpin(String u) {
        for (int i = pins.size() - 1; i >= 0; i--) {
            if (u.equals(pins.get(i).optString("url"))) pins.remove(i);
        }
        Store.savePins(this, accId, pins);
        for (Tab t : tabs) if (u.equals(t.pinUrl)) t.pinUrl = null;
        rebuildTabs();
        Toast.makeText(this, "Unpinned", Toast.LENGTH_SHORT).show();
    }

    private String shorten(String s, int n) {
        if (s == null) return "";
        return s.length() > n ? s.substring(0, n - 1) + "\u2026" : s;
    }

    // ---------- link / image menu ----------
    private void linkMenu(final WebView from, final String link, final boolean image) {
        if (!(link.startsWith("http://") || link.startsWith("https://"))) return;
        String[] items = image
                ? new String[]{"Open image in new tab", "Copy image link"}
                : new String[]{"Open in new tab", "Open in background tab", "Open here", "Copy link"};
        Ui.menu(this, shorten(link, 50), items, -1, which -> {
            if (image) {
                if (which == 0) openInNewTab(link, true);
                else copyLink(link);
            } else {
                if (which == 0) openInNewTab(link, true);
                else if (which == 1) openInNewTab(link, false);
                else if (which == 2) from.loadUrl(link);
                else copyLink(link);
            }
        });
    }

    private void openInNewTab(String link, boolean select) {
        if (tabs.size() >= MAX_TABS) {
            Toast.makeText(this, "Up to " + MAX_TABS + " tabs", Toast.LENGTH_SHORT).show();
            return;
        }
        newTab(link, select);
        if (!select) Toast.makeText(this, "Opening in a background tab", Toast.LENGTH_SHORT).show();
    }

    private void copyLink(String link) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("link", link));
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
    }

    // ---------- bottom bar, menu, downloads ----------
    private ImageView navKey(LinearLayout nav, int res, String label, View.OnClickListener l) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setColorFilter(Ui.FG);
        v.setContentDescription(label);
        v.setPadding(0, dp(11), 0, dp(11));
        v.setBackground(Ui.ripple(this, Ui.rounded(this, 0, 14), 14));
        v.setOnClickListener(l);
        nav.addView(v, new LinearLayout.LayoutParams(0, dp(46), 1f));
        return v;
    }

    private TextView textKey(String label, View.OnClickListener l) {
        TextView t = Ui.tv(this, label, 20, Ui.FG, false);
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        t.setOnClickListener(l);
        return t;
    }

    private void updateNav() {
        if (cur == null || backBtn == null) return;
        backBtn.setAlpha(cur.web.canGoBack() ? 1f : 0.3f);
        fwdBtn.setAlpha(cur.web.canGoForward() ? 1f : 0.3f);
    }

    private void closeFind() {
        findText.setText("");
        findCount.setText("");
        findBar.setVisibility(View.GONE);
        for (Tab t : tabs) t.web.clearMatches();
    }

    private void moreMenu() {
        if (cur == null) return;
        final Tab t = cur;
        String[] items = {"Find in page", t.desktop ? "Mobile site" : "Desktop site",
                "Share link", "Copy link", "Downloads"};
        Ui.menu(this, shorten(t.title, 30), items, -1, i -> {
            String u = t.web.getUrl();
            if (i == 0) {
                findBar.setVisibility(View.VISIBLE);
                findText.requestFocus();
            } else if (i == 1) {
                t.desktop = !t.desktop;
                t.web.getSettings().setUserAgentString(t.desktop
                        ? t.mobileUa.replaceFirst("\\(Linux;[^)]*\\)", "(X11; Linux x86_64)").replace(" Mobile", "")
                        : t.mobileUa);
                t.web.reload();
            } else if (i == 4) {
                try {
                    startActivity(new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS));
                } catch (Exception e) {
                    Toast.makeText(this, "No downloads app found", Toast.LENGTH_SHORT).show();
                }
            } else if (u != null) {
                if (i == 3) copyLink(u);
                else startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                        .setType("text/plain").putExtra(Intent.EXTRA_TEXT, u), "Share link"));
            }
        });
    }

    private void askDownload(final String link, final String ua, String disposition, final String mime, long len) {
        if (!(link.startsWith("http://") || link.startsWith("https://"))) {
            Toast.makeText(this, "This kind of download isn't supported", Toast.LENGTH_LONG).show();
            return;
        }
        final String name = android.webkit.URLUtil.guessFileName(link, disposition, mime);
        Ui.confirm(this, "Download file?", name + (len > 0 ? "\n" + Ui.size(len) : ""), "Download", false, () -> {
            try {
                android.app.DownloadManager.Request r = new android.app.DownloadManager.Request(Uri.parse(link));
                String cookie = CookieManager.getInstance().getCookie(link);
                if (cookie != null) r.addRequestHeader("Cookie", cookie);
                r.addRequestHeader("User-Agent", ua);
                r.setMimeType(mime);
                r.setTitle(name);
                r.setNotificationVisibility(
                        android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                String dir = android.os.Environment.DIRECTORY_DOWNLOADS;
                if (android.os.Build.VERSION.SDK_INT >= 29) r.setDestinationInExternalPublicDir(dir, name);
                else r.setDestinationInExternalFilesDir(this, dir, name);
                ((android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
                Toast.makeText(this, "Downloading\u2026", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Couldn't download: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void exitFullScreen() {
        if (fullView == null) return;
        ((ViewGroup) getWindow().getDecorView()).removeView(fullView);
        fullView = null;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        if (fullCb != null) fullCb.onCustomViewHidden();
        fullCb = null;
    }

    @Override
    protected void onStart() {
        super.onStart();
        Lock.guard(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        Lock.paused(this);
    }

    // ---------- navigation / close ----------
    private void goUrl() {
        String u = url.getText().toString().trim();
        if (u.isEmpty() || cur == null) return;
        if (!u.contains("://")) {
            u = u.contains(" ") || !u.contains(".")
                    ? "https://www.google.com/search?q=" + android.net.Uri.encode(u)
                    : "https://" + u;
        }
        cur.web.loadUrl(u);
    }

    private void closeAndSave() {
        if (closing) return;
        closing = true;
        Toast.makeText(this, "Saving\u2026", Toast.LENGTH_SHORT).show();
        for (Tab t : tabs) {
            t.web.stopLoading();
            t.web.loadUrl("about:blank");
        }
        CookieManager.getInstance().flush();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            CookieManager.getInstance().flush();
            finish();
        }, 1500);
    }

    @Override
    public void onBackPressed() {
        if (fullView != null) {
            exitFullScreen();
        } else if (findBar.getVisibility() == View.VISIBLE) {
            closeFind();
        } else if (cur != null && cur.web.canGoBack()) {
            cur.web.goBack();
        } else if (tabs.size() > 1) {
            if (cur.pinUrl != null) {
                Tab alt = null;
                for (Tab t : tabs) if (t != cur && t.pinUrl == null) { alt = t; break; }
                if (alt == null) for (Tab t : tabs) if (t != cur) { alt = t; break; }
                selectTab(alt);
            } else {
                closeTab(cur);
            }
        } else {
            Toast.makeText(this, "Use \"Save & close\" to exit", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_FILE || fileCb == null) return;
        Uri[] result = null;
        if (res == RESULT_OK && data != null) {
            ClipData many = data.getClipData();
            if (many != null && many.getItemCount() > 0) {
                result = new Uri[many.getItemCount()];
                for (int i = 0; i < result.length; i++) result[i] = many.getItemAt(i).getUri();
            } else {
                result = WebChromeClient.FileChooserParams.parseResult(res, data);
            }
        }
        fileCb.onReceiveValue(result);
        fileCb = null;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (fileCb != null) {
            fileCb.onReceiveValue(null);
            fileCb = null;
        }
        try {
            CookieManager.getInstance().flush();
        } catch (Exception ignored) {
        }
        // Kill this process so every web file is released; the main app then saves the session
        Process.killProcess(Process.myPid());
    }
}
