package com.george.w27wall;

import android.content.Context;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * «Коллекция Fold Flow 2» — наши собственные пары-анимации. Лежат на сервере обновлений,
 * каждая уже разрезана: начало — под внешний экран, продолжение — под внутренний.
 * Список кэшируется: без сети показывается последний полученный.
 */
final class Collection {

    static final class Pair {
        String id, name, work, revision;
        CollectionFiles.Media thumb, cover, inner, phone, phoneThumb;
        long coverBytes, innerBytes, phoneBytes;
        int order;
        String scene = "";
        String group = "", title = "", color = "";
        int swatch;
        List<Pair> colors = java.util.Collections.emptyList();

        String cardTitle() {
            if (!colors.isEmpty()) return title;
            return work.equals("smoke") ? name + " · " + L.t("Серый") : name;
        }

        Pair selected(Context c) {
            if (colors.isEmpty()) return this;
            String saved = Store.prefs(c).getString("collection_color_" + group, "");
            for (Pair p : colors) if (p.work.equals(saved)) return p;
            return colors.get(0);
        }

        boolean matches(String query) {
            java.util.Locale root = java.util.Locale.ROOT;
            if (cardTitle().toLowerCase(root).contains(query)) return true;
            for (Pair p : colors)
                if (p.name.toLowerCase(root).contains(query) || p.color.toLowerCase(root).contains(query)) return true;
            return false;
        }
    }

    // Only collapse cards in the UI. Library, update and format lookups need every work.
    static List<Pair> cards(List<Pair> all) {
        List<Pair> result = new ArrayList<>();
        for (Pair p : all) if (p.colors.isEmpty() || p.colors.get(0) == p) result.add(p);
        return result;
    }

    private static volatile CollectionManifest current;
    private static final Object FETCH = new Object();
    private static long checkedAt = -15000L;

    private static CollectionManifest snapshot(Context c) {
        CollectionManifest result = current;
        if (result != null || c == null) return result;
        synchronized (Collection.class) {
            if (current == null) {
                try { current = CollectionManifest.local(c); }
                catch (Exception missing) {
                    try { current = CollectionManifest.baseline(c); }
                    catch (Exception invalid) { android.util.Log.w("FoldFlow", "Missing collection metadata"); }
                }
            }
            return current;
        }
    }

    static List<Pair> cached(Context c) {
        CollectionManifest list = snapshot(c);
        return list == null ? java.util.Collections.emptyList() : list.pairs;
    }

    /** Fetch on a worker. Cached readers never wait for the network. */
    static List<Pair> load(Context c) {
        synchronized (FETCH) {
            CollectionManifest previous = snapshot(c);
            if (android.os.SystemClock.elapsedRealtime() - checkedAt < 15000L) return cached(c);
            try {
                byte[] data = CollectionFiles.fetchList();
                if (!CollectionManifest.ORIGINAL.equals(CollectionFiles.sha(data))) {
                    CollectionManifest next = new CollectionManifest(data);
                    if (next.version > CollectionManifest.BASE_VERSION
                            && (previous == null || next.version > previous.version)) {
                        CollectionManifest.persist(c, data);
                        current = next;
                    }
                }
            } catch (Exception failed) {
                Store.log(c, L.t("коллекция: ") + failed.getClass().getSimpleName());
            } finally {
                checkedAt = android.os.SystemClock.elapsedRealtime();
            }
            return cached(c);
        }
    }

    static String localName(Context c, String title) {
        CollectionManifest list = snapshot(c);
        if (list == null || !list.names.containsKey(title)) return null;
        boolean wantEn = !L.t("Затмение").equals("Затмение");
        return wantEn == list.english.contains(title) ? title : list.names.get(title);
    }

    /** Лучшие пары — всегда первыми, в этом порядке (по началу id, чтобы новые версии тех же обоев тоже вставали вперёд). */
    private static final String[] TOP = {"morphogenesis_", "metal_", "flower_", "orbits_"};

