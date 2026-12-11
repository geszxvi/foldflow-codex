package com.george.w27wall;

import android.content.Intent;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Кнопка в шторке: тап — следующие обои из «Моих обоев», долгое нажатие — открыть приложение. */
public class W27TileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        refresh(null);
    }

    @Override
    public void onClick() {
        super.onClick();
        Lib.Item it = Store.next(this);
        if (it != null) Store.log(this, L.t("кнопка в шторке: поставлены «") + it.name + "»");
        refresh(it);
    }

    private void refresh(Lib.Item now) {
        Tile t = getQsTile();
        if (t == null) return;
        if (now == null) {
            String id = Store.prefs(this).getString(Store.activeKey(Store.INNER),
                    Store.prefs(this).getString(Store.activeKey(Store.COVER), null));
            now = Lib.get(this, id);
        }
        t.setIcon(Icon.createWithResource(this, R.drawable.ic_tile));
        t.setLabel("Fold Flow 2");
        t.setSubtitle(now != null ? now.name : L.t("Нет обоев"));
        t.setState(now != null ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
