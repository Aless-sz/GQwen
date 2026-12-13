package com.alesssz.cuaderno;

import android.content.*;
import android.os.*;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

abstract class Session extends Ui {
    Notebook book=Notebook.empty(true);
    int selected, count;
    private int serial;
    private Messenger interpreter;
    private ServiceConnection link;
    private final ArrayDeque<Integer> queue=new ArrayDeque<>();
    private final Runnable timeout=()->disconnect("Se agotó el tiempo de la celda. Se reinició el intérprete.");
    boolean busy, trusted;
    abstract void display(int at);
    abstract void save();
    abstract void status(String s);
    boolean free(){if(busy)notice("Espera a que termine o detén la celda.");return !busy;}
    void execute(int index, boolean all){
        if(!free())return;
        Runnable action=()->{
            trusted=true;
            if(all){for(int i=0;i<book.cells.length();i++)if(book.code(i)&&!Notebook.source(book.at(i)).trim().isEmpty())queue.add(i);}
            else if(!Notebook.source(book.at(index)).trim().isEmpty())queue.add(index);
            if(queue.isEmpty()){notice("Escribe una instrucción de Python.");return;}
            busy=true;status("Preparando Python…");
            main.postDelayed(timeout,40000);
            if(interpreter!=null){next();return;}
            link=new ServiceConnection(){
                public void onServiceConnected(ComponentName n,IBinder binder){if(link!=this)return;interpreter=new Messenger(binder);next();}
                public void onServiceDisconnected(ComponentName n){if(link==this)disconnect("El sistema cerró Python. Tu código sigue aquí.");}
                public void onNullBinding(ComponentName n){onServiceDisconnected(n);}
                public void onBindingDied(ComponentName n){onServiceDisconnected(n);}
            };
            try {
                if(!bindService(new Intent(this,Kernel.class),link,Context.BIND_AUTO_CREATE))disconnect("No se pudo conectar Python.");
            }catch(RuntimeException e){disconnect("No se pudo abrir el proceso aislado.");}
        };
        if(!trusted||all)confirm(all?"Ejecutar todas":"Ejecutar código","Se usará la CPU del teléfono. Ejecuta solo código de confianza. Esta sesión no tiene conexión con Drive ni con una GPU de Colab.","Ejecutar",action);
        else action.run();
    }
    void next() {
        if(queue.isEmpty()){busy=false;status("Python local · "+count+" ejecuciones");return;}
        final int index=queue.remove();
        final int id=++serial;
        String code=Notebook.source(book.at(index));
        main.removeCallbacks(timeout);main.postDelayed(timeout,40000);
        status("Ejecutando celda "+(index+1)+"…");
        Message req=Message.obtain(null,1,id,0);req.getData().putByteArray("source",code.getBytes(StandardCharsets.UTF_8));
        req.replyTo=new Messenger(new Handler(Looper.getMainLooper(),msg->{
            if(!busy || id!=serial || msg.arg1!=id)return true;
            main.removeCallbacks(timeout);
            String answer=msg.getData().getString("text","");
            if(answer.length()<1 || answer.length()>100000){disconnect("Respuesta no válida.");return true;}
            boolean error=answer.charAt(0)!='0';
            Notebook.result(book.at(index),answer.substring(1),error,++count);
            if(error)queue.clear();
            save();display(index);
            if(msg.arg2!=0)disconnect("Python no pudo arrancar.");
            else if(error){busy=false;status("Revisa la salida de la celda "+(index+1));}
            else next();
            return true;
        }));
        try {interpreter.send(req);}catch(RemoteException e){disconnect("La sesión se cerró.");}
    }
    void disconnect(String note){
        main.removeCallbacks(timeout);serial++;queue.clear();count=0;busy=false;
        if(interpreter!=null)try{interpreter.send(Message.obtain(null,2));}catch(RemoteException ignored){}
        interpreter=null;
        ServiceConnection old=link;link=null;
        if(old!=null)try{unbindService(old);}catch(IllegalArgumentException ignored){}
        if(!note.isEmpty())status(note);
    }
    @Override protected void onDestroy(){disconnect("");super.onDestroy();}
}
