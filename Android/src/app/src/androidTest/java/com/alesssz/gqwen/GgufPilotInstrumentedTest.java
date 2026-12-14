package com.alesssz.gqwen;

import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class GgufPilotInstrumentedTest {
    @Test public void serviceIsIsolatedAndPrivate() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        ServiceInfo i=c.getPackageManager().getServiceInfo(new ComponentName(c,InferenceService.class),0);
        assertFalse(i.exported);
        assertTrue((i.flags & ServiceInfo.FLAG_ISOLATED_PROCESS)!=0);
        assertTrue(i.processName.endsWith(":gqwen_gguf"));
    }
    @Test public void malformedDescriptorRejectedBeforeNativeLoadAndServiceExits() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File file=File.createTempFile("bad-gguf-",".gguf",c.getCacheDir());
        try(FileOutputStream out=new FileOutputStream(file)){out.write(new byte[]{1,2,3});}
        CountDownLatch answer=new CountDownLatch(1), dead=new CountDownLatch(1);
        AtomicReference<int[]> stats=new AtomicReference<>();
        AtomicReference<String> message=new AtomicReference<>();
        AtomicReference<Throwable> failure=new AtomicReference<>();
        try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)) {
            ServiceConnection connection=new ServiceConnection(){
                @Override public void onServiceConnected(ComponentName name,IBinder binder) {
                    try {
                        binder.linkToDeath(dead::countDown,0);
                        Message req=Message.obtain(null,InferenceService.START);
                        req.replyTo=new Messenger(new Handler(Looper.getMainLooper(),msg->{
                            if(msg.what==InferenceService.RESPONSE){
                                stats.set(msg.getData().getIntArray("stats"));
                                message.set(msg.getData().getString("text"));
                                answer.countDown();
                            }
                            return true;
                        }));
                        Bundle b=new Bundle();b.putParcelable("base",fd);b.putString("prompt","hola");req.setData(b);
                        new Messenger(binder).send(req);
                    } catch(Throwable e){failure.set(e);answer.countDown();}
                }
                @Override public void onServiceDisconnected(ComponentName name){}
                @Override public void onNullBinding(ComponentName name){failure.set(new AssertionError("Null binder"));answer.countDown();}
            };
            boolean bound=c.bindService(new Intent(c,InferenceService.class),connection,Context.BIND_AUTO_CREATE);
            assertTrue(bound);
            try {
                assertTrue("No response",answer.await(25,TimeUnit.SECONDS));
                assertNull(failure.get());
                assertArrayEquals(new int[]{13,0,0},stats.get());
                assertEquals("",message.get());
                assertTrue("Isolated process did not exit",dead.await(15,TimeUnit.SECONDS));
            } finally {c.unbindService(connection);}
        } finally {assertTrue(file.delete());}
    }
}
