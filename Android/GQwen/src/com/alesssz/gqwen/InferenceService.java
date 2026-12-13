package com.alesssz.gqwen;
import android.app.*;
import android.content.Intent;
import android.os.*;
import android.system.Os;
import android.system.OsConstants;
import java.io.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/** One isolated UID, no provider grants, read-only descriptors only. */
public final class InferenceService extends Service {
    static final int START=1,CANCEL=2,RESPONSE=3;
    private static native byte[] generate(int fd,int lora,byte[] data,int max,int context,int threads,int style,int[] stats);
    private static native void stopNative();
    private final AtomicBoolean stopped=new AtomicBoolean();
    private volatile boolean loaded;
    private boolean started;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Messenger api=new Messenger(new Handler(Looper.getMainLooper(),msg->{
        if(msg.what==CANCEL){abort();return true;}
        if(msg.what!=START||started||msg.replyTo==null)return true;
        started=true;Bundle b=msg.getData();Messenger target=msg.replyTo;
        new Thread(()->run(b,target),"gguf-cpu").start();return true;
    }));
    static boolean lowMemory(ActivityManager manager) {
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();manager.getMemoryInfo(m);
        return m.lowMemory||m.availMem<m.threshold+512*Core.MB;
    }
    void verify(ParcelFileDescriptor f,String expected)throws Exception {
        if(expected.isEmpty())return;
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(f.getFileDescriptor()))){
            byte[] buf=new byte[256*1024];long total=0;
            for(int n;(n=in.read(buf))!=-1;){
                if(stopped.get()||(total+=n)>Library.LIMIT)throw new IOException();
                hash.update(buf,0,n);
            }
        }
        if(!Core.hex(hash.digest()).equals(expected))throw new IOException();
        Os.lseek(f.getFileDescriptor(),0,OsConstants.SEEK_SET);
    }
    private void run(Bundle b,Messenger reply){
        long t=SystemClock.elapsedRealtime();int[] stats={8,0,0}; String answer="";
        try(ParcelFileDescriptor f=b.getParcelable("base");ParcelFileDescriptor l=b.getParcelable("adapter")){
            verify(f,b.getString("hash",""));if(l!=null)verify(l,b.getString("lhash",""));
            System.loadLibrary("gqwen");loaded=true;
            if(!stopped.get()){
                byte[] out=generate(f.getFd(),l==null?-1:l.getFd(),b.getByteArray("prompt"),b.getInt("limit"),b.getInt("ctx"),b.getInt("threads"),b.getInt("style"),stats);
                if(out!=null)answer=Core.visible(new String(out,StandardCharsets.UTF_8));
            }
        }catch(IOException e){stats[0]=13;}catch(Exception|LinkageError e){stats[0]=8;}
        Message res=Message.obtain(null,RESPONSE);Bundle data=res.getData();
        data.putString("text",answer);data.putIntArray("stats",stats);data.putLong("ms",SystemClock.elapsedRealtime()-t);
        try{reply.send(res);}catch(RemoteException ignored){}
        main.postDelayed(this::exit,2000);
    }
    void abort(){stopped.set(true);if(loaded)stopNative();}
    private void exit(){android.os.Process.killProcess(android.os.Process.myPid());}
    @Override public IBinder onBind(Intent i){return api.getBinder();}
    @Override public boolean onUnbind(Intent i){abort();exit();return false;}
    @Override public void onLowMemory(){super.onLowMemory();abort();}
}
