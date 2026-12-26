package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.Consumer;
import java.util.function.Function;
import static com.george.w27wall.Glass.dp;

/** Choose a separately rendered work before starting any video download. */
final class ColorPicker {
    private static View dot(Activity a, int color, int size, boolean selected) {
        View view = new View(a);
        GradientDrawable disk = new GradientDrawable();
        disk.setShape(GradientDrawable.OVAL);
        disk.setColor(color);
        disk.setStroke(dp(a,selected ? 2 : 1),selected ? 0xFFFFFFFF : 0x66FFFFFF);
        view.setBackground(disk);
        int d = dp(a,size);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d,d);
        lp.setMarginStart(dp(a,3));
        view.setLayoutParams(lp);
        return view;
    }

    static void badge(Activity a, FrameLayout tile, Collection.Pair current) {
        LinearLayout strip = new LinearLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xBC080B12);
        bg.setCornerRadius(dp(a,16));
        strip.setBackground(bg);
        strip.setPadding(dp(a,2),dp(a,5),dp(a,5),dp(a,5));
        for (Collection.Pair p : current.colors)
            strip.addView(dot(a,p.swatch,13,p==current));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);
        lp.leftMargin = lp.bottomMargin = dp(a,6);
        tile.addView(strip,lp);
    }

    static void show(Activity a, Collection.Pair current, Function<Collection.Pair,String> status,
                     Consumer<Collection.Pair> pick) {
        Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = Glass.sheetBox(a);
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Glass.title(a,current.title,20),new LinearLayout.LayoutParams(0,-2,1));
        View close = Glass.circle(a,R.drawable.ic_close,44);
        close.setContentDescription(L.t("Закрыть"));
        close.setOnClickListener(v -> dialog.dismiss());
        head.addView(close);
        box.addView(head);
        box.addView(Glass.text(a,L.t("Выберите цвет"),14,Glass.TEXT_2,false));
        ScrollView scroll = new ScrollView(a);
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        box.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        for (Collection.Pair p : current.colors) {
            boolean chosen = p == current;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Glass.chrome(a,dp(a,18),chosen));
            int pad = dp(a,10);
            row.setPadding(pad,pad,dp(a,16),pad);
            boolean phone = Collection.portrait(a,p);
            ImageView image = new ImageView(a);
            int w = dp(a,phone ? 36 : 78);
            image.setBackgroundColor(0xFF090A0B);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Glass.roundClip(image,dp(a,9));
            Thumbs.collection(a,phone ? p.phoneThumb : p.thumb,image,w);
            row.addView(image,new LinearLayout.LayoutParams(w,dp(a,phone ? 76 : 58)));
            LinearLayout details = new LinearLayout(a);
            details.setOrientation(LinearLayout.VERTICAL);
            details.setPadding(dp(a,12),0,dp(a,6),0);
            details.addView(Glass.text(a,p.color,16,Glass.WHITE,true));
            String detail = status.apply(p);
            TextView subtitle = Glass.text(a,detail,13,Glass.TEXT_2,false);
            details.addView(subtitle);
            row.addView(details,new LinearLayout.LayoutParams(0,-2,1));
            row.addView(dot(a,p.swatch,22,chosen));
            row.setSelected(chosen);
            row.setContentDescription(p.color+" · "+detail);
            Glass.press(row);
            row.setOnClickListener(v -> { dialog.dismiss(); pick.accept(p); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin = dp(a,10);
            rows.addView(row,lp);
        }
        Glass.showSheet(a,dialog,box);
    }

    private ColorPicker() {}
}
