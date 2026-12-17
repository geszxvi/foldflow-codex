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

/** Вкладка «Настройки»: анимация, эффекты, система, обновления. */
abstract class SettingsPart extends LibraryPart {

    /** Перезапуск приложения (смена языка): строки переводятся при запуске. */
    void restartApp() {
        Intent i = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (i == null) return;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        // новый экран уже запрошен; процесс перезапускается, чтобы все строки собрались на новом языке
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 300);
    }

    void buildSettings(LinearLayout col) {
        if ("animation".equals(sub)) { buildAnimationPage(col); return; }
        if ("effects".equals(sub)) { buildEffectsPage(col); return; }
        if ("system".equals(sub)) { buildSystemPage(col); return; }

        TextView v = Glass.text(this, L.t("Версия ") + Updater.installedName(this), 14, Glass.TEXT_2, false);
        // «Диагностика» спрятана: долгое нажатие на номер версии
        v.setOnLongClickListener(x -> {
            x.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            startActivity(new Intent(this, DiagActivity.class));
            return true;
        });
        v.setPadding(0, dp(2), 0, 0);
        col.addView(v);
        Updater.Info upd = availableUpdate();
        if (upd != null) col.addView(updateCard(upd), lp(20));

        LinearLayout main = Glass.card(this);
        main.setPadding(dp(18), dp(6), dp(18), dp(6));
        main.addView(settingsRow(R.drawable.ic_play, L.t("Анимация"), animationSummary(), () -> openSub("animation")));
        main.addView(Glass.divider(this));
        main.addView(settingsRow(R.drawable.ic_sparkle, L.t("Эффекты"), effectsSummary(), () -> openSub("effects")));
        main.addView(Glass.divider(this));
        main.addView(settingsRow(R.drawable.ic_screens, L.t("Система"), systemSummary(), () -> openSub("system")));
        col.addView(main, lp(20));

        LinearLayout app = Glass.card(this);
        app.setPadding(dp(18), dp(16), dp(18), dp(6));
        app.addView(caps(L.t("ПРИЛОЖЕНИЕ")));
        app.addView(Glass.spacer(this, 4));
        if (upd != null) {
            View ur = settingsRow(R.drawable.ic_refresh, L.t("Обновить до ") + upd.name, L.t("Сейчас установлена ") + Updater.installedName(this),
                    () -> startUpdate(upd));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(22), dp(22));
            bl.rightMargin = dp(10);
            ((LinearLayout) ur).addView(countBadge("1"), ((LinearLayout) ur).getChildCount() - 1, bl);
            app.addView(ur);
        } else app.addView(settingsRow(R.drawable.ic_refresh, L.t("Проверить обновления"), L.t("Скачать и установить новую версию"), this::checkUpdate));
        app.addView(Glass.divider(this));
        app.addView(settingsRow(R.drawable.ic_backup, L.t("Резервная копия"), L.t("Сохранить или восстановить «Мои обои» и настройки"),
                () -> Glass.sheet(this, L.t("Резервная копия"),
                        L.t("Копия содержит обои и настройки без ключа Pixabay. Доступ к ИИ можно перенести отдельно под паролем."),
                        new String[]{L.t("Сохранить копию"), L.t("Восстановить из копии"), L.t("Копия с доступом к ИИ"), L.t("Отмена")}, i -> {
                            if (i == 0 || i == 2) {
                                Intent x = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                                x.addCategory(Intent.CATEGORY_OPENABLE);
                                x.setType("application/zip");
                                x.putExtra(Intent.EXTRA_TITLE, L.t("Fold Flow 2 — копия ") +
                                        new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).format(new java.util.Date()) + ".zip");
                                startActivityForResult(x, i==2 ? REQ_TRANSFER : REQ_BACKUP_SAVE);
                            } else if (i == 1) {
                                Intent x = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                                x.addCategory(Intent.CATEGORY_OPENABLE);
                                x.setType("*/*");
                                x.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/octet-stream"});
                                startActivityForResult(x, REQ_BACKUP_OPEN);
                            }
                        })));
        app.addView(Glass.divider(this));
        app.addView(settingsRow(R.drawable.ic_download, L.t("Переустановить живые обои"), L.t("Если обои на экране сбились"), () -> {
            prefs.edit().putBoolean(Store.installedKey(Store.COVER), false)
                    .putBoolean(Store.installedKey(Store.INNER), false).apply();
            switchTab("screens");
        }));
        app.addView(Glass.divider(this));
        app.addView(settingsRow(R.drawable.ic_edit, L.t("Сообщить о проблеме"), L.t("Описание и технические данные — одним сообщением"),
                this::reportProblem));
        app.addView(Glass.divider(this));
        String lang = prefs.getString("app_lang", "");
        app.addView(settingsRow(R.drawable.ic_globe, L.t("Язык"),
                "ru".equals(lang) ? "Русский" : "en".equals(lang) ? "English" : L.t("Как в системе"), () ->
                Glass.sheet(this, L.t("Язык"), L.t("Приложение перезапустится, чтобы сменить язык."),
                        new String[]{L.t("Как в системе"), "Русский", "English", L.t("Отмена")}, i -> {
                            if (i > 2) return;
                            String lv = i == 1 ? "ru" : i == 2 ? "en" : "";
                            if (lv.equals(prefs.getString("app_lang", ""))) return;
                            prefs.edit().putString("app_lang", lv).commit();
                            restartApp();
                        })));
        app.addView(Glass.divider(this));
        app.addView(settingsRow(R.drawable.ic_sliders, L.t("Сбросить настройки"), L.t("Анимация, эффекты и система — как после установки"),
                this::resetSettings));
        col.addView(app, lp(12));
    }

    /** «Сообщить о проблеме»: человек пишет, что случилось, — уходит одним сообщением вместе с данными для поиска причины. */
    void reportProblem() {
        android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = Glass.sheetBox(this);
        box.addView(Glass.title(this, L.t("Сообщить о проблеме"), 20));
        TextView m = Glass.text(this, L.t("Что случилось и что вы делали перед этим? К сообщению добавятся модель телефона, версия приложения и журнал событий обоев."),
                14, Glass.TEXT_2, false);
        m.setLineSpacing(0, 1.2f);
        m.setPadding(0, dp(8), 0, 0);
        box.addView(m);
        android.widget.EditText et = new android.widget.EditText(this);
        et.setMinLines(4);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setHint(L.t("Например: на внешнем экране обои застыли после разблокировки"));
        et.setTextColor(Glass.WHITE);
        et.setHintTextColor(Glass.TEXT_3);
        et.setTextSize(15);
        et.setPadding(dp(16), dp(12), dp(16), dp(12));
        et.setBackground(Glass.chrome(this, dp(20), false));
        box.addView(et, lp(14));
        TextView send = Glass.pill(this, L.t("Отправить"), true);
        send.setOnClickListener(v -> {
            String body = et.getText().toString().trim();
            StringBuilder t = new StringBuilder();
            t.append("Fold Flow 2 ").append(Updater.installedName(this)).append(" — ").append(L.t("проблема")).append("\n\n");
            t.append(body.isEmpty() ? L.t("(без описания)") : body).append("\n\n");
            t.append("— — —\n");
            t.append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
                    .append(" · Android ").append(android.os.Build.VERSION.RELEASE).append('\n');
            t.append(L.t("Экран: ")).append(here).append(" · ").append(L.t("эффекты: ")).append(effectsSummary()).append('\n');
            t.append(L.t("Анимация: ")).append(animationSummary()).append("\n\n");
            t.append(Store.logText(this));
            Intent x = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Fold Flow 2 " + Updater.installedName(this) + " — " + L.t("проблема"))
                    .putExtra(Intent.EXTRA_TEXT, t.toString());
            d.dismiss();
            startActivity(Intent.createChooser(x, L.t("Отправить сообщение")));
        });
        box.addView(send, lp(16));
        TextView cancel = Glass.text(this, L.t("Отмена"), 15, Glass.TEXT_2, false);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(12), 0, dp(4));
        cancel.setOnClickListener(v -> d.dismiss());
        box.addView(cancel, lp(6));
        Glass.showSheet(this, d, box);
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    /** Сбросить настройки анимации, эффектов и системы. Обои, «Мои обои» и правки картинок не трогаем. */
    void resetSettings() {
        Glass.sheet(this, L.t("Сбросить настройки?"),
                L.t("Анимация, эффекты и системные настройки вернутся к начальным. «Мои обои», выбранные обои и правки картинок останутся."),
                new String[]{L.t("Сбросить"), L.t("Отмена")}, i -> {
                    if (i != 0) return;
                    SharedPreferences raw = Store.prefs(this);
                    SharedPreferences.Editor e = raw.edit();
                    for (String k : raw.getAll().keySet())
                        if (k.startsWith("fx_") || k.startsWith("sys_") || k.equals(Store.KEY_MODE) || k.equals(Store.KEY_HOLD)
                                || k.equals(Store.KEY_SPEED) || k.equals("qfx_page")) e.remove(k);
                    e.apply();
                    Toast.makeText(this, L.t("Настройки сброшены"), Toast.LENGTH_SHORT).show();
                    build();
                });
    }

    String animationSummary() {
        String mode = Store.always(this, prefs) ? L.t("При каждом показе") : L.t("При раскрытии");
        String hold = "middle".equals(prefs.getString(Store.KEY_HOLD, "end")) ? L.t("середина") : L.t("конец");
        String sp = prefs.getString(Store.KEY_SPEED, "1").replace('.', ',') + "×";
        return mode + " · " + hold + " · " + sp + (Store.foldable(this)&&prefs.getBoolean(Store.FX_REVERSE, false) ? L.t(" · обратная") : "");
    }

    String systemSummary() {
        java.util.List<String> on = new java.util.ArrayList<>();
        if (prefs.getBoolean(Store.SYS_ROTATE, false)) on.add(L.t("смена по расписанию"));
        if (prefs.getBoolean(Store.SYS_COLORS, true)) on.add(L.t("цвета под обои"));
        if (prefs.getBoolean(Store.SYS_SAVER, false)) on.add(L.t("экономия заряда"));
        if (on.isEmpty()) return L.t("Кнопка в шторке, цвета, экономия заряда");
        String j = String.join(", ", on);
        return Character.toUpperCase(j.charAt(0)) + j.substring(1);
    }

    String effectsSummary() {
        java.util.List<String> on = new java.util.ArrayList<>();
        if (prefs.getBoolean(Store.FX_RIPPLE, false)) on.add(L.t("рябь"));
        if (prefs.getBoolean(Store.FX_TAPSPARK, false)) on.add(L.t("искры от касания"));
        if (prefs.getBoolean(Store.FX_PARALLAX, false)) on.add(L.t("параллакс"));
        if (prefs.getBoolean(Store.FX_GLARE, false)) on.add(L.t("блик"));
        if (prefs.getBoolean(Store.FX_SPARKLES, false)) on.add(L.t("искры"));
        if (prefs.getBoolean(Store.FX_DIM, false)) on.add(L.t("затемнение ") + prefs.getInt(Store.FX_DIM_LEVEL, 30) + "%");
        if (prefs.getBoolean(Store.FX_NIGHT, false)) on.add(L.t("ночью темнее"));
        if (on.isEmpty()) return L.t("Все выключены");
        String j = String.join(", ", on);
        return Character.toUpperCase(j.charAt(0)) + j.substring(1);
    }

    // ----- подстраница «Анимация» -----

    String effectFocus;
    void buildAnimationPage(LinearLayout col) {
        TextView play = Glass.pill(this, L.t("Проиграть анимацию"), true);
        play.setOnClickListener(v -> {
            // обои сами проиграют анимацию, как только снова станут видны — сворачиваем приложение на рабочий стол
            prefs.edit().putLong(Store.KEY_PLAY_ONCE, System.currentTimeMillis()).apply();
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
        });
        col.addView(play, lp(16));
        TextView ph = Glass.text(this, L.t("Приложение свернётся, и на рабочем столе проиграется анимация с текущими настройками"),
                12, Glass.TEXT_2, false);
        ph.setGravity(Gravity.CENTER);
        ph.setPadding(dp(8), dp(8), dp(8), 0);
        col.addView(ph);
        LinearLayout c1 = Glass.card(this);
        boolean fold = Store.foldable(this);
        if (fold) {                                    // у обычного телефона раскрытия нет — анимация при каждом показе
            c1.addView(Glass.text(this, L.t("Запуск анимации"), 14, Glass.WHITE, false));
            c1.addView(Glass.spacer(this, 8));
            c1.addView(segmentedN(Store.KEY_MODE, new String[]{"unfold", "always"},
                    new String[]{L.t("При раскрытии"), L.t("При каждом показе")}, "unfold", v -> { }));
            c1.addView(Glass.spacer(this, 16));
        }
        c1.addView(Glass.text(this, L.t("Скорость"), 14, Glass.WHITE, false));
        c1.addView(Glass.spacer(this, 8));
        c1.addView(segmentedN(Store.KEY_SPEED, new String[]{"0.5", "0.75", "1", "1.5", "2"},
                new String[]{"0,5×", "0,75×", "1×", "1,5×", "2×"}, "1", v -> { }));
        c1.addView(Glass.spacer(this, 16));
        c1.addView(Glass.text(this, L.t("Где остановить видео"), 14, Glass.WHITE, false));
        c1.addView(Glass.spacer(this, 8));
        c1.addView(segmented(Store.KEY_HOLD, "end", "middle", L.t("Конец"), L.t("Середина")));
        col.addView(c1, lp(16));

        if (fold) col.addView(featureCard(L.t("Обратная анимация при закрытии"),
                L.t("Когда складываете телефон, видео на внешнем экране проигрывается задом наперёд. ")
                        + L.t("Работает для видеообоев, кроме пар из коллекции Fold Flow 2 — у них своя анимация закрытия. Обратная версия видео готовится один раз."),
                Store.FX_REVERSE, on -> { if (on) Reverser.prepareAll(this); }, null), lp(12));
        col.addView(featureCard(L.t("При разблокировке"),
                L.t("Анимация играет ещё и в момент разблокировки — когда с экрана блокировки попадаете на рабочий стол."),
                Store.FX_UNLOCK, null, null), lp(12));
        if (fold && prefs.getBoolean(Store.FX_REVERSE, false)) {
            TextView st = Glass.text(this, Reverser.status(), 12, Glass.TEXT_2, false);
            st.setPadding(dp(6), dp(10), dp(6), 0);
            col.addView(st);
            Runnable poll = new Runnable() {
                @Override public void run() {
                    if (!st.isAttachedToWindow()) return;
                    st.setText(Reverser.status());
                    st.postDelayed(this, 600);
                }
            };
            st.post(poll);
            Reverser.prepareAll(this);
        }
    }

    // ----- подстраница «Эффекты» -----

    /** Макеты на странице «Эффекты»: большой вверху и маленький закреплённый — меняются вместе. */
    final java.util.List<HomePreview> fxPreviews = new java.util.ArrayList<>();
    View fxBig;

    void fxEach(java.util.function.Consumer<HomePreview> f) { for (HomePreview p : fxPreviews) f.accept(p); }

    void buildEffectsPage(LinearLayout col) {
        // Живой макет рабочего стола — сразу видно затемнение и рябь
        boolean separate=Store.foldable(this)&&FxPrefs.split(prefs);
        if(!separate)effectFocus=null;
        String focus=effectFocus==null?here:effectFocus;
        float aspect = Store.aspect(this, focus);
        boolean wide = Store.INNER.equals(here);
        // Макет занимает всё свободное место и стоит на месте: снаружи — сверху, внутри — слева
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int side = col.getPaddingLeft();
        // высота экрана без заголовка (~74dp), подписи под макетом (~30dp) и нижней панели (отступ страницы)
        int avail = dm.heightPixels - col.getPaddingTop() - insetBottom - dp(110) - dp(74) - dp(30);   // 110 — плавающая панель
        int ph;
        if (wide) ph = Math.min(Math.round(avail * 0.8f), Math.round((dm.widthPixels - 2 * side - dp(28)) * 0.48f / aspect));
        else ph = Math.min(Math.round(avail * 0.4f), Math.round((dm.widthPixels - 2 * side) / aspect));
        HomePreview preview = new HomePreview(this, null, aspect, ph);
        preview.fxPrefs = prefs;
        fxPreviews.clear();
        fxPreviews.add(preview);
        fxEach(p -> {
            p.setDim(prefs.getBoolean(Store.FX_DIM, false), prefs.getInt(Store.FX_DIM_LEVEL, 30));
            p.setRippleEnabled(prefs.getBoolean(Store.FX_RIPPLE, false));
            p.setParallaxEnabled(prefs.getBoolean(Store.FX_PARALLAX, false));
            p.setSparklesEnabled(prefs.getBoolean(Store.FX_SPARKLES, false));
            p.setTapSparksEnabled(prefs.getBoolean(Store.FX_TAPSPARK, false));
            p.setGlare(prefs.getBoolean(Store.FX_GLARE, false), prefs.getInt(Store.FX_GLARE_LEVEL, 50));
        });
        Lib.Item act = Lib.get(this, prefs.getString(Store.activeKey(focus), null));
        Lib.Slot actSlot = act == null ? null : act.slot(focus);
        if (actSlot != null) {
            Bg.run(() -> {
                Bitmap b = Lib.preview(this, act, actSlot, focus, 1400);
                if (b != null) runOnUiThread(() -> { if(fxPreviews.contains(preview)) preview.setWallpaper(b); });
            });
        }
        LinearLayout pv = new LinearLayout(this);
        pv.setOrientation(LinearLayout.VERTICAL);
        pv.setGravity(Gravity.CENTER_HORIZONTAL);
        pv.addView(preview);
        TextView hint = Glass.text(this, "", 12, Glass.TEXT_2, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(10), 0, 0);
        Runnable updHint = () -> {
            boolean r = prefs.getBoolean(Store.FX_RIPPLE, false) || prefs.getBoolean(Store.FX_TAPSPARK, false),
                    p = prefs.getBoolean(Store.FX_PARALLAX, false) || prefs.getBoolean(Store.FX_GLARE, false);
            hint.setText(r && p ? L.t("Коснитесь макета или наклоните телефон")
                    : r ? L.t("Коснитесь макета")
                    : p ? L.t("Наклоните телефон")
                    : L.t("Так обои выглядят на рабочем столе"));
            if(separate)hint.setText(Store.title(focus)+" · "+hint.getText());
        };
        updHint.run();
        pv.addView(hint);
        fxBig = pv;
        java.util.List<Fx> fx = new java.util.ArrayList<>();

        // Касание: рябь и искры от касания — обе реакции на касание пустого места
        LinearLayout touch = new LinearLayout(this);
        touch.setOrientation(LinearLayout.VERTICAL);
        touch.addView(subToggle(L.t("Рябь"), L.t("по обоям расходятся круги, как по воде"), Store.FX_RIPPLE,
                on -> { fxEach(p -> p.setRippleEnabled(on)); updHint.run(); }, null));
        touch.addView(Glass.spacer(this, 10));
        touch.addView(subToggle(L.t("Искры"), L.t("из точки касания разлетаются искры"), Store.FX_TAPSPARK,
                on -> { fxEach(p -> p.setTapSparksEnabled(on)); updHint.run(); }, null));
        fx.add(new Fx("touch", R.drawable.ic_pulse, L.t("Касание"), L.t("Касание"),
                L.t("Что происходит, когда касаетесь пустого места на рабочем столе"),
                null, null, touch));

        fx.add(new Fx("parallax", R.drawable.ic_layers, L.t("Параллакс"), L.t("Параллакс"),
                L.t("Обои чуть смещаются при наклоне — появляется глубина"),
                Store.FX_PARALLAX, on -> { fxEach(p -> p.setParallaxEnabled(on)); updHint.run(); }, null));

        // Блик при наклоне: сила
        LinearLayout gx = new LinearLayout(this);
        gx.setOrientation(LinearLayout.VERTICAL);
        TextView gv = Glass.text(this, prefs.getInt(Store.FX_GLARE_LEVEL, 50) + "%", 13, Glass.TEXT_2, false);
        LinearLayout gl = new LinearLayout(this);
        gl.addView(Glass.text(this, L.t("Яркость блика"), 13, Glass.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1f));
        gl.addView(gv);
        gx.addView(gl);
        Glass.Slider gs = new Glass.Slider(this, prefs.getInt(Store.FX_GLARE_LEVEL, 50));
        gs.setListener((v, done) -> {
            gv.setText(v + "%");
            fxEach(p -> p.setGlare(true, v));
            if (done) prefs.edit().putInt(Store.FX_GLARE_LEVEL, v).apply();
        });
        gx.addView(gs);
        fx.add(new Fx("glare", R.drawable.ic_glare, L.t("Блик"), L.t("Блик при наклоне"),
                L.t("По обоям скользит мягкий свет, как по стеклу"),
                Store.FX_GLARE, on -> { fxEach(p -> p.setGlare(on, prefs.getInt(Store.FX_GLARE_LEVEL, 50))); updHint.run(); }, gx));

        // Затемнение: обычное (сила) и ночное (часы и сила)
        Glass.Slider slider = new Glass.Slider(this, prefs.getInt(Store.FX_DIM_LEVEL, 30));
        TextView val = Glass.text(this, prefs.getInt(Store.FX_DIM_LEVEL, 30) + "%", 13, Glass.TEXT_2, false);
        slider.setListener((v, done) -> {
            val.setText(v + "%");
            fxEach(p -> p.setDim(true, v));                    // в реальном времени
            if (done) prefs.edit().putInt(Store.FX_DIM_LEVEL, v).apply();
        });
        LinearLayout extra = new LinearLayout(this);
        extra.setOrientation(LinearLayout.VERTICAL);
        LinearLayout lab = new LinearLayout(this);
        lab.addView(Glass.text(this, L.t("Насколько затемнить"), 13, Glass.TEXT_2, false), new LinearLayout.LayoutParams(0, -2, 1f));
        lab.addView(val);
        extra.addView(lab);
        extra.addView(slider);
        LinearLayout night = new LinearLayout(this);
        night.setOrientation(LinearLayout.VERTICAL);
        LinearLayout hours = new LinearLayout(this);
        hours.addView(cycleChip(L.t("С "), Store.FX_NIGHT_FROM, new String[]{"20", "21", "22", "23", "0"},
                new String[]{"20:00", "21:00", "22:00", "23:00", "00:00"}, "22"), new LinearLayout.LayoutParams(0, -2, 1f));
        View gap = new View(this);
        hours.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
        hours.addView(cycleChip(L.t("До "), Store.FX_NIGHT_TO, new String[]{"5", "6", "7", "8", "9"},
                new String[]{"5:00", "6:00", "7:00", "8:00", "9:00"}, "7"), new LinearLayout.LayoutParams(0, -2, 1f));
        night.addView(hours);
        night.addView(Glass.spacer(this, 10));
        TextView nv = Glass.text(this, prefs.getInt(Store.FX_NIGHT_LEVEL, 50) + "%", 13, Glass.TEXT_2, false);
        LinearLayout nl = new LinearLayout(this);
        nl.addView(Glass.text(this, L.t("Насколько затемнить ночью"), 13, Glass.TEXT_2, false), new LinearLayout.LayoutParams(0, -2, 1f));
        nl.addView(nv);
        night.addView(nl);
        Glass.Slider ns = new Glass.Slider(this, prefs.getInt(Store.FX_NIGHT_LEVEL, 50));
        ns.setListener((v, done) -> {
            nv.setText(v + "%");
            fxEach(p -> p.setDim(true, v));
            if (done) {
                prefs.edit().putInt(Store.FX_NIGHT_LEVEL, v).apply();
                fxEach(p -> p.setDim(prefs.getBoolean(Store.FX_DIM, false), prefs.getInt(Store.FX_DIM_LEVEL, 30)));
            }
        });
        night.addView(ns);
        LinearLayout dimBox = new LinearLayout(this);
        dimBox.setOrientation(LinearLayout.VERTICAL);
        dimBox.addView(subToggle(L.t("Всегда"), L.t("чтобы иконки читались на светлых обоях"), Store.FX_DIM,
                on -> fxEach(p -> p.setDim(on, prefs.getInt(Store.FX_DIM_LEVEL, 30))), extra));
        dimBox.addView(Glass.spacer(this, 10));
        dimBox.addView(subToggle(L.t("Ночью темнее"), L.t("в выбранные часы, утром — как было"), Store.FX_NIGHT, null, night));
        fx.add(new Fx("dim", R.drawable.ic_contrast, L.t("Затемнение"), L.t("Затемнение"),
                L.t("Приглушает обои — всегда или только ночью"),
                null, null, dimBox));

        LinearLayout sp = new LinearLayout(this);
        sp.setOrientation(LinearLayout.VERTICAL);
        sp.addView(Glass.text(this, L.t("Направление"), 13, Glass.WHITE, false));
        sp.addView(Glass.spacer(this, 6));
        sp.addView(segmentedN(SparkleModel.DIR, new String[]{"up", "down", "right", "left", "float"},
                new String[]{"↑", "↓", "→", "←", "✦"}, "up"));
        sp.addView(Glass.spacer(this, 10));
        sp.addView(Glass.text(this, L.t("Цвет"), 13, Glass.WHITE, false));
        sp.addView(Glass.spacer(this, 6));
        sp.addView(segmentedN(SparkleModel.COLOR, new String[]{"gold", "silver", "ice"},
                new String[]{L.t("Золото"), L.t("Серебро"), L.t("Лёд")}, "gold"));
        sp.addView(Glass.spacer(this, 10));
        sp.addView(liveSlider(L.t("Скорость"), SparkleModel.SPEED, 40));
        sp.addView(liveSlider(L.t("Яркость мерцания"), SparkleModel.BRIGHT, 60));
        sp.addView(liveSlider(L.t("Количество"), SparkleModel.AMOUNT, 45));
        fx.add(new Fx("sparkles", R.drawable.ic_sparkle, L.t("Искры"), L.t("Искры"),
                L.t("Плывут поверх обоев и мерцают · немного расходуют заряд"),
                Store.FX_SPARKLES, on -> { fxEach(p -> p.setSparklesEnabled(on)); if (on) sparksPausedHint(true); }, sp));

        if(Store.foldable(this)){
            LinearLayout pick=new LinearLayout(this);
            pick.setGravity(Gravity.CENTER);
            for(String role:new String[]{Store.COVER,Store.INNER}){
                String label=Store.COVER.equals(role)?L.t("Внешний"):L.t("Внутренний");
                TextView chip=Filters.chip(this,label);
                Filters.setOn(this,chip,role.equals(focus));
                chip.setGravity(Gravity.CENTER);
                chip.setOnClickListener(v->{effectFocus=role;build();});
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);
                if(pick.getChildCount()>0)cp.leftMargin=dp(6);
                pick.addView(chip,cp);
            }
            fx.add(new Fx("split",R.drawable.ic_fold,L.t("Экраны"),L.t("Разные эффекты на экранах"),
                    L.t("Настраивайте внешний и внутренний экраны отдельно."),FxPrefs.SPLIT,
                    on->{FxPrefs.setSplit(prefs,on);effectFocus=null;prefs.edit().putString("fx_tab","split").apply();pv.post(this::build);},pick));
        }

        // ---- раскладка ----
        String cur = prefs.getString("fx_tab", "touch");
        boolean known = cur.isEmpty();
        for (Fx f : fx) if (f.id.equals(cur)) known = true;
        if (!known) cur = "touch";
        LinearLayout body = new LinearLayout(this);
        if (wide) {
            // Both columns share one centre between the title and the floating dock.
            body.setOrientation(LinearLayout.HORIZONTAL);
            body.setGravity(Gravity.CENTER_VERTICAL);
            body.setBaselineAligned(false);
            body.setPadding(0,0,0,insetBottom+dp(96));
            // Balance the caption below the preview so the display itself is centred.
            hint.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(pv.getPaddingTop()!=b-t)pv.setPadding(0,b-t,0,0);
            });
            body.addView(pv,new LinearLayout.LayoutParams(0,-2,.48f));
            ScrollView rs=new ScrollView(this);
            rs.setVerticalScrollBarEnabled(false);
            rs.setOverScrollMode(View.OVER_SCROLL_NEVER);
            LinearLayout list=new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            for(Fx f:fx)list.addView(fxRow(f,list,f.id.equals(cur)),lp(list.getChildCount()==0?0:8));
            rs.addView(list,new FrameLayout.LayoutParams(-1,-2));
            LinearLayout.LayoutParams rl=new LinearLayout.LayoutParams(0,-2,.52f);
            rl.leftMargin=dp(28);
            body.addView(rs,rl);
        } else {
            // Внешний экран: макет сверху, под ним полоса значков и настройки выбранного эффекта
            body.setOrientation(LinearLayout.VERTICAL);
            body.addView(pv, new LinearLayout.LayoutParams(-1, -2));
            SmoothBox box = new SmoothBox(this);
            View bar = fxTabs(fx, cur, box);
            LinearLayout.LayoutParams bl2 = new LinearLayout.LayoutParams(-1, -2);
            bl2.topMargin = dp(12);
            bl2.leftMargin=bl2.rightMargin=-dp(6);
            col.setClipChildren(false);
            col.setClipToPadding(false);
            body.setClipChildren(false);
            body.addView(bar, bl2);
            ScrollView ps = new ScrollView(this);        // доходит до низа экрана, уходит под плавающую панель
            ps.setVerticalScrollBarEnabled(false);
            ps.setOverScrollMode(View.OVER_SCROLL_NEVER);
            ps.setClipToPadding(false);
            ps.setPadding(0, 0, 0, insetBottom + dp(110));
            ps.addView(box, new FrameLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 0, 1f);
            sl.topMargin = dp(10);
            body.addView(ps, sl);
        }
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, 0, 1f);
        bl.topMargin = dp(wide ? 6 : 10);
        col.addView(body, bl);
    }

    /** Один эффект: значок, названия, описание, ключ настройки, реакция на включение и его параметры. */
    static final class Fx {
        final String id, tab, title, desc, key;      // key == null — группа: свои переключатели внутри
        final int icon;
        final java.util.function.Consumer<Boolean> onChange;
        final View extra;
        Fx(String id, int icon, String tab, String title, String desc, String key,
           java.util.function.Consumer<Boolean> onChange, View extra) {
            this.id = id; this.icon = icon; this.tab = tab; this.title = title; this.desc = desc;
            this.key = key; this.onChange = onChange; this.extra = extra;
        }
    }

    /** Переключатель внутри группы: название, подпись, а под ним — его параметры (видны, пока включён). */
    View subToggle(String title, String desc, String key, java.util.function.Consumer<Boolean> onChange, View extra) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(Glass.text(this, title, 15, Glass.WHITE, false));
        if (desc != null) tx.addView(Glass.text(this, desc, 12, Glass.TEXT_2, false));
        row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        Glass.Toggle tg = new Glass.Toggle(this, prefs.getBoolean(key, false));
        row.addView(tg);
        box.addView(row);
        SmoothBox eb = null;
        if (extra != null) {
            extra.setPadding(0, dp(10), 0, 0);
            eb = new SmoothBox(this);
            eb.addView(extra, new FrameLayout.LayoutParams(-1, -2));
            eb.setOpen(prefs.getBoolean(key, false), false);
            box.addView(eb, new LinearLayout.LayoutParams(-1, -2));
        }
        SmoothBox feb = eb;
        tg.setListener(on -> {
            prefs.edit().putBoolean(key, on).apply();
            if (feb != null) {
                int grow = on ? fullH(feb.getChildAt(0)) - feb.getHeight() : 0;
                feb.setOpen(on, true);
                if (on) fxReveal(box, grow, 0);
            }
            if (onChange != null) onChange.accept(on);
        });
        return box;
    }


    /** Компактный выбор из нескольких значений: касание — следующее значение по кругу. */
    View cycleChip(String prefix, String key, String[] vals, String[] labels, String def) {
        TextView t = Glass.text(this, "", 14, Glass.WHITE, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(11), dp(10), dp(11));
        t.setBackground(Glass.chrome(this, dp(20), false));
        Runnable show = () -> {
            String cur = prefs.getString(key, def);
            int idx = 0;
            for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) idx = i;
            t.setText(prefix + labels[idx]);
        };
        show.run();
        t.setOnClickListener(v -> {
            String cur = prefs.getString(key, def);
            int idx = 0;
            for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) idx = i;
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            prefs.edit().putString(key, vals[(idx + 1) % vals.length]).apply();
            show.run();
        });
        Glass.press(t);
        return t;
    }

    LinearLayout.LayoutParams lpBelow(int gap) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.bottomMargin = dp(gap);
        return l;
    }

    // The dot follows the open settings panel, independent of the effect's switch.
    private void highlightEffect(View icon,TextView label,View dot,boolean selected){
        boolean animate=dot.isLaidOut();
        if(Boolean.valueOf(selected).equals(dot.getTag()))return;
        dot.setTag(selected);
        float alpha=selected?1f:.38f, scale=selected?1f:0f;
        int color=selected?Glass.WHITE:Glass.TEXT_3;
        icon.animate().cancel();dot.animate().cancel();
        if(label.getTag() instanceof android.animation.ValueAnimator anim)anim.cancel();
        if(!animate){
            icon.setAlpha(alpha);label.setTextColor(color);
            dot.setScaleX(scale);dot.setScaleY(scale);
            return;
        }
        icon.animate().alpha(alpha).setDuration(220).start();
        android.animation.ValueAnimator tint=android.animation.ValueAnimator.ofArgb(label.getCurrentTextColor(),color);
        tint.setDuration(220);
        tint.addUpdateListener(a->label.setTextColor((int)a.getAnimatedValue()));
        label.setTag(tint);
        tint.start();
        dot.animate().scaleX(scale).scaleY(scale).setDuration(selected?300:180)
                .setInterpolator(selected?new android.view.animation.OvershootInterpolator(3f):
                        new android.view.animation.AccelerateInterpolator()).start();
    }


    View fxDot() {
        View d = new View(this);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(Glass.WHITE);
        d.setBackground(g);
        return d;
    }

    /** Same vertical paging gesture and dots as Quick effects, with separate selection. */
    View fxTabs(java.util.List<Fx> fx, String cur, SmoothBox box) {
        int n=fx.size(), perPage=5;
        java.util.List<View> rows=new java.util.ArrayList<>();
        int firstPage=prefs.getInt("fx_settings_page",0);
        int[] last=new int[(n+perPage-1)/perPage];
        for(int i=0;i<last.length;i++)last[i]=i*perPage;
        FrameLayout[] cells = new FrameLayout[n];
        ImageView[] icons = new ImageView[n];
        TextView[] labels = new TextView[n];
        View[] dots = new View[n];
        View[] panels = new View[n];
        Runnable[] paint = new Runnable[1];
        String[] sel = {cur};
        paint[0] = () -> {
            for (int i = 0; i < n; i++) {
                boolean s = fx.get(i).id.equals(sel[0]);
                cells[i].setSelected(s);
                highlightEffect(icons[i],labels[i],dots[i],s);
            }
        };
        for (int i = 0; i < n; i++) {
            Fx f = fx.get(i);
            if(i%perPage==0){
                LinearLayout row=new LinearLayout(this);
                row.setWeightSum(perPage);
                if(n>perPage)row.setPadding(dp(10),0,0,0);
                rows.add(row);
            }
            LinearLayout bar=(LinearLayout)rows.get(i/perPage);
            if(f.id.equals(cur)){firstPage=i/perPage;last[firstPage]=i;}
            FrameLayout cell = new FrameLayout(this);
            LinearLayout in = new LinearLayout(this);
            in.setOrientation(LinearLayout.VERTICAL);
            in.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView ic=Glass.icon(this,f.icon,24);
            FrameLayout iconBox=new FrameLayout(this);
            iconBox.addView(ic,new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));
            in.addView(iconBox,new LinearLayout.LayoutParams(dp(40),dp(40)));
            TextView lb=Glass.text(this,f.tab,11,Glass.TEXT_3,false);
            lb.setMaxLines(1);
            lb.setGravity(Gravity.CENTER);
            lb.setPadding(0,dp(2),0,0);
            lb.setEllipsize(android.text.TextUtils.TruncateAt.END);
            int maxSize=Math.round(lb.getTextSize());
            lb.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1,Math.round(maxSize*.8f)),
                    maxSize,1,android.util.TypedValue.COMPLEX_UNIT_PX);
            in.addView(lb, new LinearLayout.LayoutParams(-1, -2));
            cell.addView(in, new FrameLayout.LayoutParams(-1, -2));
            View dot = fxDot();
            LinearLayout.LayoutParams dl=new LinearLayout.LayoutParams(dp(4),dp(4));
            dl.topMargin=dp(6);
            in.addView(dot,dl);
            cells[i] = cell; icons[i] = ic; labels[i] = lb; dots[i] = dot;
            int idx = i;
            panels[i] = fxPanel(f);
            cell.setOnClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                boolean close = fx.get(idx).id.equals(sel[0]);      // нажали на открытый — закрываем
                sel[0] = close ? "" : fx.get(idx).id;
                prefs.edit().putString("fx_tab", sel[0]).apply();
                paint[0].run();
                box.swap(close ? null : panels[idx]);
                last[idx/perPage]=idx;
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0,-2,1f);
            bar.addView(cell, cl);
        }
        paint[0].run();
        for (int i = 0; i < n; i++) if (fx.get(i).id.equals(cur)) { box.addView(panels[i], new FrameLayout.LayoutParams(-1, -2)); }
        box.setOpen(box.getChildCount() > 0, false);
        View pager=effectPager(rows,firstPage,8,page->{
            int idx=last[page];
            sel[0]=fx.get(idx).id;
            prefs.edit().putInt("fx_settings_page",page).putString("fx_tab",sel[0]).apply();
            paint[0].run();
            box.swap(panels[idx]);
        });
        pager.setBackground(Glass.chrome(this,dp(24),false));
        pager.setPadding(dp(n>perPage?14:6),dp(6),dp(8),dp(9));
        return pager;
    }

    /** Панель эффекта для внешнего экрана: заголовок, строка описания, переключатель, параметры. */
    View fxPanel(Fx f) {
        LinearLayout card = Glass.card(this);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(Glass.text(this, f.title, 16, Glass.WHITE, false));
        TextView d = Glass.text(this, f.desc, 12, Glass.TEXT_2, false);
        d.setPadding(0, dp(3), dp(10), 0);
        tx.addView(d);
        head.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        Glass.Toggle tg = f.key == null ? null : new Glass.Toggle(this, prefs.getBoolean(f.key, false));
        if (tg != null) head.addView(tg);
        card.addView(head);
        fxWire(card, f, tg);
        return card;
    }

    /** Строка эффекта для внутреннего экрана: нажатие раскрывает параметры, остальные сворачиваются. */
    View fxRow(Fx f, LinearLayout list, boolean open) {
        LinearLayout card = Glass.card(this);
        card.setPadding(dp(16),dp(5),dp(16),dp(5));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = Glass.icon(this, f.icon, 22);
        LinearLayout marker=new LinearLayout(this);
        marker.setOrientation(LinearLayout.VERTICAL);
        marker.setGravity(Gravity.CENTER_HORIZONTAL);
        marker.addView(ic);
        View dot=fxDot();
        LinearLayout.LayoutParams dl=new LinearLayout.LayoutParams(dp(4),dp(4));
        dl.topMargin=dp(4);
        marker.addView(dot,dl);
        head.addView(marker);
        TextView t = Glass.text(this, f.title, 16, Glass.WHITE, false);
        t.setIncludeFontPadding(false);
        head.setMinimumHeight(Math.max(dp(40),t.getLineHeight()*2));
        t.setPadding(dp(14), 0, dp(10), 0);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        Glass.Toggle tg = f.key == null ? null : new Glass.Toggle(this, prefs.getBoolean(f.key, false));
        if (tg != null) head.addView(tg);
        else {
            android.widget.ImageView chev = Glass.icon(this, R.drawable.ic_back, 16);   // группа — раскрывается, переключатели внутри
            chev.setRotation(-90);
            chev.setAlpha(0.5f);
            head.addView(chev);
        }
        card.addView(head);
        LinearLayout moreIn = new LinearLayout(this);
        moreIn.setOrientation(LinearLayout.VERTICAL);
        moreIn.setPadding(0,0,0,dp(9));
        TextView d = Glass.text(this, f.desc, 12, Glass.TEXT_2, false);
        d.setPadding(dp(36), dp(6), 0, 0);
        moreIn.addView(d);
        fxWire(moreIn, f, tg);
        SmoothBox more = new SmoothBox(this);
        more.addView(moreIn, new FrameLayout.LayoutParams(-1, -2));
        more.setOpen(open, false);
        card.addView(more, new LinearLayout.LayoutParams(-1, -2));
        card.setBackground(Glass.chrome(this,dp(22),false));
        head.setSelected(open);
        highlightEffect(ic,t,dot,open);
        head.setTag((Runnable)()->highlightEffect(ic,t,dot,head.isSelected()));
        card.setTag(more);
        head.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            boolean wasOpen = more.isOpen();      // нажали на открытую — закрываем
            prefs.edit().putString("fx_tab", wasOpen ? "" : f.id).apply();
            int grow = wasOpen ? 0 : fullH(more.getChildAt(0)) - more.getHeight();
            for (int i = 0; i < list.getChildCount(); i++) {
                View c = list.getChildAt(i);
                boolean me = c == card && !wasOpen;
                if (c.getTag() instanceof SmoothBox) ((SmoothBox) c.getTag()).setOpen(me, true);
                if(c instanceof LinearLayout row){
                    View header=row.getChildAt(0);
                    header.setSelected(me);
                    if(header.getTag() instanceof Runnable update)update.run();
                }
            }
            if (!wasOpen) fxReveal(card, grow, closedAbove(list, card));
        });
        return card;
    }

    /** Карточка, в которой лежит блок (чтобы показать её целиком). */
    View cardOf(View v) {
        // поднимаемся до прямого ребёнка того, что лежит в прокрутке (строка списка или панель эффекта)
        View p = v;
        while (p.getParent() instanceof View) {
            View up = (View) p.getParent();
            if (up.getParent() instanceof ScrollView) return p;
            p = up;
        }
        return v;
    }

    /** Полная высота блока, как если бы он был раскрыт (ширина — текущая). */
    int fullH(View v) {
        if (v == null) return 0;
        int w = v.getWidth() > 0 ? v.getWidth() : ((View) v.getParent()).getWidth();
        v.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1, w), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return v.getMeasuredHeight();
    }

    /** Насколько сожмутся раскрытые строки выше этой (они закрываются одновременно). */
    int closedAbove(LinearLayout list, View card) {
        int d = 0;
        for (int i = 0; i < list.getChildCount(); i++) {
            View c = list.getChildAt(i);
            if (c == card) break;
            if (c.getTag() instanceof SmoothBox && ((SmoothBox) c.getTag()).getHeight() > 0) d += ((SmoothBox) c.getTag()).getHeight();
        }
        return d;
    }

    /**
     * Раскрыли блок — плавно, одновременно с раскрытием, прокручиваем так, чтобы он был виден целиком:
     * всё, что выше, уезжает вверх. Если блок выше экрана — показываем его начало.
     */
    void fxReveal(View target, int grow, int shrinkAbove) {
        ScrollView sv = null;
        for (android.view.ViewParent p = target.getParent(); p != null; p = p.getParent())
            if (p instanceof ScrollView) { sv = (ScrollView) p; break; }
        if (sv == null) return;
        ScrollView s0 = sv;
        int top = 0;
        for (View v = target; v != null && v != s0; v = (View) v.getParent()) top += v.getTop();
        top -= shrinkAbove;
        int bottom = top + target.getHeight() + grow;
        int[] loc = new int[2];
        s0.getLocationOnScreen(loc);
        int topLimit = Math.max(0, insetTop + dp(10) - loc[1]);            // не заезжать под строку состояния
        int visibleBottom = s0.getHeight() - s0.getPaddingBottom();
        int from = s0.getScrollY();
        int to = Math.max(from, bottom - visibleBottom);
        to = Math.min(to, top - topLimit);
        to = Math.max(0, to);
        if (to == from) return;
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(from, to);
        va.setDuration(SmoothBox.OPEN_MS);                 // в такт с раскрытием
        va.setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f));
        va.addUpdateListener(x -> s0.scrollTo(0, (int) x.getAnimatedValue()));
        va.start();
    }

    /** Переключатель и параметры: параметры видны, пока эффект включён. */
    void fxWire(LinearLayout into, Fx f, Glass.Toggle tg) {
        View extra = f.extra;
        if (extra != null) {
            if (extra.getParent() != null) ((android.view.ViewGroup) extra.getParent()).removeView(extra);
            if (f.key != null) extra.setPadding(0, dp(12), 0, 0);
            else extra.setPadding(0, dp(14), 0, 0);
        }
        SmoothBox eb = null;
        if (extra != null && f.key != null) {          // параметры видны, пока эффект включён — раскрываются плавно
            eb = new SmoothBox(this);
            eb.addView(extra, new FrameLayout.LayoutParams(-1, -2));
            eb.setOpen(prefs.getBoolean(f.key, false), false);
            into.addView(eb, new LinearLayout.LayoutParams(-1, -2));
        } else if (extra != null) into.addView(extra);
        if (tg == null) return;
        SmoothBox feb = eb;
        tg.setListener(on -> {
            if (!FxPrefs.SPLIT.equals(f.key)) prefs.edit().putBoolean(f.key, on).apply();
            if (feb != null) {
                int grow = on ? fullH(feb.getChildAt(0)) - feb.getHeight() : 0;
                feb.setOpen(on, true);
                if (on) fxReveal(cardOf(into), grow, 0);
            }
            if (f.onChange != null) f.onChange.accept(on);
        });
    }

    // ----- подстраница «Система» -----

    void buildRotationPage(LinearLayout col){
        LinearLayout rot = new LinearLayout(this);
        TextView summary=Glass.text(this,"",13,Glass.TEXT_2,false);
        Runnable paint=()->{
            Lib.Item item=Store.upcoming(this);
            long due=prefs.getLong(Store.KEY_ROTATED_AT,System.currentTimeMillis())+
                Long.parseLong(prefs.getString(Store.SYS_ROTATE_EVERY,"24"))*3600000L;
            String folder=prefs.getString("sys_folder","");
            summary.setText((folder.isEmpty()?"":folder+" · ")+(item==null?
                (prefs.getBoolean(Store.SYS_ROTATE_FAV,false)?L.t("Добавьте обои в избранное"):L.t("Добавьте ещё обои")):
                L.t("Дальше: ")+item.shown(this)+" · "+android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(due))));
        };
        rot.setOrientation(LinearLayout.VERTICAL);
        rot.addView(Glass.text(this, L.t("Как часто"), 13, Glass.WHITE, false));
        rot.addView(Glass.spacer(this, 6));
        rot.addView(segmentedN(Store.SYS_ROTATE_EVERY, new String[]{"1", "6", "24"},
                new String[]{L.t("Каждый час"), L.t("Каждые 6 ч"), L.t("Раз в день")}, "24",v->summary.post(paint)));
        rot.addView(Glass.spacer(this, 12));
        rot.addView(Glass.text(this, L.t("Из каких обоев"), 13, Glass.WHITE, false));
        rot.addView(Glass.spacer(this, 6));
        rot.addView(segmentedN("sys_rotate_fav_s", new String[]{"all", "fav"}, new String[]{L.t("Все"), L.t("Только избранные")}, "all",
                v -> {prefs.edit().remove("sys_folder").putBoolean(Store.SYS_ROTATE_FAV, "fav".equals(v)).apply();paint.run();}));
        if(!folders().isEmpty()){
            TextView folder=Filters.chip(this,L.t("Выбрать папку"));
            folder.setOnClickListener(v->{
                java.util.List<String> names=new java.util.ArrayList<>(folders());
                names.add(L.t("Все"));
                Glass.sheet(this,L.t("Выбрать папку"),null,names.toArray(new String[0]),i->{
                    if(i>=0&&i<names.size()){
                        prefs.edit().putString("sys_folder",i==names.size()-1?"":names.get(i))
                            .putBoolean(Store.SYS_ROTATE_FAV,false).putString("sys_rotate_fav_s","all").apply();
                        build();
                    }
                });
            });
            rot.addView(folder,lp(10));
        }
        rot.addView(summary,lp(12));paint.run();
        TextView now = Glass.pill(this, L.t("Сменить сейчас"), false);
        now.setOnClickListener(v -> {
            Lib.Item it = Store.next(this);paint.run();
            Toast.makeText(this, it != null ? L.t("Поставлены «") + it.shown(this) + "»" : L.t("В «Моих обоях» пусто"), Toast.LENGTH_SHORT).show();
        });
        rot.addView(now, lp(12));
        col.addView(featureCard(L.t("Смена обоев по расписанию"),
                L.t("Обои меняются по очереди из выбранного списка."),
                Store.SYS_ROTATE, on -> { if (on) prefs.edit().putLong(Store.KEY_ROTATED_AT, System.currentTimeMillis()).apply();paint.run(); }, rot), lp(12));

    }
    void buildStoragePage(LinearLayout col){
        LinearLayout card=Glass.card(this);
        card.addView(Glass.text(this,L.t("Хранилище"),16,Glass.WHITE,false));
        card.addView(storageLine(),lp(10));col.addView(card,lp(12));
    }
    void buildSystemPage(LinearLayout col) {
        // Кнопка в шторке
        LinearLayout tile = Glass.card(this);
        tile.addView(Glass.text(this, L.t("Кнопка в шторке"), 16, Glass.WHITE, false));
        TextView td = Glass.text(this, L.t("Тап — следующие обои из «Моих обоев», по кругу. Долгое нажатие — открыть приложение."),
                13, Glass.TEXT_2, false);
        td.setLineSpacing(0, 1.2f);
        td.setPadding(0, dp(6), 0, 0);
        tile.addView(td);
        TextView add = Glass.pill(this, L.t("Добавить в шторку"), true);
        add.setOnClickListener(v -> addTile());
        tile.addView(add, lp(14));
        buildRotationPage(col);
        col.addView(tile, lp(14));

        col.addView(featureCard(L.t("Скрыть подборку дня"),L.t("В разделе «Мои обои»"),"sys_hide_daily",false,null,null),lp(12));

        col.addView(featureCard(L.t("Цвета системы под обои"),
                L.t("Шторка, переключатели, клавиатура и тематические иконки One UI окрашиваются в тон обоям. ")
                        + L.t("Палитру выберите в «Обои и стиль» → «Цветовая палитра»."),
                Store.SYS_COLORS, true, null, null), lp(12));

        col.addView(featureCard(L.t("Экономия заряда"),
                L.t("В режиме энергосбережения или когда заряда меньше 20% обои не проигрывают анимацию и искры — сразу показывают финальный кадр."),
                Store.SYS_SAVER, null, null), lp(12));
        buildStoragePage(col);
    }

    void addTile() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            android.app.StatusBarManager sbm = getSystemService(android.app.StatusBarManager.class);
            sbm.requestAddTileService(new ComponentName(this, W27TileService.class), "Fold Flow 2",
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_tile),
                    getMainExecutor(), r -> runOnUiThread(() -> Toast.makeText(this,
                            r == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED
                                    || r == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                                    ? L.t("Кнопка в шторке") : L.t("Можно добавить вручную: шторка → ✎ → Fold Flow 2"), Toast.LENGTH_LONG).show()));
        } else {
            Toast.makeText(this, L.t("Шторка → ✎ «Изменить» → перетащите Fold Flow 2"), Toast.LENGTH_LONG).show();
        }
    }

    /** Ползунок, который сразу применяет значение (предпросмотр меняется прямо во время движения). */
    // ---------- обновления ----------

    Updater.Info pendingUpdate;

    /** Найденная в фоне новая версия (или null). Хранится в настройках, чтобы значок был виден сразу. */
    Updater.Info availableUpdate() {
        long code = prefs.getLong("upd_code", 0);
        if (code <= Updater.installedCode(this)) return null;
        Updater.Info i = new Updater.Info();
        i.code = code;
        i.name = prefs.getString("upd_name", String.valueOf(code));
        i.notes = prefs.getString("upd_notes", "");
        i.apk = prefs.getString("upd_apk", "");
        i.sha256 = prefs.getString("upd_sha256", "");
        return i.valid() ? i : null;
    }

    void rememberUpdate(Updater.Info i) {
        prefs.edit().putLong("upd_code", i.code).putString("upd_name", i.name).putString("upd_notes", i.notes)
                .putString("upd_apk", i.apk).putString("upd_sha256", i.sha256).putLong("upd_checked", System.currentTimeMillis()).apply();
    }

    void refreshUpdateBadge() {
        if (dock != null) dock.setBadge(tabIndex("settings"), availableUpdate() != null);
    }

    boolean firstCheckDone;
    long lastAutoCheck;

    /** Тихая проверка при открытии приложения. */
    void autoCheckUpdate() {
        if (!Net.online(this)) return;
        long now = System.currentTimeMillis();
        if (!firstCheckDone) firstCheckDone = true;                       // при каждом запуске — сразу
        else if (now - lastAutoCheck < 2 * 60_000L) return;              // дальше — не чаще раза в 2 минуты
        lastAutoCheck = now;
        Bg.run(() -> {
            try {
                Updater.Info i = Updater.fetch();
                runOnUiThread(() -> {
                    boolean had = availableUpdate() != null;
                    rememberUpdate(i);
                    boolean has = availableUpdate() != null;
                    refreshUpdateBadge();
                    if (had != has && "settings".equals(tab) && sub == null && !isFinishing()) build();
                });
            } catch (Throwable ignored) { }
        });
    }

    /** Карточка «Доступно обновление» вверху настроек. */
    View updateCard(Updater.Info u) {
        LinearLayout c = Glass.card(this);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView k = caps(L.t("ДОСТУПНО ОБНОВЛЕНИЕ"));
        tx.addView(k);
        tx.addView(Glass.title(this, L.t("Версия ") + u.name, 20));
        top.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(countBadge("1"));
        c.addView(top);
        if (!u.notes.isEmpty()) {
            TextView n = Glass.text(this, u.notes, 13, Glass.TEXT_2, false);
            n.setLineSpacing(0, 1.2f);
            n.setPadding(0, dp(8), 0, 0);
            c.addView(n);
        }
        LinearLayout go = Glass.orbPill(this, R.drawable.ic_download, L.t("Обновить"));
        go.setOnClickListener(v -> startUpdate(u));
        c.addView(go, lp(14));
        return c;
    }

    /** Белый кружок с цифрой — как счётчик уведомлений. */
    void checkUpdate() {
        Object[] st = statusSheet(L.t("Обновления"), L.t("Проверяем…"));
        Dialog d = (Dialog) st[0];
        Bg.run(() -> {
            Updater.Info info = null;
            String err = null;
            try { info = Updater.fetch(); } catch (Throwable e) { err = e.getMessage(); }
            Updater.Info fInfo = info;
            String fErr = err;
            runOnUiThread(() -> {
                d.dismiss();
                if (fInfo != null) {
                    boolean had = availableUpdate() != null;
                    rememberUpdate(fInfo);
                    refreshUpdateBadge();
                    if (had != (availableUpdate() != null)) build();
                }
                if (fInfo == null) {
                    Store.log(this, L.t("проверка обновлений: ") + fErr);
                    Glass.sheet(this, L.t("Не удалось проверить"), L.t("Нет связи с сервером обновлений. Попробуйте позже."),
                            new String[]{L.t("Закрыть")}, null);
                } else if (fInfo.code <= Updater.installedCode(this)) {
                    Glass.sheet(this, L.t("Обновлений нет"), L.t("Установлена последняя версия ") + Updater.installedName(this) + ".",
                            new String[]{L.t("Закрыть")}, null);
                } else {
                    String msg = L.t("Доступна версия ") + fInfo.name + L.t(" (сейчас ") + Updater.installedName(this) + ")."
                            + (fInfo.notes.isEmpty() ? "" : "\n\n" + fInfo.notes);
                    Glass.sheet(this, L.t("Новая версия"), msg, new String[]{L.t("Установить"), L.t("Позже")}, i -> {
                        if (i == 0) startUpdate(fInfo);
                    });
                }
            });
        });
    }

    void startUpdate(Updater.Info info) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            pendingUpdate = info;
            Glass.sheet(this, L.t("Нужно разрешение"),
                    L.t("Разрешите Fold Flow 2 устанавливать обновления: в открывшихся настройках включите переключатель и вернитесь назад."),
                    new String[]{L.t("Открыть настройки"), L.t("Отмена")}, i -> {
                        if (i != 0) { pendingUpdate = null; return; }
                        startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName())));
                    });
            return;
        }
        Object[] st = statusSheet(L.t("Обновление ") + info.name, L.t("Скачиваем… 0%"));
        Dialog d = (Dialog) st[0];
        TextView t = (TextView) st[1];
        Bg.run(() -> {
            try {
                java.io.File apk = Updater.download(this, info, pct -> runOnUiThread(() -> t.setText(L.t("Скачиваем… ") + pct + "%")));
                runOnUiThread(() -> t.setText(L.t("Устанавливаем…")));
                Updater.install(this, apk);
                runOnUiThread(d::dismiss);
            } catch (Throwable e) {
                Store.log(this, L.t("обновление: ") + e.getClass().getSimpleName() + " " + e.getMessage());
                runOnUiThread(() -> {
                    d.dismiss();
                    Glass.sheet(this, L.t("Не получилось"), L.t("Не удалось скачать или установить обновление."),
                            new String[]{L.t("Закрыть")}, null);
                });
            }
        });
    }
}