    static void pin(List<Pair> list) {
        List<Pair> top = new ArrayList<>();
        for (String pre : TOP)
            for (Pair p : list)
                if (p.id.startsWith(pre) && !top.contains(p)) { top.add(p); break; }
        list.removeAll(top);
        list.addAll(0, top);
    }

    static boolean portrait(Context c,Pair p) {
        return p.phone!=null && p.scene.isEmpty() && !Store.foldable(c);
    }
    static String stable(String id) {
        return id.replaceFirst("_p[0-9]+$","").replaceFirst("_(?:v|bl)?[0-9]+$","");
    }
    static String origin(Context c,Pair p) {
        return "col:"+p.revision+(portrait(c,p)?":phone2":"");
    }
    static boolean sameWork(Pair p,Lib.Item it) {
        if (!it.origin.startsWith("col:")) return false;
        String old=it.origin.substring(4).replaceFirst(":phone[0-9]*$","");
        return stable(old).equals(p.work) || old.equals(p.id);
    }
    static boolean otherVariant(Context c,Lib.Item it) {
        if (!"collection".equals(it.tag) || !it.origin.startsWith("col:") || !it.scene.isEmpty()) return false;
        if(it.origin.endsWith(":phone2"))return Store.foldable(c);
        if(Store.foldable(c))return false;
        for (Pair x:cached(c)) if (sameWork(x,it) && x.phone!=null)
            return it.origin.endsWith(":phone2")!=portrait(c,x);
        return false;
    }

    /** Скачать пару и собрать обои (ещё не сохранённые — сохранятся, если применить или нажать «Сохранить»). Не из главного потока. */
    static Lib.Item download(Context c, Pair p, String previous, Updater.Progress prog) throws Exception {
        Lib.Item it = Lib.prepareNew(c, "Fold Flow 2 · " + p.name);
        it.tag = "collection";
        it.origin = origin(c, p);
        it.scene = p.scene;
        boolean live = !p.scene.isEmpty();
        String ext = live ? "jpg" : "mp4";
        boolean phone = portrait(c,p);
        it.ready=true;
        it.previous=previous;
        it.kept=false;
        // Transfer parts share the private staging lifetime, including cold-start cleanup.
        java.io.File dir = it.staging;
        java.io.File a = new java.io.File(dir, "cover.part"), b = new java.io.File(dir, "inner.part");
        long total=p.coverBytes+p.innerBytes;
        int split=phone?95:total>0&&p.coverBytes>0&&p.innerBytes>0?(int)(94*p.coverBytes/total):40;
        boolean complete=false;
        try {
            long estimate = phone ? p.phoneBytes : total;
            if (estimate > 0 && estimate < Long.MAX_VALUE / 3)
                ImportFiles.checkSpace(dir, 2 * estimate);
            (phone ? p.phone : p.cover).download(a,prog==null?null:x->prog.on(x*split/100));
            if (!phone) p.inner.download(b,prog==null?null:x->prog.on(split+x*(94-split)/100));
            try (InputStream in=new java.io.FileInputStream(a)) { it.cover=Lib.importStream(c,it,in,!live,ext); }
            if(prog!=null)prog.on(97);
            // Aliases share one physical file. A wide display may use the inner slot in phone mode.
            if(phone) it.inner=it.cover.copy();
            else try (InputStream in=new java.io.FileInputStream(b)) { it.inner=Lib.importStream(c,it,in,!live,ext); }
            it.base=phone?it.cover:it.inner;
            if (!a.delete() || (!phone && !b.delete())) throw new java.io.IOException("Temporary transfer");
            synchronized (Lib.class) {
                MediaImport.savePrepared(c, it);
                Lib.holdPreview(it.id); // Transfer releases after the main-thread handoff.
            }
            complete=true;
            if(prog!=null)prog.on(100);
            return it;
        } finally {
            a.delete(); b.delete();
            if(!complete) Lib.purge(c,it);
        }
    }

    private Collection() { }
}
