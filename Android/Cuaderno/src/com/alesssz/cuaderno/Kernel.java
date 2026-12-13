package com.alesssz.cuaderno;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** The interpreter never runs in the editor UID. No SAF grants, user files or network. */
public final class Kernel extends Service {
    private static native int init(String apk,String libraries);
    private static native byte[] run(byte[] source);
    private final ExecutorService interpreter=Executors.newSingleThreadExecutor();
    private boolean initialized;
    private final Messenger api=new Messenger(new Handler(Looper.getMainLooper(),msg->{
        if(msg.what==2) { terminate(); return true; }
        if(msg.replyTo==null || msg.what!=1)return true;
        byte[] code=msg.getData().getByteArray("source");
        Messenger reply=msg.replyTo;
        int id=msg.arg1;
        interpreter.execute(()->{
            Message result=Message.obtain(null,3,id,0);
            try {
                if(!initialized) {
                    System.loadLibrary("cell");
                    int rc=init(getApplicationInfo().sourceDir,getApplicationInfo().nativeLibraryDir);
                    if(rc!=0)throw new IllegalStateException("Python "+rc);
                    initialized=true;
                }
                if(code==null || code.length>240000) throw new IllegalArgumentException();
                byte[] output=run(code);
                if(output==null || output.length<1)throw new IllegalStateException("Respuesta inválida");
                result.getData().putString("text",new String(output,StandardCharsets.UTF_8));
            } catch(LinkageError|RuntimeException e) {
                result.arg2=1;
                result.getData().putString("text","1No se pudo iniciar Python. "+e.getClass().getSimpleName()+" "+String.valueOf(e.getMessage()));
            }
            try {reply.send(result);} catch(RemoteException ignored){}
        });
        return true;
    }));
    private void terminate(){android.os.Process.killProcess(android.os.Process.myPid());}
    @Override public IBinder onBind(Intent i){return api.getBinder();}
    @Override public boolean onUnbind(Intent i){terminate();return false;}
    @Override public void onLowMemory(){terminate();}
}
