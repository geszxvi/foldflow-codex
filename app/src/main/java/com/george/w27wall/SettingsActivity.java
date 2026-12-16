package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.List;

/** Главный экран: вкладки «Экраны», «Мои обои», «Настройки». Дизайн-система Chrome (см. Glass). */

/** Главный экран: вкладки «Экраны», «Мои обои», «Каталог», «Настройки». Части — в ScreensPart, LibraryPart, SettingsPart. */
public class SettingsActivity extends SettingsPart {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new FxPrefs(Store.prefs(this), () -> "settings".equals(tab)&&"effects".equals(sub)&&effectFocus!=null?effectFocus:here);     // эффекты — свои для экрана, если так настроено
        lastDpi = getResources().getConfiguration().densityDpi;
        if (!isInMultiWindowMode()) {                       // настоящие пропорции — сразу, ещё до первой страницы
            Rect wb = getWindowManager().getCurrentWindowMetrics().getBounds();
            Store.rememberAspect(this, wb.width(), wb.height());
        }
        Store.primeAspects(this);
        if (prefs.contains("sync")) prefs.edit().remove("sync").apply();   // настройка убрана
        if (prefs.contains("colors_test")) prefs.edit().remove("colors_test").apply();   // проверка убрана
        if (!prefs.getBoolean("origin_keys", false)) {     // отпечатки для уже сохранённых обоев — чтобы и их не дублировать
            prefs.edit().putBoolean("origin_keys", true).apply();
            Bg.run(() -> {
                java.util.List<Lib.Item> all = Lib.all(getApplicationContext());
                for (Lib.Item it : all) {
                    if (!it.origin.isEmpty() || it.base == null) continue;
                    String k = Lib.fileKey(Lib.source(getApplicationContext(), it, it.base));
                    if (k.isEmpty()) continue;
                    Lib.Item cur = Lib.get(getApplicationContext(), it.id);
                    if (cur == null) continue;
                    cur.origin = k;
                    Lib.put(getApplicationContext(), cur);
                }
            });
        }
        Bg.run(() -> {                                   // повторы в «Моих обоях» склеиваются при каждом запуске
            if (Lib.dedupe(getApplicationContext()) > 0) runOnUiThread(() -> { if (!isFinishing()) build(); });
            PairLaunch.refresh(getApplicationContext());
        });
        if (!prefs.getBoolean("thumbs_gone", false)) {   // обложки опыта с Android 16 больше не нужны
            UnfoldWallpaperService.decoder().execute(() -> EditorThumb.cleanup(getApplicationContext()));
            prefs.edit().putBoolean("thumbs_gone", true).apply();
        }
        Glass.edgeToEdge(this);
        if (savedInstanceState == null) handleShare(getIntent());
        if (savedInstanceState != null) {
            tab = savedInstanceState.getString("tab", tab);
            sub = savedInstanceState.getString("sub");
            libQuery=savedInstanceState.getString("libQuery","");effectFocus=savedInstanceState.getString("effectFocus");
            addFor = savedInstanceState.getString("addFor");
            applyAfterCrop = savedInstanceState.getString("applyAfterCrop");
            autoCompanion = savedInstanceState.getString("autoCompanion");
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShare(intent);
    }

    static final String ACTION_IMPORT_FILE = "com.george.w27wall.IMPORT_FILE";

    /** «Поделиться → Fold Flow 2» из галереи, браузера, Telegram и т. д. и файлы из онлайн-каталога. */

    /** Файл из каталога: в «Мои обои» (обычный путь с обрезкой) или сразу в окно «Применить». */
    static final int REQ_PICK_AI = 42;
    java.util.function.Consumer<Uri> pickImageDone;

