package com.alesssz.gqwen;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/** One request, isolated UID, read-only descriptors; no network or provider grants. */
public final class InferenceService extends Service {
    public static final int START=1, CANCEL=2, RESPONSE=3;
    private static native byte[] generate(int fd,int lora,byte[] data,int max,int context,int threads,int style,int[] stats);
    private static native void stopNative();
    private final AtomicBoolean stopped = new AtomicBoolean();
    private volatile boolean loaded;
    private boolean started;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Messenger api = new Messenger(new Handler(Looper.getMainLooper(), msg -> {
        if (msg.what == CANCEL) { abort(); exit(); return true; }
        if (msg.what != START || started || msg.replyTo == null) return true;
        started = true;
        Bundle b = msg.getData();
        Messenger reply = msg.replyTo;
        new Thread(() -> run(b,reply), "gqwen-gguf-cpu").start();
        return true;
    }));
    private StructStat verify(ParcelFileDescriptor f, boolean adapter) throws Exception {
        if (f == null) throw new IOException("Missing file");
        StructStat before = Os.fstat(f.getFileDescriptor());
        long size = adapter ? GgufPilotSpec.LORA_BYTES : GgufPilotSpec.BASE_BYTES;
        int flags = Os.fcntlInt(f.getFileDescriptor(), OsConstants.F_GETFL, 0);
        if (!OsConstants.S_ISREG(before.st_mode) || before.st_size != size ||
                (flags & OsConstants.O_ACCMODE) != OsConstants.O_RDONLY)
            throw new IOException("Invalid descriptor");
        Os.lseek(f.getFileDescriptor(), 0, OsConstants.SEEK_SET);
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        long total = 0;
        try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(
                ParcelFileDescriptor.dup(f.getFileDescriptor()))) {
            byte[] buf = new byte[256 * 1024];
            for (int n; (n=in.read(buf)) != -1;) {
                if (stopped.get() || (total += n) > size) throw new IOException("Cancelled or oversized");
                hash.update(buf,0,n);
            }
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte x : hash.digest()) hex.append(String.format(Locale.ROOT,"%02x",x & 255));
        if (!GgufPilotSpec.matches(total,hex.toString(),adapter) ||
                !same(before,Os.fstat(f.getFileDescriptor()))) throw new IOException("SHA-256 mismatch");
        Os.lseek(f.getFileDescriptor(),0,OsConstants.SEEK_SET);
        return before;
    }
    private static boolean same(StructStat a,StructStat b) {
        return a.st_dev==b.st_dev && a.st_ino==b.st_ino && a.st_size==b.st_size &&
                a.st_mtime==b.st_mtime && a.st_ctime==b.st_ctime;
    }
    private void run(Bundle b, Messenger reply) {
        long t=SystemClock.elapsedRealtime();
        int[] stats={8,0,0};
        String answer="";
        try (ParcelFileDescriptor f=b.getParcelable("base");
             ParcelFileDescriptor l=b.getParcelable("adapter")) {
            String q=b.getString("prompt");
            if (!GgufPilotSpec.validPrompt(q)) throw new IOException("Invalid prompt");
            StructStat model=verify(f,false), adapter=l==null?null:verify(l,true);
            if (stopped.get()) throw new IOException("Cancelled");
            System.loadLibrary("gqwen");
            loaded=true;
            if (!stopped.get()) {
                byte[] out=generate(f.getFd(),l==null?-1:l.getFd(),GgufPilotSpec.wire(q),
                        GgufPilotSpec.BUDGET,GgufPilotSpec.CONTEXT,GgufPilotSpec.THREADS,0,stats);
                if (!same(model,Os.fstat(f.getFileDescriptor())) ||
                        (l!=null && !same(adapter,Os.fstat(l.getFileDescriptor()))))
                    throw new IOException("File changed");
                if (out!=null) answer=new String(out,StandardCharsets.UTF_8);
            }
        } catch (IOException e) { stats[0]=13; answer=""; }
          catch (Exception | LinkageError e) { stats[0]=8; answer=""; }
        if (stopped.get()) { stats[0]=1; answer=""; }
        Message res=Message.obtain(null,RESPONSE);
        Bundle data=res.getData();
        data.putString("text",answer); data.putIntArray("stats",stats);
        data.putLong("ms",SystemClock.elapsedRealtime()-t);
        try { reply.send(res); } catch (RemoteException ignored) {}
        main.postDelayed(this::exit,2000);
    }
    private void abort() { stopped.set(true); if (loaded) stopNative(); }
    private void exit() { android.os.Process.killProcess(android.os.Process.myPid()); }
    @Override public IBinder onBind(Intent i) { return api.getBinder(); }
    @Override public boolean onUnbind(Intent i) { abort(); exit(); return false; }
    @Override public void onLowMemory() { super.onLowMemory(); abort(); exit(); }
}
