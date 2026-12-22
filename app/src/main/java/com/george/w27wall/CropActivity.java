package com.george.w27wall;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Обрезка обоев ровно под экран(ы). Работает и для картинок, и для видео
 * (для видео рамка ставится по кадру из середины).
 * Extras: "item" — id обоев из «Мои обои», "screens" — экраны по порядку.
 */
public class CropActivity extends Activity {
    private final WallpaperStorage.Review review = new WallpaperStorage.Review();

    @Override protected void onDestroy() {
        review.close();
        super.onDestroy();
    }


    private CropView crop;
    private TextView title, save, step;
    private Lib.Item item;
    private String[] screens;
    private int index;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Glass.edgeToEdge(this);
        item = review.open(this, getIntent().getStringExtra("item"));
        Lib.restoreDraft(getIntent().getExtras(),item);
        screens = getIntent().getStringArrayExtra("screens");
        if (item == null || screens == null || screens.length == 0) { finish(); return; }
        setResult(RESULT_CANCELED, getIntent());

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF050608);
        crop = new CropView(this);
        root.addView(crop, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = Glass.card(this);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        title = Glass.text(this, "", 18, Glass.WHITE, true);
        title.setGravity(Gravity.CENTER);
        step = Glass.text(this, "", 13, Glass.TEXT_2, false);
        step.setGravity(Gravity.CENTER);
        top.addView(title);
        top.addView(step);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(top, tlp);

        LinearLayout bar = new LinearLayout(this);
        TextView cancel = Glass.pill(this, L.t("Отмена"), false);
        cancel.setOnClickListener(v -> finish());
        save = Glass.pill(this, "", true);
        save.setOnClickListener(v -> saveCurrent());
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, -2, 1f);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, -2, 1f);
        b.leftMargin = Glass.dp(this, 12);
        bar.addView(cancel, a);
        bar.addView(save, b);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(bar, blp);

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars());
            int m = Glass.dp(this, 16);
            tlp.setMargins(m, i.top + m, m, 0);
            top.setLayoutParams(tlp);
            blp.setMargins(m, 0, m, i.bottom + m);
            bar.setLayoutParams(blp);
            crop.setInsets(i.top + Glass.dp(this, 110), i.bottom + Glass.dp(this, 96));
            return ins;
        });
        setContentView(root);

        Bitmap bmp = Lib.decode(Lib.still(this, item, template(screens[0]), "mid"), 2400);
        if (bmp == null) {
            Toast.makeText(this, L.t("Не удалось открыть файл"), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        crop.setImage(bmp, Store.aspect(this, screens[0]), existing(screens[0]));
        showStep();
    }

    /** Из чего делаем половинку: уже существующая половинка или исходный файл. */
    private Lib.Slot template(String screen) {
        Lib.Slot s = item.slot(screen);
        return s != null ? s : item.base;
    }

    private float[] existing(String screen) {
        Lib.Slot s = item.slot(screen);
        return s == null ? null : s.crop;
    }

    private void showStep() {
        String s = screens[index];
        title.setText(Store.title(s));
        step.setText((screens.length > 1 ? L.t("Шаг ") + (index + 1) + L.t(" из ") + screens.length + " · " : "")
                + L.t("двигайте одним пальцем, масштабируйте двумя"));
        save.setText(index == screens.length - 1 ? L.t("Сохранить") : L.t("Далее"));
    }

    private void saveCurrent() {
        Lib.Slot slot = template(screens[index]).copy();
        slot.crop = crop.getCrop();
        item.setSlot(screens[index], slot);
        if (index < screens.length - 1) {
            String prevSrc = template(screens[index]).src;
            index++;
            Lib.Slot next = template(screens[index]);
            if (next.src.equals(prevSrc)) {
                crop.setAspect(Store.aspect(this, screens[index]), existing(screens[index]));
            } else {
                Bitmap bmp = Lib.decode(Lib.still(this, item, next, "mid"), 2400);
                if (bmp != null) crop.setImage(bmp, Store.aspect(this, screens[index]), existing(screens[index]));
            }
            showStep();
        } else {
            if(getIntent().getBooleanExtra("draft",false)){
                Bundle b=new Bundle();Lib.draft(b,item);getIntent().putExtras(b);
            } else if (!MediaImport.save(this, item)) return;
            setResult(RESULT_OK, getIntent());
            finish();
        }
    }
}