    /** Обои уже есть: «Применить» — открыть их окно применения, иначе просто сказать, где они. */
    void openExisting(Lib.Item it, boolean applyNow) {
        if (applyNow) {
            Intent x = new Intent(this, ApplyActivity.class);
            x.putExtra("item", it.id);
            startActivityForResult(x, REQ_APPLY_ITEM);
        } else {
            android.widget.Toast.makeText(this, L.t("Эти обои уже есть в «Моих обоях»"), android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    void importFile(String path, boolean video, boolean applyNow, String name, String tag) {
        if (!applyNow) {
            tab = "library";
            sub = null;
            if (dock != null && dock.getActive() != tabIndex(tab)) switchTab(tab); else build();
        }
        Dialog wait = Glass.sheet(this, L.t("Добавляем обои…"), null, new String[]{}, null);
        Bg.run(() -> {
            java.io.File f = new java.io.File(path);
            // те же обои уже есть в «Моих обоях» — не создаём копию, открываем их
            String key = Lib.fileKey(f);
            Lib.Item same = Lib.byOrigin(this, key);
            if (same != null) {
                f.delete();
                runOnUiThread(() -> { wait.dismiss(); openExisting(same, applyNow); });
                return;
            }
            Lib.Item it = Lib.newItem(name != null ? name : L.t("Мои обои ") + (Lib.all(this).size() + 1));
            if (tag != null) it.tag = tag;
            it.origin = key;
            Lib.Slot base = null;
            try (java.io.InputStream in = new java.io.FileInputStream(f)) {
                base = Lib.importStream(this, it, in, video, video ? "mp4" : "jpg");
            } catch (Throwable e) { Store.log(this, L.t("импорт из каталога: ") + e.getMessage()); }
            f.delete();
            Lib.Slot fb = base;
            runOnUiThread(() -> {
                wait.dismiss();
                if (!applyNow || fb == null) { afterImport(it, fb); return; }
                it.base = fb;
                Lib.put(this, it);
                Intent x = new Intent(this, ApplyActivity.class);
                x.putExtra("item", it.id);
                x.putExtra("fresh", true);
                startActivityForResult(x, REQ_APPLY_ITEM);
            });
        });
    }

    void handleShare(Intent intent) {
        if (intent != null && ACTION_IMPORT_FILE.equals(intent.getAction())) {
            String path = intent.getStringExtra("path");
            boolean video = intent.getBooleanExtra("video", false);
            intent.setAction(Intent.ACTION_MAIN);
            if (path == null) return;
            getWindow().getDecorView().post(() -> importFile(path, video, false, null, null));
            return;
        }
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        Uri u = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        intent.setAction(Intent.ACTION_MAIN);          // не обрабатывать повторно при повороте
        if (u == null) return;
        tab = "library";
        sub = null;
        getWindow().getDecorView().post(() -> { build(); importAndCrop(u); });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if(catalogPane!=null)catalogPane.savePosition();
        out.putString("libQuery",libQuery);
        out.putString("effectFocus",effectFocus);
        out.putString("tab", tab);
        out.putString("sub", sub);
        out.putString("addFor", addFor);
        out.putString("applyAfterCrop", applyAfterCrop);
        out.putString("autoCompanion", autoCompanion);
    }

    String builtSig;

    /** Всё, от чего зависит содержимое страницы: если ничего не поменялось, пересобирать незачем. */
    String pageSig() {
        StringBuilder b = new StringBuilder();
        b.append(tab).append('|').append(sub).append('|').append(here).append('|').append(selecting)
                .append('|').append(prefs.getLong("library_rev", 0)).append('|').append(prefs.getString("history", ""));
        for (String sc : new String[]{Store.COVER, Store.INNER})
            b.append('|').append(prefs.getString(Store.activeKey(sc), "")).append(',').append(prefs.getString(Store.lockKey(sc), ""))
                    .append(',').append(prefs.getBoolean(Store.installedKey(sc), false));
        b.append("|L").append(Store.lockIsOurs(this));
        if ("library".equals(tab)) b.append("|r").append(System.currentTimeMillis() / 1_800_000L);
        if ("library".equals(tab)) b.append("|p").append(photosAllowed());          // дали доступ к фото в настройках   // рекомендуемое — раз в 30 минут
        b.append('|').append(getResources().getConfiguration().fontScale).append('|').append(getResources().getDisplayMetrics().widthPixels);
        return b.toString();
    }

    @Override
    protected void onPause() {
        W27App.where = "";
        W27App.ev("приложение свёрнуто");
        super.onPause();
        uiResumed = false;
        try { unregisterReceiver(powerWatch); } catch (Throwable ignored) { }
    }

    private boolean lastSaving;
    private android.app.Dialog foldSheet;           // подсказка «сложите/раскройте телефон» — закрыть при смене экрана

    /** Заряд или энергосбережение изменились, пока приложение открыто — обновить значок паузы у искр. */
    private final android.content.BroadcastReceiver powerWatch = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, Intent i) {
            boolean s = Store.saving(SettingsActivity.this, prefs);
            if (s == lastSaving) return;
            if("screens".equals(tab))build();
            lastSaving = s;
            if (fxPaints != null) for (Runnable r : fxPaints) r.run();
        }
    };

    private int lastDpi;

    /**
     * Сложили или раскрыли телефон: экран не пересоздаётся, а перестраивается под новый размер —
     * вкладка, прокрутка и открытые окна сохраняются.
     */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration nc) {
        super.onConfigurationChanged(nc);
        W27App.ev("смена экрана приложения: " + nc.screenWidthDp + "×" + nc.screenHeightDp + " dp");
        if (lastDpi != 0 && nc.densityDpi != lastDpi) { recreate(); return; }   // другая плотность — проще пересоздать
        lastDpi = nc.densityDpi;
        String byDisplay = Store.screenFor(getDisplay());
        Rect b = getWindowManager().getCurrentWindowMetrics().getBounds();
        String was = here;
        here = byDisplay != null ? byDisplay : Store.screenFor(b.width(), b.height());
        if (!isInMultiWindowMode()) Store.rememberAspect(this, b.width(), b.height());
        Store.log(this, "экран сменился: " + was + " → " + here + " · " + b.width() + "×" + b.height());
        // «Закройте/раскройте телефон» — уже сделано: подсказка больше не нужна
        if (!here.equals(was) && foldSheet != null) { try { foldSheet.dismiss(); } catch (Throwable ignored) { } foldSheet = null; }
        build();
        builtSig = pageSig();
        if (onScreenChange != null) getWindow().getDecorView().post(() -> { if (onScreenChange != null) onScreenChange.run(); });
        // второй шаг установки — как при возврате в приложение
        if (here.equals(prefs.getString(Store.KEY_PENDING_APPLY, null)) || here.equals(prefs.getString(Tone.PENDING, null)))
            getWindow().getDecorView().postDelayed(this::onResumeChecks, 400);
    }

