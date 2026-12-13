package com.alesssz.cuaderno;

import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.AtomicFile;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

abstract class Documents extends Session {
    private static final ExecutorService disk=Executors.newSingleThreadExecutor();
    private static final int PICK=31,EXPORT=32;
    private AtomicFile draft;
    boolean loaded,modified;
    private int revision;
    private int exportRevision;
    private byte[] pending;
    private boolean exportPrivate;
    void restore(){
        draft=new AtomicFile(new File(getNoBackupFilesDir(),"current.json"));
        disk.execute(()->{
            try {
                boolean fresh=!draft.getBaseFile().exists();
                Notebook value;
                if(fresh)value=Notebook.empty(true);
                else {
                    JSONObject data=new JSONObject(new String(draft.readFully(),StandardCharsets.UTF_8));
                    value=Notebook.parse(data.getJSONObject("book").toString(),data.optString("name","Mi cuaderno"));
                }
                runOnUiThread(()->{if(!isDestroyed()){loaded=true;book=value;trusted=fresh;modified=!fresh;display(0);}});
            }catch(Exception e){draft=new AtomicFile(new File(getNoBackupFilesDir(),"recovered.json"));runOnUiThread(()->{loaded=true;display(0);notice("No se pudo abrir el borrador. Se conservará sin cambios.");
            });}
        });
    }
    @Override void save(){
        modified=true;
        int ticket=++revision;
        JSONObject data=Notebook.put(new JSONObject(),"name",book.name);Notebook.put(data,"book",book.root);
        byte[] bytes=data.toString().getBytes(StandardCharsets.UTF_8);
        disk.execute(()->{
            FileOutputStream out=null;
            try{
                if(bytes.length>16*1024*1024)throw new IOException();
                out=draft.startWrite();out.write(bytes);draft.finishWrite(out);
            }catch(Exception e){
                if(out!=null)draft.failWrite(out);
                runOnUiThread(()->{if(revision==ticket)status("No se guardó el borrador. Exporta una copia.");});
            }
        });
    }
    void replace(Runnable action) {
        if(!free())return;
        if(modified)confirm("¿Cambiar de cuaderno?","Se reemplazará el borrador de este teléfono. Exporta antes si quieres conservar tus cambios.","Continuar",action);
        else action.run();
    }
    void newBook(){replace(()->{disconnect("");book=Notebook.empty(false);trusted=true;save();display(0);});}
    void pick(){
        replace(()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try{startActivityForResult(i,PICK);}catch(ActivityNotFoundException e){notice("No hay selector de archivos.");}
        });
    }
    void export(){
        if(!free())return;
        try{
            exportPrivate=prefs.getBoolean("private",false);
            pending=book.export(exportPrivate).getBytes(StandardCharsets.UTF_8);exportRevision=revision;
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,book.name+"-copia.ipynb");
            startActivityForResult(i,EXPORT);
        }catch(Exception e){pending=null;notice("No se pudo preparar la copia.");}
    }
    @Override protected void onActivityResult(int code,int result,Intent i){
        super.onActivityResult(code,result,i);
        if(result!=Activity.RESULT_OK||i==null||i.getData()==null){pending=null;return;}
        Uri u=i.getData();if(!"content".equals(u.getScheme()))return;
        if(code==PICK){
            int before=revision;
            status("Abriendo archivo…");
            disk.execute(()->{
                try {
                    String name="Cuaderno";
                    try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                        if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)name=c.getString(0);
                    }
                    String contents=Notebook.read(getContentResolver().openInputStream(u));
                    Notebook n=Notebook.parse(contents,name.replaceFirst("(?i)\\.ipynb$",""));
                    runOnUiThread(()->{
                        if(isDestroyed() || before!=revision || busy || !layers.isEmpty()){notice("El borrador cambió. Intenta abrirlo otra vez.");return;}
                        disconnect("");trusted=false;book=n;save();display(0);status("Copia local · revisa el código antes de ejecutar");
                    });
                }catch(Exception|StackOverflowError e){runOnUiThread(()->status("No se abrió. Usa .ipynb v4 de hasta 8 MiB."));}
            });
        }else if(code==EXPORT){
            if(pending==null){notice("Elige de nuevo el destino.");return;}
            byte[] payload=pending;pending=null;
            int at=exportRevision;boolean privacy=exportPrivate;
            disk.execute(()->{
                try{
                    try(OutputStream os=getContentResolver().openOutputStream(u,"wt")){
                        if(os==null)throw new IOException();os.write(payload);
                    }
                    runOnUiThread(()->{if(at==revision&&!privacy)modified=false;notice(privacy?"Copia sin salidas guardada":"Copia guardada");});
                } catch(Exception e){runOnUiThread(()->notice("No se pudo escribir la copia. Se mantiene el borrador."));}
            });
        }
    }
}
