package com.george.w27wall;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Журнал событий обоев — для поиска проблем. */
public class DiagActivity extends Activity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Glass.edgeToEdge(this);
        build();
    }

    private void build() {
        SharedPreferences p = Store.prefs(this);
        FrameLayout root = Glass.backdrop(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int m = Glass.dp(this, 18);
        col.setPadding(m, m, m, m * 2);
        scroll.addView(col);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        scroll.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(0, i.top, 0, i.bottom);
            return ins;
        });

        LinearLayout head = new LinearLayout(this);
        android.view.View back = Glass.circle(this, R.drawable.ic_back, 48);
        back.setOnClickListener(v -> finish());
        head.addView(back);
        col.addView(head);

        col.addView(Glass.title(this, L.t("Диагностика"), 32), lp(18));
        TextView editor=Glass.pill(this,Store.foldable(this)?L.t("Моя пара"):L.t("Мой фрагмент"),false);
        editor.setOnClickListener(v->startActivity(new android.content.Intent(this,PairEditor.class)));
        col.addView(editor,lp(14));
        col.addView(Glass.text(this,
                L.t("Внешний: ") + (p.getBoolean(Store.installedKey(Store.COVER), false) ? L.t("установлено") : L.t("нет"))
                + L.t(" · Внутренний: ") + (p.getBoolean(Store.installedKey(Store.INNER), false) ? L.t("установлено") : L.t("нет")),
                13, Glass.TEXT_2, false), lp(4));

        // Тест: вести себя как обычный (не складной) телефон — склейки коллекции, анимация при каждом показе
        LinearLayout tp = Glass.card(this);
        LinearLayout tpr = new LinearLayout(this);
        tpr.setGravity(android.view.Gravity.CENTER_VERTICAL);
        tpr.addView(Glass.text(this, L.t("Как обычный телефон (тест)"), 15, Glass.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1f));
        Glass.Toggle tt = new Glass.Toggle(this, p.getBoolean(Store.TEST_PHONE, false));
        tt.setListener(on -> p.edit().putBoolean(Store.TEST_PHONE, on).apply());
        tpr.addView(tt);
        tp.addView(tpr);
        TextView tdsc = Glass.text(this, L.t("Приложение считает телефон не складным: один экран, пары коллекции скачиваются склейкой, анимация — при каждом показе. Уже скачанные пары скачайте заново."), 12, Glass.TEXT_2, false);
        tdsc.setPadding(0, Glass.dp(this, 6), 0, 0);
        tp.addView(tdsc);
        col.addView(tp, lp(14));

        // Источники для разработчика: каталог Wallhaven (у сайта нет прав на картинки — в версии для всех его нет)
        LinearLayout ds = Glass.card(this);
        LinearLayout dsr = new LinearLayout(this);
        dsr.setGravity(android.view.Gravity.CENTER_VERTICAL);
        dsr.addView(Glass.text(this, L.t("Источники для разработчика"), 15, Glass.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1f));
        Glass.Toggle dst = new Glass.Toggle(this, p.getBoolean(Store.DEV_SOURCES, false));
        dst.setListener(on -> p.edit().putBoolean(Store.DEV_SOURCES, on).apply());
        dsr.addView(dst);
        ds.addView(dsr);
        TextView dsd = Glass.text(this, L.t("Показывает в «Каталоге» вкладку Wallhaven, как раньше. Только для проверки: у сайта нет прав на картинки, поэтому у других этой вкладки нет. Изменение видно после перезапуска приложения."), 12, Glass.TEXT_2, false);
        dsd.setPadding(0, Glass.dp(this, 6), 0, 0);
        ds.addView(dsd);
        col.addView(ds, lp(14));

        // Номер устройства для ИИ: по нему вручную начисляются генерации (до покупок в Google Play)
        LinearLayout ai = Glass.card(this);
        ai.addView(Glass.text(this, L.t("Номер устройства для ИИ"), 15, Glass.WHITE, false));
        String aiId = Ai.uid(this);
        TextView aiv = Glass.text(this, aiId, 14, 0xFFD8D8DC, false);
        aiv.setTextIsSelectable(true);
        aiv.setPadding(0, Glass.dp(this, 6), 0, 0);
        ai.addView(aiv);
        TextView aid = Glass.text(this, L.t("Нужен, чтобы начислить генерации вручную (Cloud Shell → grant.sh). Нажмите на карточку — номер скопируется."), 12, Glass.TEXT_2, false);
        aid.setPadding(0, Glass.dp(this, 6), 0, 0);
        ai.addView(aid);
        ai.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Fold Flow 2 AI", aiId));
            android.widget.Toast.makeText(this, L.t("Номер скопирован"), android.widget.Toast.LENGTH_SHORT).show();
        });
        col.addView(ai, lp(14));

        LinearLayout launch = Glass.card(this);
        boolean ru = L.russian();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.addView(Glass.text(this, ru ? "Исходный запуск" : "Original start",
                15, Glass.WHITE, true), new LinearLayout.LayoutParams(0, -2, 1f));
        Glass.Toggle original = new Glass.Toggle(this, p.getBoolean(PairLaunch.ORIGINAL, false));
        original.setListener(on -> p.edit().putBoolean(PairLaunch.ORIGINAL, on).apply());
        row.addView(original);
        launch.addView(row);
        TextView hint = Glass.text(this, ru
                ? "Включите для сравнения без предварительной подготовки и ускорения при раскрытии. Действует на все видеопары коллекции."
                : "Enable to compare without preloading or catch-up on unfold. Applies to all video pairs in the collection.",
                12, Glass.TEXT_2, false);
        hint.setPadding(0, Glass.dp(this, 6), 0, Glass.dp(this, 10));
        launch.addView(hint);
        String report = p.getString(PairLaunch.LAST, "");
        launch.addView(Glass.text(this, report.isEmpty()
                ? (ru ? "Пока нет замеров" : "No measurements yet")
                : (ru ? "Последнее раскрытие\n" : "Last unfold\n") + report, 13, Glass.WHITE, false));
        col.addView(launch, lp(14));

        if(FoldGL.supported()){
            LinearLayout model = Glass.card(this);
            LinearLayout modelRow = new LinearLayout(this);
            modelRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            modelRow.addView(Glass.text(this, ru ? "3D-модель телефона" : "3D phone model",
                    15, Glass.WHITE, true),new LinearLayout.LayoutParams(0,-2,1f));
            Glass.Toggle modelToggle = new Glass.Toggle(this,p.getBoolean(FoldGL.ENABLED,true));
            modelToggle.setListener(on -> p.edit().putBoolean(FoldGL.ENABLED,on).apply());
            modelRow.addView(modelToggle);
            model.addView(modelRow);
            TextView modelHint=Glass.text(this,ru
                    ? "Только для анимации раскрытия в предпросмотре. Выключите для сравнения с обычным вариантом."
                    : "Only affects unfolding in the preview. Turn off to compare with the standard version.",
                    12, Glass.TEXT_2,false);
            modelHint.setPadding(0,Glass.dp(this,6),0,0);
            model.addView(modelHint);
            String[] timing=p.getString(FoldGL.LAST,"").split(",");
            if(timing.length==4){
                String stats=ru
                        ? "Последнее раскрытие · отправка кадров\n"+timing[0]+" кадр/с · наибольший интервал "+timing[1]+" мс\n"+
                          "Подготовка до "+timing[2]+" мс · отправка до "+timing[3]+" мс"
                        : "Last unfold · frame submission\n"+timing[0]+" fps · longest gap "+timing[1]+" ms\n"+
                          "Preparation up to "+timing[2]+" ms · swap up to "+timing[3]+" ms";
                model.addView(Glass.text(this,stats,13,Glass.WHITE,false));
            }
            col.addView(model,lp(14));
        }

        // Проверка шарнира: какой точностью угол доходит до обычного приложения
        LinearLayout hc = Glass.card(this);
        hc.addView(Glass.text(this, L.t("Угол шарнира"), 15, Glass.WHITE, true));
        TextView hv = Glass.text(this, "—", 30, Glass.WHITE, true);
        hv.setTypeface(Typeface.MONOSPACE);
        hc.addView(hv);
        TextView hi = Glass.text(this, "", 12, Glass.TEXT_2, false);
        hi.setTypeface(Typeface.MONOSPACE);
        hc.addView(hi);
        hc.addView(Glass.text(this, L.t("Медленно прикройте и откройте телефон и посмотрите, у какого датчика значения меняются плавно, по градусу."), 12, Glass.TEXT_3, false));
        col.addView(hc, lp(14));
        startHinge(hv, hi);

        LinearLayout card = Glass.card(this);
        TextView log = Glass.text(this, (Store.logText(this).isEmpty() ? L.t("Пока пусто") : Store.logText(this)), 12, Glass.TEXT_2, false);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextIsSelectable(true);
        card.addView(log);
        String stall = p.getString(W27App.STALL, "");
        if (!stall.isEmpty()) {
            TextView detail = Glass.text(this, "\n" + stall, 12, Glass.TEXT_2, false);
            detail.setTypeface(Typeface.MONOSPACE);
            detail.setTextIsSelectable(true);
            card.addView(detail);
        }
        col.addView(card, lp(14));

        TextView clear = Glass.pill(this, L.t("Очистить журнал"), false);
        clear.setOnClickListener(v -> { Store.clearLog(this); p.edit().remove(PairLaunch.LAST).remove(W27App.STALL).remove("ui_delay_at").apply(); build(); });
        col.addView(clear, lp(14));
        TextView tr = Glass.pill(this, "Подробный журнал на 2 минуты", true);
        tr.setOnClickListener(v -> {
            Store.clearLog(this);
            Store.prefs(this).edit().putLong("trace_until", android.os.SystemClock.elapsedRealtime() + 120_000).apply();
            android.widget.Toast.makeText(this, "Записываю 2 минуты: заблокируйте и разблокируйте телефон 2–3 раза, потом вернитесь сюда", android.widget.Toast.LENGTH_LONG).show();
        });
        col.addView(tr, lp(10));

        setContentView(root);
    }

    private android.hardware.SensorManager sm;

    /**
     * Живые значения всех датчиков складывания: стандартный угол Android и собственные датчики Samsung.
     * Для каждого — текущее значение, сколько разных значений пришло и сколько событий в секунду.
     */
    private void startHinge(TextView big, TextView info) {
        stopHinge();
        sm = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        if (sm == null) return;
        java.util.List<android.hardware.Sensor> list = new java.util.ArrayList<>();
        for (android.hardware.Sensor x : sm.getSensorList(android.hardware.Sensor.TYPE_ALL)) {
            String n = (x.getName() + " " + x.getStringType()).toLowerCase(java.util.Locale.ROOT);
            if ((n.contains("hinge") || n.contains("angle") || n.contains("fold")) && !n.contains("hall")) list.add(x);
        }
        if (list.isEmpty()) { big.setText(L.t("нет датчика")); return; }
        int N = list.size();
        float[][] val = new float[N][];
        java.util.List<java.util.Set<Float>> seen = new java.util.ArrayList<>();
        long[] cnt = new long[N]; long[] t0 = new long[N]; float[] rate = new float[N];
        boolean[] ok = new boolean[N];
        for (int k = 0; k < N; k++) { seen.add(new java.util.TreeSet<>()); t0[k] = android.os.SystemClock.elapsedRealtime(); }
        Runnable paint = () -> {
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < N; k++) {
                android.hardware.Sensor x = list.get(k);
                sb.append(k == 0 ? "" : "\n\n").append(x.getName()).append("\n  ").append(x.getStringType());
                if (!ok[k]) { sb.append(L.t("\n  нет доступа")); continue; }
                sb.append(L.t("\n  значение: "));
                if (val[k] == null) sb.append("—");
                else for (int v = 0; v < Math.min(3, val[k].length); v++) sb.append(v == 0 ? "" : " / ").append(String.format(java.util.Locale.ROOT, "%.1f", val[k][v]));
                sb.append(L.t("\n  разных значений: ")).append(seen.get(k).size())
                  .append(L.t(" · событий/с: ")).append(Math.round(rate[k]))
                  .append(L.t(" · шаг: ")).append(x.getResolution());
            }
            info.setText(sb.toString());
        };
        hingeLs.clear();
        for (int k = 0; k < N; k++) {
            int kk = k;
            android.hardware.SensorEventListener l = new android.hardware.SensorEventListener() {
                @Override public void onSensorChanged(android.hardware.SensorEvent e) {
                    val[kk] = e.values.clone();
                    seen.get(kk).add(Math.round(e.values[0] * 10f) / 10f);
                    cnt[kk]++;
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (now - t0[kk] >= 1000) { rate[kk] = cnt[kk] * 1000f / (now - t0[kk]); cnt[kk] = 0; t0[kk] = now; }
                    if (kk == 0 || list.get(kk).getStringType().contains("folding_angle"))
                        big.setText(String.format(java.util.Locale.ROOT, "%.1f°", e.values[0]));
                    paint.run();
                }
                @Override public void onAccuracyChanged(android.hardware.Sensor s, int a) { }
            };
            try { ok[k] = sm.registerListener(l, list.get(k), android.hardware.SensorManager.SENSOR_DELAY_FASTEST); }
            catch (Throwable e) { ok[k] = false; }
            if (ok[k]) hingeLs.add(l);
        }
        paint.run();
    }

    private final java.util.List<android.hardware.SensorEventListener> hingeLs = new java.util.ArrayList<>();

    private void stopHinge() {
        if (sm != null) for (android.hardware.SensorEventListener l : hingeLs) sm.unregisterListener(l);
        hingeLs.clear();
    }

    @Override protected void onDestroy() { stopHinge(); super.onDestroy(); }

    private String lockInfo() {
        android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(this);
        android.app.WallpaperInfo wi = wm.getWallpaperInfo();
        return "живые: " + (wi == null ? "нет" : wi.getPackageName()) + " · id дом " + wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM)
                + " · id блок " + wm.getWallpaperId(android.app.WallpaperManager.FLAG_LOCK);
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Glass.dp(this, top);
        return l;
    }
}