    @Override
    protected void onResume() {
        W27App.where = "открыто, вкладка " + tab;
        W27App.ev("приложение открыто, вкладка " + tab);
        super.onResume();
        uiResumed = true;
        lastSaving = Store.saving(this, prefs);
        android.content.IntentFilter pf = new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        pf.addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        try { registerReceiver(powerWatch, pf, android.content.Context.RECEIVER_NOT_EXPORTED); } catch (Throwable ignored) { }
        if (fxPaints != null) for (Runnable r : fxPaints) r.run();
        // Экран определяем по самому дисплею, а не по окну: в режиме «два приложения» окно узкое,
        // и раньше приложение путало внутренний экран с внешним
        String byDisplay = Store.screenFor(getDisplay());
        Rect b = getWindowManager().getCurrentWindowMetrics().getBounds();
        here = byDisplay != null ? byDisplay : Store.screenFor(b.width(), b.height());
        if (!isInMultiWindowMode()) Store.rememberAspect(this, b.width(), b.height());
        dropBuiltin();
        // Возврат на тот же экран без изменений (например, «Назад» из обоев) — страницу не пересобираем:
        // раньше каждая пересборка заново создавала все превью, плеер подборки дня и сферы
        String sig = pageSig();
        if (currentPage == null || currentPage.getParent() == null || !sig.equals(builtSig)) build();
        builtSig = sig;

        refreshUpdateBadge();
        autoCheckUpdate();
        String crash = prefs.getString("last_crash", null);
        java.io.File frz = new java.io.File(getFilesDir(), "freeze.txt");
        if (crash == null && frz.exists()) {
            try { crash = new String(java.nio.file.Files.readAllBytes(frz.toPath()), "UTF-8"); } catch (Throwable ignored) { }
            frz.delete();
        }
        if (crash != null) {
            prefs.edit().remove("last_crash").apply();
            Store.log(this, L.t("ПАДЕНИЕ ") + crash);
            String report = "Fold Flow 2 " + Updater.installedName(this) + " · Android " + android.os.Build.VERSION.RELEASE
                    + " · " + android.os.Build.MODEL + "\n" + crash;
            getWindow().getDecorView().postDelayed(() -> Glass.sheet(this, L.t("Приложение закрылось с ошибкой"),
                    L.t("Отчёт готов — скопируйте или отправьте его, так причину можно найти точно."),
                    new String[]{L.t("Скопировать отчёт"), L.t("Отправить…"), L.t("Закрыть")}, i -> {
                        if (i == 0) {
                            android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText(L.t("Fold Flow 2 отчёт"), report));
                            Toast.makeText(this, L.t("Отчёт скопирован"), Toast.LENGTH_SHORT).show();
                        } else if (i == 1) {
                            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report);
                            startActivity(Intent.createChooser(send, L.t("Отправить отчёт")));
                        }
                    }), 600);
        }

        if (pendingUpdate != null && getPackageManager().canRequestPackageInstalls()) {
            Updater.Info u = pendingUpdate;
            pendingUpdate = null;
            startUpdate(u);
        }

        // Проверяем по-настоящему: работают ли наши обои на этом экране прямо сейчас
        String checkFor = here;
        getWindow().getDecorView().postDelayed(() -> {
            if (!checkFor.equals(here) || isFinishing()) return;
            // После обновления приложения обои перезапускаются не сразу — поэтому «не установлены»
            // ставим, только если система прямо говорит, что стоят чужие обои
            boolean live = UnfoldWallpaperService.runningOn(here) || ourWallpaperActive();
            if (isInMultiWindowMode() && !live) return;
            if (live != installed(here)) {
                prefs.edit().putBoolean(Store.installedKey(here), live).apply();
                Store.log(this, L.t("проверка ") + here + L.t(": обои ") + (live ? L.t("работают") : L.t("не установлены")));
                build();
            }
        }, 900);

        onResumeChecks();
    }

    /** Отложенные шаги установки для этого экрана (второй экран, цвет текста). */
    void onResumeChecks() {
        // Цвет текста: второй экран ждёт смены варианта обоев
        if (here.equals(prefs.getString(Tone.PENDING, null))) {
            prefs.edit().remove(Tone.PENDING).apply();
            Boolean now = Tone.lightOn(this, here);
            if (now == null || now != prefs.getBoolean(Tone.KEY, false)) {
                Store.log(this, "цвет текста: второй экран (" + here + ") — открываю установку");
                getWindow().getDecorView().postDelayed(this::launchPicker, 350);
            }
        }

        // Второй шаг установки: телефон сложили/раскрыли
        if (here.equals(prefs.getString(Store.KEY_PENDING_APPLY, null))) {
            prefs.edit().remove(Store.KEY_PENDING_APPLY).apply();
            if (!installed(here)) getWindow().getDecorView().postDelayed(this::launchPicker, 350);
        }
    }

    boolean installed(String screen) { return prefs.getBoolean(Store.installedKey(screen), false); }

    // ---------- старые встроенные пары ----------

    /** Встроенных обоев больше нет: человек сам выбирает в каталоге. Старые встроенные пары удаляются. */
    void dropBuiltin() {
        if (prefs.getBoolean("builtin_gone", false)) return;
        Bg.run(() -> {
            android.content.SharedPreferences.Editor e = prefs.edit();
            for (Lib.Item it : Lib.all(this)) {
                if (!"builtin".equals(it.tag) && (it.name == null || !it.name.startsWith("W27 ·"))) continue;
                for (String k : new String[]{Store.activeKey(Store.COVER), Store.activeKey(Store.INNER), Store.lockKey(Store.COVER), Store.lockKey(Store.INNER)})
                    if (it.id.equals(prefs.getString(k, null))) e.remove(k);
                Lib.delete(this, it.id);
            }
            e.putBoolean("builtin_gone", true).apply();
            runOnUiThread(() -> { if (!isFinishing()) build(); });
        });
    }

    void openSub(String key) {
        forgetTransfer();
        effectFocus=null;
        sub = key;
        transition(makePage(tab), 1);
    }

    void closeSub() {
        forgetTransfer();
        sub = null;
        // выбор живёт только внутри списка: уходим из него — выбор сбрасывается вместе с панелью
        if (selecting) { selecting = false; selected.clear(); }
        updateSelectionBar();
        transition(makePage(tab), -1);
    }

    /** Выбор протягиванием: после долгого нажатия движения пальца уходят в выбор, а не в прокрутку. */
    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (dragSel) {
            if (!dragMoved && ev.getActionMasked() == android.view.MotionEvent.ACTION_MOVE) {
                android.view.MotionEvent c = android.view.MotionEvent.obtain(ev);
                c.setAction(android.view.MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(c);
                c.recycle();
            }
            if (dragSelectTouch(ev)) return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void onBackPressed() {
        // «Назад» сначала снимает выбор (как в галерее), и только потом уходит со страницы
        if (selecting) { selecting = false; selected.clear(); refreshLibrary(); return; }
        if ("catalog".equals(tab)&&catalogPane!=null&&catalogPane.backToWeb())return;
        if (sub != null) { closeSub(); return; }
        super.onBackPressed();
    }

    int tabIndex(String t) {
        for (int i = 0; i < TABS.length; i++) if (TABS[i].equals(t)) return i;
        return 0;
    }

    /** Корень с панелью вкладок создаётся один раз — панель живёт между переходами. */
    void ensureRoot() {
        if (root != null && here.equals(builtFor)) return;
        builtFor = here;
        root = Glass.backdrop(this);
        if(catalogPane!=null)catalogPane.savePosition();
        catalogPane = null;                     // другой экран — другая ширина полей
        pages = new FrameLayout(this);
        root.addView(pages, new FrameLayout.LayoutParams(-1, -1));
        dock = new DockView(this,
                new int[]{R.drawable.ic_home, R.drawable.ic_gallery, R.drawable.ic_catalog, R.drawable.ic_gear},
                new String[]{L.t("Экраны"), L.t("Мои обои"), L.t("Каталог"), L.t("Настройки")}, tabIndex(tab));
        dock.setListener(i -> switchTab(TABS[i]));
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        root.addView(dock, dl);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars());
            insetTop = i.top;
            insetBottom = i.bottom;
            dl.bottomMargin = i.bottom + dp(14);
            dock.setLayoutParams(dl);
            if (currentPage != null && !(currentPage instanceof CatalogPane)) currentPage.setPadding(0, insetTop, 0, insetBottom);
            if (catalogPane != null) catalogPane.setInsets(insetTop, insetBottom);
            return ins;
        });
        setContentView(root);
        currentPage = null;
    }

    /** Перерисовать текущую вкладку на месте (после изменения данных). */
    void build() {
        ensureRoot();
        if (dock.getActive() != tabIndex(tab)) dock.select(tabIndex(tab));
        // Каталог уже на экране — не трогаем его вовсе (раньше он снимался с экрана при возврате
        // из галереи или окна «Применить», и оставался чёрный экран)
        if ("catalog".equals(tab) && catalogPane != null && currentPage == catalogPane && catalogPane.getParent() == pages) return;
        View page = makePage(tab);
        if (currentPage == page) {
            if (page.getParent() == null) pages.addView(page, new FrameLayout.LayoutParams(-1, -1));
            return;                                    // каталог не пересобираем — он помнит ленту
        } else if (currentPage != null) {
            int y = currentPage.getScrollY();
            pages.removeView(currentPage);
            if (page instanceof ScrollView && y > 0) {
                // вернуть прокрутку сразу после раскладки (без отмены кадров — это надёжнее)
                page.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                        v.removeOnLayoutChangeListener(this);
                        v.scrollTo(0, y);
                    }
                });
            }
        } else {
            page.setAlpha(0f);
            page.animate().alpha(1f).setDuration(240).start();
        }
        pages.addView(page, new FrameLayout.LayoutParams(-1, -1));
        currentPage = page;
    }

    /** Переход между вкладками: старая уезжает и гаснет, новая выезжает с той стороны, куда идём. */
    void switchTab(String newTab) {
        W27App.where = "открыто, вкладка " + newTab;
        W27App.ev("вкладка " + newTab);
        ensureRoot();
        if (newTab.equals(tab) && currentPage != null) return;
        int dir = Integer.compare(tabIndex(newTab), tabIndex(tab));
        forgetTransfer();
        tab = newTab;
        sub = null;
        if (selecting) { selecting = false; selected.clear(); }
        updateSelectionBar();
        if (dock.getActive() != tabIndex(newTab)) dock.select(tabIndex(newTab));
        transition(makePage(newTab), dir);
    }

    void transition(View page, int dir) {
        View old = currentPage;
        pages.addView(page, new FrameLayout.LayoutParams(-1, -1));
        currentPage = page;
        float shift = dp(56) * (dir == 0 ? 1 : dir);
        android.view.animation.PathInterpolator ease = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
        page.setAlpha(0f);
        page.setTranslationX(shift);
        page.setScaleX(0.985f);
        page.setScaleY(0.985f);
        page.animate().alpha(1f).translationX(0).scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(ease).start();
        if (old != null) {
            old.animate().alpha(0f).translationX(-shift * 0.6f).scaleX(0.985f).scaleY(0.985f)
                    .setDuration(260).setInterpolator(ease)
                    .withEndAction(() -> { if (old != currentPage) pages.removeView(old); }).start();
        }
    }

    View makePage(String which) {
        boolean inner = Store.INNER.equals(here);
        if ("catalog".equals(which)) {
            if (catalogPane == null) catalogPane = new CatalogPane(this, new CatalogPane.Host() {
                @Override public void importFile(String path, boolean video, boolean apply, String name, String tag) {
                    SettingsActivity.this.importFile(path, video, apply, name, tag);
                }
                @Override public void openItem(String id, boolean apply) {
                    Lib.Item it = Lib.get(SettingsActivity.this, id);
                    if (it == null) return;
                    if (apply) openExisting(it, true);
                    else android.widget.Toast.makeText(SettingsActivity.this, L.t("Сохранено в «Мои обои»"), android.widget.Toast.LENGTH_SHORT).show();
                }
                @Override public void pickImage(java.util.function.Consumer<Uri> done) {
                    pickImageDone = done;
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
                    startActivityForResult(i, REQ_PICK_AI);
                }
            }, dp(inner ? 48 : 20));
            catalogPane.animate().cancel();
            catalogPane.setAlpha(1f);
            catalogPane.setTranslationX(0);
            catalogPane.setScaleX(1f);
            catalogPane.setScaleY(1f);
            if (catalogPane.getParent() != null) ((android.view.ViewGroup) catalogPane.getParent()).removeView(catalogPane);
            catalogPane.setInsets(insetTop, insetBottom);
            return catalogPane;
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setPadding(0, insetTop, 0, insetBottom);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int side = dp(inner ? 48 : 20);
        col.setPadding(side, dp(20), side, dp(130));
        scroll.addView(col);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);      // без надписи над заголовком — кнопки по центру строки
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = Glass.text(this, "", 12, Glass.TEXT_2, false);
        kicker.setVisibility(View.GONE);             // название приложения на каждом экране не нужно
        kicker.setLetterSpacing(0.22f);
        titles.addView(kicker);
        String t = "library".equals(which) ? L.t("Мои обои") : "settings".equals(which) ? L.t("Настройки") : L.t("Экраны");
        if ("library".equals(which) && sub != null) {
            kicker.setText(L.t("МОИ ОБОИ"));
            kicker.setVisibility(View.VISIBLE);
            t = libListTitle(sub);
            View back = Glass.circle(this, R.drawable.ic_back, 44);
            back.setOnClickListener(v -> closeSub());
            LinearLayout.LayoutParams bl = (LinearLayout.LayoutParams) back.getLayoutParams();
            bl.rightMargin = dp(14);
            bl.gravity = Gravity.CENTER_VERTICAL;
            head.addView(back);
        }
        if ("settings".equals(which) && sub != null) {
            kicker.setText(L.t("НАСТРОЙКИ"));
            kicker.setVisibility(View.VISIBLE);
            t = "animation".equals(sub) ? L.t("Анимация") : "effects".equals(sub) ? L.t("Эффекты") : L.t("Система");
            View back = Glass.circle(this, R.drawable.ic_back, 48);
            back.setOnClickListener(v -> closeSub());
            LinearLayout.LayoutParams bl = (LinearLayout.LayoutParams) back.getLayoutParams();
            bl.rightMargin = dp(14);
            bl.gravity = Gravity.CENTER_VERTICAL;
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(back);
        }
        titles.addView(Glass.title(this, t, 34));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        if ("screens".equals(which)) head.addView(statusChip());
        if ("library".equals(which)) {
            View surprise = Glass.circle(this, R.drawable.ic_dice, 44);   // «Удиви меня» — кубик: случайные обои
            surprise.setContentDescription(L.t("Удиви меня"));
            surprise.setOnClickListener(v -> surpriseMe());
            ((LinearLayout.LayoutParams) surprise.getLayoutParams()).rightMargin = dp(10);
            head.addView(surprise);
            View add = Glass.circle(this, R.drawable.ic_plus, 44);
            add.setOnClickListener(v -> showAddSheet());
            head.addView(add);
        }
        col.addView(head);

        mockBoxW = mockBoxH = libGridW = 0;
        mockFitH = 0;
        libFill = false;
        if ("library".equals(which) && sub == null) {
            buildLibraryHome(col, inner);                   // главная — карточки-секции
            return scroll;
        }
        if ("library".equals(which) && "collection".equals(sub)) {
            buildCollectionPage(col, inner);                // вся коллекция — обычной вложенной страницей
            return scroll;
        }
        if ("library".equals(which) && wideLayout()) {
            // Раскрытый телефон: всё как обычно, друг за другом, но страница не прокручивается —
            // прокручивается только сетка обоев в оставшемся месте
            scroll.removeView(col);
            col.setPadding(side, dp(16), side, dp(108));
            FrameLayout page = new FrameLayout(this);
            page.setPadding(0, insetTop, 0, insetBottom);
            page.addView(col, new FrameLayout.LayoutParams(-1, -1));
            libFill = true;
            buildLibrary(col, col, inner);
            return page;
        }
        if ("screens".equals(which) && wideLayout()) {
            // Всё на одном экране: отступы меньше, а макет подгоняется по высоте под оставшееся место
            col.setPadding(side, dp(16), side, dp(108));
            buildScreens(col);
            fitScreens(scroll, col);
            return scroll;
        }
        if ("library".equals(which)) buildLibrary(col, col, inner);
        else if ("settings".equals(which) && "effects".equals(sub)) {
            // «Эффекты»: страница не прокручивается — макет стоит на месте, листается только карточка эффекта
            // Страница во весь экран: списки эффектов доходят до краёв и уходят под плавающую панель,
            // без чёрных полос сверху и снизу
            scroll.removeView(col);
            col.setPadding(side, insetTop + dp(16), side, 0);
            FrameLayout page = new FrameLayout(this);
            page.addView(col, new FrameLayout.LayoutParams(-1, -1));
            buildSettings(col);
            return page;
        }
        else if ("settings".equals(which)) buildSettings(col);
        else buildScreens(col);
        return scroll;
    }

    // ---------- установка ----------

    void launchPicker() {
        Intent i = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
        i.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                Tone.wanted(this));                         // вариант под яркость картинки — от него цвет текста
        try {
            startActivityForResult(i, REQ_APPLY);
        } catch (Throwable e) {
            Toast.makeText(this, L.t("Откройте «Обои и стиль» → Живые обои → Fold Flow 2"), Toast.LENGTH_LONG).show();
        }
    }

    /** На блокировке чужие обои: предложить поставить наши живые обои и туда. */
    void askLockReinstall() {
        Store.log(this, "на блокировке не наши обои — предлагаю установить");
        Glass.sheet(this, L.t("Экран блокировки"),
                L.t("Сейчас на экране блокировки стоят другие обои — например, поставленные через Галерею. Чтобы и там были обои Fold Flow 2, установите их ещё раз и выберите «Главный экран и экран блокировки»."),
                new String[]{L.t("Установить"), L.t("Не сейчас")}, i -> { if (i == 0) launchPicker(); });
    }

    boolean ourWallpaperActive() {
        try {
            WallpaperInfo info = WallpaperManager.getInstance(this).getWallpaperInfo();
            return info != null && getPackageName().equals(info.getPackageName());
        } catch (Throwable e) {
            return false;
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);

        // «В интернете»: человек сам выбрал картинку на сайте — дальше как с любой своей картинкой
        if (req == WebActivity.REQ) {
            if (res == RESULT_OK && data != null && data.getStringExtra("path") != null)
                importFile(data.getStringExtra("path"), false, data.getBooleanExtra("apply", false),
                        data.getStringExtra("name"), "web");
            return;
        }

        if (req == REQ_APPLY) {
            boolean ok = res == RESULT_OK || UnfoldWallpaperService.runningOn(here);
            Store.log(this, L.t("установка на ") + here + ": " + (ok ? L.t("успешно") : L.t("отменено")));
            if (!ok) return;
            prefs.edit().putBoolean(Store.installedKey(here), true).apply();
            String other = Store.other(here);
            // цвет текста: у Fold вариант обоев ставится на каждый экран отдельно — второй экран доделать при складывании
            if (Store.foldable(this) && installed(other)) {
                Boolean ol = Tone.lightOn(this, other);
                boolean want = prefs.getBoolean(Tone.KEY, false);
                if (ol != null && ol != want) {
                    prefs.edit().putString(Tone.PENDING, other).apply();
                    foldSheet = Glass.sheet(this, Store.title(here) + L.t(" готов"),
                            (Store.INNER.equals(here) ? L.t("Закройте") : L.t("Раскройте")) + L.t(" телефон и откройте Fold Flow 2 — ")
                                    + L.t("установка на ") + Store.title(other).toLowerCase() + L.t(" начнётся сама: у каждого экрана свой цвет текста."),
                            new String[]{L.t("Понятно")}, null);
                    build();
                    return;
                }
            }
            if (!installed(other)) {
                prefs.edit().putString(Store.KEY_PENDING_APPLY, other).apply();
                foldSheet = Glass.sheet(this, Store.title(here) + L.t(" готов"),
                        (Store.INNER.equals(here) ? L.t("Закройте") : L.t("Раскройте")) + L.t(" телефон и откройте Fold Flow 2 — ")
                                + L.t("установка на ") + Store.title(other).toLowerCase() + L.t(" начнётся сама."),
                        new String[]{L.t("Понятно")}, null);
            } else {
                prefs.edit().remove(Store.KEY_PENDING_APPLY).apply();
            }
            build();                                       // сразу показать «Работают», не дожидаясь смены экрана
            return;
        }

        if (req == REQ_BACKUP_SAVE || req == REQ_BACKUP_OPEN) {
            if (res != RESULT_OK || data == null || data.getData() == null) return;
            Uri u = data.getData();
            boolean save = req == REQ_BACKUP_SAVE;
            Dialog wait = Glass.sheet(this, save ? L.t("Сохраняем копию…") : L.t("Восстанавливаем…"), null, new String[]{}, null);
            Bg.run(() -> {
                String msg;
                try {
                    if (save) {
                        try (java.io.OutputStream os = getContentResolver().openOutputStream(u)) { Backup.export(this, os); }
                        msg = L.t("Копия сохранена.");
                    } else {
                        int n;
                        try (java.io.InputStream is = getContentResolver().openInputStream(u)) { n = Backup.restore(this, is); }
                        msg = L.t("Готово: добавлено обоев — ") + n + L.t(". Настройки восстановлены.");
                    }
                } catch (Throwable e) {
                    Store.log(this, L.t("копия: ") + e.getClass().getSimpleName() + " " + e.getMessage());
                    msg = save ? L.t("Не удалось сохранить копию.") : L.t("Не удалось прочитать файл копии.");
                }
                String fm = msg;
                runOnUiThread(() -> { wait.dismiss(); build(); Glass.sheet(this, L.t("Резервная копия"), fm, new String[]{L.t("Закрыть")}, null); });
            });
            return;
        }

        if (req == REQ_PICK_AI) {
            if (res == RESULT_OK && data != null && data.getData() != null && pickImageDone != null) pickImageDone.accept(data.getData());
            pickImageDone = null;
            return;
        }
        if (req == REQ_APPLY_ITEM) {
            String id = data != null ? data.getStringExtra("item") : null;
            Lib.Item it = id != null ? Lib.get(this, id) : null;
            if (it == null) return;
            if (data.getBooleanExtra("deleted", false)) { deleteItem(id); refreshLibrary(); return; }
            boolean fresh = data.getBooleanExtra("fresh", false);
            if (res == RESULT_OK) {
                Lib.accept(this,it);
                String[] sc = data.getStringArrayExtra("screens");
                if (sc != null && sc.length > 0) {
                    boolean need = false;
                    for (String x : sc) if (!installed(x)) need = true;
                    String tgt = data.getStringExtra("target") == null ? "both" : data.getStringExtra("target");
                    boolean hasTone = data.hasExtra("tone_light");
                    boolean toneLight = data.getBooleanExtra("tone_light", false);
                    if (hasTone) { prefs.edit().putBoolean(Tone.KEY, toneLight).apply(); skipTone = true; }
                    applyTo(it, tgt, sc);
                    Bg.run(() -> { if (Lib.dedupe(getApplicationContext()) > 0) runOnUiThread(this::refreshLibrary); });
                    Boolean nowTone = Tone.lightOn(this, here);
                    if (!need && hasTone && nowTone != null && nowTone != toneLight) {
                        // нужен другой цвет текста — сразу системное окно установки, без лишних вопросов
                        Store.log(this, "цвет текста: " + (toneLight ? "тёмный" : "светлый") + " — открываю установку");
                        getWindow().getDecorView().postDelayed(this::launchPicker, 250);
                    } else if (!need && !"home".equals(tgt) && !Store.lockIsOurs(this)) askLockReinstall();
                    else if (!need) Toast.makeText(this, L.t("Готово — обои применены"), Toast.LENGTH_SHORT).show();
                }
            } else if (res == RESULT_FIRST_USER) {
                Lib.accept(this,it);
                Toast.makeText(this, L.t("Сохранено в «Мои обои»"), Toast.LENGTH_SHORT).show();
                refreshLibrary();
                Bg.run(() -> { if (Lib.dedupe(getApplicationContext()) > 0) runOnUiThread(this::refreshLibrary); });
            } else if (fresh && !it.ready) {
                Lib.delete(this, id);                  // передумали — не засоряем «Мои обои»
            } else refreshLibrary();
            return;
        }
        if (req == REQ_CROP) {
            String id = data != null ? data.getStringExtra("item") : null;
            if (res != RESULT_OK && pendingImportId != null && (id == null || id.equals(pendingImportId))) {
                applyAfterCrop = null;
                autoCompanion = null;
                dropPendingImport();                     // обрезку отменили — черновик из галереи не сохраняем
                return;
            }
            if (id == null) return;
            Lib.Item it = Lib.get(this, id);
            if (it == null) return;
            if (res != RESULT_OK) {
                applyAfterCrop = null;
                if (it.cover == null && it.inner == null) Lib.delete(this, id);   // новые обои без обрезки
                return;
            }
            if (id.equals(pendingImportId)) pendingImportId = null;   // обрезали — теперь это настоящие обои
            if (id.equals(autoCompanion)) {
                autoCompanion = null;
                String other = it.cover != null ? Store.INNER : Store.COVER;
                Dialog wait = Glass.sheet(this, L.t("Делаем пару…"), L.t("Готовим версию для второго экрана"), new String[]{}, null);
                Bg.run(() -> {
                    try {
                        Lib.Slot made = Lib.companion(this, it, it.base, other);
                        it.setSlot(other, made);
                        Lib.put(this, it);
                    } catch (Throwable e) {
                        Store.log(this, L.t("авто-пара не получилась: ") + e.getClass().getSimpleName());
                    }
                    runOnUiThread(() -> {
                        wait.dismiss();
                        build();
                        Glass.sheet(this, L.t("Пара готова"), L.t("Поставить её на оба экрана сейчас?"), new String[]{L.t("Поставить"), L.t("Позже")}, k -> {
                            if (k == 0 && it.pair()) apply(it, Store.COVER, Store.INNER);
                        });
                    });
                });
                return;
            }
            if (applyAfterCrop != null) {
                String target = applyAfterCrop;
                applyAfterCrop = null;
                tab = "screens";
                apply(it, target);
                return;
            }
            String[] sc = data.getStringArrayExtra("screens");
            boolean fresh = sc != null && (sc.length == 2 || !it.id.equals(prefs.getString(Store.activeKey(sc[0]), null)));
            if (fresh) {
                String q = it.pair() ? L.t("Поставить пару на оба экрана сейчас?") : L.t("Поставить эти обои сейчас?");
                Glass.sheet(this, L.t("Обои сохранены"), q, new String[]{L.t("Поставить"), L.t("Позже")}, i -> {
                    if (i != 0) return;
                    if (it.pair()) apply(it, Store.COVER, Store.INNER);
                    else apply(it, it.cover != null ? Store.COVER : Store.INNER);
                });
            }
            tab = "library";
            return;
        }

        if (req == REQ_ADD) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                if (addFor == null) { tab = "library"; previewFromGallery(data.getData(), null); }   // сразу предпросмотр
                else importAndCrop(data.getData());
            } else {
                addFor = null;
            }
        }
    }
}
