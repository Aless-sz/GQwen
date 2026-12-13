package com.alesssz.gqwen;

import android.app.*;
import android.content.Intent;
import android.os.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/** A fresh, disposable, non-exported process for every generation. */
public final class InferenceService extends Service {
    static final int START = 1, CANCEL = 2, RESPONSE = 3;
    private static native byte[] generate(String dir, boolean adapter, byte[] prompt, int budget, int[] stats);
    private static native void stopNative();
    private final AtomicBoolean stopped = new AtomicBoolean();
    private volatile boolean loaded;
    private boolean started;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Messenger api = new Messenger(new Handler(Looper.getMainLooper(), msg -> {
        if (msg.what == CANCEL) { abort(); return true; }
        if (started || msg.what != START || msg.replyTo == null) return true;
        started = true;
        Bundle data = msg.getData();
        Messenger reply = msg.replyTo;
        new Thread(() -> compute(data,reply), "gguf-cpu").start();
        return true;
    }));

    static boolean lowMemory(ActivityManager manager) {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(m);
        return m.lowMemory || m.availMem < 5504 * Core.MB + m.threshold;
    }

    private void abort() {
        stopped.set(true);
        if (loaded) stopNative();
    }

    private void compute(Bundle request, Messenger reply) {
        long t0 = SystemClock.elapsedRealtime();
        int[] stats = {8,0,0};
        String text = "";
        boolean adapter = new ModelFiles(getFilesDir()).ready(true);
        PowerManager power = getSystemService(PowerManager.class);
        PowerManager.OnThermalStatusChangedListener hot = s -> { if (s >= PowerManager.THERMAL_STATUS_SEVERE) abort(); };
        try {
            if (lowMemory(getSystemService(ActivityManager.class))) stats[0] = 2;
            else if (power.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_SEVERE) stats[0] = 11;
            else {
                power.addThermalStatusListener(hot);
                System.loadLibrary("gqwen");
                loaded = true;
                if (stopped.get()) stats[0] = 1;
                else {
                    byte[] out = generate(getFilesDir().getAbsolutePath(), adapter, request.getByteArray("prompt"),
                        request.getInt("limit"), stats);
                    if (out != null) text = Core.visible(new String(out, StandardCharsets.UTF_8));
                    if (stopped.get()) stats[0] = power.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_SEVERE ? 11 : 1;
                }
            }
        } catch (RuntimeException | LinkageError e) { stats[0] = 8; }
        finally {
            try { power.removeThermalStatusListener(hot); } catch (RuntimeException ignored) {}
        }
        Message result = Message.obtain(null, RESPONSE);
        Bundle b = result.getData();
        b.putString("text", text);
        b.putBoolean("adapter", adapter);
        b.putIntArray("stats", stats);
        b.putLong("ms", SystemClock.elapsedRealtime()-t0);
        try { reply.send(result); } catch (RemoteException ignored) {}
        main.postDelayed(this::exitWorker, 2000);
    }

    private void exitWorker() {
        if (Application.getProcessName().endsWith(":inference")) android.os.Process.killProcess(android.os.Process.myPid());
    }
    @Override public IBinder onBind(Intent intent) { return api.getBinder(); }
    @Override public boolean onUnbind(Intent intent) { abort(); exitWorker(); return false; }
    @Override public void onLowMemory() { super.onLowMemory(); abort(); }
}
