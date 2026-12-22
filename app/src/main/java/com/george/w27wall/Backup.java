package com.george.w27wall;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Резервная копия «Моих обоев» и настроек в один ZIP-файл. */
final class Backup {

    private static boolean settingKey(String k) {
        return k.startsWith("fx_") || k.startsWith("sys_") || k.startsWith("active_")
                || k.startsWith("adj_") || k.equals("app_lang") || k.equals(Store.KEY_MODE) || k.equals(Store.KEY_HOLD) || k.equals(Store.KEY_SPEED);
    }

    static void export(Context c, OutputStream os, char[] pass) throws Exception {
        // Pin only the previews used by this archive. Don't block cache I/O on the provider.
        Set<String> saved = new HashSet<>(), pinned = new HashSet<>();
        try (ZipOutputStream z = new ZipOutputStream(os)) {
            File root = Lib.root(c);
            byte[] buf = new byte[1 << 16];
            synchronized (Lib.class) {
                for (Lib.Item it : Lib.storageSnapshot(c)) if (it.kept || it.ready) {
                    saved.add(it.id);
                    if (Lib.disposablePreview(it)) {
                        Lib.holdPreview(it.id);
                        pinned.add(it.id);
                    }
                }
            }
            File[] dirs = root.listFiles();
            if (dirs != null) for (File d : dirs) {
                if (d.isDirectory()) {
                    if(!saved.contains(d.getName()))continue;
                    File[] fs = d.listFiles();
                    if (fs == null) continue;
                    for (File f : fs) {
                        if (f.getName().endsWith("_rev.mp4")) continue;     // обратные видео пересоздадутся сами
                        z.putNextEntry(new ZipEntry("library/" + d.getName() + "/" + f.getName()));
                        try (InputStream in = new FileInputStream(f)) { int n; while ((n = in.read(buf)) > 0) z.write(buf, 0, n); }
                        z.closeEntry();
                    }
                } else if (d.getName().equals("index.json")) {
                    z.putNextEntry(new ZipEntry("library/index.json"));
                    JSONArray all=new JSONArray(new String(java.nio.file.Files.readAllBytes(d.toPath()),"UTF-8"));
                    JSONArray filtered=new JSONArray();
                    for(int i=0;i<all.length();i++)if(saved.contains(all.getJSONObject(i).getString("id")))filtered.put(all.getJSONObject(i));
                    z.write(filtered.toString().getBytes("UTF-8"));
                    z.closeEntry();
                }
            }
            JSONObject p = new JSONObject();
            for (Map.Entry<String, ?> e : Store.prefs(c).getAll().entrySet()) {
                if (!settingKey(e.getKey())) continue;
                Object v = e.getValue();
                JSONObject o = new JSONObject();
                o.put("t", v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l" : "s");
                o.put("v", v);
                p.put(e.getKey(), o);
            }
            z.putNextEntry(new ZipEntry("settings.json"));
            z.write(p.toString().getBytes("UTF-8"));
            z.closeEntry();
            if(pass!=null){
                z.putNextEntry(new ZipEntry("ai.enc"));
                z.write(crypt(true,pass,Ai.uid(c).getBytes("UTF-8")));
                z.closeEntry();
            }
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
        JSONObject settings;
        JSONArray items=new JSONArray();
        byte[] encrypted;
        String old;
        String summary;
    }

    private static byte[] read(InputStream is,int max)throws Exception {
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        byte[] buf=new byte[8192];int n;
        while((n=is.read(buf))>0){
            if(out.size()+n>max)throw new java.io.IOException();
            out.write(buf,0,n);
        }
        return out.toByteArray();
    }

    // Extract into an isolated folder. No files become visible until confirmed.
    private static Plan inspect(Context c,android.net.Uri uri,File tmp)throws Exception {
        Plan plan=new Plan();
        JSONArray arr=null;
        try(ZipInputStream z=new ZipInputStream(c.getContentResolver().openInputStream(uri))){
            ZipEntry e;byte[] buf=new byte[65536];
            while((e=z.getNextEntry())!=null){
                String name=e.getName();
                if(e.isDirectory())continue;
                if(name.equals("settings.json"))plan.settings=new JSONObject(new String(read(z,1048576),"UTF-8"));
                else if(name.equals("ai.enc"))plan.encrypted=read(z,256);
                else if(name.equals("library/index.json"))arr=new JSONArray(new String(read(z,16777216),"UTF-8"));
                else if(name.matches("library/[a-zA-Z0-9_-]+/[a-zA-Z0-9_][a-zA-Z0-9_.-]*")){
                    File out=new File(tmp,name);
                    out.getParentFile().mkdirs();
                    try(OutputStream os=new FileOutputStream(out)){
                        int n;while((n=z.read(buf))>0){
                            if(out.getParentFile().getUsableSpace()<33554432L)throw new java.io.IOException();
                            os.write(buf,0,n);
                        }
                    }
                }
            }
        }
        if(plan.settings==null)throw new java.io.IOException();
        JSONObject legacy=plan.settings.optJSONObject("ai_uid");
        if(legacy!=null)plan.old=legacy.optString("v",null);
        Set<String> seen=new HashSet<>();
        for(Lib.Item it:Lib.all(c))seen.add(it.id);
        java.util.List<String> names=new java.util.ArrayList<>();
        if(arr!=null)for(int i=0;i<arr.length();i++){
            JSONObject o=arr.getJSONObject(i);
            String id=o.getString("id");
            if(!id.matches("[a-zA-Z0-9_-]+")||!seen.add(id))continue;
            File dir=new File(tmp,"library/"+id);
            if(!dir.isDirectory()||new File(Lib.root(c),id).exists())continue;
            boolean found=false;
            for(String slot:new String[]{"base","cover","inner"}){
                JSONObject s=o.optJSONObject(slot);
                if(s==null)continue;
                String src=s.getString("src");
                if(!src.matches("[a-zA-Z0-9_][a-zA-Z0-9_.-]*")||!new File(dir,src).isFile())
                    throw new java.io.IOException();
                found=true;
            }
            if(!found)continue;
            o.remove("previous");
            plan.items.put(o);
            if(names.size()<4)names.add(o.optString("name",id));
        }
        Set<String> groups=new java.util.LinkedHashSet<>();
        Map<String,?> now=Store.prefs(c).getAll();
        for(java.util.Iterator<String> it=plan.settings.keys();it.hasNext();){
            String k=it.next();
            if(!settingKey(k))continue;
            Object v=plan.settings.getJSONObject(k).get("v");
            String type=plan.settings.getJSONObject(k).getString("t");
            Object old=now.get(k);
            if((old instanceof Boolean&&!"b".equals(type))||(old instanceof Integer&&!"i".equals(type))||
               (old instanceof Long&&!"l".equals(type))||(old instanceof String&&!"s".equals(type))||
               (k.equals(Store.SYS_ROTATE_EVERY)&&!String.valueOf(v).matches("1|6|24")))throw new java.io.IOException();
            if(v.equals(old))continue;
            groups.add(k.startsWith("active_")?L.t("Экраны"):k.startsWith("fx_")||k.startsWith("adj_")?L.t("Эффекты"):
                    k.startsWith("sys_")?L.t("Система"):k.equals("app_lang")?L.t("Язык"):L.t("Анимация"));
        }
        plan.summary=L.t("Новых обоев · ")+plan.items.length()+"\n"+String.join(", ",names)+(names.size()<plan.items.length()?"…":"")+
                "\n"+L.t("Уже сохранённые обои останутся.")+"\n"+L.t("Изменения настроек · ")+(groups.isEmpty()?"—":String.join(", ",groups));
        return plan;
    }

    private static int restore(Context c,Plan plan,File tmp,boolean transfer,char[] pass)throws Exception{
        SharedPreferences.Editor ed=Store.prefs(c).edit();
        java.util.Map<String,String> screens = new java.util.HashMap<>();
        if(transfer){
            String uid=plan.encrypted!=null?new String(crypt(false,pass,plan.encrypted),"UTF-8"):plan.old;
            if(uid==null||!uid.matches("ff_[A-Za-z0-9]{21}"))throw new java.io.IOException();
            ed.putString("ai_uid",uid);
        }
        for(java.util.Iterator<String> it=plan.settings.keys();it.hasNext();){
            String k=it.next();
            if(!settingKey(k))continue;
            JSONObject o=plan.settings.getJSONObject(k);
            if(k.startsWith("active_")){
                String id=o.getString("v");
                if (LibraryIndex.safeId(id)) screens.put(k, id);
                continue;
            }
            switch(o.getString("t")){
                case "b":ed.putBoolean(k,o.getBoolean("v"));break;
                case "i":ed.putInt(k,o.getInt("v"));break;
                case "l":ed.putLong(k,o.getLong("v"));break;
                case "s":ed.putString(k,o.getString("v"));break;
            }
        }
        synchronized(Lib.class){
            JSONArray merged=new JSONArray();
            List<File> added=new java.util.ArrayList<>();
            try{
                for(int i=0;i<plan.items.length();i++){
                    JSONObject o=plan.items.getJSONObject(i);
                    String id=o.getString("id");
                    File dst=new File(Lib.root(c),id);
                    if(dst.exists()||Lib.get(c,id)!=null)continue;
                    if(!LibraryIndex.mark(c,id) || !new File(tmp,"library/"+id).renameTo(dst))
                        throw new java.io.IOException();
                    added.add(dst);merged.put(o);
                }
                if(!added.isEmpty() && !Lib.mergeBackup(c,merged))throw new java.io.IOException();
            }catch(Exception e){for(File dir:added)Lib.purgeRemoved(c, dir.getName());throw e;}
            for(File dir:added)LibraryIndex.forget(c,dir.getName());
            for (Map.Entry<String,String> screen : screens.entrySet())
                if (Lib.available(c, screen.getValue())) ed.putString(screen.getKey(), screen.getValue());
            if(!ed.putLong("library_rev",System.currentTimeMillis()).commit())throw new java.io.IOException();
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
        File tmp=new File(a.getCacheDir(),"restore-"+java.util.UUID.randomUUID());
        if(req==HostBase.REQ_TRANSFER)password(a,p->run(a,uri,tmp,true,null,false,p),()->{});
        else run(a,uri,tmp,req==HostBase.REQ_BACKUP_SAVE,null,false,null);
    }

    private static void run(SettingsActivity a,android.net.Uri uri,File tmp,boolean save,Plan plan,boolean transfer,char[] pass){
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
            }catch(Exception e){
                message=save?L.t("Не удалось сохранить копию."):transfer?L.t("Проверьте пароль и файл копии."):L.t("Не удалось прочитать файл копии.");
            }finally{
                if(pass!=null)java.util.Arrays.fill(pass,(char)0);
                if(preview==null)deleteTree(tmp);
            }
            final Plan p=preview;
            final String msg=message;
            final boolean done=restored;
            Runnable drop=()->Bg.run(()->deleteTree(tmp));
            a.runOnUiThread(()->{
                if(a.isFinishing()||a.isDestroyed()){drop.run();return;}
                wait.dismiss();
                if(p==null){
                    android.app.Dialog d=Glass.sheet(a,L.t("Резервная копия"),msg,new String[]{L.t("Закрыть")},null);
                    if(done){if(transfer)AiPane.resetAccount();d.setOnDismissListener(x->a.recreate());}
                    return;
                }
                boolean[] chosen={false};
                boolean ai=p.encrypted!=null||p.old!=null;
                String restore=L.t("Восстановить"),cancel=L.t("Отмена");
                android.app.Dialog d=Glass.sheet(a,L.t("Резервная копия"),msg+(ai?"\n"+L.t("Перенос ИИ заменит текущий доступ."):""),
                        ai?new String[]{restore,L.t("Восстановить вместе с ИИ"),cancel}:new String[]{restore,cancel},i->{
                    chosen[0]=true;
                    if(i==0)run(a,uri,tmp,false,p,false,null);
                    else if(ai&&i==1){
                        if(p.encrypted==null)run(a,uri,tmp,false,p,true,null);
                        else password(a,key->run(a,uri,tmp,false,p,true,key),drop);
                    }else drop.run();
                });
                d.setOnDismissListener(x->{if(!chosen[0])drop.run();});
            });
        });
    }

    private static void deleteTree(File f) {
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) deleteTree(x);
        f.delete();
    }

    private Backup() { }
}
