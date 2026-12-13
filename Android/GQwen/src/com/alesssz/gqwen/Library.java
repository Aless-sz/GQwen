package com.alesssz.gqwen;

import android.content.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.system.*;
import org.json.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.*;

/** Index by content, never by a provider supplied path or filename. */
final class Library {
    static final long LIMIT=64L<<30;
    static final String[] FORMATS={"Auto","ChatML","Llama 3","Gemma","Mistral","Texto plano"};
    final Context app; final SharedPreferences index;
    final File dir;
    Library(Context c){
        app=c.getApplicationContext();index=c.getSharedPreferences("models_v2",0);
        dir=new File(app.getNoBackupFilesDir(),"weights");dir.mkdirs();
    }
    static String human(long bytes){
        return bytes>=1024*Core.MB?String.format(Locale.US,"%.2f GiB",bytes/(1024.*Core.MB)):String.format(Locale.US,"%.1f MiB",bytes/(double)Core.MB);
    }
    JSONObject get(String id) {
        if(!id.matches("[a-f0-9]{64}"))return null;
        try{return new JSONObject(index.getString(id,""));}catch(Exception e){return null;}
    }
    JSONObject current(){return get(index.getString("active",""));}
    boolean ready(boolean adapter) {
        JSONObject x=current();return x!=null&&(!adapter||get(x.optString("lora"))!=null);
    }
    String label(){JSONObject b=current();return b==null?"Elegir modelo":b.optString("name");}
    ArrayList<JSONObject> entries(){
        ArrayList<JSONObject> out=new ArrayList<>();
        for(String key:index.getAll().keySet()){JSONObject o=get(key);if(o!=null)out.add(o);}
        out.sort(Comparator.comparing(o->o.optString("name")));return out;
    }
    void select(String id){index.edit().putString("active",id).apply();}
    void update(JSONObject o){index.edit().putString(o.optString("id"),o.toString()).apply();}
    static JSONObject set(JSONObject o,String key,Object value){try{return o.put(key,value);}catch(JSONException e){throw new IllegalArgumentException(e);}}
    File privateFile(String hash){
        if(!hash.matches("[a-f0-9]{64}"))throw new IllegalArgumentException();
        return new File(dir,hash+".gguf");
    }
    ParcelFileDescriptor open(JSONObject o)throws IOException {
        String link=o.optString("uri");
        try {
            ParcelFileDescriptor fd=link.isEmpty()?ParcelFileDescriptor.open(privateFile(o.optString("id")),ParcelFileDescriptor.MODE_READ_ONLY):
                app.getContentResolver().openFileDescriptor(Uri.parse(link),"r");
            if(fd==null)throw new IOException();
            if(fd.getStatSize()!=o.optLong("bytes")){fd.close();throw new IOException("Cambió el tamaño de "+o.optString("name")+". Vuelve a importarlo.");}
            return fd;
        }catch(FileNotFoundException|SecurityException e){throw new IOException("No se puede abrir "+o.optString("name")+". Restaura el archivo o vuelve a elegirlo.");}
    }
    synchronized void remove(JSONObject o)throws IOException {
        String id=o.optString("id");SharedPreferences.Editor e=index.edit().remove(id);
        if(id.equals(index.getString("active","")))e.remove("active");
        for(JSONObject b:entries())if(id.equals(b.optString("lora")))e.putString(b.optString("id"),set(b,"lora","").toString());
        if(!e.commit())throw new IOException("No se pudo actualizar la biblioteca.");
        if(o.optString("uri").isEmpty()) {
            File f=privateFile(id);if(f.exists()&&!f.delete())throw new IOException("La copia privada sigue ocupando espacio.");
        }else release(Uri.parse(o.optString("uri")));
    }
    void release(Uri u){try{app.getContentResolver().releasePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}}
    boolean canLink(Uri u) {
        if(u==null||!"com.android.externalstorage.documents".equals(u.getAuthority()))return false;
        try(ParcelFileDescriptor p=app.getContentResolver().openFileDescriptor(u,"r")){
            if(p==null||p.getStatSize()<32||!OsConstants.S_ISREG(Os.fstat(p.getFileDescriptor()).st_mode))return false;
            Os.lseek(p.getFileDescriptor(),0,OsConstants.SEEK_SET);
            app.getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            return true;
        }catch(Exception e){return false;}
    }
    static long estimate(JSONObject x){return Gguf.estimate(x.optLong("bytes"),x.optInt("ctx"),x.optInt("blocks"),x.optInt("embed"),x.optInt("heads"),x.optInt("kv"));}
    // kind 0 = external GGUF, 1 = strictly pinned reference, 2 = strictly pinned adapter.
    synchronized String install(Uri u,InputStream net,String expected,int kind,boolean link,BooleanSupplier cancelled,LongConsumer progress)throws Exception{
        boolean linked=link&&canLink(u);
        File temp=new File(dir,"incoming.part");
        boolean retain=false;
        try {
            if(link&&!linked)throw new IOException("Ese proveedor no ofrece acceso local persistente. Elige Copia privada.");
            if(linked){
                for(JSONObject entry:entries()) if(u.toString().equals(entry.optString("uri"))){retain=true;throw new IOException("Ese documento ya está vinculado. Para cambiar su contenido, quita el vínculo anterior.");}
            }
            byte[] buf=new byte[256*1024];long total=0,next=0;Gguf meta;
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            try(InputStream from=net!=null?net:app.getContentResolver().openInputStream(u)){
                if(from==null)throw new IOException("El proveedor no entregó el archivo.");
                try(BufferedInputStream input=new BufferedInputStream(new java.security.DigestInputStream(from,md),buf.length);
                    FileOutputStream out=linked?null:new FileOutputStream(temp)){
                    if(linked) {
                        long size;
                        try(ParcelFileDescriptor fd=app.getContentResolver().openFileDescriptor(u,"r")){size=fd.getStatSize();}
                        if(size>LIMIT)throw new IOException("Archivo superior a 64 GiB.");
                        // Sequential digest, including bytes skipped by the metadata reader in its own second pass.
                    }
                    for(int n;(n=input.read(buf))!=-1;){
                        if(cancelled.getAsBoolean())throw new InterruptedIOException();
                        if(total==0 && n>=4 && (buf[0]!='G'||buf[1]!='G'||buf[2]!='U'||buf[3]!='F'))throw new IOException("Cabecera inválida. Selecciona el archivo GGUF completo.");
                        total+=n;
                        if(total>LIMIT)throw new IOException("Archivo superior a 64 GiB.");
                        if(total>=next){if(!linked&&dir.getUsableSpace()<160*Core.MB)throw new IOException("Espacio insuficiente. Prueba Vincular desde el almacenamiento interno.");progress.accept(total/Core.MB);next=total+8*Core.MB;}
                        if(out!=null)out.write(buf,0,n);
                    }
                    if(out!=null)out.getFD().sync();
                }
            }
            if(cancelled.getAsBoolean())throw new InterruptedIOException();
            byte[] digest=md.digest();String id=Core.hex(digest);
            boolean base=Core.trusted(digest,false),adapter=Core.trusted(digest,true);
            if((kind==1&&!base)||(kind==2&&!adapter))throw new IOException("SHA-256 diferente de la referencia oficial. No se reemplazó ningún modelo.");
            if(!expected.isEmpty()&&!id.equalsIgnoreCase(expected))throw new IOException("La huella SHA-256 difiere de la publicada. Descarga descartada.");
            if(get(id)!=null)throw new IOException("Ese contenido ya está registrado. No se duplicó.");
            try(InputStream header=new BufferedInputStream(linked?app.getContentResolver().openInputStream(u):new FileInputStream(temp),131072)){meta=Gguf.read(header,total);}
            if((base&&meta.lora)||(adapter&&!meta.lora))throw new IOException("El tipo de archivo oficial no coincide.");
            JSONObject obj=new JSONObject().put("name",meta.name).put("id",id).put("bytes",total).put("adapter",meta.lora)
                .put("arch",meta.arch).put("quant",meta.quant).put("official",base||adapter).put("uri",linked?u.toString():"")
                .put("version",meta.version).put("tensors",meta.tensors).put("train",meta.train).put("template",meta.template)
                .put("blocks",meta.blocks).put("embed",meta.embed).put("heads",meta.heads).put("kv",meta.kv)
                .put("ctx",meta.train>=512?Math.min(meta.train,2048):2048).put("threads",4).put("style",0);
            if(cancelled.getAsBoolean())throw new InterruptedIOException();
            if(!linked)java.nio.file.Files.move(temp.toPath(),privateFile(id).toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            SharedPreferences.Editor ed=index.edit().putString(id,obj.toString());
            if(!meta.lora&&current()==null)ed.putString("active",id);
            if(!ed.commit()){if(!linked)privateFile(id).delete();throw new IOException("No se pudo guardar el índice.");}
            retain=true;
            return (meta.lora?"LoRA registrado · actívalo en su modelo":"Modelo registrado")+" · "+meta.arch+" · "+human(total);
        } finally {temp.delete();if(linked&&!retain)release(u);}
    }
}
