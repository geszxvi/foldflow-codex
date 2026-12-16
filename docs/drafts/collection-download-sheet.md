# Плашка загрузки коллекции

Черновик от 16 декабря 2026 года. По решению владельца с версии 12.8.12 прогресс в коллекции показывает только кольцо. Воспроизвести прежний вариант можно по [снимку LibraryPart.java версии 12.8.11](https://github.com/geszxvi/foldflow-codex/blob/1c1de9d39a0e417b650f1470aa5460fe24eb3178/app/src/main/java/com/george/w27wall/LibraryPart.java#L607-L702). Ниже сохранена реализация из этого снимка. Она не входит в сборку. При переносе использовать только части, относящиеся к диалогу, сохраняя актуальную обработку загрузок и ошибок.

```java
    /** Найти в окне строку с этим текстом (чтобы показать проценты загрузки). */
    static TextView findText(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return (TextView) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { TextView t = findText(g.getChildAt(i), text); if (t != null) return t; }
        }
        return null;
    }

    /** Скачать пару из коллекции и открыть «Применить» (если передумать — обои не сохранятся). */
    void openCollection(Collection.Pair p) {
        if (transfers.containsKey(p.id)) return;
        Lib.Item same = Lib.byOrigin(this, Collection.origin(this, p));
        Lib.Item older = null;                           // та же пара, но старой версии (или без метки) — заменим новой
        if (same == null) {
            String nm = "Fold Flow 2 · " + p.name;
            for (Lib.Item x : Lib.all(this)) if (x.kept && "collection".equals(x.tag) && (nm.equals(x.name) || ("Fold Flow · " + p.name).equals(x.name))) { older = x; break; }
            if (older != null && !Net.online(this)) { same = older; older = null; }   // без сети — открыть, что есть
        }
        if (same != null) {                              // эта пара уже в «Моих обоях» — открыть её, а не качать заново
            Intent x = new Intent(this, ApplyActivity.class);
            x.putExtra("item", same.id);
            startActivityForResult(x, REQ_APPLY_ITEM);
            return;
        }
        if (!Net.online(this)) { android.widget.Toast.makeText(this, Net.offlineText(), android.widget.Toast.LENGTH_LONG).show(); return; }
        String msg = Store.foldable(this) ? L.t("Пара для обоих экранов, пара секунд…") : L.t("Пара секунд…");
        android.app.Dialog wait = Glass.sheet(this, L.t("Загружаем «") + p.name + "»", msg, new String[]{}, null);
        TextView line = wait.getWindow() == null ? null : findText(wait.getWindow().getDecorView(), msg);
        Transfer t = new Transfer(p, older, wait, line);
        transfers.put(p.id,t);
        DownloadRing.update(p.id,0);
        t.start(getApplicationContext());
    }

    // Main-thread state survives rebuilding the grid or recreating the Activity on unfold.
    private static final java.util.Map<String,Transfer> transfers = new java.util.LinkedHashMap<>();
    private static final android.os.Handler transferUi = new android.os.Handler(android.os.Looper.getMainLooper());
    private static java.lang.ref.WeakReference<LibraryPart> foreground = new java.lang.ref.WeakReference<>(null);

    static int collectionProgress(String key) {
        Transfer t = transfers.get(key);
        return t == null || t.done ? -1 : t.percent;
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        foreground = new java.lang.ref.WeakReference<>(this);
        deliverTransfer();
    }

    @Override protected void onPause() {
        if (foreground.get() == this) foreground.clear();
        super.onPause();
    }

    private static final class Transfer {
        final Collection.Pair pair;
        final Lib.Item old;
        final java.lang.ref.WeakReference<Dialog> dialog;
        final java.lang.ref.WeakReference<TextView> label;
        int percent;
        boolean done;
        Lib.Item result;

        Transfer(Collection.Pair pair, Lib.Item old, Dialog sheet, TextView label) {
            this.pair = pair;
            this.old = old;
            dialog = new java.lang.ref.WeakReference<>(sheet);
            this.label = new java.lang.ref.WeakReference<>(label);
        }
        void progress(int value) {
            if (done || value <= percent) return;
            percent = Math.min(100,value);
            DownloadRing.update(pair.id,percent);
            TextView line = label.get();
            if (line != null && line.isAttachedToWindow()) line.setText(L.t("Загрузка ") + percent + "%");
        }
        void start(android.content.Context app) {
            Bg.run(() -> {
                Lib.Item loaded = null;
                try {
                    loaded = Collection.download(app, pair, pc -> transferUi.post(() -> progress(pc)));
                    if (old != null) Lib.replace(app,old,loaded);
                } catch (Throwable e) { Store.log(app,L.t("коллекция: ") + e.getMessage()); }
                Lib.Item item = loaded;
                transferUi.post(() -> {
                    result = item;
                    done = true;
                    DownloadRing.update(pair.id,-1);
                    Dialog d = dialog.get();
                    if (d != null && d.isShowing()) try { d.dismiss(); } catch (RuntimeException ignored) { }
                    LibraryPart host = foreground.get();
                    if (host != null) host.deliverTransfer();
                });
            });
        }
    }
```
