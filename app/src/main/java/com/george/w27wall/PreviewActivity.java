package com.george.w27wall;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;

/** Host the same preview used by Screens, with a specific item or online video. */
public class PreviewActivity extends Activity {
    private final WallpaperStorage.Review review = new WallpaperStorage.Review();

    @Override protected void onDestroy() {
        review.close();
        super.onDestroy();
    }

    private ScreenPreview preview;
    private String screen,coverUrl,innerUrl;
    private Lib.Item item;
    private Boolean darkText;
    private boolean paused,openPair;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        Glass.edgeToEdge(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        Intent data=getIntent();
        item=review.open(this,data.getStringExtra("item"));
        Lib.restoreDraft(data.getExtras(),item);
        coverUrl=data.getStringExtra("cover_url");
        innerUrl=data.getStringExtra("inner_url");
        if(data.hasExtra("dark_text"))darkText=data.getBooleanExtra("dark_text",false);
        if(item!=null&&!Store.foldable(this)&&item.cover==null)item.cover=item.any();
        boolean cover=coverUrl!=null||item!=null&&item.cover!=null;
        boolean inner=innerUrl!=null||item!=null&&item.inner!=null;
        if(!cover&&!inner){finish();return;}
        String role=state==null?data.getStringExtra("screen"):state.getString("screen");
        if(role==null)role=Store.foldable(this)?Store.screenFor(getDisplay()):Store.COVER;
        if(!inner)role=Store.COVER;
        if(!cover)role=Store.INNER;
        openPair=state==null&&data.getBooleanExtra("sequence",false)&&Store.foldable(this)&&cover&&inner;
        if(openPair)role=Store.INNER;
        switchScreen(role,state==null?data.getBooleanExtra("icons",Store.prefs(this).getBoolean("mock_icons",false)):state.getBoolean("icons"));
    }
    void switchScreen(String role,boolean icons){
        if(preview!=null)preview.pause();
        screen=role;
        preview=new ScreenPreview(this,item,icons,darkText,coverUrl,innerUrl);
        preview.show(screen,openPair);
        openPair=false;
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putString("screen",screen);
        if(preview!=null)out.putBoolean("icons",preview.iconsVisible());
    }
    @Override protected void onPause(){
        if(preview!=null)preview.pause();
        paused=true;
        super.onPause();
    }
    @Override protected void onResume(){
        super.onResume();
        if(paused&&preview!=null)preview.resume();
        paused=false;
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(preview!=null)switchScreen(screen,preview.iconsVisible());
    }
}
