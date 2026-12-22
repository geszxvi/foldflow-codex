package com.george.w27wall;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Резервная копия «Моих обоев» и настроек в один ZIP-файл. */
final class Backup {

    private static void write(ZipOutputStream zip, BackupArchive budget, String name, byte[] data) throws Exception {
        budget.account(name, data.length);
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }

    static void export(Context c, OutputStream os, char[] pass) throws Exception {
        BackupArchive budget = new BackupArchive();
        Set<String> saved = new HashSet<>(), pinned = new HashSet<>();
        try (ZipOutputStream zip = new ZipOutputStream(os)) {
            byte[] index;
            Map<String, ?> prefs;
            synchronized (Lib.class) {
                for (Lib.Item it : Lib.storageSnapshot(c)) if (it.kept || it.ready) {
                    saved.add(it.id);
                    if (Lib.disposablePreview(it)) {
                        Lib.holdPreview(it.id);
                        pinned.add(it.id);
                    }
                }
                index = LibraryIndex.read(c);
                prefs = Store.prefs(c).getAll();
            }
            JSONArray all = index == null ? new JSONArray() : new JSONArray(new String(index, "UTF-8"));
            JSONArray filtered = new JSONArray();
            byte[] buf = new byte[65536];
            for (int i = 0; i < all.length(); i++) {
                JSONObject item = all.getJSONObject(i);
                String id = item.getString("id");
                if (!saved.remove(id)) continue;
                File dir = new File(Lib.root(c), id);
                if (java.nio.file.Files.isSymbolicLink(dir.toPath())) throw new java.io.IOException();
                Set<String> files = new java.util.LinkedHashSet<>();
                for (String key : new String[]{"base", "cover", "inner"}) {
                    JSONObject slot = item.optJSONObject(key);
                    if (slot == null) continue;
                    String src = slot.getString("src");
                    files.add(src);
                    if ("video".equals(slot.optString("type", "video"))) {
                        for (String frame : new String[]{"start", "mid", "end"}) {
                            String name = src + "_" + frame + ".jpg";
                            if (new File(dir, name).isFile()) files.add(name);
                        }
                    }
                }
                if (files.isEmpty()) throw new java.io.IOException();
                for (String name : files) {
                    File file = new File(dir, name);
                    long length = file.length();
                    if (length == 0 || !file.isFile() || java.nio.file.Files.isSymbolicLink(file.toPath()))
                        throw new java.io.IOException();
                    String path = "library/" + id + "/" + name;
                    budget.account(path, length);
                    zip.putNextEntry(new ZipEntry(path));
                    try (InputStream in = new FileInputStream(file)) {
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            if (n <= 0 || n > length) throw new java.io.IOException();
                            zip.write(buf, 0, n);
                            length -= n;
                        }
                        if (length != 0) throw new java.io.IOException();
                    }
                    zip.closeEntry();
                }
                filtered.put(item);
            }
            if (!saved.isEmpty()) throw new java.io.IOException();
            write(zip, budget, "library/index.json", filtered.toString().getBytes("UTF-8"));
            JSONObject p = new JSONObject();
            for (Map.Entry<String, ?> e : prefs.entrySet()) {
                String type = BackupSettings.type(e.getKey());
                if (type.isEmpty()) continue;
                p.put(e.getKey(), new JSONObject().put("t", type).put("v", e.getValue()));
            }
            BackupSettings.parse(p);
            if (pass != null) write(zip, budget, "ai.enc", crypt(true, pass, Ai.uid(c).getBytes("UTF-8")));
            // Write the required settings last. A failed media export must not look complete.
            write(zip, budget, "settings.json", p.toString().getBytes("UTF-8"));
        } finally {
            for (String id : pinned) Lib.releasePreview(id);
            if (!pinned.isEmpty()) WallpaperStorage.schedule(c);
        }
    }

    private static byte[] crypt(boolean encrypt,char[] pass,byte[] data)throws Exception {
        byte[] header=new byte[28];
        if(encrypt)new java.security.SecureRandom().nextBytes(header);
        else System.arraycopy(data,0,header,0,28);
        javax.crypto.spec.PBEKeySpec k=new javax.crypto.spec.PBEKeySpec(pass,java.util.Arrays.copyOf(header,16),250000,256);
        try {
            byte[] key=javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(k).getEncoded();
            javax.crypto.Cipher cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(encrypt?1:2,new javax.crypto.spec.SecretKeySpec(key,"AES"),
                    new javax.crypto.spec.GCMParameterSpec(128,header,16,12));
            if(!encrypt)return cipher.doFinal(data,28,data.length-28);
            byte[] body=cipher.doFinal(data);
            return java.nio.ByteBuffer.allocate(28+body.length).put(header).put(body).array();
        }finally{k.clearPassword();}
    }

    private static final class Plan {
        Map<String, Object> settings;
        JSONArray items=new JSONArray();
        byte[] encrypted;
        String old;
        String summary;
    }

    private static Plan inspect(Context c, android.net.Uri uri, File tmp) throws Exception {
        BackupArchive archive = BackupArchive.inspect(c, uri, tmp);
        Plan plan = new Plan();
        plan.settings = BackupSettings.parse(archive.settings);
        plan.encrypted = archive.encrypted;
        JSONObject legacy = archive.settings.optJSONObject("ai_uid");
        if (legacy != null) plan.old = legacy.optString("v", null);
        Set<String> seen = new HashSet<>();
        for (Lib.Item item : Lib.storageSnapshot(c)) seen.add(item.id);
        List<String> names = new java.util.ArrayList<>();
        File root = Lib.root(c);
        for (int i = 0; i < archive.index.length(); i++) {
            JSONObject item = archive.index.getJSONObject(i);
            String id = item.getString("id");
            if (seen.contains(id) || new File(root, id).exists()) continue;
            plan.items.put(item);
            if (names.size() < 4) names.add(item.optString("name", id));
        }
        Set<String> groups = new java.util.LinkedHashSet<>();
        Map<String, ?> now = Store.prefs(c).getAll();
        for (Map.Entry<String, Object> entry : plan.settings.entrySet()) {
            String k = entry.getKey();
            if (entry.getValue().equals(now.get(k))) continue;
            groups.add(k.startsWith("active_") ? L.t("Экраны") : k.startsWith("fx_") || k.startsWith("adj_")
                    ? L.t("Эффекты") : k.startsWith("sys_") ? L.t("Система")
                    : k.equals("app_lang") ? L.t("Язык") : L.t("Анимация"));
        }
        plan.summary=L.t("Новых обоев · ")+plan.items.length()+"\n"+String.join(", ",names)+(names.size()<plan.items.length()?"…":"")+
                "\n"+L.t("Уже сохранённые обои останутся.")+"\n"+L.t("Изменения настроек · ")+(groups.isEmpty()?"—":String.join(", ",groups));
        return plan;
    }

    private static int restore(Context c, Plan plan, File tmp, boolean transfer, char[] pass) throws Exception {
        Map<String, Object> values = new java.util.LinkedHashMap<>(plan.settings);
        if (transfer) {
            String uid = plan.encrypted != null ? new String(crypt(false, pass, plan.encrypted), "UTF-8") : plan.old;
            if (uid == null || !uid.matches("ff_[A-Za-z0-9]{21}")) throw new java.io.IOException();
            values.put("ai_uid", uid);
        }
        synchronized (Lib.class) {
            Lib.storageSnapshot(c); // finish any previous recovery before preparing a new journal
            File root = Lib.root(c);
            ImportFiles.checkSpace(root, 2 * LibraryIndex.index(c).length() + 16 * ImportFiles.MIB);
            JSONArray merged = new JSONArray();
            List<String> added = new java.util.ArrayList<>();
            File before = LibraryIndex.beginRestore(c);
            try {
                for (int i = 0; i < plan.items.length(); i++) {
                    JSONObject item = plan.items.getJSONObject(i);
                    String id = item.getString("id");
                    File dst = new File(root, id);
                    if (dst.exists() || Lib.get(c, id) != null) continue;
                    File source = new File(tmp, "library/" + id);
                    if (!source.isDirectory() || java.nio.file.Files.isSymbolicLink(source.toPath())
                            || !LibraryIndex.mark(c, id) || !source.renameTo(dst))
                        throw new java.io.IOException("Cannot install backup media");
                    added.add(id);
                    merged.put(item);
                }
                if (!added.isEmpty() && !Lib.mergeBackup(c, merged)) throw new java.io.IOException("Index commit");
                BackupSettings.commit(c, values, before.getName());
            } catch (Exception failed) {
                Lib.rollbackRestore(c);
                for (String id : added) Lib.purgeRemoved(c, id);
                throw failed;
            }
            before.delete(); // the settings receipt also handles a crash before this point
            for (String id : added) LibraryIndex.forget(c, id);
            WallpaperStorage.schedule(c);
            return added.size();
        }
    }

    private static void password(SettingsActivity a,java.util.function.Consumer<char[]> go,Runnable cancel){
        android.widget.EditText field=new android.widget.EditText(a);
        field.setInputType(129);
        field.setSaveEnabled(false);
        field.setHint(L.t("Не менее 10 символов"));
        android.app.AlertDialog d=new android.app.AlertDialog.Builder(a).setTitle(L.t("Пароль для доступа к ИИ"))
                .setView(field).setPositiveButton(android.R.string.ok,null).setNegativeButton(android.R.string.cancel,(x,i)->cancel.run())
                .setOnCancelListener(x->cancel.run()).show();
        d.getButton(-1).setOnClickListener(v->{
            if(field.length()<10){field.setError(field.getHint());return;}
            char[] chars=new char[field.length()];field.getText().getChars(0,chars.length,chars,0);
            field.getText().clear();d.dismiss();go.accept(chars);
        });
    }

    static void open(SettingsActivity a,android.net.Uri uri,int req){
        File tmp=BackupArchive.session(a);
        if(req==HostBase.REQ_TRANSFER)password(a,p->run(a,uri,tmp,true,null,false,p),()->{});
        else run(a,uri,tmp,req==HostBase.REQ_BACKUP_SAVE,null,false,null);
    }

    private static void run(SettingsActivity a,android.net.Uri uri,File tmp,boolean save,Plan plan,boolean transfer,char[] pass){
        if (plan != null) a.cancelPendingRestore = null;
        android.app.Dialog wait=Glass.sheet(a,save?L.t("Сохраняем копию…"):plan==null?L.t("Читаем копию…"):L.t("Восстанавливаем…"),null,new String[]{},null);
        wait.setCancelable(false);
        Bg.run(()->{
            Plan preview=null;
            String message;
            boolean restored=false;
            try{
                if(save){
                    try(OutputStream out=a.getContentResolver().openOutputStream(uri)){export(a,out,pass);}
                    message=L.t("Копия сохранена.");
                }else if(plan==null){
                    preview=inspect(a,uri,tmp);message=preview.summary;
                }else{
                    int n=restore(a,plan,tmp,transfer,pass);
                    restored=true;
                    message=L.t("Готово: добавлено обоев — ")+n+L.t(". Настройки восстановлены.");
                }
            }catch(ImportFiles.Failure limit){
                message=limit.reason==ImportFiles.Reason.SPACE ? L.t("Недостаточно свободного места")
                        : limit.reason==ImportFiles.Reason.SIZE ? L.t("Копия слишком большая. Допустимо до 2 ГиБ распакованных данных, 10 000 записей и 512 МиБ на медиафайл.")
                        : L.t("Не удалось прочитать файл копии.");
            }catch(Exception e){
                message=save?L.t("Не удалось сохранить копию."):transfer?L.t("Проверьте пароль и файл копии."):L.t("Не удалось прочитать файл копии.");
            }finally{
                if(pass!=null)java.util.Arrays.fill(pass,(char)0);
                if(preview==null)BackupArchive.discard(tmp);
            }
            final Plan p=preview;
            final String msg=message;
            final boolean done=restored;
            Runnable drop=()->Bg.run(()->BackupArchive.discard(tmp));
            a.runOnUiThread(()->{
                if(a.isFinishing()||a.isDestroyed()){drop.run();return;}
                wait.dismiss();
                if(p==null){
                    android.app.Dialog d=Glass.sheet(a,L.t("Резервная копия"),msg,new String[]{L.t("Закрыть")},null);
                    if(done){if(transfer)AiPane.resetAccount();d.setOnDismissListener(x->a.recreate());}
                    return;
                }
                if (a.cancelPendingRestore != null) a.cancelPendingRestore.run();
                a.cancelPendingRestore = drop;
                Runnable cancelPlan = () -> {
                    if (a.cancelPendingRestore == drop) {
                        a.cancelPendingRestore = null;
                        drop.run();
                    }
                };
                boolean[] chosen={false};
                boolean ai=p.encrypted!=null||p.old!=null;
                String restore=L.t("Восстановить"),cancel=L.t("Отмена");
                android.app.Dialog d=Glass.sheet(a,L.t("Резервная копия"),msg+(ai?"\n"+L.t("Перенос ИИ заменит текущий доступ."):""),
                        ai?new String[]{restore,L.t("Восстановить вместе с ИИ"),cancel}:new String[]{restore,cancel},i->{
                    if (a.cancelPendingRestore != drop || chosen[0]) return;
                    chosen[0]=true;
                    if(i==0)run(a,uri,tmp,false,p,false,null);
                    else if(ai&&i==1){
                        if(p.encrypted==null)run(a,uri,tmp,false,p,true,null);
                        else password(a, key -> {
                            if (a.cancelPendingRestore == drop) run(a,uri,tmp,false,p,true,key);
                            else java.util.Arrays.fill(key, (char)0);
                        }, cancelPlan);
                    }else cancelPlan.run();
                });
                d.setOnDismissListener(x->{if(!chosen[0])cancelPlan.run();});
            });
        });
    }

    private Backup() { }
}
