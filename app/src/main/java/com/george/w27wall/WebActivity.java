package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * «В интернете»: обычный браузер внутри приложения. Человек сам ходит по сайтам с обоями;
 * когда на странице открыта большая картинка (или он подержал палец на картинке) — снизу кнопка
 * «Поставить как обои». Картинку скачивает он сам, для себя — приложение ничего не подбирает и не хранит.
 */
public class WebActivity extends Activity {

    static final int REQ = 91;

    private WebView web;
    private TextView addr, setBtn;
    private View bar;
    private String found;                      // адрес крупной картинки на странице
    private final Handler ui = new Handler(Looper.getMainLooper());

    // Самая крупная видимая картинка на странице (на Wallhaven — сама обоина на её странице)
    private static final String FIND_JS = "(function(){var b=null,bs=0;var im=document.images;"
            + "for(var i=0;i<im.length;i++){var e=im[i];var w=e.naturalWidth,h=e.naturalHeight;if(w<900||h<900)continue;"
            + "var r=e.getBoundingClientRect();if(r.width<innerWidth*0.5)continue;if(r.bottom<0||r.top>innerHeight)continue;"
            + "var s=r.width*r.height;if(s>bs){bs=s;b=e;}}"
            + "return b?JSON.stringify({src:b.currentSrc||b.src,w:b.naturalWidth,h:b.naturalHeight}):'';})()";

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (web != null) web.evaluateJavascript(FIND_JS, v -> onFound(v));
            ui.postDelayed(this, 1200);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        root.setFitsSystemWindows(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // Верх: закрыть, назад, адрес
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Glass.dp(this, 10), Glass.dp(this, 8), Glass.dp(this, 10), Glass.dp(this, 8));
        View close = Glass.circle(this, R.drawable.ic_close, 40);
        close.setOnClickListener(v -> finish());
        top.addView(close);
        View back = Glass.circle(this, R.drawable.ic_back, 40);
        ((LinearLayout.LayoutParams) back.getLayoutParams()).leftMargin = Glass.dp(this, 8);
        back.setOnClickListener(v -> { if (web.canGoBack()) web.goBack(); });
        top.addView(back);
        addr = Glass.text(this, "", 13, Glass.TEXT_2, false);
        addr.setSingleLine(true);
        addr.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addr.setPadding(Glass.dp(this, 12), 0, 0, 0);
        top.addView(addr, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(top);
        bar = new View(this);
        bar.setBackgroundColor(0xCCFFFFFF);
        bar.setPivotX(0);
        bar.setScaleX(0f);
        col.addView(bar, new LinearLayout.LayoutParams(-1, Glass.dp(this, 2)));

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setBuiltInZoomControls(true);
        ws.setDisplayZoomControls(false);
        ws.setMediaPlaybackRequiresUserGesture(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String s = r.getUrl().getScheme();
                return !("http".equals(s) || "https".equals(s));     // приложения/магазины по ссылкам не открываем
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap f) { showAddr(url); hideSet(); }
            @Override public void onPageFinished(WebView v, String url) { showAddr(url); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                bar.animate().scaleX(p / 100f).alpha(p >= 100 ? 0f : 1f).setDuration(150).start();
            }
        });
        // Подержать палец на картинке — поставить именно её
        web.setOnLongClickListener(v -> {
            WebView.HitTestResult h = web.getHitTestResult();
            int t = h.getType();
            if ((t == WebView.HitTestResult.IMAGE_TYPE || t == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)
                    && h.getExtra() != null && h.getExtra().startsWith("http")) {
                askSet(h.getExtra());
                return true;
            }
            return false;
        });
        col.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));

        setBtn = Glass.pill(this, L.t("Поставить как обои"), true);
        setBtn.setVisibility(View.GONE);
        setBtn.setOnClickListener(v -> { if (found != null) askSet(found); });
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        sl.bottomMargin = Glass.dp(this, 28);
        root.addView(setBtn, sl);

        setContentView(root);
        String url = getIntent().getStringExtra("url");
        web.loadUrl(url != null ? url : "https://wallhaven.cc/");
    }

    private void showAddr(String url) {
        try { String h = android.net.Uri.parse(url).getHost(); addr.setText(h != null ? h.replaceFirst("^www\\.", "") : url); }
        catch (Throwable e) { addr.setText(url); }
    }

    private void onFound(String v) {
        String src = null;
        String label = L.t("Поставить как обои");
        try {
            if (v != null && v.length() > 2 && !v.equals("\"\"") && !v.equals("null")) {
                JSONObject o = new JSONObject(new JSONObject("{\"x\":" + v + "}").getString("x"));
                src = o.optString("src", null);
                if (src != null && !src.startsWith("http")) src = null;
                if (src != null) label += " · " + o.optInt("w") + "×" + o.optInt("h");
            }
        } catch (Throwable ignored) { }
        found = src;
        if (src == null) { hideSet(); return; }
        setBtn.setText(label);
        if (setBtn.getVisibility() != View.VISIBLE) {
            setBtn.setVisibility(View.VISIBLE);
            setBtn.setAlpha(0f);
            setBtn.setTranslationY(Glass.dp(this, 16));
            setBtn.animate().alpha(1f).translationY(0).setDuration(220).start();
        }
    }

    private void hideSet() {
        found = null;
        if (setBtn.getVisibility() == View.VISIBLE)
            setBtn.animate().alpha(0f).translationY(Glass.dp(this, 16)).setDuration(180)
                    .withEndAction(() -> { if (found == null) setBtn.setVisibility(View.GONE); }).start();
    }

    private void askSet(String url) {
        Glass.sheet(this, L.t("Поставить эту картинку?"),
                L.t("Картинка скачается в «Мои обои». Она принадлежит её автору — ставьте её для себя."),
                new String[]{L.t("Применить"), L.t("В «Мои обои»"), L.t("Отмена")}, i -> {
                    if (i == 0 || i == 1) download(url, i == 0);
                });
    }

    private void download(String url, boolean apply) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = Glass.sheetBox(this);
        box.addView(Glass.title(this, L.t("Скачиваем…"), 20));
        TextView pct = Glass.text(this, "0%", 14, Glass.TEXT_2, false);
        pct.setPadding(0, Glass.dp(this, 8), 0, 0);
        box.addView(pct);
        d.setCancelable(false);
        Glass.showSheet(this, d, box);
        String host = addr.getText().toString();
        Bg.run(() -> {
            java.io.File file = null;
            String error = L.t("Сайт не отдал картинку. Откройте её крупнее и попробуйте ещё раз.");
            try { file = MediaImport.download(this, url, p -> runOnUiThread(() -> pct.setText(p + "%"))); }
            catch (Exception ex) { if (ex instanceof ImportFiles.Failure) error = MediaImport.message(ex); }
            java.io.File f = file;
            String failure = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) { if (f != null) f.delete(); return; }
                d.dismiss();
                if (f == null || f.length() <= 10_000) {
                    if (f != null) f.delete();
                    Glass.sheet(this, L.t("Не получилось"), failure, new String[]{L.t("Закрыть")}, null);
                    return;
                }
                setResult(RESULT_OK, new Intent().putExtra("importToken", f.getName()).putExtra("apply", apply)
                        .putExtra("name", L.t("Интернет · ") + host));
                finish();
            });
        });
    }

    @Override protected void onResume() { super.onResume(); web.onResume(); ui.postDelayed(poll, 800); }
    @Override protected void onPause() { ui.removeCallbacks(poll); web.onPause(); super.onPause(); }
    @Override protected void onDestroy() { if (web != null) { web.destroy(); web = null; } super.onDestroy(); }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
